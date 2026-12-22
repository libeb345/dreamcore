package com.dreamcore.dream;

import com.dreamcore.config.DreamConfig;
import com.dreamcore.data.PlayerDreamData;
import com.dreamcore.net.ModPayloads;
import com.dreamcore.registry.MemoryRegistry;
import com.dreamcore.registry.Reaction;
import com.dreamcore.registry.ThemeRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The knowledge gallery: every registered reaction, with the ones this player solved written out and
 * the rest masked.
 *
 * <p>Masking happens here, on the server, so an unsolved pair never leaves the machine — a client
 * cannot read what it has not earned. Both the screen and the {@code /dream codex} chat listing are
 * built from the same rows.
 */
public final class Codex {

    private Codex() {
    }

    public static ModPayloads.CodexPayload build(ServerPlayer player) {
        PlayerDreamData data = PlayerDreamData.load(player);
        List<Reaction> reactions = new ArrayList<>(Reaction.all());
        reactions.sort(Comparator.comparing((Reaction reaction) -> reaction.productKind().ordinal())
                .thenComparing(Reaction::pairKey));
        List<ModPayloads.CodexEntry> entries = new ArrayList<>(reactions.size());
        int known = 0;
        for (Reaction reaction : reactions) {
            boolean solved = data.knowsKnowledge(reaction.pairKey());
            if (solved) {
                known++;
            }
            entries.add(new ModPayloads.CodexEntry(reaction.pairKey(), reaction.productKind().name(), solved,
                    name(reaction.a(), data), name(reaction.b(), data), themeName(reaction.theme()),
                    solved ? product(reaction, data) : Component.translatable("dreamcore.codex.hidden")));
        }
        return new ModPayloads.CodexPayload(entries, known, reactions.size(), data.shards(),
                Math.max(1, DreamConfig.shardsPerMemory()));
    }

    /** Opens the gallery on a client that can draw it; otherwise writes the same rows into chat. */
    public static boolean open(ServerPlayer player) {
        ModPayloads.CodexPayload payload = build(player);
        if (ModPayloads.sendCodex(player, payload)) {
            return true;
        }
        player.sendSystemMessage(Component.translatable("dreamcore.cmd.codex.header",
                payload.known(), payload.total(), payload.shards(), payload.shardsPerMemory())
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        for (ModPayloads.CodexEntry entry : payload.entries()) {
            Component line = Component.translatable(entry.known() ? "dreamcore.cmd.codex.line"
                            : "dreamcore.cmd.codex.unknown",
                    Component.translatable("dreamcore.codex.kind." + entry.kind().toLowerCase(java.util.Locale.ROOT)),
                    entry.known() ? entry.product() : Component.translatable("dreamcore.codex.hidden"),
                    entry.aName(), entry.bName());
            player.sendSystemMessage(line.copy().withStyle(
                    entry.known() ? ChatFormatting.GRAY : ChatFormatting.DARK_GRAY));
        }
        return false;
    }

    /**
     * A coordinate entry is worth more once the place has been found: the row says where it is, so the
     * gallery is also the place a player looks up where to walk.
     */
    private static Component product(Reaction reaction, PlayerDreamData data) {
        Component product = reaction.productName();
        return data.lead(reaction.pairKey())
                .<Component>map(lead -> product.copy().append(Component.translatable("dreamcore.codex.lead",
                        Leads.label(lead), lead.x(), lead.z())))
                .orElse(product);
    }

    /** A memory the player has not lived through is not named here either: the codex masks the row. */
    private static Component name(String memoryId, PlayerDreamData data) {
        if (!data.knows(memoryId)) {
            return Component.translatable("dreamcore.codex.hidden");
        }
        var tag = MemoryRegistry.get(memoryId);
        return tag == null ? Component.literal(memoryId) : tag.name();
    }

    private static Component themeName(String themeId) {
        return ThemeRegistry.byId(themeId).map(theme -> theme.name())
                .orElse(Component.translatableWithFallback("theme." + themeId + ".name", themeId));
    }
}
