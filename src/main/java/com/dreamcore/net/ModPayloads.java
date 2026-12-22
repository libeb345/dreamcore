package com.dreamcore.net;

import com.dreamcore.DreamCore;
import com.dreamcore.dream.DreamService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.List;

/**
 * Wire format for one night: pages down, choices up.
 *
 * <p>Text crosses the wire as {@link Component}s, not as finished strings, so every client reads the
 * dream in its own language — including a script's own wording, which travels inside the component
 * as a fallback.
 */
public final class ModPayloads {

    private ModPayloads() {
    }

    /**
     * Payloads are optional on purpose: the framework is installed on servers whose clients may not
     * have it at all (a vanilla or third-party launcher profile, or a server-side-only jar). A required
     * channel would make those clients fail the connection negotiation; an optional one lets the same
     * world run with the dream screen on some clients and the title-layer dream on the rest.
     */
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToClient(ScriptPayload.TYPE, ScriptPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (FMLEnvironment.dist.isClient()) {
                        com.dreamcore.client.ClientBridge.openScript(payload);
                    }
                }));
        registrar.playToClient(SettlePayload.TYPE, SettlePayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (FMLEnvironment.dist.isClient()) {
                        com.dreamcore.client.ClientBridge.closeDream(payload);
                    }
                }));
        registrar.playToServer(ChoicePayload.TYPE, ChoicePayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        DreamService.choose(player, payload.page(), payload.choice());
                    }
                }));
        registrar.playToServer(FinishPayload.TYPE, FinishPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        DreamService.finish(player);
                    }
                }));
        registrar.playToClient(OfferPayload.TYPE, OfferPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (FMLEnvironment.dist.isClient()) {
                        com.dreamcore.client.ClientBridge.openOffer(payload);
                    }
                }));
        registrar.playToServer(PickedPayload.TYPE, PickedPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        DreamService.pick(player, payload.memories(), payload.deep(), payload.auto(),
                                payload.cancel());
                    }
                }));
        registrar.playToClient(CloseOfferPayload.TYPE, CloseOfferPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (FMLEnvironment.dist.isClient()) {
                        com.dreamcore.client.ClientBridge.closeOffer();
                    }
                }));
        registrar.playToClient(CodexPayload.TYPE, CodexPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (FMLEnvironment.dist.isClient()) {
                        com.dreamcore.client.ClientBridge.openCodex(payload);
                    }
                }));
    }

    /** Caps on what a script or another mod may push through a payload; a night is never this big. */
    private static final int MAX_PAGES = 64;
    private static final int MAX_LINES = 64;

    private static final StreamCodec<RegistryFriendlyByteBuf, List<Component>> LINES =
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_LINES));

    public record PageView(Component heading, List<Component> lines, List<Component> choices) {
        static final StreamCodec<RegistryFriendlyByteBuf, PageView> CODEC =
                StreamCodec.of(PageView::encode, PageView::decode);

        static void encode(RegistryFriendlyByteBuf buf, PageView page) {
            ComponentSerialization.STREAM_CODEC.encode(buf, page.heading());
            LINES.encode(buf, page.lines());
            LINES.encode(buf, page.choices());
        }

        static PageView decode(RegistryFriendlyByteBuf buf) {
            return new PageView(ComponentSerialization.STREAM_CODEC.decode(buf),
                    LINES.decode(buf), LINES.decode(buf));
        }
    }

    public record ScriptPayload(List<PageView> pages, boolean deep) implements CustomPacketPayload {
        public static final Type<ScriptPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(DreamCore.MODID, "script"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ScriptPayload> CODEC =
                StreamCodec.of(ScriptPayload::encode, ScriptPayload::decode);

        private static void encode(RegistryFriendlyByteBuf buf, ScriptPayload payload) {
            buf.writeVarInt(payload.pages.size());
            payload.pages.forEach(page -> PageView.encode(buf, page));
            buf.writeBoolean(payload.deep);
        }

        private static ScriptPayload decode(RegistryFriendlyByteBuf buf) {
            int size = Math.max(0, Math.min(buf.readVarInt(), MAX_PAGES));
            java.util.List<PageView> pages = new java.util.ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                pages.add(PageView.decode(buf));
            }
            return new ScriptPayload(pages, buf.readBoolean());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ChoicePayload(int page, int choice) implements CustomPacketPayload {
        public static final Type<ChoicePayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(DreamCore.MODID, "choice"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ChoicePayload> CODEC =
                StreamCodec.of((buf, payload) -> {
                    buf.writeVarInt(payload.page);
                    buf.writeVarInt(payload.choice);
                }, buf -> new ChoicePayload(buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record FinishPayload() implements CustomPacketPayload {
        public static final Type<FinishPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(DreamCore.MODID, "finish"));
        public static final StreamCodec<RegistryFriendlyByteBuf, FinishPayload> CODEC =
                StreamCodec.unit(new FinishPayload());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SettlePayload(int residue) implements CustomPacketPayload {
        public static final Type<SettlePayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(DreamCore.MODID, "settle"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SettlePayload> CODEC =
                StreamCodec.of((buf, payload) -> buf.writeVarInt(payload.residue),
                        buf -> new SettlePayload(buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** One row of the memory picker: what the player may put in tonight's dream. */
    public record OfferEntry(String id, Component name, Component affinity, int strength, int uses) {
    }

    /**
     * The picker itself: every memory the player owns, how many of them may be chosen, and whether
     * the night can be deep yet.
     */
    public record OfferPayload(List<OfferEntry> entries, int slots, boolean deepAvailable,
                               boolean deepSuggested, int drowsiness, int threshold)
            implements CustomPacketPayload {
        public static final Type<OfferPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(DreamCore.MODID, "offer"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OfferPayload> CODEC =
                StreamCodec.of(OfferPayload::encode, OfferPayload::decode);

        private static void encode(RegistryFriendlyByteBuf buf, OfferPayload payload) {
            buf.writeVarInt(payload.entries.size());
            for (OfferEntry entry : payload.entries) {
                buf.writeUtf(entry.id, 128);
                ComponentSerialization.STREAM_CODEC.encode(buf, entry.name);
                ComponentSerialization.STREAM_CODEC.encode(buf, entry.affinity);
                buf.writeVarInt(entry.strength);
                buf.writeVarInt(entry.uses);
            }
            buf.writeVarInt(payload.slots);
            buf.writeBoolean(payload.deepAvailable);
            buf.writeBoolean(payload.deepSuggested);
            buf.writeVarInt(payload.drowsiness);
            buf.writeVarInt(payload.threshold);
        }

        private static OfferPayload decode(RegistryFriendlyByteBuf buf) {
            int size = Math.max(0, Math.min(buf.readVarInt(), MAX_OFFER));
            List<OfferEntry> entries = new java.util.ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                entries.add(new OfferEntry(buf.readUtf(128),
                        ComponentSerialization.STREAM_CODEC.decode(buf),
                        ComponentSerialization.STREAM_CODEC.decode(buf),
                        buf.readVarInt(), buf.readVarInt()));
            }
            return new OfferPayload(entries, buf.readVarInt(), buf.readBoolean(), buf.readBoolean(),
                    buf.readVarInt(), buf.readVarInt());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** The picker's answer. An empty list is a deliberate empty dream, not a cancel. */
    public record PickedPayload(List<String> memories, boolean deep, boolean auto, boolean cancel)
            implements CustomPacketPayload {
        public static final Type<PickedPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(DreamCore.MODID, "picked"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PickedPayload> CODEC =
                StreamCodec.of(PickedPayload::encode, PickedPayload::decode);

        private static void encode(RegistryFriendlyByteBuf buf, PickedPayload payload) {
            buf.writeVarInt(payload.memories.size());
            payload.memories.forEach(id -> buf.writeUtf(id, 128));
            buf.writeBoolean(payload.deep);
            buf.writeBoolean(payload.auto);
            buf.writeBoolean(payload.cancel);
        }

        private static PickedPayload decode(RegistryFriendlyByteBuf buf) {
            int size = Math.max(0, Math.min(buf.readVarInt(), MAX_PICKED));
            List<String> ids = new java.util.ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                ids.add(buf.readUtf(128));
            }
            return new PickedPayload(ids, buf.readBoolean(), buf.readBoolean(), buf.readBoolean());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Told to a client whose picker expired, so the screen does not hang over a night that is over. */
    public record CloseOfferPayload() implements CustomPacketPayload {
        public static final Type<CloseOfferPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(DreamCore.MODID, "close_offer"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CloseOfferPayload> CODEC =
                StreamCodec.unit(new CloseOfferPayload());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** One codex row. Unknown rows carry "???" for the product; the server does the masking. */
    public record CodexEntry(String pairKey, String kind, boolean known, Component aName,
                             Component bName, Component themeName, Component product) {
    }

    /** The whole gallery, opened by {@code /dream codex}. */
    public record CodexPayload(List<CodexEntry> entries, int known, int total, int shards,
                               int shardsPerMemory) implements CustomPacketPayload {
        public static final Type<CodexPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(DreamCore.MODID, "codex"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CodexPayload> CODEC =
                StreamCodec.of(CodexPayload::encode, CodexPayload::decode);

        private static void encode(RegistryFriendlyByteBuf buf, CodexPayload payload) {
            buf.writeVarInt(payload.entries.size());
            for (CodexEntry entry : payload.entries) {
                buf.writeUtf(entry.pairKey, 128);
                buf.writeUtf(entry.kind, 32);
                buf.writeBoolean(entry.known);
                ComponentSerialization.STREAM_CODEC.encode(buf, entry.aName);
                ComponentSerialization.STREAM_CODEC.encode(buf, entry.bName);
                ComponentSerialization.STREAM_CODEC.encode(buf, entry.themeName);
                ComponentSerialization.STREAM_CODEC.encode(buf, entry.product);
            }
            buf.writeVarInt(payload.known);
            buf.writeVarInt(payload.total);
            buf.writeVarInt(payload.shards);
            buf.writeVarInt(payload.shardsPerMemory);
        }

        private static CodexPayload decode(RegistryFriendlyByteBuf buf) {
            int size = Math.max(0, Math.min(buf.readVarInt(), MAX_CODEX));
            List<CodexEntry> entries = new java.util.ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                entries.add(new CodexEntry(buf.readUtf(128), buf.readUtf(32), buf.readBoolean(),
                        ComponentSerialization.STREAM_CODEC.decode(buf),
                        ComponentSerialization.STREAM_CODEC.decode(buf),
                        ComponentSerialization.STREAM_CODEC.decode(buf),
                        ComponentSerialization.STREAM_CODEC.decode(buf)));
            }
            return new CodexPayload(entries, buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static final int MAX_OFFER = 256;
    private static final int MAX_PICKED = 8;
    private static final int MAX_CODEX = 512;

    /**
     * Whether this player's client negotiated the dream screen channel. Sending a payload it never
     * registered disconnects it, so callers ask first and fall back to the title layer.
     */
    public static boolean canReachScreen(ServerPlayer player) {
        return canReach(player, ScriptPayload.TYPE);
    }

    /**
     * A client old enough to have the dream screen but not the picker must not be sent a picker:
     * an unknown optional payload still disconnects, so each feature asks about its own channel.
     */
    public static boolean canOffer(ServerPlayer player) {
        return canReach(player, OfferPayload.TYPE);
    }

    private static boolean canReach(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return player.connection != null && player.connection.hasChannel(type);
    }

    public static boolean sendScript(ServerPlayer player, ScriptPayload payload) {
        if (!canReachScreen(player)) {
            return false;
        }
        PacketDistributor.sendToPlayer(player, payload);
        return true;
    }

    public static void sendSettle(ServerPlayer player, int residue) {
        if (canReachScreen(player)) {
            PacketDistributor.sendToPlayer(player, new SettlePayload(residue));
        }
    }

    public static boolean sendOffer(ServerPlayer player, OfferPayload payload) {
        if (!canReach(player, OfferPayload.TYPE)) {
            return false;
        }
        PacketDistributor.sendToPlayer(player, payload);
        return true;
    }

    public static void closeOffer(ServerPlayer player) {
        if (canReach(player, CloseOfferPayload.TYPE)) {
            PacketDistributor.sendToPlayer(player, new CloseOfferPayload());
        }
    }

    public static boolean sendCodex(ServerPlayer player, CodexPayload payload) {
        if (!canReach(player, CodexPayload.TYPE)) {
            return false;
        }
        PacketDistributor.sendToPlayer(player, payload);
        return true;
    }
}
