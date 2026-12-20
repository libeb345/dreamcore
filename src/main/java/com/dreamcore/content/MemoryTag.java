package com.dreamcore.content;

import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * One countable daytime experience. Anything a mod or a script can hand to the core is described
 * with this record, so the capture layer, the narration layer and reactions all share a vocabulary.
 *
 * <p>The strings are the fallback text, not the source of truth: every shipped memory also has
 * {@code memory.<id>.name / .form / .fragment.<n>} entries in its owner's language files, and a script
 * that registers a memory without any gets its own wording shown verbatim.
 *
 * @param id        stable id, unique across every registered mod
 * @param zh        fallback Chinese display name
 * @param en        fallback English display name
 * @param affinity  material family, decides the dream theme when this memory dominates
 * @param strength  base potency, 1..3
 * @param valence   LIGHT if it was good for you, TRAUMA if it hurt
 * @param dreamForm one clause describing how the memory appears inside a dream
 * @param fragments dream lines this memory can contribute
 */
public record MemoryTag(
        String id,
        String zh,
        String en,
        Affinity affinity,
        int strength,
        Valence valence,
        String dreamForm,
        List<String> fragments) {

    public MemoryTag {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("memory id must not be blank");
        }
        fragments = List.copyOf(fragments);
        if (fragments.size() < 3) {
            throw new IllegalArgumentException("memory " + id + " needs three dream fragments");
        }
    }

    /**
     * Builds a tag whose wording lives in language files only; a pack that ships text inline passes it
     * as the fallback, and a missing entry then shows that text instead of the key.
     */
    public static MemoryTag data(String id, Affinity affinity, int strength, Valence valence,
                                 List<String> fragments, String name, String form) {
        int count = Math.max(3, fragments.size());
        List<String> padded = new java.util.ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            padded.add(i < fragments.size() ? fragments.get(i) : "");
        }
        String fallback = name == null ? "" : name;
        return new MemoryTag(id, fallback, fallback, affinity, strength, valence,
                form == null ? "" : form, padded);
    }

    /** The name in the client's own language, falling back to the registered text. */
    public Component name() {
        return Component.translatableWithFallback("memory." + id + ".name", blankToNull(zh));
    }

    public Component name(boolean chinese) {
        return Component.translatableWithFallback("memory." + id + ".name", blankToNull(chinese ? zh : en));
    }

    /** How the memory looks inside a dream: "梦狼伴在身侧" and the like. */
    public Component form() {
        return Component.translatableWithFallback("memory." + id + ".form", blankToNull(dreamForm));
    }

    public Component fragment(int index) {
        return Component.translatableWithFallback("memory." + id + ".fragment." + index,
                blankToNull(fragments.get(Math.floorMod(index, fragments.size()))));
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text;
    }

    public int fragmentCount() {
        return fragments.size();
    }

    public String displayName(boolean chinese) {
        return chinese ? zh : en;
    }
}
