package com.dreamcore.registry;

import com.dreamcore.DreamCore;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The sounds the framework plays. Each one is a named sound event with its own subtitle in both
 * languages; {@code assets/dreamcore/sounds.json} maps them to vanilla sounds today, so swapping in
 * custom audio later needs no code change.
 */
public final class DreamSounds {

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, DreamCore.MODID);

    /** The dream screen opens. */
    public static final DeferredHolder<SoundEvent, SoundEvent> DREAM_ENTER = register("dream_enter");
    /** The waking tally lands. */
    public static final DeferredHolder<SoundEvent, SoundEvent> DREAM_WAKE = register("dream_wake");
    /** A deep dream solved a reaction that was not in the codex yet. */
    public static final DeferredHolder<SoundEvent, SoundEvent> KNOWLEDGE_FOUND = register("knowledge_found");

    private DreamSounds() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(DreamCore.MODID, name);
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(id));
    }

    public static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }
}
