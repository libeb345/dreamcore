package com.dreamcore.dream;

import com.dreamcore.content.Affinity;
import com.dreamcore.data.PlayerDreamData;
import com.dreamcore.content.MemoryTag;
import com.dreamcore.content.Valence;
import com.dreamcore.registry.MemoryRegistry;
import com.dreamcore.registry.Reaction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The two payoffs that are not a blueprint: where a coordinate is, and what a question answers. */
class LeadsTest {

    @BeforeAll
    static void setUp() {
        for (String id : List.of("lead_alpha", "lead_beta", "lead_gamma")) {
            MemoryRegistry.register(new MemoryTag(id, id + "·中", id, Affinity.VOID, 2, Valence.LIGHT,
                    "它出现在梦里", List.of("一", "二", "三")));
        }
        Reaction.register(new Reaction("lead_alpha", "lead_beta", "lead_place", "一处坐标", Reaction.Kind.COORD));
        Reaction.register(new Reaction("lead_beta", "lead_gamma", "lead_place", "一条情报", Reaction.Kind.INTEL));
    }

    @Test
    void aQuestionNamesOneMemoryHeldAndOneMissing() {
        Optional<Leads.Advice> advice = Leads.ask(Set.of("lead_alpha"), Set.of(), RandomSource.create(4L));
        assertTrue(advice.isPresent());
        assertEquals("lead_alpha", advice.get().held());
        assertEquals("lead_beta", advice.get().missing(), "the missing half is what the dream has to name");
    }

    @Test
    void aQuestionSkipsSolvedPairsAndPairsWithNothingMissing() {
        // Holding every half leaves nothing to ask about: every pair is already in reach.
        assertTrue(Leads.ask(Set.of("lead_alpha", "lead_beta", "lead_gamma"), Set.of(),
                RandomSource.create(1L)).isEmpty());

        // With everything but the coordinate pair solved, only that one may be answered.
        Optional<Leads.Advice> advice = Leads.ask(Set.of("lead_beta", "lead_gamma"),
                Set.of("lead_beta__lead_gamma"), RandomSource.create(2L));
        assertEquals("lead_alpha", advice.orElseThrow().missing());

        // A solved pair is never named again, even when one of its halves is in the library.
        assertTrue(Leads.ask(Set.of("lead_alpha"), Set.of("lead_alpha__lead_beta"),
                RandomSource.create(3L)).isEmpty());
    }

    @Test
    void aQuestionNamingNothingIsNotWorthSpending() {
        assertTrue(Leads.ask(Set.of(), Set.of(), RandomSource.create(5L)).isEmpty(),
                "a library with no material has no pairing to describe");
        assertTrue(Leads.ask(Set.of("lead_alpha", "lead_beta", "lead_gamma"),
                Set.of("lead_alpha__lead_beta", "lead_beta__lead_gamma"),
                RandomSource.create(6L)).isEmpty());
    }

    @Test
    void aWalkIsDescribedByDistanceAndCompassSector() {
        assertEquals(Leads.Bearing.NORTH, Leads.bearing(0, -10));
        assertEquals(Leads.Bearing.NORTH_EAST, Leads.bearing(10, -10));
        assertEquals(Leads.Bearing.EAST, Leads.bearing(10, 0));
        assertEquals(Leads.Bearing.SOUTH_EAST, Leads.bearing(10, 10));
        assertEquals(Leads.Bearing.SOUTH, Leads.bearing(0, 10));
        assertEquals(Leads.Bearing.SOUTH_WEST, Leads.bearing(-10, 10));
        assertEquals(Leads.Bearing.WEST, Leads.bearing(-10, 0));
        assertEquals(Leads.Bearing.NORTH_WEST, Leads.bearing(-10, -10));

        assertEquals(0, Leads.distance(0, 0));
        assertEquals(5, Leads.distance(3, 4));
        assertEquals(705, Leads.distance(-700, 80), "a walk is rounded to whole blocks");
        assertFalse(Leads.distance(1000, 1000) < 1000);
    }

    @Test
    void aLeadWithoutALabelStillReadsAsSomewhere() {
        assertTrue(key(Leads.label(lead("  "))).equals("dreamcore.lead.unnamed"));
        assertTrue(key(Leads.label(lead("dreamcrucible.lead.mineshaft"))).equals("dreamcrucible.lead.mineshaft"));
    }

    private static PlayerDreamData.Lead lead(String label) {
        return new PlayerDreamData.Lead("lead_alpha__lead_beta", "minecraft:overworld", 1, 2, 3, label, false);
    }

    /** The translation key a component is asking for, so the wording itself stays in the language files. */
    private static String key(Component component) {
        return component.getContents() instanceof TranslatableContents contents ? contents.getKey() : "";
    }
}
