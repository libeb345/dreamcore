package com.dreamcore.command;

import com.dreamcore.DreamCore;
import com.dreamcore.api.DreamCoreApi;
import com.dreamcore.api.DreamUpgrade;
import com.dreamcore.config.DreamConfig;
import com.dreamcore.data.PlayerDreamData;
import com.dreamcore.dream.DreamService;
import com.dreamcore.dream.Leads;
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
import java.util.Optional;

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
                .then(Commands.literal("choose").executes(ctx -> choose(ctx.getSource())))
                .then(Commands.literal("codex").executes(ctx -> codex(ctx.getSource())))
                .then(Commands.literal("shards").executes(ctx -> shards(ctx.getSource())))
                .then(Commands.literal("lead").executes(ctx -> lead(ctx.getSource())))
                .then(Commands.literal("ask").executes(ctx -> ask(ctx.getSource())))
                .then(Commands.literal("status").executes(ctx -> status(ctx.getSource())))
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

    /** Opens the picker without a bed; the same path a dreamer buff takes when falling asleep. */
    private static int choose(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        return DreamService.offer(player) ? 1 : 0;
    }

    private static int codex(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        com.dreamcore.dream.Codex.open(player);
        return 1;
    }

    private static int shards(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        PlayerDreamData data = PlayerDreamData.load(player);
        source.sendSuccess(() -> Component.translatable("dreamcore.cmd.shards",
                        data.shards(), DreamConfig.shardsPerMemory(), data.knowledge().size(),
                        com.dreamcore.registry.Reaction.size())
                .withStyle(ChatFormatting.GRAY), false);
        return data.shards();
    }

    /** Every place a dream pointed at, with the walk to it from where the player is standing. */
    private static int lead(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        List<PlayerDreamData.Lead> leads = PlayerDreamData.load(player).leads();
        if (leads.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("dreamcore.cmd.lead.empty")
                    .withStyle(ChatFormatting.GRAY), false);
            return 0;
        }
        long unvisited = leads.stream().filter(lead -> !lead.visited()).count();
        source.sendSuccess(() -> Component.translatable("dreamcore.cmd.lead.header", leads.size(), unvisited)
                .withStyle(ChatFormatting.LIGHT_PURPLE), false);
        for (PlayerDreamData.Lead lead : leads) {
            source.sendSuccess(() -> Leads.line(lead, player).copy().withStyle(
                    lead.visited() ? ChatFormatting.DARK_GRAY : ChatFormatting.GRAY), false);
        }
        return leads.size();
    }

    /**
     * Spends one unanswered piece of intel on a pairing the player has not solved: the dream names a
     * memory they hold and the one that would react with it. A question is only spent when there is
     * something to say, so asking early never wastes one.
     */
    private static int ask(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        PlayerDreamData data = PlayerDreamData.load(player);
        if (data.questions() <= 0) {
            source.sendSuccess(() -> Component.translatable("dreamcore.cmd.ask.none")
                    .withStyle(ChatFormatting.GRAY), false);
            return 0;
        }
        Optional<Leads.Advice> advice = Leads.ask(data.known(), data.knowledge(), player.getRandom());
        if (advice.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("dreamcore.cmd.ask.nothing")
                    .withStyle(ChatFormatting.GRAY), false);
            return 0;
        }
        data.spendQuestion();
        data.save(player);
        source.sendSuccess(() -> advice.get().line().copy().withStyle(ChatFormatting.LIGHT_PURPLE), false);
        source.sendSuccess(() -> Component.translatable("dreamcore.cmd.ask.left", data.questions())
                .withStyle(ChatFormatting.DARK_GRAY), false);
        return 1;
    }

    /**
     * Why a night will or will not start, straight from the flags the server keeps. This is the first
     * place to look when a pack says "sleeping does nothing": every gate is named, and none of them is
     * a guess from the outside.
     */
    private static int status(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        PlayerDreamData data = PlayerDreamData.load(player);
        Component lure = DreamService.lureOffering(player);
        source.sendSuccess(() -> Component.translatable("dreamcore.cmd.status.busy",
                        yes(DreamService.isBusy(player)), yes(DreamService.isDreaming(player)),
                        yes(DreamService.isSelecting(player)), yes(DreamService.hasTextNight(player)),
                        yes(DreamService.inRun(player)), yes(DreamCoreApi.hasParkedDream(player)))
                .withStyle(ChatFormatting.GRAY), false);
        source.sendSuccess(() -> Component.translatable("dreamcore.cmd.status.sleep",
                        data.drowsiness(), DreamConfig.drowsinessMax(), DreamConfig.deepSleepThreshold(),
                        yes(data.canDreamDeep()), yes(DreamConfig.captureEnabled()))
                .withStyle(ChatFormatting.GRAY), false);
        source.sendSuccess(() -> Component.translatable("dreamcore.cmd.status.lure",
                        lure == null ? Component.translatable("dreamcore.cmd.status.none") : lure)
                .withStyle(ChatFormatting.DARK_GRAY), false);
        long unvisited = data.leads().stream().filter(lead -> !lead.visited()).count();
        source.sendSuccess(() -> Component.translatable("dreamcore.cmd.status.leads",
                        data.leads().size(), unvisited, data.questions())
                .withStyle(ChatFormatting.DARK_GRAY), false);
        return 1;
    }

    private static Component yes(boolean value) {
        return Component.translatable(value ? "dreamcore.cmd.status.yes" : "dreamcore.cmd.status.no");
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
