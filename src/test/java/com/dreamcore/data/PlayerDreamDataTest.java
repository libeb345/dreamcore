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
    void aJournalLineSavedBeforeTranslationSurvivesAsPlainText() {
        CompoundTag root = new PlayerDreamData().encode(RegistryAccess.EMPTY);
        ListTag log = new ListTag();
        log.add(StringTag.valueOf("第14夜：驯狼在灰烬森林里独自响了一声。"));
        root.put("journal", log);

        PlayerDreamData back = PlayerDreamData.decode(root, RegistryAccess.EMPTY);

        assertEquals("第14夜：驯狼在灰烬森林里独自响了一声。", back.journal().get(0).getString());
    }
}
