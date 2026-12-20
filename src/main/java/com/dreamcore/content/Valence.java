package com.dreamcore.content;

/** Whether a memory is something you got away from. */
public enum Valence {
    LIGHT,
    TRAUMA;

    public static Valence byId(String id) {
        return "trauma".equalsIgnoreCase(id) || "dark".equalsIgnoreCase(id) ? TRAUMA : LIGHT;
    }
}
