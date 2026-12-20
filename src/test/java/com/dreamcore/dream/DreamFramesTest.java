package com.dreamcore.dream;

import com.dreamcore.Lang;
import com.dreamcore.narration.DreamChoice;
import com.dreamcore.narration.DreamPage;
import com.dreamcore.narration.DreamScript;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Frame planning is pure data, so the pacing, the split and the wording can be checked without a client. */
class DreamFramesTest {

    private static final Map<String, String> ZH = Lang.load("dreamcore", "zh_cn");
    private static final Map<String, String> EN = Lang.load("dreamcore", "en_us");

    private static DreamScript script() {
        return new DreamScript(true, "ashwood", Component.literal("灰烬森林"), List.of(
                new DreamPage(Component.literal("入睡"),
                        List.of(Component.literal("你躺下，把「岩浆逃生」放在枕边。"),
                                Component.literal("床板往下沉了一层。")),
                        List.of(new DreamChoice(Component.literal("握住它"), 1, Component.literal("你攥紧了。")))),
                new DreamPage(Component.literal("灰烬森林"),
                        List.of(Component.literal("林子是烧过的，但还站着。")), List.of()),
                new DreamPage(Component.literal("原料"),
                        List.of(Component.literal("灼痕顺着小臂爬。")), List.of()),
                new DreamPage(Component.literal("更深"),
                        List.of(Component.literal("梦开始有重量。")), List.of()),
                new DreamPage(Component.literal("醒铃"),
                        List.of(Component.literal("梦的尽头立着一口钟。")), List.of()),
                new DreamPage(Component.literal("醒"),
                        List.of(Component.literal("什么也没带走。")), List.of())),
                6, Component.literal("余烬项圈：让狼踩过岩浆三秒不伤"), null,
                List.of(Component.literal("第1夜：测试。")));
    }

    private static int totalTicks(List<DreamFrames.Frame> frames) {
        return frames.stream().mapToInt(DreamFrames.Frame::stay).sum();
    }

    @Test
    void theDreamBeatFitsFiveFramesAndUnderEightSeconds() {
        List<DreamFrames.Frame> frames = DreamFrames.buildDream(script());
        assertTrue(frames.size() <= 5, "too many frames: " + frames.size());
        assertTrue(totalTicks(frames) <= 160, "dream runs too long: " + totalTicks(frames) + " ticks");
    }

    @Test
    void everyFrameReadsInBothLanguages() {
        for (DreamFrames.Frame frame : DreamFrames.buildDream(script())) {
            for (Map<String, String> table : List.of(ZH, EN)) {
                String title = Lang.render(frame.title(), table);
                String subtitle = Lang.render(frame.subtitle(), table);
                assertFalse(title.contains("dreamcore."), "title leaked a key: " + title);
                assertFalse(subtitle.contains("dreamcore."), "subtitle leaked a key: " + subtitle);
                assertFalse(subtitle.isEmpty(), "empty subtitle in frame " + frame.ink());
            }
            assertTrue(frame.stay() > 0);
        }
    }

    @Test
    void onlyPageStartsCarryATitle() {
        List<DreamFrames.Frame> frames = DreamFrames.buildDream(script());
        List<String> titles = new ArrayList<>();
        frames.stream().filter(frame -> !Lang.render(frame.title(), ZH).isEmpty())
                .forEach(frame -> titles.add(Lang.render(frame.title(), ZH)));
        assertEquals(List.of("入梦", "灰烬森林", "原料"), titles);
        assertEquals(DreamFrames.Ink.INSIGHT, frames.get(frames.size() - 1).ink());
    }

    @Test
    void theWakingIsItsOwnSingleFrameWithThePayout() {
        List<DreamFrames.Frame> frames = DreamFrames.buildWake(script(), 9);
        assertEquals(1, frames.size());
        DreamFrames.Frame wake = frames.get(0);
        assertEquals("醒", Lang.render(wake.title(), ZH));
        assertEquals("Waking", Lang.render(wake.title(), EN));
        assertEquals(DreamFrames.Ink.TALLY, wake.ink());
        String subtitle = Lang.render(wake.subtitle(), ZH);
        assertTrue(subtitle.contains("灰烬森林"), subtitle);
        assertTrue(subtitle.contains("残渣 +9"), subtitle);
        assertTrue(Lang.render(wake.subtitle(), EN).contains("residue +9"));
    }
}
