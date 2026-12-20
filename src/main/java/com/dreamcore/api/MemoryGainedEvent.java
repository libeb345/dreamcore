package com.dreamcore.api;

import com.dreamcore.content.MemoryTag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/** Fired when a daytime experience is written into a player's memory library. */
public class MemoryGainedEvent extends Event {
    private final ServerPlayer player;
    private final MemoryTag memory;

    public MemoryGainedEvent(ServerPlayer player, MemoryTag memory) {
        this.player = player;
        this.memory = memory;
    }

    public ServerPlayer getPlayer() {
        return player;
    }

    public MemoryTag getMemory() {
        return memory;
    }

    public String getMemoryId() {
        return memory.id();
    }
}
