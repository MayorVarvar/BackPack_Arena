package dev.backpackarena.plugin.match.journal;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatResult;
import dev.backpackarena.core.combat.CombatText;
import dev.backpackarena.results.JournalOverview;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.jetbrains.annotations.NotNull;

/** Ход боя: все события, которые видны отдельной строкой на экране боя, и конец боя. */
final class TimelinePages {

    private static final int EVENTS_PER_PAGE = 6;

    private TimelinePages() {
    }

    /** Не больше {@code pagesLeft} страниц: если событий больше, последняя строка — «…и ещё N событий». */
    @NotNull
    static List<Component> of(@NotNull CombatResult result, int me, int pagesLeft) {
        List<CombatEvent> events = result.events().stream()
                .filter(event -> CombatLog.shown(event) || event.type() == CombatEvent.Type.END)
                .toList();
        int room = pagesLeft * EVENTS_PER_PAGE;
        boolean cut = events.size() > room;
        int shown = cut ? Math.max(0, room - 1) : events.size();

        List<Component> pages = new ArrayList<>();
        for (int start = 0; start < shown; start += EVENTS_PER_PAGE) {
            int end = Math.min(shown, start + EVENTS_PER_PAGE);
            TextComponent.Builder page = Component.text().append(header(events.get(start)));
            for (CombatEvent event : events.subList(start, end)) {
                page.append(entry(event, result, me));
            }
            if (cut && end == shown) {
                page.append(Component.text("…и ещё " + (events.size() - shown) + " событий", JournalInk.DIM));
            }
            pages.add(page.build());
        }
        return pages;
    }

    private static Component header(CombatEvent first) {
        return Component.text("Ход боя · " + CombatText.fmt(first.time()) + " с\n", JournalInk.HEAD);
    }

    /** «12,3 ⚔ Меч 12 ⛨4»; при наведении — полная фраза и состояние обеих сторон. */
    private static Component entry(CombatEvent event, CombatResult result, int me) {
        Component body = CombatLog.parts(event)
                .map(parts -> body(parts, JournalInk.side(event.side() == me), event.source()))
                .orElseGet(() -> Component.text(event.text(), JournalInk.HEAD).decorate(TextDecoration.BOLD));
        String clock = event.side() < 0 ? JournalOverview.END : event.side() == me ? JournalOverview.MINE : JournalOverview.ENEMY;
        return Component.text().append(Component.text(CombatText.fmt(event.time()) + " ", JournalInk.DIM).insertion(clock))
                .append(body)
                .append(Component.newline())
                .hoverEvent(hover(event, result, me)).build();
    }

    private static Component body(CombatLog.Parts parts, TextColor color, String source) {
        TextComponent.Builder body = Component.text()
                .append(Component.text(parts.icon() + " ", color))
                .append(Component.text(parts.label(), JournalInk.INK).insertion(parts.label().endsWith("…") && !source.isEmpty()
                        ? JournalOverview.SOURCE + source : null));
        if (!parts.value().isEmpty()) body.append(Component.text(" " + parts.value(), color));
        if (!parts.note().isEmpty()) body.append(Component.text(" " + parts.note(), JournalInk.NOTE));
        return body.build();
    }

    private static Component hover(CombatEvent event, CombatResult result, int me) {
        int foe = 1 - me;
        String phrase = event.text().isEmpty() ? event.type().name() : event.text();
        return Component.text(phrase, NamedTextColor.WHITE)
                .append(Component.text("\n" + result.names()[me] + ": " + FighterStateText.of(event.state(me)),
                        NamedTextColor.GREEN))
                .append(Component.text("\n" + result.names()[foe] + ": " + FighterStateText.of(event.state(foe)),
                        NamedTextColor.RED));
    }
}
