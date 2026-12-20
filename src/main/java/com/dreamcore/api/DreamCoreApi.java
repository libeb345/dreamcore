package com.dreamcore.api;

import com.dreamcore.DreamCore;
import com.dreamcore.config.DreamConfig;
import com.dreamcore.content.MemoryTag;
import com.dreamcore.data.PlayerDreamData;
import com.dreamcore.dream.DreamService;
import com.dreamcore.narration.DreamScript;
import com.dreamcore.registry.MemoryRegistry;
import com.dreamcore.registry.Reaction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What other mods and script integrations call. Everything here is safe to use from a mod
 * constructor (registration) or from the server thread (awards and dreams).
 */
public final class DreamCoreApi {

    private DreamCoreApi() {
    }

    /** Write a registered memory into a player's library. No-op if capture is disabled or unknown. */
    public static boolean award(ServerPlayer player, String memoryId) {
        if (!DreamConfig.captureEnabled()) {
            return false;
        }
        MemoryTag tag = MemoryRegistry.get(memoryId);
        if (tag == null) {
            DreamCore.LOGGER.warn("award for unregistered memory '{}'", memoryId);
            return false;
        }
        PlayerDreamData data = PlayerDreamData.load(player);
        if (!data.remember(memoryId)) {
            return false;
        }
        data.addJournal(List.of(Component.translatable("dreamcore.journal.recorded", tag.name())));
        data.save(player);
        player.displayClientMessage(Component.translatable("dreamcore.msg.awarded", tag.name()), true);
        NeoForge.EVENT_BUS.post(new MemoryGainedEvent(player, tag));
        if (DreamConfig.verboseLogging()) {
            DreamCore.LOGGER.info("{} gained memory {}", player.getGameProfile().getName(), memoryId);
        }
        return true;
    }

    /** Start a dream from explicit memory ids (script integrations, commands, other mods). */
    public static boolean play(ServerPlayer player, List<String> memoryIds, boolean deep) {
        List<MemoryTag> chosen = new ArrayList<>();
        for (String id : memoryIds) {
            MemoryTag tag = MemoryRegistry.get(id);
            if (tag != null) {
                chosen.add(tag);
            }
        }
        return DreamService.begin(player, chosen, deep);
    }

    /** Start a dream the way a bed would. */
    public static boolean playAuto(ServerPlayer player) {
        return DreamService.begin(player, null, null);
    }

    /** Installed once by a content mod that can build a walkable dream. */
    public static void registerRunLauncher(DreamRunLauncher launcher) {
        DreamService.setLauncher(launcher);
    }

    /** Pay out the dream currently parked behind a run. Returns the residue granted. */
    public static int settleDream(ServerPlayer player, int extraResidue, boolean failure) {
        return com.dreamcore.dream.DreamSettlement.settle(player, extraResidue, failure);
    }

    public static boolean hasParkedDream(ServerPlayer player) {
        return com.dreamcore.dream.DreamSettlement.parked(player);
    }

    public static DreamScript parkedDream(ServerPlayer player) {
        return com.dreamcore.dream.DreamSettlement.parkedScript(player);
    }

    public static PlayerDreamData data(ServerPlayer player) {
        return PlayerDreamData.load(player);
    }

    public static Optional<Reaction> reaction(String a, String b) {
        return Reaction.find(a, b);
    }

    public static List<Reaction> reactions() {
        return Reaction.all();
    }

    public static DreamScript preview(List<String> memoryIds, boolean deep, long seed, long day) {
        List<MemoryTag> chosen = new ArrayList<>();
        for (String id : memoryIds) {
            MemoryTag tag = MemoryRegistry.get(id);
            if (tag != null) {
                chosen.add(tag);
            }
        }
        int potency = chosen.stream().mapToInt(MemoryTag::strength).sum();
        return com.dreamcore.narration.DreamNarrator.narrate(
                new com.dreamcore.narration.DreamRequest(chosen, deep, potency, seed, day, DreamConfig.tuning()));
    }
}
