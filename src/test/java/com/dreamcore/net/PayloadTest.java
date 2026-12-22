package com.dreamcore.net;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The picker and the codex cross the wire as components, so the two sides must agree on the codec
 * field by field. A mismatch here is a disconnect, not a glitch, which is why it is pinned.
 */
class PayloadTest {

    private static RegistryFriendlyByteBuf buffer() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
    }

    @Test
    void thePickerSurvivesTheWire() {
        ModPayloads.OfferPayload offer = new ModPayloads.OfferPayload(
                List.of(new ModPayloads.OfferEntry("wolf_tamed", Component.literal("驯狼"),
                                Component.literal("兽"), 2, 3),
                        new ModPayloads.OfferEntry("lost", Component.literal("迷路"),
                                Component.literal("石"), 1, 0)),
                3, true, false, 82, 75);
        RegistryFriendlyByteBuf buf = buffer();
        ModPayloads.OfferPayload.CODEC.encode(buf, offer);
        ModPayloads.OfferPayload back = ModPayloads.OfferPayload.CODEC.decode(buf);

        assertEquals(2, back.entries().size());
        assertEquals("wolf_tamed", back.entries().get(0).id());
        assertEquals("驯狼", back.entries().get(0).name().getString());
        assertEquals(2, back.entries().get(0).strength());
        assertEquals(3, back.slots());
        assertTrue(back.deepAvailable());
        assertFalse(back.deepSuggested());
        assertEquals(82, back.drowsiness());
        assertEquals(75, back.threshold());
    }

    @Test
    void theAnswerSurvivesTheWire() {
        RegistryFriendlyByteBuf buf = buffer();
        ModPayloads.PickedPayload picked = new ModPayloads.PickedPayload(List.of("a", "b"), true, false, false);
        ModPayloads.PickedPayload.CODEC.encode(buf, picked);
        ModPayloads.PickedPayload back = ModPayloads.PickedPayload.CODEC.decode(buf);

        assertEquals(List.of("a", "b"), back.memories());
        assertTrue(back.deep());
        assertFalse(back.auto());
        assertFalse(back.cancel());
    }

    @Test
    void theCodexSurvivesTheWire() {
        ModPayloads.CodexEntry entry = new ModPayloads.CodexEntry("a__b", "BLUEPRINT", true,
                Component.literal("驯狼"), Component.literal("岩浆逃生"),
                Component.literal("灰烬森林"), Component.literal("余烬项圈"));
        ModPayloads.CodexPayload codex = new ModPayloads.CodexPayload(List.of(entry), 1, 31, 2, 3);
        RegistryFriendlyByteBuf buf = buffer();
        ModPayloads.CodexPayload.CODEC.encode(buf, codex);
        ModPayloads.CodexPayload back = ModPayloads.CodexPayload.CODEC.decode(buf);

        assertEquals(1, back.entries().size());
        ModPayloads.CodexEntry row = back.entries().get(0);
        assertEquals("a__b", row.pairKey());
        assertEquals("BLUEPRINT", row.kind());
        assertTrue(row.known());
        assertEquals("余烬项圈", row.product().getString());
        assertEquals(1, back.known());
        assertEquals(31, back.total());
        assertEquals(2, back.shards());
        assertEquals(3, back.shardsPerMemory());
    }
}
