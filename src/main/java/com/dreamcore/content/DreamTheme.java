package com.dreamcore.content;

import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * A dream place and the three lines that describe it. Themes are chosen by the dominant affinity.
 *
 * <p>The scene text lives in {@code theme.<id>.scene.<n>} keys so each client reads it in its own
 * language; the registered strings are only the fallback for a pack that forgot the entry.
 */
public record DreamTheme(String id, String zh, String en, List<String> scene) {

    public DreamTheme {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("theme id must not be blank");
        }
        scene = List.copyOf(scene);
        if (scene.size() < 3) {
            throw new IllegalArgumentException("theme " + zh + " needs three scene lines");
        }
    }

    public Component name() {
        return Component.translatableWithFallback("theme." + id + ".name", blankToNull(zh));
    }

    public Component line(int index) {
        return Component.translatableWithFallback("theme." + id + ".scene." + index,
                blankToNull(scene.get(Math.floorMod(index, scene.size()))));
    }

    /** A place whose wording lives in language files; inline text is only the fallback. */
    public static DreamTheme data(String id, String name, List<String> scenes) {
        List<String> padded = new java.util.ArrayList<>(Math.max(3, scenes.size()));
        for (int i = 0; i < Math.max(3, scenes.size()); i++) {
            padded.add(i < scenes.size() ? scenes.get(i) : "");
        }
        String fallback = name == null ? "" : name;
        return new DreamTheme(id, fallback, fallback, padded);
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text;
    }

    public int lineCount() {
        return scene.size();
    }

    public static DreamTheme fallback(Affinity affinity) {
        return new DreamTheme("unnamed_" + affinity.id(), "无名之地", "Somewhere", List.of(
                "这里没有名字，也没有边界。",
                "你走了一段，脚下的路变得和身后的一样。",
                "远处有声音，听起来像你自己。"));
    }
}
