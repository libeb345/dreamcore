package com.dreamcore;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a mod's language files and resolves components against them.
 *
 * <p>Tests cannot rely on the game's {@code Language}: it only knows vanilla's keys, so a translatable
 * would come back as its own key. This reads the shipped JSON instead, which is also what makes the
 * coverage test meaningful — it checks the real files a client loads.
 */
public final class Lang {

    /** A language file is a flat map of key to text; that is all this needs to understand. */
    private static final Pattern PAIR = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");

    private Lang() {
    }

    public static Path file(String namespace, String locale) {
        Path relative = Path.of("src/main/resources/assets", namespace, "lang", locale + ".json");
        // The test task does not run from the project root, so walk up until the source tree shows up.
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path candidate = dir.resolve(relative);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return relative;
    }

    public static Map<String, String> load(String namespace, String locale) {
        Path path = file(namespace, locale);
        try {
            return parse(Files.readString(path, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + path, e);
        }
    }

    public static Map<String, String> parse(String json) {
        Map<String, String> table = new LinkedHashMap<>();
        Matcher matcher = PAIR.matcher(json);
        while (matcher.find()) {
            table.put(unescape(matcher.group(1)), unescape(matcher.group(2)));
        }
        return table;
    }

    private static String unescape(String text) {
        return text.replace("\\\"", "\"").replace("\\\\", "\\");
    }

    /** Every translation key a component tree refers to. */
    public static Set<String> keys(Component component) {
        Set<String> found = new LinkedHashSet<>();
        collectKeys(component, found);
        return found;
    }

    private static void collectKeys(Component component, Set<String> found) {
        if (component.getContents() instanceof TranslatableContents translatable) {
            found.add(translatable.getKey());
            for (Object arg : translatable.getArgs()) {
                if (arg instanceof Component nested) {
                    collectKeys(nested, found);
                }
            }
        }
        component.getSiblings().forEach(sibling -> collectKeys(sibling, found));
    }

    /** Every key a whole rendered night refers to, pages and journal included. */
    public static Set<String> keys(com.dreamcore.narration.DreamScript script) {
        Set<String> found = new LinkedHashSet<>();
        for (com.dreamcore.narration.DreamPage page : script.pages()) {
            collectKeys(page.heading(), found);
            page.lines().forEach(line -> collectKeys(line, found));
            for (com.dreamcore.narration.DreamChoice choice : page.choices()) {
                collectKeys(choice.text(), found);
                collectKeys(choice.line(), found);
            }
        }
        if (script.hasInsight()) {
            collectKeys(script.insight(), found);
        }
        if (script.hasHint()) {
            collectKeys(script.hint(), found);
        }
        script.journal().forEach(line -> collectKeys(line, found));
        collectKeys(script.themeName(), found);
        return found;
    }

    /** Renders a component in the given language, the way a client with that language would see it. */
    public static String render(Component component, Map<String, String> table) {
        StringBuilder out = new StringBuilder();
        append(component, table, out);
        return out.toString();
    }

    private static void append(Component component, Map<String, String> table, StringBuilder out) {
        ComponentContents contents = component.getContents();
        if (contents instanceof TranslatableContents translatable) {
            String template = table.get(translatable.getKey());
            if (template == null && translatable.getFallback() != null) {
                template = translatable.getFallback();
            }
            if (template == null) {
                template = translatable.getKey();
            }
            Object[] args = translatable.getArgs();
            Object[] rendered = new Object[args.length];
            for (int i = 0; i < args.length; i++) {
                rendered[i] = args[i] instanceof Component nested ? render(nested, table) : args[i];
            }
            out.append(String.format(template, rendered));
        } else if (contents instanceof PlainTextContents plain) {
            out.append(plain.text());
        } else {
            out.append(component.getString());
        }
        component.getSiblings().forEach(sibling -> append(sibling, table, out));
    }
}
