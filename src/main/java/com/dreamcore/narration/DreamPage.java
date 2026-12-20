package com.dreamcore.narration;

import net.minecraft.network.chat.Component;

import java.util.List;

/** One screen of the text dream: a heading, a few lines, and either choices or a single continue. */
public record DreamPage(Component heading, List<Component> lines, List<DreamChoice> choices) {

    public DreamPage {
        lines = List.copyOf(lines);
        choices = List.copyOf(choices);
    }

    public static DreamPage plain(Component heading, List<Component> lines) {
        return new DreamPage(heading, lines, List.of());
    }

    public boolean hasChoices() {
        return !choices.isEmpty();
    }
}
