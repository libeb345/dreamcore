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
            return;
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
