package com.dreamcore.narration;

import com.dreamcore.content.Affinity;
import com.dreamcore.content.DreamTheme;
import com.dreamcore.content.MemoryTag;
import com.dreamcore.content.Valence;
import com.dreamcore.registry.Reaction;
import com.dreamcore.registry.ThemeRegistry;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * Turns two memories into a dream you can read.
 *
 * The shape is fixed and short on purpose: fall asleep, land somewhere, meet your own material,
 * choose whether to go deeper, wake. The choice is the roguelite thesis in text form — one decision
 * that costs something you cannot see until morning.
 *
 * <p>Nothing here is a finished string: every line is a translatable {@link Component}, so the same
 * rendered night reads in whatever language the client runs. Material names, places and knowledge come
 * from the registries, which carry their own keys and fall back to the text a script registered.
 *
 * <p>Pure Java and registry driven: no game classes beyond chat components, so any content mod can be
 * balanced and tested without launching Minecraft.
 */
public final class DreamNarrator {

    private static final String PREFIX = "dreamcore.";

    private DreamNarrator() {
    }

    public static DreamScript narrate(DreamRequest req) {
        Random rng = new Random(req.seed());
        List<MemoryTag> memories = req.memories();
        MemoryTag a = memories.isEmpty() ? null : memories.get(0);
        MemoryTag b = memories.size() < 2 ? null : memories.get(1);

        DreamTheme theme = ThemeRegistry.get(req.lure() != null ? req.lure() : dominant(a, b));
        List<DreamPage> pages = new ArrayList<>();

        pages.add(opening(a, b));
        pages.add(new DreamPage(theme.name(), themeLines(theme, req), List.of()));
        pages.add(new DreamPage(line("page.material"), materials(a, b, rng), List.of()));

        if (req.deep()) {
            pages.add(descent(a));
            pages.add(new DreamPage(line("page.bell"), List.of(
                    line("line.bell.ring"),
                    line("line.bell.no_more")), List.of()));
        }

        Component insight = null;
        Component hint = null;
        String knowledgeKey = null;
        if (a != null && b != null) {
            Optional<Reaction> reaction = Reaction.find(a.id(), b.id());
            if (reaction.isPresent() && req.deep()) {
                insight = reaction.get().productName();
                knowledgeKey = reaction.get().pairKey();
            } else if (reaction.isPresent()) {
                hint = Component.translatable(PREFIX + "hint.reaction", reaction.get().productName());
            } else if (req.tuning().hintsEnabled()) {
                hint = Reaction.hint(a.id(), b.id(), rng, req.known()::contains).map(Reaction.Hint::line).orElse(null);
            }
        }

        pages.add(waking(insight, hint, theme));

        int potencyBonus = Math.max(0, req.potency()) / req.tuning().potencyDivisor();
        int base = req.tuning().residueBase(req.deep()) + potencyBonus + (b != null ? 1 : 0);
        List<Component> journal = journal(req, a, b, theme, insight, hint);

        return new DreamScript(req.deep(), theme.id(), theme.name(), pages, base, insight, hint, journal,
                knowledgeKey);
    }

    /** The scene is three lines; a lure adds one more, pointing the whole night at its family. */
    private static List<Component> themeLines(DreamTheme theme, DreamRequest req) {
        List<Component> lines = new ArrayList<>();
        if (req.lure() != null) {
            lines.add(Component.translatable(PREFIX + "line.lure", offering(req)));
        }
        lines.add(theme.line(0));
        lines.add(theme.line(1));
        lines.add(theme.line(2));
        return lines;
    }

    private static Component offering(DreamRequest req) {
        return req.offering() != null ? req.offering() : req.lure().displayName();
    }

    private static DreamPage opening(MemoryTag a, MemoryTag b) {
        List<Component> lines = new ArrayList<>();
        if (a == null) {
            lines.add(line("line.sleep.empty"));
        } else {
            lines.add(Component.translatable(PREFIX + "line.sleep.with", a.name()));
        }
        if (b != null) {
            lines.add(Component.translatable(PREFIX + "line.sleep.and", b.name()));
        }
        lines.add(line("line.sleep.sink"));
        return new DreamPage(line("page.sleep"), lines, List.of(
                new DreamChoice(line("choice.hold"), 1, line("choice.hold.line")),
                new DreamChoice(line("choice.release"), 0, line("choice.release.line"))));
    }

    private static List<Component> materials(MemoryTag a, MemoryTag b, Random rng) {
        List<Component> lines = new ArrayList<>();
        if (a == null) {
            lines.add(line("line.material.empty"));
            return lines;
        }
        lines.add(a.form());
        lines.add(a.fragment(rng.nextInt(a.fragmentCount())));
        if (b != null) {
            lines.add(b.form());
            lines.add(b.fragment(rng.nextInt(b.fragmentCount())));
        }
        return lines;
    }

    private static DreamPage descent(MemoryTag a) {
        List<Component> lines = new ArrayList<>();
        lines.add(line("line.deeper.weight"));
        if (a != null && a.valence() == Valence.TRAUMA) {
            lines.add(line("line.deeper.scar"));
        } else {
            lines.add(line("line.deeper.light"));
        }
        return new DreamPage(line("page.deeper"), lines, List.of(
                new DreamChoice(line("choice.descend"), 3, line("choice.descend.line"), true),
                new DreamChoice(line("choice.stop"), -2, line("choice.stop.line"), false)));
    }

    private static DreamPage waking(Component insight, Component hint, DreamTheme theme) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(PREFIX + "line.wake.open", theme.name()));
        if (insight != null) {
            lines.add(Component.translatable(PREFIX + "line.wake.insight", insight));
        } else if (hint != null) {
            lines.add(hint);
        } else {
            lines.add(line("line.wake.nothing"));
        }
        return DreamPage.plain(line("page.wake"), lines);
    }

    private static List<Component> journal(DreamRequest req, MemoryTag a, MemoryTag b, DreamTheme theme,
                                           Component insight, Component hint) {
        List<Component> log = new ArrayList<>();
        if (req.lure() != null) {
            log.add(Component.translatable(PREFIX + "journal.lure", offering(req)));
        }
        if (a == null) {
            log.add(Component.translatable(PREFIX + "journal.empty", req.day()));
            return log;
        }
        if (b == null) {
            log.add(Component.translatable(PREFIX + "journal.single", req.day(), a.name(), theme.name()));
            return log;
        }
        if (insight != null) {
            log.add(Component.translatable(PREFIX + "journal.reacted", req.day(), a.name(), b.name(), theme.name()));
            log.add(Component.translatable(PREFIX + "journal.product", insight));
        } else if (hint != null) {
            log.add(Component.translatable(PREFIX + "journal.no_reaction", req.day(), a.name(), b.name()));
            log.add(hint);
        } else {
            log.add(Component.translatable(PREFIX + "journal.nothing", req.day(), a.name(), b.name()));
        }
        return log;
    }

    private static Component line(String key) {
        return Component.translatable(PREFIX + key);
    }

    /** The stronger material sets the scene; ties fall back to id order so the dream is stable. */
    public static Affinity dominant(MemoryTag a, MemoryTag b) {
        if (a == null && b == null) {
            return Affinity.VOID;
        }
        if (a == null) {
            return b.affinity();
        }
        if (b == null) {
            return a.affinity();
        }
        if (a.strength() != b.strength()) {
            return a.strength() > b.strength() ? a.affinity() : b.affinity();
        }
        return a.id().compareTo(b.id()) <= 0 ? a.affinity() : b.affinity();
    }
}
