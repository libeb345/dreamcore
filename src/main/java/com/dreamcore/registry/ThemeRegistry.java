package com.dreamcore.registry;

import com.dreamcore.content.Affinity;
import com.dreamcore.content.DreamTheme;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/** Which place a dream lands in when a given material dominates. Unregistered affinities get a fallback. */
public final class ThemeRegistry {
    private static final Map<Affinity, DreamTheme> THEMES = new EnumMap<>(Affinity.class);

    private ThemeRegistry() {
    }

    public static synchronized void register(Affinity affinity, DreamTheme theme) {
        THEMES.put(affinity, theme);
    }

    public static DreamTheme get(Affinity affinity) {
        DreamTheme theme = THEMES.get(affinity);
        return theme != null ? theme : DreamTheme.fallback(affinity);
    }

    /** Looks a theme up by id, for content that only kept the id after a dream was rendered. */
    public static Optional<DreamTheme> byId(String themeId) {
        if (themeId == null) {
            return Optional.empty();
        }
        for (DreamTheme theme : THEMES.values()) {
            if (theme.id().equals(themeId)) {
                return Optional.of(theme);
            }
        }
        return Optional.empty();
    }

    /** The affinity a rendered dream theme belongs to, for callers that only kept the theme id. */
    public static Optional<Affinity> affinityOf(String themeId) {
        if (themeId == null) {
            return Optional.empty();
        }
        for (Map.Entry<Affinity, DreamTheme> entry : THEMES.entrySet()) {
            if (entry.getValue().id().equals(themeId)) {
                return Optional.of(entry.getKey());
            }
        }
        return Optional.empty();
    }

    public static int size() {
        return THEMES.size();
    }
}
