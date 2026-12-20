package com.dreamcore.api;

import com.dreamcore.narration.DreamScript;
import net.minecraft.server.level.ServerPlayer;

/**
 * Implemented by a content mod that can turn a dream into a place you walk around in.
 *
 * The text dream still happens; when the player chooses to go deeper, the core hands the rendered
 * script to this launcher instead of paying out immediately. The launcher owns the run from there
 * and calls {@link DreamCoreApi#settleDream} when it ends.
 */
public interface DreamRunLauncher {

    /** @return true if the player was taken into the run; false falls back to a normal settlement. */
    boolean launch(ServerPlayer player, DreamScript script);
}
