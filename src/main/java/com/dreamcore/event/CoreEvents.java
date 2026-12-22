package com.dreamcore.event;

import com.dreamcore.DreamCore;
import com.dreamcore.config.DreamConfig;
import com.dreamcore.data.PlayerDreamData;
import com.dreamcore.dream.DreamService;
import com.dreamcore.dream.DreamSettlement;
import com.dreamcore.dream.DreamTheatre;
import com.dreamcore.dream.Leads;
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
        // A single-player sleep skips to dawn in one tick, so a pending picker is not cancelled here:
        // the screen is still open and the answer is still worth waiting for.
        Long layDown = LAY_DOWN.remove(player.getUUID());
        boolean dreamedWhileAsleep = DREAMED_THIS_SLEEP.remove(player.getUUID());
        if (dreamedWhileAsleep) {
            DreamService.wakeUp(player);
            return;
        }
        if (layDown != null && ticks - layDown <= DreamConfig.wakeFallbackTicks()
                && !DreamService.isDreaming(player)) {
            dreamAfterSleep(player);
        }
    }

    /**
     * A deep sleep is drowsiness the player earned during the day, so it opens the screen on its own;
     * the dreamer effect is only a way to force one early (testing, or a content mod's ritual).
     */
    private static boolean prefersDeep(ServerPlayer player) {
        return player.hasEffect(DreamEffects.DREAMER)
                || com.dreamcore.data.PlayerDreamData.load(player).canDreamDeep();
    }

    /**
     * The night started while the player is still in bed: the script is told on the title layer and
     * parked, and the payload waits for the wake-up event. Settling here instead would hand out the
     * residue at bedtime and play the 醒 frame to someone who is still asleep.
     */
    private static void dreamInBed(ServerPlayer player) {
        if (prefersDeep(player)) {
            // The picker decides which memories go in; without a client that can draw it, offer()
            // starts the night itself from the strongest material.
            DreamService.offer(player);
        } else {
            DreamService.whisper(player);
        }
    }

    /**
     * A sleep that was already over by the time the tick poll looked: both beats are queued together
     * because the waking has happened and nobody is going to wait in bed for the dream.
     */
    private static void dreamAfterSleep(ServerPlayer player) {
        if (prefersDeep(player)) {
            DreamService.offer(player);
        } else {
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
            DreamService.cancelSelection(player);
            DreamService.clearLure(player);
            // A content run cannot outlive its connection; the launcher has already paid it out.
            DreamService.setRunInProgress(player, false);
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
        DreamService.tick(event.getServer());
        if (!DreamConfig.ready()) {
            return;
        }
        ticks++;
        List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
        // Checked every tick: a single-player sleep can skip the night in one tick.
        for (ServerPlayer player : players) {
            if (player.isSleeping() && LAY_DOWN.containsKey(player.getUUID())
                    && !DreamService.isDreaming(player) && DREAMED_THIS_SLEEP.add(player.getUUID())) {
                dreamInBed(player);
            }
        }

        // Once a second is enough to notice a player walking onto a place a dream named.
        if (ticks % 20 == 0) {
            for (ServerPlayer player : players) {
                PlayerDreamData data = PlayerDreamData.load(player);
                if (!data.leads().isEmpty()) {
                    Leads.checkArrival(player, data);
                }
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
            if (player.isSleeping() || DreamService.isBusy(player)) {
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
