package com.dreamcore;

import com.dreamcore.content.Affinity;
import com.dreamcore.api.DreamUpgrade;
import com.dreamcore.content.MemoryTag;
import com.dreamcore.dream.DreamFrames;
import com.dreamcore.narration.DreamNarrator;
import com.dreamcore.narration.DreamRequest;
import com.dreamcore.narration.DreamScript;
import com.dreamcore.registry.MemoryRegistry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A missing translation is invisible in code review and obvious to a player, so the language files are
 * held to the keys the mod actually uses: every literal key, every runtime-built key, and the same
 * argument count on both sides.
 */
class LangCoverageTest {

    private static Map<String, String> zh;
    private static Map<String, String> en;

    @BeforeAll
    static void load() {
        zh = Lang.load("dreamcore", "zh_cn");
        en = Lang.load("dreamcore", "en_us");
    }

    @Test
    void bothLanguagesDefineTheSameKeys() {
        assertEquals(zh.keySet(), en.keySet());
    }

    @Test
    void everyKeyTheCodeMentionsIsTranslated() throws IOException {
        Set<String> used = new LinkedHashSet<>();
        try (Stream<Path> files = Files.walk(sourceRoot())) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                Matcher matcher = Pattern.compile("\"((?:dreamcore|affinity)\\.[a-z0-9_.]+)\"")
                        .matcher(Files.readString(file, StandardCharsets.UTF_8));
                while (matcher.find()) {
                    String key = matcher.group(1);
                    // A trailing dot is a namespace built at runtime, not a key of its own.
                    if (!key.endsWith(".")) {
                        used.add(key);
                    }
                }
            }
        }
        assertFalse(used.isEmpty(), "the scanner found no keys at all");
        assertTrue(zh.keySet().containsAll(used), "missing from zh_cn: " + minus(used, zh.keySet()));
        assertTrue(en.keySet().containsAll(used), "missing from en_us: " + minus(used, en.keySet()));
    }

    @Test
    void keysBuiltAtRuntimeAreTranslatedToo() {
        Set<String> built = new LinkedHashSet<>();
        for (Affinity affinity : Affinity.values()) {
            built.add("affinity." + affinity.id());
        }
        for (DreamUpgrade upgrade : DreamUpgrade.values()) {
            built.add("dreamcore.upgrade." + upgrade.key());
        }
        assertEquals(built, filter(zh.keySet(), "affinity.", "dreamcore.upgrade."));
        assertTrue(en.keySet().containsAll(built), "missing from en_us: " + minus(built, en.keySet()));
    }

    @Test
    void theSameKeyTakesTheSameArgumentsInBothLanguages() {
        for (String key : zh.keySet()) {
            assertEquals(placeholders(zh.get(key)), placeholders(en.get(key)),
                    "placeholder count differs for " + key);
        }
    }

    @Test
    void aRenderedNightReadsInEitherLanguage() {
        MemoryTag a = new MemoryTag("probe_a", "旧钥匙", "An Old Key", Affinity.HOME, 2,
                com.dreamcore.content.Valence.LIGHT, "钥匙在掌心里发热", List.of("一", "二", "三"));
        MemoryTag b = new MemoryTag("probe_b", "空房间", "An Empty Room", Affinity.VOID, 2,
                com.dreamcore.content.Valence.TRAUMA, "房间在梦里变长", List.of("一", "二", "三"));
        MemoryRegistry.register(a);
        MemoryRegistry.register(b);
        DreamScript script = DreamNarrator.narrate(new DreamRequest(List.of(a, b), true, 4, 5L, 3,
                com.dreamcore.api.DreamTuning.DEFAULT));

        String openingZh = Lang.render(script.pages().get(0).lines().get(0), zh);
        String openingEn = Lang.render(script.pages().get(0).lines().get(0), en);
        assertTrue(openingZh.startsWith("你躺下"), openingZh);
        assertTrue(openingEn.startsWith("You lie down"), openingEn);
        // A memory registered without language entries keeps the wording its author wrote, in both.
        assertTrue(openingZh.contains("旧钥匙"), openingZh);
        assertTrue(openingEn.contains("旧钥匙"), openingEn);
        assertFalse(openingZh.contains("dreamcore."), "a key leaked into the Chinese text: " + openingZh);
        assertFalse(openingEn.contains("dreamcore."), "a key leaked into the English text: " + openingEn);

        for (DreamFrames.Frame frame : DreamFrames.buildDream(script)) {
            String title = Lang.render(frame.title(), en);
            String subtitle = Lang.render(frame.subtitle(), en);
            assertFalse(title.contains("dreamcore."), "frame title leaked a key: " + title);
            assertFalse(subtitle.contains("dreamcore."), "frame subtitle leaked a key: " + subtitle);
        }
    }

    /** The test JVM does not start in the project root, so the source tree is found by walking up. */
    private static Path sourceRoot() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path candidate = dir.resolve("src/main/java");
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
        }
        throw new AssertionError("src/main/java not found above " + Path.of("").toAbsolutePath());
    }

    private static Set<String> minus(Set<String> a, Set<String> b) {
        Set<String> out = new LinkedHashSet<>(a);
        out.removeAll(b);
        return out;
    }

    private static Set<String> filter(Set<String> keys, String... prefixes) {
        Set<String> out = new LinkedHashSet<>();
        for (String key : keys) {
            for (String prefix : prefixes) {
                if (key.startsWith(prefix)) {
                    out.add(key);
                }
            }
        }
        return out;
    }

    private static int placeholders(String text) {
        int count = 0;
        Matcher matcher = Pattern.compile("%(?:(\\d+)\\$)?[sd]").matcher(text);
        while (matcher.find()) {
            count = Math.max(count, matcher.group(1) == null ? count + 1 : Integer.parseInt(matcher.group(1)));
        }
        return count;
    }

    @Test
    void everySoundHasASubtitleInBothLanguages() throws IOException {
        Path relative = Path.of("src/main/resources/assets/dreamcore/sounds.json");
        Path sounds = null;
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path candidate = dir.resolve(relative);
            if (Files.isRegularFile(candidate)) {
                sounds = candidate;
                break;
            }
        }
        assertTrue(sounds != null, "sounds.json not found");
        String json = Files.readString(sounds, StandardCharsets.UTF_8);
        for (var entry : com.dreamcore.registry.DreamSounds.SOUNDS.getEntries()) {
            assertTrue(json.contains("\"" + entry.getId().getPath() + "\""),
                    "sounds.json has no entry for " + entry.getId());
        }
        Matcher matcher = Pattern.compile("\"subtitle\"\s*:\s*\"([^\"]+)\"").matcher(json);
        int count = 0;
        while (matcher.find()) {
            String key = matcher.group(1);
            assertTrue(zh.containsKey(key), "missing from zh_cn: " + key);
            assertTrue(en.containsKey(key), "missing from en_us: " + key);
            count++;
        }
        assertEquals(com.dreamcore.registry.DreamSounds.SOUNDS.getEntries().size(), count);
    }
}
