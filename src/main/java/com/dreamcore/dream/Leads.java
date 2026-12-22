package com.dreamcore.dream;

import com.dreamcore.config.DreamConfig;
import com.dreamcore.content.MemoryTag;
import com.dreamcore.data.PlayerDreamData;
import com.dreamcore.registry.MemoryRegistry;
import com.dreamcore.registry.Reaction;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Knowledge that is neither a blueprint nor a page: a coordinate has to name somewhere real, and a
 * piece of intel has to answer something.
 *
 * <p>The framework owns the two payoffs that need no content knowledge — listing a place, measuring
 * the walk to it, recognising the moment the player gets there, and trading an unanswered piece of
 * intel for a certain pairing — so the codex, the commands and the tick agree on all of them. The
 * content mod is the one that knows which structure a coordinate entry is about.
 */
public final class Leads {

    private Leads() {
    }

    /** The eight compass sectors a dream map would use. */
    public enum Bearing {
        NORTH,
        NORTH_EAST,
        EAST,
        SOUTH_EAST,
        SOUTH,
        SOUTH_WEST,
        WEST,
        NORTH_WEST;

        public Component displayName() {
            return Component.translatable("dreamcore.lead.bearing." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** A pairing the dream is willing to name: one memory the player holds, one they do not. */
    public record Advice(String held, String missing) {

        public Component line() {
            return Component.translatable("dreamcore.cmd.ask.line", name(held), name(missing));
        }

        private static Component name(String id) {
            MemoryTag tag = MemoryRegistry.get(id);
            return tag == null ? Component.literal(id) : tag.name();
        }
    }

    public static int distance(int dx, int dz) {
        return (int) Math.round(Math.sqrt((double) dx * dx + (double) dz * dz));
    }

    /** Minecraft reads +X as east and +Z as south, which is the convention this follows. */
    public static Bearing bearing(int dx, int dz) {
        if (dx == 0 && dz == 0) {
            return Bearing.NORTH;
        }
        int sector = (int) Math.round(Math.toDegrees(Math.atan2(dx, -dz)) / 45.0);
        return Bearing.values()[Math.floorMod(sector, 8)];
    }

    /** "640 blocks to the south-east", the wording a dream map would use. */
    public static Component walk(int dx, int dz) {
        return Component.translatable("dreamcore.lead.walk", distance(dx, dz), bearing(dx, dz).displayName());
    }

    public static Component label(PlayerDreamData.Lead lead) {
        if (lead.label() == null || lead.label().isBlank()) {
            return Component.translatable("dreamcore.lead.unnamed");
        }
        return Component.translatableWithFallback(lead.label(), lead.label());
    }

    public static Component dimensionName(String id) {
        if (id == null || id.isBlank()) {
            return Component.translatable("dreamcore.lead.unnamed");
        }
        ResourceLocation key = ResourceLocation.tryParse(id);
        String slug = key == null ? id : key.getNamespace() + "." + key.getPath().replace('/', '.');
        return Component.translatableWithFallback("dreamcore.lead.dimension." + slug, id);
    }

    /** One row of {@code /dream lead}: where it is, how far, and whether it has been reached. */
    public static Component line(PlayerDreamData.Lead lead, ServerPlayer player) {
        Component label = label(lead);
        Component dimension = dimensionName(lead.dimension());
        if (lead.visited()) {
            return Component.translatable("dreamcore.cmd.lead.visited", label, dimension, lead.x(), lead.z());
        }
        String here = player.level().dimension().location().toString();
        if (lead.inDimension(here)) {
            int dx = lead.x() - player.getBlockX();
            int dz = lead.z() - player.getBlockZ();
            return Component.translatable("dreamcore.cmd.lead.line", label, dimension, lead.x(), lead.z(),
                    walk(dx, dz));
        }
        return Component.translatable("dreamcore.cmd.lead.away", label, dimension, lead.x(), lead.z());
    }

    /**
     * Picks a pair worth telling the player about: a reaction they have not solved, where they hold one
     * half and not the other. A pair they already solved, or a pair they hold both halves of, would be
     * advice they do not need.
     */
    public static Optional<Advice> ask(Set<String> held, Set<String> solved, RandomSource rng) {
        List<Advice> candidates = new ArrayList<>();
        for (Reaction reaction : Reaction.all()) {
            if (solved.contains(reaction.pairKey())) {
                continue;
            }
            boolean knowsA = held.contains(reaction.a());
            boolean knowsB = held.contains(reaction.b());
            if (knowsA == knowsB) {
                continue;
            }
            String missing = knowsA ? reaction.b() : reaction.a();
            if (!MemoryRegistry.has(missing)) {
                continue;
            }
            candidates.add(new Advice(knowsA ? reaction.a() : reaction.b(), missing));
        }
        if (candidates.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(candidates.get(rng.nextInt(candidates.size())));
    }

    /**
     * Marks every lead the player is standing on and pays the shard for it.
     *
     * @return how many places were reached by this check
     */
    public static int checkArrival(ServerPlayer player, PlayerDreamData data) {
        if (!DreamConfig.leadsEnabled() || data.leads().isEmpty()) {
            return 0;
        }
        String here = player.level().dimension().location().toString();
        int radius = Math.max(1, DreamConfig.leadArriveRadius());
        long within = (long) radius * radius;
        int reached = 0;
        for (PlayerDreamData.Lead lead : data.leads()) {
            if (lead.visited() || !lead.inDimension(here)) {
                continue;
            }
            double dx = lead.x() + 0.5 - player.getX();
            double dz = lead.z() + 0.5 - player.getZ();
            if (dx * dx + dz * dz > within || !data.visitLead(lead.key())) {
                continue;
            }
            reached++;
            data.addJournal(List.of(Component.translatable("dreamcore.journal.lead", label(lead))));
            player.displayClientMessage(Component.translatable("dreamcore.msg.lead.arrived", label(lead))
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            int shards = DreamConfig.leadShardsOnArrival();
            if (shards > 0) {
                data.addShards(shards);
                player.displayClientMessage(Component.translatable("dreamcore.msg.lead.shard", shards)
                        .withStyle(ChatFormatting.GRAY), true);
            }
        }
        if (reached > 0) {
            if (DreamConfig.leadShardsOnArrival() > 0) {
                Shards.assemble(player, data);
            }
            data.save(player);
        }
        return reached;
    }
}
