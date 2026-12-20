package com.dreamcore.narration;

import net.minecraft.network.chat.Component;

/**
 * One option inside a dream page.
 *
 * @param descend true when picking this option should carry the player into the dream run rather
 *                than ending the night
 */
public record DreamChoice(Component text, int residue, Component line, boolean descend) {

    public DreamChoice(Component text, int residue, Component line) {
        this(text, residue, line, false);
    }
}
