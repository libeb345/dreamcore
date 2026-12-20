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

    /**
     * Whether this player's client negotiated the dream screen channel. Sending a payload it never
     * registered disconnects it, so callers ask first and fall back to the title layer.
     */
    public static boolean canReachScreen(ServerPlayer player) {
        return player.connection != null && player.connection.hasChannel(ScriptPayload.TYPE);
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
}
