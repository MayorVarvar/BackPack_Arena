package dev.backpackarena.plugin.match.journal;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatResult;
import dev.backpackarena.core.combat.CombatText;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.jetbrains.annotations.NotNull;

/** Урон стороны по источникам — оружие, питомцы, Ожог, Яд, шипы — по убыванию. */
final class DamageSourcesPage {

    private static final int MAX_SOURCES = 10;
    private static final int MAX_NAME = 12;
    private static final int PERCENT = 100;

    private record Source(String name, double damage, int count, int crits) {

        static Source of(CombatEvent event) {
            return new Source(event.source(), event.amount(), 1, event.type() == CombatEvent.Type.CRIT ? 1 : 0);
        }

        Source plus(Source other) {
            return new Source(name, damage + other.damage, count + other.count, crits + other.crits);
        }

        double average() {
            return damage / count;
        }
    }

    private DamageSourcesPage() {
    }

    @NotNull
    static Component of(@NotNull CombatResult result, int side, @NotNull String title, @NotNull TextColor color) {
        Map<String, Source> sources = new LinkedHashMap<>();
        double total = 0;
        for (CombatEvent event : result.events()) {
            if (event.side() != side || !event.dealsDamage()) continue;

            sources.merge(event.source(), Source.of(event), Source::plus);
            total += event.amount();
        }

        TextComponent.Builder page = Component.text()
                .append(Component.text(title + "\n", color).decorate(TextDecoration.BOLD))
                .append(Component.text("всего " + JournalInk.rounded(total) + "\n\n", JournalInk.DIM));
        if (sources.isEmpty()) return page.append(Component.text("Урона не было.", JournalInk.DIM)).build();

        double all = total;
        sources.values().stream()
                .sorted(Comparator.comparingDouble(Source::damage).reversed())
                .limit(MAX_SOURCES)
                .forEach(source -> page.append(line(source, all, color)));
        return page.build();
    }

    /** «Меч 84 62%»; при наведении — сколько раз, критов и в среднем. */
    private static Component line(Source source, double total, TextColor color) {
        long percent = total > 0 ? Math.round(source.damage() * PERCENT / total) : 0;
        String hint = source.name() + "\n" + JournalInk.rounded(source.damage()) + " урона · " + source.count() + " раз"
                + (source.crits() > 0 ? " · критов " + source.crits() : "")
                + "\nв среднем " + CombatText.fmt(source.average()) + " · " + percent + "% всего урона";
        return Component.text().append(Component.text(CombatLog.cut(source.name(), MAX_NAME) + " ", JournalInk.INK)
                        .insertion(dev.backpackarena.results.JournalOverview.SOURCE + source.name()))
                .append(Component.text(JournalInk.rounded(source.damage()), color))
                .append(Component.text(" " + percent + "%\n", JournalInk.DIM))
                .hoverEvent(JournalInk.hint(hint)).build();
    }
}
