package com.dreamcore.data;

import com.dreamcore.content.Affinity;
import com.dreamcore.content.MemoryTag;
import com.dreamcore.content.Valence;
import com.dreamcore.registry.MemoryRegistry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The stored layout is the only thing between a player and a lost library, so it is pinned here. */
class PlayerDreamDataTest {

    @BeforeAll
    static void setUp() {
        for (String id : List.of("alpha", "beta", "gamma")) {
            MemoryRegistry.register(new MemoryTag(id, id + "·中", id, Affinity.FIRE, 2, Valence.LIGHT,
                    "它出现在梦里", List.of("一", "二", "三")));
        }
    }

    @Test
    void aLibrarySurvivesAWriteAndARead() {
        PlayerDreamData data = new PlayerDreamData();
        data.remember("alpha");
        data.markUsed("alpha");
        data.addResidue(12);
        data.noteDream(4, true, 30, 10);
        data.addDrowsiness(9, 100);
        data.addJournal(List.of(Component.literal("第4夜：测试。")));
        data.unlock("third_slot");

        PlayerDreamData back = PlayerDreamData.decode(data.encode(RegistryAccess.EMPTY), RegistryAccess.EMPTY);

        assertEquals(12, back.residue());
        assertEquals(9, back.drowsiness());
        assertEquals(1, back.uses("alpha"));
        assertEquals(1, back.sleepStreak());
        assertEquals(4, back.lastDreamDay());
        assertTrue(back.hasUnlock("third_slot"));
        assertEquals(1, back.slotBonus());
        assertEquals(List.of("第4夜：测试。"), back.journal().stream().map(Component::getString).toList());
        assertEquals(1, back.allMemories().size());
    }

    @Test
    void theJournalKeepsTheNewestLinesOnly() {
        PlayerDreamData data = new PlayerDreamData();
        for (int i = 0; i < 30; i++) {
            data.addJournal(List.of(Component.literal("line " + i)));
        }

        List<Component> journal = PlayerDreamData.decode(data.encode(RegistryAccess.EMPTY), RegistryAccess.EMPTY).journal();

        assertEquals(24, journal.size());
        assertEquals("line 6", journal.get(0).getString());
        assertEquals("line 29", journal.get(23).getString());
    }

    @Test
    void aMemoryWhoseContentModIsMissingIsNotThrownAway() {
        CompoundTag root = new PlayerDreamData().encode(RegistryAccess.EMPTY);
        CompoundTag memories = new CompoundTag();
        memories.putInt("from_an_absent_mod", 3);
        root.put("memories", memories);

        PlayerDreamData back = PlayerDreamData.decode(root, RegistryAccess.EMPTY);

        assertTrue(back.knows("from_an_absent_mod"));
        assertEquals(3, back.uses("from_an_absent_mod"));
    }

    @Test
    void knownIsTheLibraryAndNothingElse() {
        PlayerDreamData data = new PlayerDreamData();
        assertTrue(data.remember("alpha"));
        assertFalse(data.remember("never-registered"));
        assertFalse(data.remember("alpha"));

        assertEquals(Set.of("alpha"), data.known());
    }

    @Test
    void knowledgeAndShardsSurviveAWriteAndARead() {
        PlayerDreamData data = new PlayerDreamData();
        assertTrue(data.learn("alpha__beta"));
        assertFalse(data.learn("alpha__beta"), "solving the same pair twice is not new knowledge");
        data.addShards(2);
        assertTrue(data.takeShards(1));
        assertFalse(data.takeShards(5));

        PlayerDreamData back = PlayerDreamData.decode(data.encode(RegistryAccess.EMPTY), RegistryAccess.EMPTY);

        assertTrue(back.knowsKnowledge("alpha__beta"));
        assertEquals(1, back.shards());
        assertEquals(Set.of("alpha__beta"), back.knowledge());
    }

    @Test
    void leadsAndQuestionsSurviveAWriteAndARead() {
        PlayerDreamData data = new PlayerDreamData();
        data.putLead(new PlayerDreamData.Lead("alpha__beta", "minecraft:overworld", 120, 64, -340,
                "test.lead.mine", false));
        data.putLead(new PlayerDreamData.Lead("beta__gamma", "minecraft:the_nether", 8, 40, 9, "", true));
        data.addQuestions(2);

        PlayerDreamData back = PlayerDreamData.decode(data.encode(RegistryAccess.EMPTY), RegistryAccess.EMPTY);

        assertEquals(2, back.leads().size());
        PlayerDreamData.Lead lead = back.lead("alpha__beta").orElseThrow();
        assertEquals("minecraft:overworld", lead.dimension());
        assertEquals(120, lead.x());
        assertEquals(64, lead.y());
        assertEquals(-340, lead.z());
        assertEquals("test.lead.mine", lead.label());
        assertFalse(lead.visited());
        assertTrue(back.lead("beta__gamma").orElseThrow().visited());
        assertEquals(2, back.questions());
        assertTrue(back.spendQuestion());
        assertEquals(1, back.questions());
        assertTrue(back.spendQuestion());
        assertEquals(0, back.questions());
        assertFalse(back.spendQuestion(), "a spent question cannot be spent twice");
    }

    @Test
    void aPlaceWithoutAKeyIsNotALead() {
        PlayerDreamData data = new PlayerDreamData();
        data.putLead(null);
        data.putLead(new PlayerDreamData.Lead(null, "minecraft:overworld", 0, 64, 0, "", false));
        data.putLead(new PlayerDreamData.Lead("  ", "minecraft:overworld", 0, 64, 0, "", false));
        assertTrue(data.leads().isEmpty(), "a place with no knowledge key cannot be shown or visited");
    }

    @Test
    void aPlaceIsOnlyCountedAsReachedOnceAndIsNeverDuplicated() {
        PlayerDreamData data = new PlayerDreamData();
        data.putLead(new PlayerDreamData.Lead("alpha__beta", "minecraft:overworld", 0, 64, 0, "", false));
        assertTrue(data.visitLead("alpha__beta"));
        assertFalse(data.visitLead("alpha__beta"), "walking over the same spot again is the same visit");
        assertTrue(data.lead("alpha__beta").orElseThrow().visited());

        // A second dream about the same knowledge replaces the place instead of adding a second row.
        data.putLead(new PlayerDreamData.Lead("alpha__beta", "minecraft:overworld", 5, 70, 5, "", false));
        assertEquals(1, data.leads().size());
        assertEquals(5, data.lead("alpha__beta").orElseThrow().x());
        assertFalse(data.lead("alpha__beta").orElseThrow().visited());
    }

    @Test
    void aLurePullsItsFamilyAheadOfStrongerMaterial() {
        MemoryTag home = new MemoryTag("probe_home", "家", "Home", Affinity.HOME, 1, Valence.LIGHT,
                "屋里有人等你", List.of("一", "二", "三"));
        MemoryTag fire = new MemoryTag("probe_fire", "火", "Fire", Affinity.FIRE, 3, Valence.LIGHT,
                "远处有火", List.of("一", "二", "三"));
        MemoryRegistry.register(home);
        MemoryRegistry.register(fire);
        PlayerDreamData data = new PlayerDreamData();
        data.remember("probe_home");
        data.remember("probe_fire");

        assertEquals("probe_fire", data.topMemories(2, com.dreamcore.api.DreamTuning.DEFAULT, null).get(0).id());
        assertEquals("probe_home",
                data.topMemories(2, com.dreamcore.api.DreamTuning.DEFAULT, Affinity.HOME).get(0).id());
        assertEquals("probe_fire",
                data.topMemories(2, com.dreamcore.api.DreamTuning.DEFAULT, Affinity.FIRE).get(0).id());
    }

    @Test
    void anEmptyCompoundReadsAsAnEmptyLibrary() {
        PlayerDreamData back = PlayerDreamData.decode(new CompoundTag(), RegistryAccess.EMPTY);

        assertEquals(0, back.residue());
        assertEquals(0, back.drowsiness());
        assertTrue(back.journal().isEmpty());
        assertTrue(back.allMemories().isEmpty());
        assertEquals(-1, back.lastDreamDay());
    }

    @Test
    void theJournalKeepsItsKeysSoAnOldNightStillTranslates() {
        PlayerDreamData data = new PlayerDreamData();
        data.addJournal(List.of(Component.translatable("dreamcore.journal.empty", 7)));

        Component line = PlayerDreamData.decode(data.encode(RegistryAccess.EMPTY), RegistryAccess.EMPTY)
                .journal().get(0);

        assertTrue(line.getContents() instanceof TranslatableContents, "the line was flattened into text");
        assertEquals("dreamcore.journal.empty", ((TranslatableContents) line.getContents()).getKey());
    }

    @Test
    void aDeepNightNeedsDrowsinessThePlayerActuallyHas() {
        PlayerDreamData data = new PlayerDreamData();
        // The default threshold is 75 and the config is not loaded under test, so the defaults decide.
        assertFalse(data.canDreamDeep(), "a fresh player has not earned a deep night");
        data.addDrowsiness(74, 100);
        assertFalse(data.canDreamDeep());
        data.addDrowsiness(1, 100);
        assertTrue(data.canDreamDeep());
    }

    @Test
    void thePickerListsTheLibraryInTheOrderTheConfiguredDecayWouldPickIt() {
        MemoryTag slow = new MemoryTag("probe_slow", "慢", "Slow", Affinity.FIRE, 3, Valence.LIGHT,
                "它出现在梦里", List.of("一", "二", "三"));
        MemoryTag fast = new MemoryTag("probe_fast", "快", "Fast", Affinity.FIRE, 1, Valence.LIGHT,
                "它出现在梦里", List.of("一", "二", "三"));
        MemoryRegistry.register(slow);
        MemoryRegistry.register(fast);
        PlayerDreamData data = new PlayerDreamData();
        data.remember("probe_slow");
        data.remember("probe_fast");
        for (int i = 0; i < 3; i++) {
            data.markUsed("probe_slow");
        }

        List<String> ordered = data.allMemories(new com.dreamcore.api.DreamTuning(4, 1, 2, 0.5, true))
                .stream().map(MemoryTag::id).toList();

        assertEquals("probe_fast", ordered.get(0), "the unused memory is the strong one under a steep decay");
        assertEquals("probe_slow", ordered.get(1));
    }

    @Test
    void aJournalLineSavedBeforeTranslationSurvivesAsPlainText() {
        CompoundTag root = new PlayerDreamData().encode(RegistryAccess.EMPTY);
        ListTag log = new ListTag();
        log.add(StringTag.valueOf("第14夜：驯狼在灰烬森林里独自响了一声。"));
        root.put("journal", log);

        PlayerDreamData back = PlayerDreamData.decode(root, RegistryAccess.EMPTY);

        assertEquals("第14夜：驯狼在灰烬森林里独自响了一声。", back.journal().get(0).getString());
    }

    @Test
    void theSavedFormatCarriesASchemaVersionAndLegacySavesStillRead() {
        PlayerDreamData data = new PlayerDreamData();
        data.remember("alpha");
        CompoundTag root = data.encode(RegistryAccess.EMPTY);
        assertEquals(PlayerDreamData.SCHEMA_VERSION, root.getInt("schemaVersion"));

        root.remove("schemaVersion");
        PlayerDreamData back = PlayerDreamData.decode(root, RegistryAccess.EMPTY);

        assertEquals(PlayerDreamData.SCHEMA_VERSION, back.schemaVersion());
        assertTrue(back.knows("alpha"), "a save from before the stamp keeps its library");
    }
}
