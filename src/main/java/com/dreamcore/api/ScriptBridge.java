package com.dreamcore.api;

import com.dreamcore.content.Affinity;
import com.dreamcore.content.MemoryTag;
import com.dreamcore.content.Valence;
import com.dreamcore.data.PlayerDreamData;
import com.dreamcore.registry.MemoryRegistry;
import com.dreamcore.registry.Reaction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Static, string-only entry points for script integrations (KubeJS, CraftTweaker) and for anyone
 * poking at the mod from a command. No loader types leak in here, so both compat mods can wrap it
 * without depending on each other.
 */
public final class ScriptBridge {

    private ScriptBridge() {
    }

    public static void addMemory(String id, String zh, String en, String affinity, int strength,
                                 boolean trauma, String dreamForm, String... fragments) {
        if (id == null || id.isBlank()) {
            // A script that forgot the id is a script bug, not a reason to take the loading phase down.
            com.dreamcore.DreamCore.LOGGER.warn("ignoring a memory registration without an id");
            return;
        }
        List<String> lines = new ArrayList<>();
        for (String fragment : fragments) {
            if (fragment != null && !fragment.isBlank()) {
                lines.add(fragment);
            }
        }
        while (lines.size() < 3) {
            lines.add("（这条记忆还没有写好的句子。）");
        }
        MemoryRegistry.register(new MemoryTag(id, zh, en, Affinity.byId(affinity),
                Math.max(1, Math.min(3, strength)), trauma ? Valence.TRAUMA : Valence.LIGHT,
                dreamForm, lines));
    }

    public static void addReaction(String a, String b, String theme, String product) {
        addReaction(a, b, theme, product, "BLUEPRINT");
    }

    public static void addReaction(String a, String b, String theme, String product, String kind) {
        if (!MemoryRegistry.has(a) || !MemoryRegistry.has(b)) {
            com.dreamcore.DreamCore.LOGGER.warn(
                    "ignoring reaction {}/{}: one of the two memories is not registered", a, b);
            return;
        }
        if (com.dreamcore.registry.ThemeRegistry.byId(theme).isEmpty()) {
            // Scripts cannot register dream places, only point at the ones a content mod shipped, so a
            // display name here is the usual mistake: the codex would otherwise show it untranslated.
            com.dreamcore.DreamCore.LOGGER.warn(
                    "reaction {}/{} names dream place '{}', which is not registered; the codex will show it as-is",
                    a, b, theme);
        }
        Reaction.register(new Reaction(a, b, theme, product, Reaction.Kind.byId(kind)));
    }

    public static boolean hasMemory(String id) {
        return MemoryRegistry.has(id);
    }

    public static List<String> memories() {
        return MemoryRegistry.ids();
    }

    public static List<String> reactions() {
        List<String> out = new ArrayList<>();
        for (Reaction reaction : Reaction.all()) {
            out.add(reaction.a() + " + " + reaction.b() + " -> " + reaction.product());
        }
        return out;
    }

    /** Opens the memory picker for a player; false when there is no client to draw it. */
    public static boolean choose(MinecraftServer server, String playerName) {
        ServerPlayer player = find(server, playerName);
        return player != null && DreamCoreApi.offerSelection(player);
    }

    public static int shards(MinecraftServer server, String playerName) {
        ServerPlayer player = find(server, playerName);
        return player == null ? -1 : DreamCoreApi.shards(player);
    }

    /** Adds dream shards and returns how many memories they assembled into. */
    public static int addShards(MinecraftServer server, String playerName, int amount) {
        ServerPlayer player = find(server, playerName);
        return player == null ? -1 : DreamCoreApi.addShards(player, amount);
    }

    /** Whether this player has solved the reaction between two memories. */
    public static boolean knows(MinecraftServer server, String playerName, String a, String b) {
        ServerPlayer player = find(server, playerName);
        if (player == null) {
            return false;
        }
        return Reaction.find(a, b).map(reaction -> DreamCoreApi.knowsKnowledge(player, reaction.pairKey()))
                .orElse(false);
    }

    public static int residue(MinecraftServer server, String playerName) {
        ServerPlayer player = find(server, playerName);
        return player == null ? -1 : PlayerDreamData.load(player).residue();
    }

    public static boolean grant(MinecraftServer server, String playerName, String memoryId) {
        ServerPlayer player = find(server, playerName);
        return player != null && DreamCoreApi.award(player, memoryId);
    }

    public static boolean dream(MinecraftServer server, String playerName, String... memoryIds) {
        ServerPlayer player = find(server, playerName);
        if (player == null) {
            return false;
        }
        List<String> ids = new ArrayList<>();
        if (memoryIds != null) {
            for (String id : memoryIds) {
                if (id != null && !id.isBlank()) {
                    ids.add(id);
                }
            }
        }
        return DreamCoreApi.play(player, ids, true);
    }

    public static ServerPlayer find(MinecraftServer server, String playerName) {
        if (server == null || playerName == null) {
            return null;
        }
        return server.getPlayerList().getPlayerByName(playerName);
    }
}
