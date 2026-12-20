package com.dreamcore.registry;

import com.dreamcore.DreamCore;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The one status effect the framework owns: {@code dreamcore:dreamer}.
 *
 * It is the key to the dream screen. While it lasts, falling asleep opens the page-by-page dream;
 * without it, the same night is told as text in chat and the bed stays vanilla.
 */
public final class DreamEffects {

    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, DreamCore.MODID);

    public static final DeferredHolder<MobEffect, MobEffect> DREAMER = EFFECTS.register("dreamer",
            () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x9B7BFF) {
            });

    private DreamEffects() {
    }

    public static void register(IEventBus modBus) {
        EFFECTS.register(modBus);
    }
}
