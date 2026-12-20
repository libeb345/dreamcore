package com.dreamcore.narration;

import com.dreamcore.api.DreamTuning;
import com.dreamcore.content.MemoryTag;

import java.util.Collection;
import java.util.List;

/**
 * Everything the narrator needs: which memories went into the crucible, how strong they still are,
 * whether this is a deep sleep or a nap, and a seed so one night renders one dream.
 *
 * <p>{@code known} is the player's whole library. Hints only use it to avoid naming material the
 * player already holds, so a night never closes on advice they cannot act on.
 */
public record DreamRequest(
        List<MemoryTag> memories,
        boolean deep,
        int potency,
        long seed,
        long day,
        DreamTuning tuning,
        Collection<String> known) {

    public DreamRequest {
        memories = List.copyOf(memories);
        tuning = tuning == null ? DreamTuning.DEFAULT : tuning;
        known = known == null ? List.of() : List.copyOf(known);
    }

    /** A request that knows nothing beyond its own two memories; used by tests and previews. */
    public DreamRequest(List<MemoryTag> memories, boolean deep, int potency, long seed, long day,
                        DreamTuning tuning) {
        this(memories, deep, potency, seed, day, tuning, List.of());
    }

    public static DreamRequest of(List<MemoryTag> memories, boolean deep, int potency, long seed, long day) {
        return new DreamRequest(memories, deep, potency, seed, day, DreamTuning.DEFAULT);
    }

    /** Same day, same memories, same dream; another world or day gives another one. */
    public static long seedFor(long worldSeed, long day, List<String> chosen, boolean deep) {
        long h = worldSeed * 0x9E3779B97F4A7C15L;
        h ^= day * 0xC2B2AE3D27D4EB4FL;
        h ^= deep ? 0x165667B19E3779F9L : 0x27D4EB2F165667C5L;
        for (String s : chosen) {
            h = h * 31L + s.hashCode();
        }
        return h;
    }
}
