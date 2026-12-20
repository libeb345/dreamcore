package com.dreamcore.dream;

import com.dreamcore.api.DreamRunLauncher;
import com.dreamcore.api.DreamTuning;
import com.dreamcore.config.DreamConfig;
import com.dreamcore.content.MemoryTag;
import com.dreamcore.data.PlayerDreamData;
import com.dreamcore.narration.DreamNarrator;
import com.dreamcore.narration.DreamRequest;
import com.dreamcore.narration.DreamScript;
import com.dreamcore.net.ModPayloads;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server side of one night: the rendered script, the page the player is on, the residue accumulated
 * through choices, and whether they chose to go deeper.
 */
public final class DreamService {

    private static final Map<UUID, Run> RUNS = new HashMap<>();
    /** Nights told on the title layer that have not been paid out yet; they settle when the player wakes. */
    private static final Set<UUID> TEXT_NIGHTS = new HashSet<>();
    private static DreamRunLauncher launcher;

    private DreamService() {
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
    }

    public static boolean isDreaming(ServerPlayer player) {
        return RUNS.containsKey(player.getUUID());
    }

    /** One rendered night before it is shown: what it is made of, and where it lands. */
    private record Night(DreamScript script, List<MemoryTag> memories, long day) {
    }

    /**
     * @param chosen explicit memories, or null to let the player's library decide
     * @param deep   explicit mode, or null to decide from drowsiness
     */
    private static Night prepare(ServerPlayer player, List<MemoryTag> chosen, Boolean deep) {
        if (isDreaming(player)) {
            player.displayClientMessage(Component.translatable("dreamcore.msg.already_dreaming")
                    .withStyle(ChatFormatting.GRAY), true);
            return null;
        }
        DreamTuning tuning = DreamConfig.tuning();
        PlayerDreamData data = PlayerDreamData.load(player);

        boolean isDeep = deep != null
                ? deep
                : !DreamConfig.drowsinessEnabled() || data.drowsiness() >= DreamConfig.deepSleepThreshold();

        int slots = DreamConfig.maxMemoriesPerDream() + data.slotBonus();
        List<MemoryTag> memories = chosen != null
                ? new ArrayList<>(chosen.subList(0, Math.min(chosen.size(), slots)))
                : data.topMemories(slots, tuning);

        if (memories.isEmpty() && !DreamConfig.allowEmptyDream()) {
            player.displayClientMessage(Component.translatable("dreamcore.msg.no_material")
                    .withStyle(ChatFormatting.GRAY), true);
            return null;
        }

        long day = PlayerDreamData.dayOf(player.level().getDayTime());
        long seed = DreamRequest.seedFor(player.getServer().overworld().getSeed(), day,
                memories.stream().map(MemoryTag::id).toList(), isDeep);
        int potency = memories.stream().mapToInt(tag -> data.effectiveStrength(tag, tuning)).sum();
        DreamScript script = DreamNarrator.narrate(
                new DreamRequest(memories, isDeep, potency, seed, day, tuning, data.known()));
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
        RUNS.put(player.getUUID(), new Run(night.script(), night.memories(), night.day()));
        ModPayloads.sendScript(player, toPayload(night.script()));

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

    public static void abandon(ServerPlayer player) {
        RUNS.remove(player.getUUID());
        DreamSettlement.discard(player);
    }
}
