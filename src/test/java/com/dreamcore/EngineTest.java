package com.dreamcore;

import com.dreamcore.content.Affinity;
import com.dreamcore.content.DreamTheme;
import com.dreamcore.content.MemoryTag;
import com.dreamcore.content.Valence;
import com.dreamcore.narration.DreamChoice;
import com.dreamcore.narration.DreamNarrator;
import com.dreamcore.narration.DreamPage;
import com.dreamcore.narration.DreamRequest;
import com.dreamcore.narration.DreamScript;
import com.dreamcore.registry.MemoryRegistry;
import com.dreamcore.registry.Reaction;
import com.dreamcore.registry.ThemeRegistry;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The engine is content-agnostic, so the tests register their own tiny content set. */
class EngineTest {

    private static MemoryTag tag(String id, Affinity affinity, int strength, Valence valence) {
        return new MemoryTag(id, id + "·中", id, affinity, strength, valence, "它出现在梦里",
                List.of("一", "二", "三"));
    }

    @BeforeAll
    static void setUp() {
        MemoryRegistry.register(tag("alpha", Affinity.FIRE, 3, Valence.LIGHT));
        MemoryRegistry.register(tag("beta", Affinity.VOID, 2, Valence.TRAUMA));
        MemoryRegistry.register(tag("gamma", Affinity.BEAST, 2, Valence.LIGHT));
        MemoryRegistry.register(tag("delta", Affinity.HOME, 1, Valence.LIGHT));
        ThemeRegistry.register(Affinity.FIRE, new DreamTheme("test_fire", "火之地", "Fire", List.of("a", "b", "c")));
        ThemeRegistry.register(Affinity.VOID, new DreamTheme("test_void", "虚之地", "Void", List.of("a", "b", "c")));
        Reaction.register(new Reaction("alpha", "beta", "test_fire", "一项图纸", Reaction.Kind.BLUEPRINT));
        Reaction.register(new Reaction("beta", "gamma", "test_fire", "一处坐标", Reaction.Kind.COORD));
    }

    private static DreamRequest request(String a, String b, boolean deep, com.dreamcore.api.DreamTuning tuning, long day) {
        List<MemoryTag> memories = List.of(MemoryRegistry.get(a), MemoryRegistry.get(b));
        int potency = memories.stream().mapToInt(MemoryTag::strength).sum();
        return new DreamRequest(memories, deep, potency,
                DreamRequest.seedFor(7L, day, List.of(a, b), deep), day, tuning);
    }

    @Test
    void registryKeepsFirstRegistrationAndStaysQueryable() {
        assertNotNull(MemoryRegistry.get("alpha"));
        // The registry is process-wide, so this class asserts its own entries, not a total count.
        for (String id : List.of("alpha", "beta", "gamma", "delta")) {
            assertTrue(MemoryRegistry.has(id), id);
        }
        assertEquals(MemoryTag.class, MemoryRegistry.get("alpha").getClass());
        Set<String> ids = new HashSet<>(MemoryRegistry.ids());
        assertTrue(ids.contains("delta"));
    }

    @Test
    void reactionLookupIsSymmetricAndSingleUse() {
        assertTrue(Reaction.find("alpha", "beta").isPresent());
        assertTrue(Reaction.find("beta", "alpha").isPresent());
        assertTrue(Reaction.find("alpha", "alpha").isEmpty());
        assertTrue(Reaction.find("alpha", "delta").isEmpty());
    }

    @Test
    void reactionIndexRejectsDuplicatesInEitherDirection() {
        int before = Reaction.size();
        Reaction.register(new Reaction("epsilon", "zeta", "test_fire", "第一版", Reaction.Kind.INTEL));
        Reaction.register(new Reaction("zeta", "epsilon", "test_fire", "重复的另一半", Reaction.Kind.INTEL));
        assertEquals(before + 1, Reaction.size());
        assertEquals("第一版", Reaction.find("epsilon", "zeta").orElseThrow().product());
        assertEquals("第一版", Reaction.find("zeta", "epsilon").orElseThrow().product());
        assertEquals(before + 1, Reaction.all().size());
    }

    @Test
    void hintAlwaysPointsAtSomethingThatCompletesAReaction() {
        Random rng = new Random(3);
        Optional<Reaction.Hint> hint = Reaction.hint("alpha", "gamma", rng);
        assertTrue(hint.isPresent());
        String missing = hint.get().tagId();
        assertEquals("beta", missing);
        assertTrue(Reaction.find("alpha", missing).isPresent() || Reaction.find("gamma", missing).isPresent());
        assertFalse(missing.equals("alpha") || missing.equals("gamma"));
    }

    @Test
    void hintNeverNamesMaterialThePlayerAlreadyHas() {
        // alpha + delta react with nothing together; the only way forward is beta.
        Optional<Reaction.Hint> blind = Reaction.hint("alpha", "delta", new Random(1));
        assertEquals("beta", blind.orElseThrow().tagId());
        assertTrue(Reaction.hint("alpha", "delta", new Random(1), id -> id.equals("beta")).isEmpty(),
                "a hint must not point at a memory the library already holds");

        List<MemoryTag> pair = List.of(MemoryRegistry.get("alpha"), MemoryRegistry.get("delta"));
        DreamScript blindDream = DreamNarrator.narrate(new DreamRequest(pair, false, 4, 11L, 2,
                com.dreamcore.api.DreamTuning.DEFAULT, List.of("alpha", "delta")));
        DreamScript informedDream = DreamNarrator.narrate(new DreamRequest(pair, false, 4, 11L, 2,
                com.dreamcore.api.DreamTuning.DEFAULT, List.of("alpha", "delta", "beta")));
        assertTrue(blindDream.hasHint());
        assertFalse(informedDream.hasHint());
    }

    @Test
    void deepDreamIsDeterministicAndPaysTheConfiguredBase() {
        com.dreamcore.api.DreamTuning tuning = new com.dreamcore.api.DreamTuning(6, 2, 2, 0.75, true);
        DreamScript first = DreamNarrator.narrate(request("alpha", "beta", true, tuning, 4));
        DreamScript second = DreamNarrator.narrate(request("alpha", "beta", true, tuning, 4));
        assertEquals(6 + 5 / 2 + 1, first.baseResidue());
        assertEquals(first.pages().size(), second.pages().size());
        for (int i = 0; i < first.pages().size(); i++) {
            assertEquals(first.pages().get(i).lines(), second.pages().get(i).lines());
        }
    }

    @Test
    void configurationChangesResidueAndHintBehaviour() {
        com.dreamcore.api.DreamTuning lean = new com.dreamcore.api.DreamTuning(1, 1, 4, 0.5, false);
        DreamScript leanScript = DreamNarrator.narrate(request("alpha", "gamma", true, lean, 2));
        assertFalse(leanScript.hasHint(), "hints disabled in tuning must not emit a hint");
        assertEquals(1 + 5 / 4 + 1, leanScript.baseResidue());

        com.dreamcore.api.DreamTuning rich = new com.dreamcore.api.DreamTuning(9, 1, 1, 0.75, true);
        DreamScript richScript = DreamNarrator.narrate(request("alpha", "gamma", true, rich, 2));
        assertTrue(richScript.hasHint());
        assertTrue(richScript.baseResidue() > leanScript.baseResidue());
    }

    @Test
    void napIsShorterAndNeverYieldsInsight() {
        com.dreamcore.api.DreamTuning tuning = com.dreamcore.api.DreamTuning.DEFAULT;
        DreamScript deep = DreamNarrator.narrate(request("alpha", "beta", true, tuning, 1));
        DreamScript nap = DreamNarrator.narrate(request("alpha", "beta", false, tuning, 1));
        assertTrue(deep.pages().size() > nap.pages().size());
        assertTrue(deep.hasInsight());
        assertNull(deep.hint());
        assertFalse(nap.hasInsight());
        assertTrue(nap.hasHint());
        assertEquals(4, deep.choiceCount());
        assertEquals(2, nap.choiceCount());
    }

    @Test
    void everyPageIsReadable() {
        com.dreamcore.api.DreamTuning tuning = com.dreamcore.api.DreamTuning.DEFAULT;
        for (String a : MemoryRegistry.ids()) {
            for (String b : MemoryRegistry.ids()) {
                if (a.equals(b)) {
                    continue;
                }
                DreamScript script = DreamNarrator.narrate(request(a, b, true, tuning, 6));
                assertFalse(script.pages().isEmpty());
                assertFalse(script.journal().isEmpty());
                for (DreamPage page : script.pages()) {
                    assertFalse(page.heading().getString().isBlank());
                    assertFalse(page.lines().isEmpty());
                    page.lines().forEach(line -> assertFalse(line.getString().isBlank()));
                    for (DreamChoice choice : page.choices()) {
                        assertFalse(choice.text().getString().isBlank());
                        assertFalse(choice.line().getString().isBlank());
                    }
                }
            }
        }
    }

    @Test
    void everyLineIsAKeyNotAFinishedSentence() {
        DreamScript script = DreamNarrator.narrate(request("alpha", "beta", true,
                com.dreamcore.api.DreamTuning.DEFAULT, 3));
        Set<String> keys = Lang.keys(script);
        assertTrue(keys.contains("dreamcore.page.sleep"), keys.toString());
        assertFalse(keys.contains("入睡"), "the narrator must not bake a language in");
        for (String key : keys) {
            assertTrue(key.startsWith("dreamcore.") || key.startsWith("memory.") || key.startsWith("theme.")
                    || key.startsWith("reaction."),
                    "unexpected key: " + key);
        }
    }

    @Test
    void aLureDecidesThePlaceAndIsNamedInTheScene() {
        MemoryTag a = MemoryRegistry.get("alpha");
        MemoryTag b = MemoryRegistry.get("delta");
        DreamScript plain = DreamNarrator.narrate(new DreamRequest(List.of(a, b), true, 5, 21L, 2,
                com.dreamcore.api.DreamTuning.DEFAULT));
        // alpha is fire and dominates by strength, so without a lure the night lands there.
        assertEquals("test_fire", plain.themeId());

        DreamScript lured = DreamNarrator.narrate(new DreamRequest(List.of(a, b), true, 5, 21L, 2,
                com.dreamcore.api.DreamTuning.DEFAULT)
                .withLure(Affinity.HOME, Component.literal("一根骨头")));
        assertEquals("unnamed_home", lured.themeId());
        assertEquals(4, lured.pages().get(1).lines().size(), "a lure adds one line to the scene");
        assertTrue(Lang.keys(lured).contains("dreamcore.line.lure"));
        assertTrue(Lang.keys(lured).contains("dreamcore.journal.lure"));
    }

    @Test
    void aSolvedReactionCarriesItsPairKeyForTheCodex() {
        DreamScript script = DreamNarrator.narrate(request("alpha", "beta", true,
                com.dreamcore.api.DreamTuning.DEFAULT, 3));
        assertTrue(script.hasKnowledge());
        assertEquals("alpha__beta", script.knowledgeKey());

        DreamScript nap = DreamNarrator.narrate(request("alpha", "beta", false,
                com.dreamcore.api.DreamTuning.DEFAULT, 3));
        assertFalse(nap.hasKnowledge(), "a nap never solves a reaction");
    }

    @Test
    void emptyDreamFallsBackToTheVoidTheme() {
        DreamScript script = DreamNarrator.narrate(new DreamRequest(List.of(), false, 0, 42L, 1,
                com.dreamcore.api.DreamTuning.DEFAULT));
        assertFalse(script.pages().isEmpty());
        assertEquals("test_void", script.themeId());
        assertEquals("虚之地", Lang.render(script.themeName(), Lang.load("dreamcore", "zh_cn")));
        assertTrue(script.baseResidue() >= 1);
    }
}
