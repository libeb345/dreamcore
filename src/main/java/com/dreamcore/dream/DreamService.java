package com.dreamcore.dream;

import com.dreamcore.api.DreamRunLauncher;
import com.dreamcore.api.DreamTuning;
import com.dreamcore.config.DreamConfig;
import com.dreamcore.content.Affinity;
import com.dreamcore.content.MemoryTag;
import com.dreamcore.data.PlayerDreamData;
import com.dreamcore.narration.DreamNarrator;
import com.dreamcore.narration.DreamRequest;
import com.dreamcore.narration.DreamScript;
import com.dreamcore.net.ModPayloads;
import com.dreamcore.registry.DreamSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server side of one night: the rendered script, the page the player is on, the residue accumulated
 * through choices, and whether they chose to go deeper.
 *
 * <p>Three things can shape a night before it is rendered: memories picked by hand in the picker, a
 * lure left at the pillow (its family wins the scene), and the library itself when neither is there.
 */
public final class DreamService {

    private static final Map<UUID, Run> RUNS = new HashMap<>();
    /** Nights told on the title layer that have not been paid out yet; they settle when the player wakes. */
    private static final Set<UUID> TEXT_NIGHTS = new HashSet<>();
    /** Offerings waiting at a pillow; consumed by the next night that actually starts. */
    private static final Map<UUID, Lure> LURES = new HashMap<>();
    /** Players looking at the picker, with the memories it offered and when it gives up. */
    private static final Map<UUID, Selection> SELECTING = new HashMap<>();
    /**
     * Players walking around a content mod's dream right now. The core cannot see that dimension, so
     * the launcher tells it: without this every "am I already in a night" check answers no, and a
     * command (or a second bed) can start another night on top of the one being played.
     */
    private static final Set<UUID> RUNNING = new HashSet<>();
    private static DreamRunLauncher launcher;

    /** Server ticks since this world started, for deadlines that must not run while the game is paused. */
    private static long clock;
    /** Five minutes of play: long enough to answer the picker, short enough not to steer a later night. */
    private static final long LURE_TTL_TICKS = 6_000L;

    private DreamService() {
    }

    /** Something left at the pillow: which family it belongs to and how the dream should name it. */
    public record Lure(Affinity affinity, Component offering, long expiresAt) {
        boolean alive() {
            return clock < expiresAt;
        }
    }

    private static final class Selection {
        final Set<String> options;
        final int slots;
        final long deadline;

        Selection(Set<String> options, int slots, long deadline) {
            this.options = options;
            this.slots = slots;
            this.deadline = deadline;
        }
    }

    private static final class Run {
        final DreamScript script;
        final List<MemoryTag> memories;
        final long day;
        int page;
        int residue;
        boolean descend;

        Run(DreamScript script, List<MemoryTag> memories, long day) {
            this.script = script;
            this.memories = memories;
            this.day = day;
            this.residue = script.baseResidue();
        }

        /** Residue the player earned by choosing, on top of what the script was worth on its own. */
        int choiceResidue() {
            return residue - script.baseResidue();
        }
    }

    public static void setLauncher(DreamRunLauncher runLauncher) {
        launcher = runLauncher;
    }

    public static DreamRunLauncher launcher() {
        return launcher;
    }

    /** Drops every per-player run; called when the server stops so no night leaks into the next world. */
    public static void reset() {
        RUNS.clear();
        TEXT_NIGHTS.clear();
        LURES.clear();
        SELECTING.clear();
        RUNNING.clear();
    }

    /** True while a page-by-page dream is on screen; a parked night is not one until it is read. */
    public static boolean isDreaming(ServerPlayer player) {
        return RUNS.containsKey(player.getUUID());
    }

    /** True while a night told on the title layer is still waiting for the wake-up that pays it. */
    public static boolean hasTextNight(ServerPlayer player) {
        return TEXT_NIGHTS.contains(player.getUUID());
    }

    /**
     * True whenever this player already owes the dream something: a screenplay, a night parked behind
     * a walkable run, or a text night waiting for the wake. A new night must not start over any of them.
     */
    public static boolean isBusy(ServerPlayer player) {
        return RUNS.containsKey(player.getUUID())
                || TEXT_NIGHTS.contains(player.getUUID())
                || RUNNING.contains(player.getUUID())
                || DreamSettlement.parked(player);
    }

    /** Called by a content mod's launcher: a walkable night has started, or has ended. */
    public static void setRunInProgress(ServerPlayer player, boolean running) {
        if (running) {
            RUNNING.add(player.getUUID());
        } else {
            RUNNING.remove(player.getUUID());
        }
    }

    public static boolean inRun(ServerPlayer player) {
        return RUNNING.contains(player.getUUID());
    }

    /** What the pillow is offering right now, or null; {@code /dream status} shows it. */
    public static Component lureOffering(ServerPlayer player) {
        Lure lure = LURES.get(player.getUUID());
        return lure == null || !lure.alive() ? null : lure.offering();
    }

    // ---- the picker -----------------------------------------------------------

    /** Records what the content layer found at the pillow; the next night uses it and drops it. */
    public static void setLure(ServerPlayer player, Affinity affinity, Component offering) {
        if (affinity == null) {
            LURES.remove(player.getUUID());
            return;
        }
        LURES.put(player.getUUID(), new Lure(affinity, offering, clock + LURE_TTL_TICKS));
    }

    public static void clearLure(ServerPlayer player) {
        LURES.remove(player.getUUID());
    }

    /**
     * Opens the memory picker. Without a client that can draw it, this is simply a night built the
     * old way: the picker is a convenience, never a gate.
     */
    public static boolean offer(ServerPlayer player) {
        if (isBusy(player)) {
            player.displayClientMessage(Component.translatable("dreamcore.msg.already_dreaming")
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        if (!DreamConfig.selectionEnabled() || !ModPayloads.canOffer(player)) {
            return begin(player, null, null);
        }
        PlayerDreamData data = PlayerDreamData.load(player);
        List<MemoryTag> all = data.allMemories(DreamConfig.tuning());
        if (all.isEmpty() && !DreamConfig.allowEmptyDream()) {
            player.displayClientMessage(Component.translatable("dreamcore.msg.no_material")
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        int slots = DreamConfig.maxMemoriesPerDream() + data.slotBonus();
        List<ModPayloads.OfferEntry> entries = new ArrayList<>(all.size());
        for (MemoryTag tag : all) {
            entries.add(new ModPayloads.OfferEntry(tag.id(), tag.name(), tag.affinity().displayName(),
                    data.effectiveStrength(tag, DreamConfig.tuning()), data.uses(tag.id())));
        }
        Set<String> options = new LinkedHashSet<>();
        all.forEach(tag -> options.add(tag.id()));
        SELECTING.put(player.getUUID(), new Selection(options, slots,
                clock + DreamConfig.selectionTimeoutSeconds() * 20L));
        boolean deepAvailable = data.canDreamDeep();
        boolean sent = ModPayloads.sendOffer(player, new ModPayloads.OfferPayload(entries, slots, deepAvailable,
                deepAvailable, data.drowsiness(), DreamConfig.deepSleepThreshold()));
        if (!sent) {
            // The channel went away between the check and the packet: fall back to a plain night
            // rather than leaving the player waiting on a picker that never arrived.
            SELECTING.remove(player.getUUID());
            return begin(player, null, null);
        }
        return true;
    }

    /** The picker's answer: these memories, that depth. Unknown or extra ids are dropped. */
    public static void pick(ServerPlayer player, List<String> ids, boolean deep, boolean auto, boolean cancel) {
        Selection selection = SELECTING.remove(player.getUUID());
        if (selection == null) {
            return;
        }
        if (cancel) {
            // Backing out of the picker is allowed; it just means no dream tonight. The offering was
            // already taken off the pillow, so it does not hang around to steer a later night.
            LURES.remove(player.getUUID());
            player.displayClientMessage(Component.translatable("dreamcore.msg.selection.cancelled")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        if (auto) {
            // "Let the library decide": the picker closes without naming a single memory.
            begin(player, null, deepIfPaidFor(player, deep));
            return;
        }
        PlayerDreamData data = PlayerDreamData.load(player);
        List<MemoryTag> chosen = new ArrayList<>();
        if (ids != null) {
            for (String id : ids) {
                if (chosen.size() >= selection.slots) {
                    break;
                }
                if (!selection.options.contains(id) || !data.knows(id)) {
                    continue;
                }
                MemoryTag tag = com.dreamcore.registry.MemoryRegistry.get(id);
                if (tag != null && chosen.stream().noneMatch(t -> t.id().equals(id))) {
                    chosen.add(tag);
                }
            }
        }
        begin(player, chosen, deepIfPaidFor(player, deep));
    }

    /**
     * The picker's switch is a request, not a grant: the drowsiness a deep night costs has to be in the
     * player's own library. A client that asks for one it did not earn gets a nap instead of a free
     * deep dream, and the server stays the side that decides what a night is worth.
     */
    private static boolean deepIfPaidFor(ServerPlayer player, boolean requested) {
        return requested && PlayerDreamData.load(player).canDreamDeep();
    }

    /** The player got up, logged out, or the picker timed out: no night is owed. */
    public static void cancelSelection(ServerPlayer player) {
        SELECTING.remove(player.getUUID());
    }

    public static boolean isSelecting(ServerPlayer player) {
        return SELECTING.containsKey(player.getUUID());
    }

    /** Expires pickers and stale lures. A picker whose sleeper got up is dropped, never paid out. */
    public static void tick(MinecraftServer server) {
        clock++;
        long now = clock;
        LURES.values().removeIf(lure -> !lure.alive());
        settleNightsNobodyWokeUpFrom(server);
        if (SELECTING.isEmpty()) {
            return;
        }
        List<UUID> expired = new ArrayList<>();
        for (Map.Entry<UUID, Selection> entry : SELECTING.entrySet()) {
            if (now < entry.getValue().deadline) {
                continue;
            }
            expired.add(entry.getKey());
        }
        for (UUID id : expired) {
            Selection selection = SELECTING.remove(id);
            if (selection == null) {
                continue;
            }
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null) {
                continue;
            }
            if (player.isSleeping()) {
                begin(player, null, null);
            } else {
                // Single-player skips the night the moment you lie down, so the picker outlives the
                // sleep. If it is answered, fine; if not, it closes instead of dreaming an hour later.
                LURES.remove(id);
                ModPayloads.closeOffer(player);
                player.displayClientMessage(Component.translatable("dreamcore.msg.selection.left")
                        .withStyle(ChatFormatting.GRAY), true);
            }
        }
    }

    /**
     * A night told on the title layer is paid out by the wake-up event, and a client that cannot draw
     * the screen is paid out by the next second here. Without this, a player who is pulled out of bed
     * by something that never fires a wake-up (another mod's teleport, a scripted wake), or who runs
     * {@code /dream now} without the screen, keeps an unpaid night parked and every later sleep is
     * refused as "already dreaming".
     */
    private static void settleNightsNobodyWokeUpFrom(MinecraftServer server) {
        if (TEXT_NIGHTS.isEmpty() || clock % 20 != 0) {
            return;
        }
        for (UUID id : List.copyOf(TEXT_NIGHTS)) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null && !player.isSleeping()) {
                wakeUp(player);
            }
        }
    }

    // ---- the night ------------------------------------------------------------

    /** One rendered night before it is shown: what it is made of, and where it lands. */
    private record Night(DreamScript script, List<MemoryTag> memories, long day) {
    }

    /**
     * @param chosen explicit memories, or null to let the player's library decide
     * @param deep   explicit mode, or null to decide from drowsiness
     */
    private static Night prepare(ServerPlayer player, List<MemoryTag> chosen, Boolean deep) {
        if (isBusy(player)) {
            player.displayClientMessage(Component.translatable("dreamcore.msg.already_dreaming")
                    .withStyle(ChatFormatting.GRAY), true);
            return null;
        }
        DreamTuning tuning = DreamConfig.tuning();
        PlayerDreamData data = PlayerDreamData.load(player);
        Lure lure = LURES.get(player.getUUID());
        if (lure != null && !lure.alive()) {
            LURES.remove(player.getUUID());
            lure = null;
        }

        // An explicit mode (a command, a script, a content mod's ritual) is honoured as given; only the
        // answer that came out of the picker is checked against drowsiness, in pick().
        boolean isDeep = deep != null ? deep : data.canDreamDeep();

        int slots = DreamConfig.maxMemoriesPerDream() + data.slotBonus();
        List<MemoryTag> memories = chosen != null
                ? new ArrayList<>(chosen.subList(0, Math.min(chosen.size(), slots)))
                : data.topMemories(slots, tuning, lure == null ? null : lure.affinity());

        if (memories.isEmpty() && !DreamConfig.allowEmptyDream()) {
            player.displayClientMessage(Component.translatable("dreamcore.msg.no_material")
                    .withStyle(ChatFormatting.GRAY), true);
            return null;
        }

        long day = PlayerDreamData.dayOf(player.level().getDayTime());
        List<String> seedMaterial = new ArrayList<>(memories.stream().map(MemoryTag::id).toList());
        if (lure != null) {
            // The offering is part of the night, so it is part of the seed.
            seedMaterial.add("lure:" + lure.affinity().id());
        }
        long seed = DreamRequest.seedFor(player.getServer().overworld().getSeed(), day,
                seedMaterial, isDeep);
        int potency = memories.stream().mapToInt(tag -> data.effectiveStrength(tag, tuning)).sum();
        DreamRequest request = new DreamRequest(memories, isDeep, potency, seed, day, tuning, data.known());
        if (lure != null) {
            request = request.withLure(lure.affinity(), lure.offering());
        }
        DreamScript script = DreamNarrator.narrate(request);
        return new Night(script, memories, day);
    }

    /** Opens the page-by-page dream screen. Only the dreamer buff gets here from a bed. */
    public static boolean begin(ServerPlayer player, List<MemoryTag> chosen, Boolean deep) {
        Night night = prepare(player, chosen, deep);
        if (night == null) {
            return false;
        }
        DreamTheatre.stop(player);
        if (!ModPayloads.canReachScreen(player)) {
            // The client never negotiated the screen channel: tell the same night on the title layer
            // instead of parking the server on a click that cannot arrive.
            return tellText(player, night);
        }
        LURES.remove(player.getUUID());
        SELECTING.remove(player.getUUID());
        RUNS.put(player.getUUID(), new Run(night.script(), night.memories(), night.day()));
        ModPayloads.sendScript(player, toPayload(night.script()));
        player.playNotifySound(DreamSounds.DREAM_ENTER.get(), SoundSource.AMBIENT, 0.6F, 1.0F);

        String mood = night.memories().isEmpty() ? "dreamcore.msg.mood.empty"
                : night.script().deep() ? "dreamcore.msg.mood.deep" : "dreamcore.msg.mood.nap";
        player.displayClientMessage(Component.translatable(mood).withStyle(ChatFormatting.DARK_PURPLE), true);
        player.sendSystemMessage(Component.translatable("dreamcore.msg.header",
                        night.script().themeName(),
                        Component.translatable(night.script().deep() ? "dreamcore.msg.deep" : "dreamcore.msg.nap"),
                        night.script().pages().size())
                .withStyle(ChatFormatting.DARK_PURPLE));
        return true;
    }

    /**
     * The night without the screen: the same script told on the title layer. This is what an ordinary
     * sleep gets when the dreamer buff is missing. Payout waits for the real wake-up, which in
     * multiplayer can be long after the player lay down.
     */
    public static boolean whisper(ServerPlayer player) {
        Night night = prepare(player, null, null);
        return night != null && tellText(player, night);
    }

    /** Parks the night for the wake-up payout and plays it on the title layer. */
    private static boolean tellText(ServerPlayer player, Night night) {
        LURES.remove(player.getUUID());
        DreamSettlement.park(player, night.script(), night.memories(), night.day());
        TEXT_NIGHTS.add(player.getUUID());
        DreamTheatre.playDream(player, night.script());
        return true;
    }

    /** The real wake-up: pay the night, then let the 醒 frame follow the dream it belongs to. */
    public static void wakeUp(ServerPlayer player) {
        if (!TEXT_NIGHTS.remove(player.getUUID())) {
            return;
        }
        DreamScript script = DreamSettlement.parkedScript(player);
        if (script == null) {
            return;
        }
        int residue = DreamSettlement.settle(player, 0, false, true);
        player.playNotifySound(DreamSounds.DREAM_WAKE.get(), SoundSource.AMBIENT, 0.6F, 1.0F);
        DreamTheatre.playWake(player, script, residue);
    }

    /** A sleep that skipped the whole night in one tick: the dream and the waking are queued together. */
    public static boolean whisperThenWake(ServerPlayer player) {
        if (!whisper(player)) {
            return false;
        }
        wakeUp(player);
        return true;
    }

    /** Logging out mid-sleep still pays for the night; the queue goes away with the connection. */
    public static void forgetTextNight(ServerPlayer player) {
        if (TEXT_NIGHTS.remove(player.getUUID())) {
            DreamSettlement.settle(player, 0, false, true);
        }
        DreamTheatre.stop(player);
    }

    private static ModPayloads.ScriptPayload toPayload(DreamScript script) {
        List<ModPayloads.PageView> pages = new ArrayList<>(script.pages().size());
        for (var page : script.pages()) {
            List<Component> choices = new ArrayList<>(page.choices().size());
            page.choices().forEach(choice -> choices.add(choice.text()));
            pages.add(new ModPayloads.PageView(page.heading(), page.lines(), choices));
        }
        return new ModPayloads.ScriptPayload(pages, script.deep());
    }

    public static void choose(ServerPlayer player, int page, int choice) {
        Run run = RUNS.get(player.getUUID());
        if (run == null || page != run.page || page < 0 || page >= run.script.pages().size()) {
            return;
        }
        var choices = run.script.pages().get(page).choices();
        if (choice < 0 || choice >= choices.size()) {
            return;
        }
        var picked = choices.get(choice);
        run.residue = Math.max(1, run.residue + picked.residue());
        run.descend |= picked.descend();
        run.page = page + 1;
        player.displayClientMessage(picked.line().copy().withStyle(ChatFormatting.DARK_GRAY), true);
    }

    public static void finish(ServerPlayer player) {
        Run run = RUNS.remove(player.getUUID());
        if (run == null) {
            return;
        }
        DreamSettlement.park(player, run.script, run.memories, run.day);
        if (run.descend && run.script.deep() && launcher != null && launcher.launch(player, run.script)) {
            return;
        }
        int residue = DreamSettlement.settle(player, run.choiceResidue(), false);
        ModPayloads.sendSettle(player, residue);
    }

    /**
     * Logging out with the dream screen open. The night is paid at what was already chosen, the same
     * deal a text night and a walkable run already got, instead of vanishing because nobody was left
     * to press the last button.
     */
    public static void abandon(ServerPlayer player) {
        Run run = RUNS.remove(player.getUUID());
        if (run == null) {
            DreamSettlement.discard(player);
            return;
        }
        DreamSettlement.park(player, run.script, run.memories, run.day);
        DreamSettlement.settle(player, run.choiceResidue(), false, true);
    }
}
