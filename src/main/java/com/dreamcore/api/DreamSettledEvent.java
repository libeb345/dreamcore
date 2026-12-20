package com.dreamcore.api;

import com.dreamcore.narration.DreamScript;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/**
 * Fired once per night after the dream is paid out: residue granted, journal written, freshness
 * advanced. The dimension layer, the relic layer and script integrations all hang off this.
 */
public class DreamSettledEvent extends Event {
    private final ServerPlayer player;
    private final DreamScript script;
    private final int residue;

    public DreamSettledEvent(ServerPlayer player, DreamScript script, int residue) {
        this.player = player;
        this.script = script;
        this.residue = residue;
    }

    public ServerPlayer getPlayer() {
        return player;
    }

    public DreamScript getScript() {
        return script;
    }

    public int getResidue() {
        return residue;
    }

    public boolean isDeep() {
        return script.deep();
    }
}
