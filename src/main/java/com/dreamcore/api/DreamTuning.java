package com.dreamcore.api;

/**
 * Numbers the pure narration and settlement layers need. Built from the mod config at runtime, or
 * constructed directly by tests and by content mods that want different pacing.
 */
public record DreamTuning(
        int baseDeep,
        int baseNap,
        int potencyDivisor,
        double freshnessDecay,
        boolean hintsEnabled) {

    public static final DreamTuning DEFAULT = new DreamTuning(4, 1, 2, 0.75, true);

    public DreamTuning {
        if (potencyDivisor < 1) {
            potencyDivisor = 1;
        }
        if (freshnessDecay <= 0.0 || freshnessDecay > 1.0) {
            freshnessDecay = 0.75;
        }
    }

    public int residueBase(boolean deep) {
        return deep ? baseDeep : baseNap;
    }
}
