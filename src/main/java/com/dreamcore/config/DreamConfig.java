package com.dreamcore.config;

import com.dreamcore.api.DreamTuning;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

/** Everything a pack author or server owner might want to retune, without recompiling. */
public final class DreamConfig {

    public static final ModConfigSpec COMMON_SPEC;
    public static final Common COMMON;
    public static final ModConfigSpec CLIENT_SPEC;
    public static final Client CLIENT;

    static {
        Pair<Common, ModConfigSpec> common = new ModConfigSpec.Builder().configure(Common::new);
        COMMON = common.getLeft();
        COMMON_SPEC = common.getRight();
        Pair<Client, ModConfigSpec> client = new ModConfigSpec.Builder().configure(Client::new);
        CLIENT = client.getLeft();
        CLIENT_SPEC = client.getRight();
    }

    private DreamConfig() {
    }

    /**
     * Safe to call from any tick: false until the server config has actually been read.
     *
     * <p>NeoForge only loads configs after mod construction, and not at all when another mod has
     * left the loading phase broken. Every value below has a guarded accessor so this mod can never
     * turn "config not read yet" into an {@code IllegalStateException} crash; the defaults reported
     * here are the values the spec itself would have contained.
     */
    public static boolean ready() {
        return COMMON_SPEC.isLoaded();
    }

    /** True while the client config is readable; the dream screen is client only. */
    public static boolean clientReady() {
        return CLIENT_SPEC.isLoaded();
    }

    public static boolean captureEnabled() {
        return !COMMON_SPEC.isLoaded() || COMMON.captureEnabled.get();
    }

    public static boolean commandsEnabled() {
        return !COMMON_SPEC.isLoaded() || COMMON.commandsEnabled.get();
    }

    public static boolean allowEmptyDream() {
        return !COMMON_SPEC.isLoaded() || COMMON.allowEmptyDream.get();
    }

    public static int maxMemoriesPerDream() {
        return COMMON_SPEC.isLoaded() ? COMMON.maxMemoriesPerDream.get() : 2;
    }

    public static boolean drowsinessEnabled() {
        return !COMMON_SPEC.isLoaded() || COMMON.drowsinessEnabled.get();
    }

    public static int drowsinessGainIntervalTicks() {
        return COMMON_SPEC.isLoaded() ? COMMON.drowsinessGainIntervalTicks.get() : 600;
    }

    public static int drowsinessMax() {
        return COMMON_SPEC.isLoaded() ? COMMON.drowsinessMax.get() : 100;
    }

    public static int deepSleepThreshold() {
        return COMMON_SPEC.isLoaded() ? COMMON.deepSleepThreshold.get() : 75;
    }

    public static int deepSleepCost() {
        return COMMON_SPEC.isLoaded() ? COMMON.deepSleepCost.get() : 75;
    }

    public static int napCost() {
        return COMMON_SPEC.isLoaded() ? COMMON.napCost.get() : 25;
    }

    public static int wakeFallbackTicks() {
        return COMMON_SPEC.isLoaded() ? COMMON.wakeFallbackTicks.get() : 600;
    }

    public static int wakeCooldownTicks() {
        return COMMON_SPEC.isLoaded() ? COMMON.wakeCooldownTicks.get() : 40;
    }

    public static boolean selectionEnabled() {
        return !COMMON_SPEC.isLoaded() || COMMON.selectionEnabled.get();
    }

    public static int selectionTimeoutSeconds() {
        return COMMON_SPEC.isLoaded() ? COMMON.selectionTimeoutSeconds.get() : 90;
    }

    public static int shardsPerMemory() {
        return COMMON_SPEC.isLoaded() ? COMMON.shardsPerMemory.get() : 3;
    }

    public static int shardsPerFailedDeepDream() {
        return COMMON_SPEC.isLoaded() ? COMMON.shardsPerFailedDeepDream.get() : 1;
    }

    public static int shownPages() {
        return COMMON_SPEC.isLoaded() ? COMMON.shownPages.get() : 2;
    }

    public static int dreamerBuffSeconds() {
        return COMMON_SPEC.isLoaded() ? COMMON.dreamerBuffSeconds.get() : 600;
    }

    public static int journalCap() {
        return COMMON_SPEC.isLoaded() ? COMMON.journalCap.get() : 24;
    }

    public static int frameHeadingStayTicks() {
        return COMMON_SPEC.isLoaded() ? COMMON.frameHeadingStayTicks.get() : 30;
    }

    public static int frameLineStayTicks() {
        return COMMON_SPEC.isLoaded() ? COMMON.frameLineStayTicks.get() : 20;
    }

    public static int frameFadeInTicks() {
        return COMMON_SPEC.isLoaded() ? COMMON.frameFadeInTicks.get() : 4;
    }

    public static int frameFadeOutTicks() {
        return COMMON_SPEC.isLoaded() ? COMMON.frameFadeOutTicks.get() : 6;
    }

    public static double frameInterruptDistance() {
        return COMMON_SPEC.isLoaded() ? COMMON.frameInterruptDistance.get() : 3.0;
    }

    public static boolean leadsEnabled() {
        return !COMMON_SPEC.isLoaded() || COMMON.leadsEnabled.get();
    }

    public static int leadArriveRadius() {
        return COMMON_SPEC.isLoaded() ? COMMON.leadArriveRadius.get() : 24;
    }

    public static int leadShardsOnArrival() {
        return COMMON_SPEC.isLoaded() ? COMMON.leadShardsOnArrival.get() : 1;
    }

    public static boolean verboseLogging() {
        return COMMON_SPEC.isLoaded() && COMMON.verboseLogging.get();
    }

    public static int revealCharMillis() {
        return CLIENT_SPEC.isLoaded() ? CLIENT.revealCharMillis.get() : 18;
    }

    public static boolean showPageProgress() {
        return !CLIENT_SPEC.isLoaded() || CLIENT.showPageProgress.get();
    }

    public static boolean allowEscClose() {
        return !CLIENT_SPEC.isLoaded() || CLIENT.allowEscClose.get();
    }

    public static DreamTuning tuning() {
        if (!COMMON_SPEC.isLoaded()) {
            return DreamTuning.DEFAULT;
        }
        return new DreamTuning(
                COMMON.residueBaseDeep.get(),
                COMMON.residueBaseNap.get(),
                COMMON.residuePotencyDivisor.get(),
                COMMON.freshnessDecay.get(),
                COMMON.hintsOnFailedPair.get());
    }

    public static final class Common {
        public final ModConfigSpec.BooleanValue captureEnabled;
        public final ModConfigSpec.BooleanValue commandsEnabled;
        public final ModConfigSpec.IntValue maxMemoriesPerDream;
        public final ModConfigSpec.BooleanValue allowEmptyDream;
        public final ModConfigSpec.IntValue wakeFallbackTicks;
        public final ModConfigSpec.IntValue wakeCooldownTicks;
        public final ModConfigSpec.BooleanValue drowsinessEnabled;
        public final ModConfigSpec.IntValue drowsinessGainIntervalTicks;
        public final ModConfigSpec.IntValue drowsinessMax;
        public final ModConfigSpec.IntValue deepSleepThreshold;
        public final ModConfigSpec.IntValue deepSleepCost;
        public final ModConfigSpec.IntValue napCost;
        public final ModConfigSpec.IntValue residueBaseDeep;
        public final ModConfigSpec.IntValue residueBaseNap;
        public final ModConfigSpec.IntValue residuePotencyDivisor;
        public final ModConfigSpec.DoubleValue freshnessDecay;
        public final ModConfigSpec.BooleanValue hintsOnFailedPair;
        public final ModConfigSpec.IntValue dreamerBuffSeconds;
        public final ModConfigSpec.IntValue shownPages;
        public final ModConfigSpec.IntValue journalCap;
        public final ModConfigSpec.BooleanValue selectionEnabled;
        public final ModConfigSpec.IntValue selectionTimeoutSeconds;
        public final ModConfigSpec.IntValue shardsPerMemory;
        public final ModConfigSpec.IntValue shardsPerFailedDeepDream;
        public final ModConfigSpec.IntValue frameHeadingStayTicks;
        public final ModConfigSpec.IntValue frameLineStayTicks;
        public final ModConfigSpec.IntValue frameFadeInTicks;
        public final ModConfigSpec.IntValue frameFadeOutTicks;
        public final ModConfigSpec.DoubleValue frameInterruptDistance;
        public final ModConfigSpec.BooleanValue leadsEnabled;
        public final ModConfigSpec.IntValue leadArriveRadius;
        public final ModConfigSpec.IntValue leadShardsOnArrival;
        public final ModConfigSpec.BooleanValue verboseLogging;

        Common(ModConfigSpec.Builder builder) {
            builder.push("general");
            captureEnabled = builder
                    .comment("Whether daytime experience is written into the memory library.")
                    .define("captureEnabled", true);
            commandsEnabled = builder
                    .comment("Register the /dream command.")
                    .define("commandsEnabled", true);
            selectionEnabled = builder
                    .comment("Open a picker before a dream so the player chooses which memories go in.")
                    .define("selectionEnabled", true);
            selectionTimeoutSeconds = builder
                    .comment("Seconds the picker waits before the night starts with the strongest memories.")
                    .defineInRange("selectionTimeoutSeconds", 90, 5, 600);
            maxMemoriesPerDream = builder
                    .comment("How many memories one dream may be built from.")
                    .defineInRange("maxMemoriesPerDream", 2, 1, 4);
            allowEmptyDream = builder
                    .comment("Allow entering a dream with no memories at all (weak but not blocked).")
                    .define("allowEmptyDream", true);
            wakeFallbackTicks = builder
                    .comment("How long after lying down a night may still be told from the wake-up itself.")
                    .defineInRange("wakeFallbackTicks", 600, 20, 12000);
            wakeCooldownTicks = builder
                    .comment("Two wake-ups closer than this belong to the same sleep.")
                    .defineInRange("wakeCooldownTicks", 40, 1, 1200);
            builder.pop();

            builder.push("drowsiness");
            drowsinessEnabled = builder
                    .comment("Gate deep dreams behind accumulated drowsiness instead of every night.")
                    .define("enabled", true);
            drowsinessGainIntervalTicks = builder
                    .comment("Ticks of being awake per point of drowsiness (600 = 30s).")
                    .defineInRange("gainIntervalTicks", 600, 20, 24000);
            drowsinessMax = builder.comment("Upper bound for drowsiness.").defineInRange("max", 100, 1, 1000);
            deepSleepThreshold = builder
                    .comment("Drowsiness needed for a deep dream.")
                    .defineInRange("deepSleepThreshold", 75, 0, 1000);
            deepSleepCost = builder.comment("Drowsiness spent on a deep dream.").defineInRange("deepSleepCost", 75, 0, 1000);
            napCost = builder.comment("Drowsiness spent on a nap.").defineInRange("napCost", 25, 0, 1000);
            builder.pop();

            builder.push("settlement");
            residueBaseDeep = builder.comment("Residue floor for a deep dream.").defineInRange("residueBaseDeep", 4, 0, 100);
            residueBaseNap = builder.comment("Residue floor for a nap.").defineInRange("residueBaseNap", 1, 0, 100);
            residuePotencyDivisor = builder
                    .comment("Memory potency is divided by this before being added as residue.")
                    .defineInRange("residuePotencyDivisor", 2, 1, 10);
            freshnessDecay = builder
                    .comment("Strength multiplier applied each time a memory is used in a dream.")
                    .defineInRange("freshnessDecay", 0.75, 0.1, 1.0);
            shardsPerMemory = builder
                    .comment("Shards needed to assemble one memory the player never lived through.")
                    .defineInRange("shardsPerMemory", 3, 1, 64);
            shardsPerFailedDeepDream = builder
                    .comment("Shards a deep dream pays when its two memories did not react.")
                    .defineInRange("shardsPerFailedDeepDream", 1, 0, 64);
            hintsOnFailedPair = builder
                    .comment("When a dream combination has no reaction, hint at the missing memory.")
                    .define("hintsOnFailedPair", true);
            builder.pop();

            builder.push("pacing");
            shownPages = builder.comment("Pages of the night shown on the title layer after the opening.")
                    .defineInRange("shownPages", 2, 1, 6);
            dreamerBuffSeconds = builder.comment("Default seconds /dream buff grants without an argument.")
                    .defineInRange("dreamerBuffSeconds", 600, 1, 7200);
            journalCap = builder.comment("How many journal lines one player keeps.")
                    .defineInRange("journalCap", 24, 4, 512);
            frameHeadingStayTicks = builder.comment("Ticks a heading stays on the title layer.")
                    .defineInRange("frameHeadingStayTicks", 30, 5, 400);
            frameLineStayTicks = builder.comment("Ticks a body line stays on the title layer.")
                    .defineInRange("frameLineStayTicks", 20, 5, 400);
            frameFadeInTicks = builder.comment("Fade in of a title-layer frame.")
                    .defineInRange("frameFadeInTicks", 4, 0, 200);
            frameFadeOutTicks = builder.comment("Fade out of a title-layer frame.")
                    .defineInRange("frameFadeOutTicks", 6, 0, 200);
            frameInterruptDistance = builder.comment("Moving this far cancels the dream told in the title layer.")
                    .defineInRange("frameInterruptDistance", 3.0, 0.5, 64.0);
            builder.pop();

            builder.push("leads");
            leadsEnabled = builder
                    .comment("Whether a coordinate is paid off with a real place the player can walk to.")
                    .define("enabled", true);
            leadArriveRadius = builder
                    .comment("How close to a place the dream named counts as having got there.")
                    .defineInRange("arriveRadius", 24, 2, 256);
            leadShardsOnArrival = builder
                    .comment("Shards found on the spot; shards assemble into memories the player never lived.")
                    .defineInRange("shardsOnArrival", 1, 0, 16);
            builder.pop();

            verboseLogging = builder.comment("Log every memory award and settlement.").define("verboseLogging", false);
        }
    }

    public static final class Client {
        public final ModConfigSpec.IntValue revealCharMillis;
        public final ModConfigSpec.BooleanValue showPageProgress;
        public final ModConfigSpec.BooleanValue allowEscClose;

        Client(ModConfigSpec.Builder builder) {
            builder.push("text");
            revealCharMillis = builder
                    .comment("Milliseconds per revealed character in the dream text.")
                    .defineInRange("revealCharMillis", 18, 0, 200);
            showPageProgress = builder.comment("Show the page counter while dreaming.").define("showPageProgress", true);
            allowEscClose = builder.comment("Allow leaving a dream with Escape.").define("allowEscClose", true);
            builder.pop();
        }
    }
}
