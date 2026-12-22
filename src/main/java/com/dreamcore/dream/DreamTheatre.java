package com.dreamcore.dream;

import com.dreamcore.config.DreamConfig;
import com.dreamcore.narration.DreamScript;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundClearTitlesPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.inventory.InventoryMenu;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The dream without a screen: one frame at a time, on the vanilla title layer.
 *
 * A night is told in two stages — the dream while the player lies there, and the waking when they
 * actually get up — queued per player so the second one starts on the right beat even in multiplayer,
 * where the two can be minutes apart. Packets go to one connection only: nobody else sees the dream.
 */
public final class DreamTheatre {


    private record Stage(List<DreamFrames.Frame> frames, boolean interruptible) {
    }

    private static final class Showing {
        final Deque<Stage> stages = new ArrayDeque<>();
        Stage stage;
        int next;
        long nextTick;
        double x;
        double y;
        double z;
    }

    private static final Map<UUID, Showing> SHOWING = new HashMap<>();
    private static long clock;

    private DreamTheatre() {
    }

    /** Queues the sleep itself. Interruptible: a player who gets up ends it. */
    public static void playDream(ServerPlayer player, DreamScript script) {
        enqueue(player, new Stage(DreamFrames.buildDream(script), true));
    }

    /** Queues the waking, which follows the dream beat and is never interrupted. */
    public static void playWake(ServerPlayer player, DreamScript script, int residue) {
        enqueue(player, new Stage(DreamFrames.buildWake(script, residue), false));
    }

    private static void enqueue(ServerPlayer player, Stage stage) {
        Showing showing = SHOWING.computeIfAbsent(player.getUUID(), id -> new Showing());
        showing.stages.addLast(stage);
        if (showing.stage == null) {
            startStage(player, showing);
        }
    }

    /** Stops the sequence and takes the leftover title off the screen. */
    public static void stop(ServerPlayer player) {
        if (SHOWING.remove(player.getUUID()) != null) {
            clearTitles(player);
        }
    }

    /** Only the title layer is cleared here; the queue is the tick loop's to edit. */
    private static void clearTitles(ServerPlayer player) {
        if (player.connection != null) {
            player.connection.send(new ClientboundClearTitlesPacket(true));
        }
    }

    /** Drops every queued night and restarts the clock, for a server that is shutting down. */
    public static void clear() {
        SHOWING.clear();
        clock = 0L;
    }

    public static void tick(MinecraftServer server) {
        clock++;
        if (SHOWING.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, Showing>> it = SHOWING.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Showing> entry = it.next();
            Showing showing = entry.getValue();
            if (clock < showing.nextTick) {
                continue;
            }
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                it.remove();
                continue;
            }
            if (showing.stage.interruptible() && interrupted(player, showing)) {
                // Removing from SHOWING here would bump the map's mod count and make the very next
                // it.remove() throw; the iterator is the only thing allowed to edit the map.
                clearTitles(player);
                it.remove();
                continue;
            }
            if (!advance(player, showing)) {
                it.remove();
            }
        }
    }

    /**
     * The dream beat keeps playing whether it started in bed or after waking up, so the first sign of
     * the player doing something else — moving, sneaking, using an item, taking a hit, opening a
     * screen — ends it instead of talking over them.
     */
    private static boolean interrupted(ServerPlayer player, Showing showing) {
        if (player.isShiftKeyDown() || player.hurtTime > 0 || player.isUsingItem()) {
            return true;
        }
        if (!(player.containerMenu instanceof InventoryMenu)) {
            return true;
        }
        double dx = player.getX() - showing.x;
        double dy = player.getY() - showing.y;
        double dz = player.getZ() - showing.z;
        double limit = DreamConfig.frameInterruptDistance();
        return dx * dx + dy * dy + dz * dz > limit * limit;
    }

    private static void startStage(ServerPlayer player, Showing showing) {
        showing.stage = showing.stages.pollFirst();
        showing.next = 0;
        showing.x = player.getX();
        showing.y = player.getY();
        showing.z = player.getZ();
        advance(player, showing);
    }

    /** @return false once the whole queue is done */
    private static boolean advance(ServerPlayer player, Showing showing) {
        if (showing.stage == null) {
            return false;
        }
        if (showing.next >= showing.stage.frames().size()) {
            showing.stage = null;
            if (showing.stages.isEmpty()) {
                clearTitles(player);
                return false;
            }
            startStage(player, showing);
            return true;
        }
        DreamFrames.Frame frame = showing.stage.frames().get(showing.next++);
        if (player.connection == null) {
            return false;
        }
        player.connection.send(new ClientboundSetTitlesAnimationPacket(
                DreamConfig.frameFadeInTicks(), frame.stay(), DreamConfig.frameFadeOutTicks()));
        player.connection.send(new ClientboundSetTitleTextPacket(title(frame)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle(frame)));
        if (frame.chime()) {
            player.playNotifySound(SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.AMBIENT, 0.35F, frame.pitch());
        }
        showing.nextTick = clock + frame.stay() + DreamConfig.frameFadeOutTicks();
        return true;
    }

    /** Frames arrive translated; the theatre only decides how they are painted. */
    private static Component title(DreamFrames.Frame frame) {
        ChatFormatting colour = frame.ink() == DreamFrames.Ink.OPENING || frame.ink() == DreamFrames.Ink.TALLY
                ? ChatFormatting.DARK_PURPLE : ChatFormatting.LIGHT_PURPLE;
        return frame.title().copy().withStyle(colour, ChatFormatting.BOLD);
    }

    private static Component subtitle(DreamFrames.Frame frame) {
        ChatFormatting colour = switch (frame.ink()) {
            case INSIGHT -> ChatFormatting.GOLD;
            case HINT -> ChatFormatting.GRAY;
            case TALLY -> ChatFormatting.DARK_PURPLE;
            default -> ChatFormatting.WHITE;
        };
        return frame.subtitle().copy().withStyle(colour);
    }
}
