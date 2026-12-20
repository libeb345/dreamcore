package com.dreamcore.content;

import net.minecraft.network.chat.Component;

/** The six materials a memory can taste of. */
public enum Affinity {
    FIRE("火", "fire"),
    BEAST("兽", "beast"),
    STONE("石", "stone"),
    VOID("虚空", "void"),
    BLOOM("花", "bloom"),
    HOME("家", "home");

    private final String zh;
    private final String id;

    Affinity(String zh, String id) {
        this.zh = zh;
        this.id = id;
    }

    public String zh() {
        return zh;
    }

    public String id() {
        return id;
    }

    /** The material's name in the client's language. */
    public Component displayName() {
        return Component.translatableWithFallback("affinity." + id, zh);
    }

    public static Affinity byId(String id) {
        for (Affinity a : values()) {
            if (a.id.equalsIgnoreCase(id) || a.name().equalsIgnoreCase(id)) {
                return a;
            }
        }
        return VOID;
    }
}
