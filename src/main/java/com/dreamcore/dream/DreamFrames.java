package com.dreamcore.dream;

import com.dreamcore.config.DreamConfig;
import com.dreamcore.narration.DreamPage;
import com.dreamcore.narration.DreamScript;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns a rendered dream into the few frames the title layer shows, split into two beats.
 *
 * The dream beat is what happens while the player is asleep: arrival, place, material, insight.
 * The wake beat is separate on purpose — it is queued when the player actually wakes up, which in
 * multiplayer can be minutes after they lay down, and it carries the payout.
 *
 * <p>Frames carry components, never finished strings: the length budget of a subtitle depends on the
 * client's language, so each line is written to fit its own translation instead of being cut to a
 * character count here.
 */
public final class DreamFrames {


    static int headingStay() {
        return DreamConfig.frameHeadingStayTicks();
    }

    static int lineStay() {
        return DreamConfig.frameLineStayTicks();
    }

    /** How a frame is coloured; the theatre maps it to a chat colour. */
    public enum Ink {
        OPENING,
        HEADING,
        BODY,
        INSIGHT,
        HINT,
        TALLY
    }

    public record Frame(Component title, Component subtitle, Ink ink, int stay, boolean chime, float pitch) {
    }

    private DreamFrames() {
    }

    /** The night itself: 入梦, the place, the material, and what came out of it. */
    public static List<Frame> buildDream(DreamScript script) {
        List<Frame> frames = new ArrayList<>();
        List<DreamPage> pages = script.pages();
        frames.add(new Frame(key("frame.enter"), firstLine(pages, 0), Ink.OPENING, headingStay(), true, 0.7F));

        int shown = DreamConfig.shownPages();
        for (int i = 1; i <= shown && i < pages.size() - 1; i++) {
            Component line = firstLine(pages, i);
            if (line != null) {
                frames.add(new Frame(pages.get(i).heading(), line, Ink.HEADING, headingStay(), true,
                        0.8F + i * 0.1F));
            }
        }

        if (script.hasInsight()) {
            frames.add(new Frame(Component.empty(), script.insight(), Ink.INSIGHT, lineStay(), false, 1.0F));
        } else if (script.hasHint()) {
            frames.add(new Frame(Component.empty(), script.hint(), Ink.HINT, lineStay(), false, 1.0F));
        }
        return frames;
    }

    /** The morning: one frame, so the night ends on a beat instead of just stopping. */
    public static List<Frame> buildWake(DreamScript script, int residue) {
        return List.of(new Frame(key("frame.wake"),
                Component.translatable("dreamcore.frame.tally", script.themeName(), residue),
                Ink.TALLY, headingStay(), true, 0.6F));
    }

    /** The first line of a page; a page without lines contributes nothing. */
    private static Component firstLine(List<DreamPage> pages, int index) {
        if (index < 0 || index >= pages.size() || pages.get(index).lines().isEmpty()) {
            return null;
        }
        return pages.get(index).lines().get(0);
    }

    private static Component key(String path) {
        return Component.translatable("dreamcore." + path);
    }
}
