package com.dreamcore.dream;

import com.dreamcore.api.DreamSettledEvent;
import com.dreamcore.config.DreamConfig;
import com.dreamcore.content.MemoryTag;
import com.dreamcore.data.PlayerDreamData;
import com.dreamcore.narration.DreamScript;
import com.dreamcore.registry.DreamSounds;
import com.dreamcore.registry.Reaction;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Holds the dream that a player has not been paid for yet.
 *
 * Normally the text dream settles the moment it ends. When a run launcher takes over, the script is
 * parked here instead, so the run can pay out at depth (or fail) without the journal and the memory
 * freshness being written twice.
 */
public final class DreamSettlement {

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    private DreamSettlement() {
    }

    private record Pending(DreamScript script, List<MemoryTag> memories, long day) {
    }

    public static void park(ServerPlayer player, DreamScript script, List<MemoryTag> memories, long day) {
        PENDING.put(player.getUUID(), new Pending(script, List.copyOf(memories), day));
    }

    public static boolean parked(ServerPlayer player) {
        return PENDING.containsKey(player.getUUID());
    }

    public static DreamScript parkedScript(ServerPlayer player) {
        Pending pending = PENDING.get(player.getUUID());
        return pending == null ? null : pending.script();
    }

    /**
     * Pay out the parked dream.
     *
     * @param extraResidue residue earned inside the run
     * @param failure      true when the player died in the dream: no insight, half the residue
     */
    public static int settle(ServerPlayer player, int extraResidue, boolean failure) {
        return settle(player, extraResidue, failure, false);
    }

    /**
     * @param quiet true for the dream told on the title layer: the numbers still land, but chat stays
     *              empty because the theatre is already showing them
     */
    public static int settle(ServerPlayer player, int extraResidue, boolean failure, boolean quiet) {
        Pending pending = PENDING.remove(player.getUUID());
        if (pending == null) {
            return 0;
        }
        DreamScript script = pending.script();
        PlayerDreamData data = PlayerDreamData.load(player);

        int residue = Math.max(1, script.baseResidue() + extraResidue);
        if (failure) {
            residue = Math.max(1, residue / 2);
        }
        data.addResidue(residue);
        data.addJournal(script.journal());
        for (MemoryTag memory : pending.memories()) {
            data.markUsed(memory.id());
        }
        data.noteDream(pending.day(), script.deep(), DreamConfig.deepSleepCost(), DreamConfig.napCost());
        // A night that solved a reaction is pinned into the codex; neither a failure nor a nap counts.
        boolean newKnowledge = !failure && script.hasKnowledge() && data.learn(script.knowledgeKey());
        // Intel is worth nothing until it is asked about, so it arrives as a question rather than text.
        boolean intel = newKnowledge && Reaction.byKey(script.knowledgeKey())
                .map(reaction -> reaction.productKind() == Reaction.Kind.INTEL).orElse(false);
        if (intel) {
            data.addQuestions(1);
        }
        if (newKnowledge) {
            player.playNotifySound(DreamSounds.KNOWLEDGE_FOUND.get(), SoundSource.AMBIENT, 0.6F, 1.0F);
        }
        int shardsBefore = data.shards();
        if (!failure && script.deep() && !script.hasInsight() && pending.memories().size() >= 2) {
            // Two materials that did not react still left something behind to work with later.
            data.addShards(DreamConfig.shardsPerFailedDeepDream());
        }
        int assembled = Shards.assemble(player, data);
        data.save(player);

        List<Component> summary = new ArrayList<>();
        summary.add(Component.translatable(failure ? "dreamcore.settle.wake_failure" : "dreamcore.settle.wake",
                script.themeName(), residue));
        if (!failure && script.hasInsight()) {
            summary.add(Component.translatable("dreamcore.settle.insight", script.insight()));
            if (newKnowledge) {
                summary.add(Component.translatable("dreamcore.settle.codex", script.insight()));
            }
            if (intel) {
                summary.add(Component.translatable("dreamcore.settle.intel", data.questions()));
            }
        } else if (!failure && script.hasHint()) {
            summary.add(script.hint());
        } else if (failure) {
            summary.add(Component.translatable("dreamcore.settle.ashes"));
        }
        if (data.shards() != shardsBefore || assembled > 0) {
            summary.add(Component.translatable("dreamcore.settle.shards", data.shards(),
                    Math.max(1, DreamConfig.shardsPerMemory())));
        }
        if (!quiet) {
            summary.forEach(line -> player.sendSystemMessage(line.copy().withStyle(ChatFormatting.GRAY)));
            script.journal().forEach(line -> player.sendSystemMessage(
                    Component.translatable("dreamcore.msg.journal_line", line).withStyle(ChatFormatting.DARK_GRAY)));
        }

        NeoForge.EVENT_BUS.post(new DreamSettledEvent(player, script, residue));
        return residue;
    }

    public static void discard(ServerPlayer player) {
        PENDING.remove(player.getUUID());
    }

    /** Drops every parked night; called when the server stops, before the next world starts. */
    public static void reset() {
        PENDING.clear();
    }
}
