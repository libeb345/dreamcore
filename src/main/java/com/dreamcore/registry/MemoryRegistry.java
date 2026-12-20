package com.dreamcore.registry;

import com.dreamcore.content.MemoryTag;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Every memory tag every installed mod has contributed. Registration happens during mod loading. */
public final class MemoryRegistry {
    private static final Map<String, MemoryTag> TAGS = new LinkedHashMap<>();

    private MemoryRegistry() {
    }

    public static synchronized MemoryTag register(MemoryTag tag) {
        MemoryTag existing = TAGS.putIfAbsent(tag.id(), tag);
        return existing == null ? tag : existing;
    }

    public static MemoryTag get(String id) {
        return id == null ? null : TAGS.get(id);
    }

    public static boolean has(String id) {
        return id != null && TAGS.containsKey(id);
    }

    public static List<MemoryTag> all() {
        return List.copyOf(TAGS.values());
    }

    public static List<String> ids() {
        return new ArrayList<>(TAGS.keySet());
    }

    public static int size() {
        return TAGS.size();
    }
}
