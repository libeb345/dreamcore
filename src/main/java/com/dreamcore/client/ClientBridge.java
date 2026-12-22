package com.dreamcore.client;

import com.dreamcore.net.ModPayloads;
import net.minecraft.client.Minecraft;

/** Keeps client-only classes out of the common payload handler. */
public final class ClientBridge {

    private ClientBridge() {
    }

    public static void openScript(ModPayloads.ScriptPayload payload) {
        // An empty script has no page to show; opening the screen on one indexes past the end.
        if (payload.pages().isEmpty()) {
            return;
        }
        Minecraft.getInstance().setScreen(new DreamScreen(payload));
    }

    public static void openOffer(ModPayloads.OfferPayload payload) {
        Minecraft.getInstance().setScreen(new SelectionScreen(payload));
    }

    public static void closeOffer() {
        if (Minecraft.getInstance().screen instanceof SelectionScreen) {
            Minecraft.getInstance().setScreen(null);
        }
    }

    public static void openCodex(ModPayloads.CodexPayload payload) {
        Minecraft.getInstance().setScreen(new CodexScreen(payload));
    }

    public static void closeDream(ModPayloads.SettlePayload payload) {
        if (Minecraft.getInstance().screen instanceof DreamScreen) {
            Minecraft.getInstance().setScreen(null);
        }
    }
}
