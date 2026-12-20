package com.dreamcore.command;

import com.dreamcore.DreamCore;
import com.dreamcore.api.DreamCoreApi;
import com.dreamcore.api.DreamUpgrade;
import com.dreamcore.config.DreamConfig;
import com.dreamcore.data.PlayerDreamData;
import com.dreamcore.dream.DreamService;
import com.dreamcore.registry.DreamEffects;
import com.dreamcore.registry.MemoryRegistry;
import com.dreamcore.content.MemoryTag;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.List;

/** {@code /dream} — inspect the library, force a night, grant material while testing. */
@EventBusSubscriber(modid = DreamCore.MODID)
public final class DreamCommand {

    private DreamCommand() {
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        if (!DreamConfig.commandsEnabled()) {
            return;
        }
        event.getDispatcher().register(Commands.literal("dream")
                .then(Commands.literal("list").executes(ctx -> list(ctx.getSource())))
                .then(Commands.literal("journal").executes(ctx -> journal(ctx.getSource())))
                .then(Commands.literal("now")
                        .executes(ctx -> begin(ctx.getSource(), null))
                        .then(Commands.literal("deep").executes(ctx -> begin(ctx.getSource(), true)))
                        .then(Commands.literal("nap").executes(ctx -> begin(ctx.getSource(), false))))
                .then(Commands.literal("grant")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("memory", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(MemoryRegistry.ids(), builder))
                                .executes(ctx -> grant(ctx.getSource(), StringArgumentType.getString(ctx, "memory")))))
                .then(Commands.literal("buff")
                        .executes(ctx -> buff(ctx.getSource(), DreamConfig.dreamerBuffSeconds()))
                        .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 7200))
                                .executes(ctx -> buff(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "seconds")))))
                .then(Commands.literal("unlocks").executes(ctx -> unlocks(ctx.getSource())))
                .then(Commands.literal("unlock")
                        .then(Commands.argument("key", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(DreamUpgrade.keys(), builder))
                                .executes(ctx -> unlock(ctx.getSource(), StringArgumentType.getString(ctx, "key")))))
                .then(Commands.literal("reset")
                        .requires(source -> source.hasPermission(2))
                        .executes(ctx -> reset(ctx.getSource()))));
    }

    private static int list(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        PlayerDreamData data = PlayerDreamData.load(player);
        List<MemoryTag> memories = data.allMemories();
        var dreamer = player.getEffect(DreamEffects.DREAMER);
        Component buff = dreamer == null
                ? Component.translatable("dreamcore.cmd.buff.none")
                : Component.translatable("dreamcore.cmd.buff.seconds", dreamer.getDuration() / 20);
        source.sendSuccess(() -> Component.translatable("dreamcore.cmd.list",
                        data.residue(), data.drowsiness(), memories.size(), MemoryRegistry.size(), buff)
                .withStyle(ChatFormatting.GRAY), false);
        for (MemoryTag tag : memories) {
            source.sendSuccess(() -> Component.translatable("dreamcore.cmd.list.line",
                            tag.name(), tag.affinity().displayName(),
                            data.effectiveStrength(tag, DreamConfig.tuning()), data.uses(tag.id()))
                    .withStyle(ChatFormatting.DARK_GRAY), false);
        }
        return memories.size();
    }

    private static int journal(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        List<Component> lines = PlayerDreamData.load(player).journal();
        if (lines.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("dreamcore.cmd.journal.empty")
                    .withStyle(ChatFormatting.GRAY), false);
            return 0;
        }
        lines.forEach(line -> source.sendSuccess(() -> line.copy().withStyle(ChatFormatting.GRAY), false));
        return lines.size();
    }

    private static int begin(CommandSourceStack source, Boolean deep) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        return DreamService.begin(player, null, deep) ? 1 : 0;
    }

    private static int grant(CommandSourceStack source, String id) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        if (!MemoryRegistry.has(id)) {
            source.sendFailure(Component.translatable("dreamcore.cmd.unknown_memory", id));
            return 0;
        }
        return DreamCoreApi.award(player, id) ? 1 : 0;
    }

    /** Everything the dream screen needs is this one effect; without it a bed only reads out text. */
    private static int buff(CommandSourceStack source, int seconds) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        player.addEffect(new MobEffectInstance(DreamEffects.DREAMER, seconds * 20, 0, false, false, true));
        source.sendSuccess(() -> Component.translatable("dreamcore.cmd.buff.granted", seconds)
                .withStyle(ChatFormatting.LIGHT_PURPLE), false);
        return seconds;
    }

    private static int unlocks(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        PlayerDreamData data = PlayerDreamData.load(player);
        source.sendSuccess(() -> Component.translatable("dreamcore.cmd.unlocks.header", data.residue())
                .withStyle(ChatFormatting.GRAY), false);
        for (DreamUpgrade upgrade : DreamUpgrade.values()) {
            boolean owned = data.hasUnlock(upgrade.key());
            Component line = Component.translatable(owned ? "dreamcore.cmd.unlocks.owned" : "dreamcore.cmd.unlocks.line",
                    upgrade.displayName(), upgrade.cost());
            source.sendSuccess(() -> line.copy().withStyle(owned ? ChatFormatting.DARK_GREEN : ChatFormatting.DARK_GRAY),
                    false);
        }
        return 1;
    }

    private static int unlock(CommandSourceStack source, String key) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        boolean bought = DreamUpgrade.buy(player, key);
        source.sendSuccess(() -> Component.translatable(bought ? "dreamcore.cmd.unlock.done" : "dreamcore.cmd.unlock.failed")
                .withStyle(ChatFormatting.GRAY), false);
        return bought ? 1 : 0;
    }

    private static int reset(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        PlayerDreamData.reset(player);
        source.sendSuccess(() -> Component.translatable("dreamcore.cmd.reset").withStyle(ChatFormatting.GRAY), false);
        return 1;
    }
}
