package com.dreamcore.event;

import com.dreamcore.DreamCore;
import com.dreamcore.config.DreamConfig;
import com.dreamcore.data.PlayerDreamData;
import com.dreamcore.dream.DreamService;
import com.dreamcore.dream.DreamSettlement;
import com.dreamcore.dream.DreamTheatre;
import com.dreamcore.registry.DreamEffects;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Framework-side hooks: falling asleep, the drowsiness clock, and cleanup on logout. */
@EventBusSubscriber(modid = DreamCore.MODID)
public final class CoreEvents {

    private static long ticks;
    /** Players already dreamed for during their current sleep, so one nap is one dream. */
    private static final Set<UUID> DREAMED_THIS_SLEEP = new HashSet<>();
    /**
     * When each player last lay down in a bed. A wake-up fires for anyone, including someone another
     * mod, a command or a damage tick pulled out of bed without a night behind them; only a bed makes
     * a night, so the dream trigger asks this table instead of the wake event alone.
     */
    private static final Map<UUID, Long> LAY_DOWN = new HashMap<>();
    /** Vanilla can fire more than one wake in a row for one sleep; a second night must not start. */
    private static final Map<UUID, Long> LAST_WAKE = new HashMap<>();

    private CoreEvents() {
    }

    /**
     * Records that a sleep attempt got past every mod's veto. Fired with LOWEST so the final verdict of
     * the chain is the one that counts: a pack that blocks the bed leaves no entry behind.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCanSleep(CanPlayerSleepEvent event) {
        if (event.getProblem() == null) {
            LAY_DOWN.put(event.getEntity().getUUID(), ticks);
        }
    }

    /** If the whole sleep lasted a single tick, the tick poll never saw it: dream on waking instead. */
    @SubscribeEvent
    public static void onWake(PlayerWakeUpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Long lastWake = LAST_WAKE.get(player.getUUID());
        if (lastWake != null && ticks - lastWake < DreamConfig.wakeCooldownTicks()) {
            return;
        }
        LAST_WAKE.put(player.getUUID(), ticks);
        boolean dreamedWhileAsleep = DREAMED_THIS_SLEEP.remove(player.getUUID());
        if (dreamedWhileAsleep) {
            DreamService.wakeUp(player);
            return;
        }
        Long layDown = LAY_DOWN.remove(player.getUUID());
        if (layDown != null && ticks - layDown <= DreamConfig.wakeFallbackTicks()
                && !DreamService.isDreaming(player)) {
            dreamOn(player);
        }
    }

    /**
     * The dreamer buff is the key to the dream screen. Without it a sleep is still a dream, but it is
     * told frame by frame on the title layer and paid out when the player actually wakes.
     */
    private static void dreamOn(ServerPlayer player) {
        if (player.hasEffect(DreamEffects.DREAMER)) {
            DreamService.begin(player, null, null);
        } else {
            // The wake event is the only place a one-tick sleep is seen, so the whole night starts here.
            DreamService.whisperThenWake(player);
        }
    }

    /**
     * Leave a parked dream alone here: a walkable run parks it and pays it out itself, and discarding
     * it from this hook would silently cancel the night's residue.
     */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DREAMED_THIS_SLEEP.remove(player.getUUID());
            LAY_DOWN.remove(player.getUUID());
            LAST_WAKE.remove(player.getUUID());
            DreamService.forgetTextNight(player);
            if (DreamService.isDreaming(player)) {
                DreamService.abandon(player);
            }
            PlayerDreamData.invalidate(player);
        }
    }

    /** A fresh connection reads its library back from disk instead of a stale snapshot. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerDreamData.invalidate(player);
        }
    }

    /** Respawning builds a new player entity, so the cached library belongs to nobody. */
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerDreamData.invalidate(player);
        }
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        DreamCore.LOGGER.info("Dream Crucible Core ready");
    }

    /**
     * A single client session can open several worlds, and every static table here is keyed by
     * player UUID: without this reset a dream parked in world A would settle into world B.
     */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        MinecraftServer server = event.getServer();
        if (server != null) {
            for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
                DreamService.forgetTextNight(player);
                PlayerDreamData.invalidate(player);
            }
        }
        DREAMED_THIS_SLEEP.clear();
        LAY_DOWN.clear();
        LAST_WAKE.clear();
        DreamTheatre.clear();
        DreamService.reset();
        DreamSettlement.reset();
        PlayerDreamData.clearCache();
        ticks = 0;
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        DreamTheatre.tick(event.getServer());
        if (!DreamConfig.ready()) {
            return;
        }
        ticks++;
        List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
        // Checked every tick: a single-player sleep can skip the night in one tick.
        for (ServerPlayer player : players) {
            if (player.isSleeping() && LAY_DOWN.containsKey(player.getUUID())
                    && !DreamService.isDreaming(player) && DREAMED_THIS_SLEEP.add(player.getUUID())) {
                dreamOn(player);
            }
        }

        if (!DreamConfig.drowsinessEnabled()) {
            return;
        }
        int interval = DreamConfig.drowsinessGainIntervalTicks();
        if (interval <= 0 || ticks % interval != 0) {
            return;
        }
        int max = DreamConfig.drowsinessMax();
        for (ServerPlayer player : players) {
            if (player.isSleeping() || DreamService.isDreaming(player)) {
                continue;
            }
            PlayerDreamData data = PlayerDreamData.load(player);
            if (data.drowsiness() >= max) {
                continue;
            }
            data.addDrowsiness(1, max);
            data.save(player);
        }
    }
}
