package com.dreamcore.narration;

import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * The rendered dream, ready to be shown page by page.
 *
 * <p>Everything the player reads is a {@link Component}, so the client renders it in its own language;
 * {@code themeId} is the machine-readable name the run layer uses to pick its arena.
 * {@code baseResidue} excludes choice deltas, which the server adds as the player picks;
 * {@code insight} and {@code hint} are mutually exclusive.
 */
public record DreamScript(
        boolean deep,
        String themeId,
        Component themeName,
        List<DreamPage> pages,
        int baseResidue,
        Component insight,
        Component hint,
        List<Component> journal,
        String knowledgeKey) {

    public DreamScript {
        pages = List.copyOf(pages);
        journal = List.copyOf(journal);
    }

    /** A night that solves nothing, for previews and frame tests. */
    public DreamScript(boolean deep, String themeId, Component themeName, List<DreamPage> pages,
                       int baseResidue, Component insight, Component hint, List<Component> journal) {
        this(deep, themeId, themeName, pages, baseResidue, insight, hint, journal, null);
    }

    public boolean hasInsight() {
        return insight != null;
    }

    /** True when this night solved a reaction; the codex and the blueprint payout follow it. */
    public boolean hasKnowledge() {
        return knowledgeKey != null && !knowledgeKey.isBlank();
    }

    public boolean hasHint() {
        return hint != null;
    }

    public int choiceCount() {
        return pages.stream().mapToInt(page -> page.choices().size()).sum();
    }
}
