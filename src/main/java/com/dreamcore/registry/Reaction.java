package com.dreamcore.registry;

import com.dreamcore.content.MemoryTag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.Predicate;

/**
 * A known reaction: two memories that, dreamed together, condense into one piece of knowledge.
 *
 * @param theme       id of the dream place this knowledge belongs to
 * @param product     fallback wording of the knowledge; the shipped entries also have a
 *                    {@code reaction.<a>__<b>.product} key in their owner's language files
 * @param productKind BLUEPRINT, COORD or INTEL; never an item, never a resource
 */
public record Reaction(String a, String b, String theme, String product, Kind productKind) {

    public enum Kind {
        BLUEPRINT,
        COORD,
        INTEL;

        public static Kind byId(String id) {
            for (Kind kind : values()) {
                if (kind.name().equalsIgnoreCase(id)) {
                    return kind;
                }
            }
            return BLUEPRINT;
        }
    }

    private static final List<Reaction> ALL = new ArrayList<>();
    /** Unordered pair -> reaction, so a lookup never walks the whole table. */
    private static final Map<String, Reaction> BY_PAIR = new HashMap<>();
    /** Memory id -> the reactions it takes part in, in registration order. */
    private static final Map<String, List<Reaction>> BY_TAG = new HashMap<>();

    public boolean matches(String x, String y) {
        return (a.equals(x) && b.equals(y)) || (a.equals(y) && b.equals(x));
    }

    public String other(String x) {
        return a.equals(x) ? b : a;
    }

    /** Stable key for this pair, in id order, used for the translation lookup. */
    public String pairKey() {
        return a.compareTo(b) <= 0 ? a + "__" + b : b + "__" + a;
    }

    /** The knowledge in the client's language; the registered text is only the fallback. */
    public Component productName() {
        return Component.translatableWithFallback("reaction." + pairKey() + ".product",
                product == null || product.isBlank() ? null : product);
    }

    public static synchronized void register(Reaction reaction) {
        if (BY_PAIR.containsKey(pairKey(reaction.a(), reaction.b()))) {
            return;
        }
        ALL.add(reaction);
        BY_PAIR.put(pairKey(reaction.a(), reaction.b()), reaction);
        BY_TAG.computeIfAbsent(reaction.a(), key -> new ArrayList<>()).add(reaction);
        BY_TAG.computeIfAbsent(reaction.b(), key -> new ArrayList<>()).add(reaction);
    }

    public static List<Reaction> all() {
        return List.copyOf(ALL);
    }

    public static int size() {
        return ALL.size();
    }

    public static Optional<Reaction> find(String a, String b) {
        if (a == null || b == null || a.equals(b)) {
            return Optional.empty();
        }
        return Optional.ofNullable(BY_PAIR.get(pairKey(a, b)));
    }

    /**
     * The reaction behind a stored knowledge key ({@code a__b}). Memory ids never contain a double
     * underscore, so the first one separates the two halves.
     */
    public static Optional<Reaction> byKey(String pairKey) {
        if (pairKey == null) {
            return Optional.empty();
        }
        int split = pairKey.indexOf("__");
        if (split <= 0 || split + 2 >= pairKey.length()) {
            return Optional.empty();
        }
        return find(pairKey.substring(0, split), pairKey.substring(split + 2));
    }

    /**
     * For a pair with no reaction, name one missing memory that would have reacted with something the
     * player is holding. Without this, the majority of pairs are dead ends and nobody learns the table.
     */
    public static Optional<Hint> hint(String a, String b, Random rng) {
        return hint(a, b, rng, id -> false);
    }

    /**
     * @param alreadyHeld memories the player owns; a hint that names one of those is worthless
     *                    advice, so those candidates are skipped
     */
    public static Optional<Hint> hint(String a, String b, Random rng, Predicate<String> alreadyHeld) {
        List<Hint> candidates = new ArrayList<>();
        for (String held : new String[]{a, b}) {
            if (held == null || !MemoryRegistry.has(held)) {
                continue;
            }
            for (Reaction reaction : BY_TAG.getOrDefault(held, List.of())) {
                String missing = reaction.other(held);
                if (missing.equals(a) || missing.equals(b) || alreadyHeld.test(missing)) {
                    continue;
                }
                MemoryTag tag = MemoryRegistry.get(missing);
                if (tag != null) {
                    candidates.add(new Hint(missing, reaction, tag));
                }
            }
        }
        if (candidates.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(candidates.get(rng.nextInt(candidates.size())));
    }

    private static String pairKey(String x, String y) {
        return x.compareTo(y) <= 0 ? x + '\u0000' + y : y + '\u0000' + x;
    }

    public record Hint(String tagId, Reaction reaction, MemoryTag tag) {
        public Component line() {
            return Component.translatable("dreamcore.hint.memory", tag.name());
        }
    }
}
