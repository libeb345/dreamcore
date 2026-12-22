package com.dreamcore.dream;

import com.dreamcore.api.MemoryGainedEvent;
import com.dreamcore.config.DreamConfig;
import com.dreamcore.content.MemoryTag;
import com.dreamcore.data.PlayerDreamData;
import com.dreamcore.registry.MemoryRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.List;

/**
 * Shards are the payoff of a night that reacted with nothing: enough of them assemble into a memory
 * the player never lived through.
 *
 * <p>Kept separate from the library so the "three of these make one of those" rule has exactly one
 * implementation, whether the shards came from a failed deep dream or from how far a walkable run got.
 */
public final class Shards {

    private Shards() {
    }

    /**
     * Spends every complete set of shards on an unknown memory.
     *
     * @return how many memories were assembled; the caller saves the library
     */
    public static int assemble(ServerPlayer player, PlayerDreamData data, RandomSource rng) {
        int per = Math.max(1, DreamConfig.shardsPerMemory());
        int assembled = 0;
        while (data.shards() >= per) {
            List<String> unknown = new ArrayList<>();
            for (String id : MemoryRegistry.ids()) {
                if (!data.knows(id)) {
                    unknown.add(id);
                }
            }
            if (unknown.isEmpty()) {
                break;
            }
            String id = unknown.get(rng.nextInt(unknown.size()));
            MemoryTag tag = MemoryRegistry.get(id);
            if (tag == null || !data.takeShards(per) || !data.remember(id)) {
                break;
            }
            data.addJournal(List.of(Component.translatable("dreamcore.journal.shard", tag.name())));
            player.displayClientMessage(Component.translatable("dreamcore.msg.shard.assembled", tag.name())
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            NeoForge.EVENT_BUS.post(new MemoryGainedEvent(player, tag));
            assembled++;
        }
        return assembled;
    }

    public static int assemble(ServerPlayer player, PlayerDreamData data) {
        return assemble(player, data, player.getRandom());
    }
}
