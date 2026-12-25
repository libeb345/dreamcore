package com.dreamcore;

import com.dreamcore.net.ModPayloads;
import com.dreamcore.registry.DreamEffects;
import com.dreamcore.registry.DreamSounds;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import com.dreamcore.config.DreamConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Dream Crucible Core: the daytime-tagging and text-dream engine.
 *
 * It knows nothing about wolves or creepers. Content mods register memories, themes and reactions;
 * script integrations can do the same at runtime.
 */
@Mod(DreamCore.MODID)
public class DreamCore {
    public static final String MODID = "dreamcore";
    public static final Logger LOGGER = LoggerFactory.getLogger("DreamCore");

    public DreamCore(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, DreamConfig.COMMON_SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, DreamConfig.CLIENT_SPEC);
        DreamEffects.register(modBus);
        DreamSounds.register(modBus);
        modBus.addListener(ModPayloads::register);
    }
}
