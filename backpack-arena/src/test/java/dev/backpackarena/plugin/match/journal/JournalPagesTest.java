package dev.backpackarena.plugin.match.journal;

import static dev.backpackarena.plugin.match.journal.Fights.FOE;
import static dev.backpackarena.plugin.match.journal.Fights.ME;
import static dev.backpackarena.plugin.match.journal.Fights.end;
import static dev.backpackarena.plugin.match.journal.Fights.event;
import static dev.backpackarena.plugin.match.journal.Fights.fight;
import static dev.backpackarena.plugin.match.journal.Fights.plain;
import static dev.backpackarena.plugin.match.journal.Fights.quiet;
import static dev.backpackarena.plugin.match.journal.Fights.snapshot;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatEvent.Type;
import dev.backpackarena.core.combat.CombatResult;
import dev.backpackarena.core.combat.FighterState;
import java.util.List;
import java.util.stream.IntStream;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

class JournalPagesTest {

    @Test
    void strongestDamageSourceComesFirst() {
        CombatResult result = fight(
                event(ME, Type.HIT, "Меч", 10),
                event(ME, Type.HIT, "Лук", 30),
                event(ME, Type.CRIT, "Меч", 10));

        String page = plain(DamageSourcesPage.of(result, ME, "Ваш урон", JournalInk.ME));

        assertEquals("Ваш урон\nвсего 50\n\nЛук 30 60%\nМеч 20 40%\n", page);
    }

    @Test
    void sideWithoutDamageSaysSo() {
        CombatResult result = fight(event(FOE, Type.HIT, "Лук", 7));

        String page = plain(DamageSourcesPage.of(result, ME, "Ваш урон", JournalInk.ME));

        assertEquals("Ваш урон\nвсего 0\n\nУрона не было.", page);
    }

    @Test
    void listsOnlyTheTenStrongestSources() {
        CombatResult result = fight(hits(12));

        String page = plain(DamageSourcesPage.of(result, ME, "Ваш урон", JournalInk.ME));

        assertTrue(page.contains("Оружие 12 "));
        assertTrue(page.contains("Оружие 3 "));
        assertFalse(page.contains("Оружие 2 "));
        assertFalse(page.contains("Оружие 1 "));
    }

    @Test
    void effectsAreSummedByStatusName() {
        CombatResult result = fight(
                event(ME, Type.STATUS, "Факел", 2, 0, "+2♨"),
                event(ME, Type.STATUS, "Костёр", 3, 0, "+3♨"),
                event(ME, Type.BUFF, "Щит", 5, 0, "+5⛨"),
                event(ME, Type.BLOCK, "Щит", 8),
                event(ME, Type.BLOCK, "Щит", 4));

        String page = plain(EffectsPage.of(result, ME));

        assertEquals("Эффекты\n\nВы\nна врага: Ожог 5\nсебе: Броня 5\nщиты: 2 раз, 12 урона\n"
                + "\nСоперник\nна вас: —\nсебе: —\nщиты: —\n", page);
    }

    @Test
    void shortFightFitsOnOnePageAndEndsWithTheResult() {
        CombatResult result = fight(event(ME, Type.HIT, "Меч", 10), end());

        List<Component> pages = TimelinePages.of(result, ME, 10);

        assertEquals(1, pages.size());
        assertEquals("Ход боя · 1,5 с\n1,5 ⚔ Меч 10\n12,5 Бой окончен\n", plain(pages.get(0)));
    }

    @Test
    void timelineLeavesOutSnapshotsAndEventsShownInTheHitLine() {
        CombatResult result = fight(
                snapshot(),
                event(ME, Type.HIT, "Меч", 10),
                quiet(event(ME, Type.STATUS, "Факел", 2, 0, "+2♨")));

        List<Component> pages = TimelinePages.of(result, ME, 10);

        assertEquals("Ход боя · 1,5 с\n1,5 ⚔ Меч 10\n", plain(pages.get(0)));
    }

    @Test
    void timelinePageHoldsSixEvents() {
        List<Component> pages = TimelinePages.of(fight(hits(13)), ME, 10);

        assertEquals(3, pages.size());
        assertEquals(7, plain(pages.get(0)).lines().count());
        assertEquals(2, plain(pages.get(2)).lines().count());
    }

    @Test
    void tooLongFightSaysHowManyEventsAreLeft() {
        List<Component> pages = TimelinePages.of(fight(hits(20)), ME, 2);

        assertEquals(2, pages.size());
        assertTrue(plain(pages.get(1)).endsWith("Оружие 11 11\n…и ещё 9 событий"));
    }

    @Test
    void fightThatFillsThePagesExactlyIsNotCut() {
        List<Component> pages = TimelinePages.of(fight(hits(12)), ME, 2);

        assertEquals(2, pages.size());
        assertTrue(plain(pages.get(1)).endsWith("Оружие 12 12\n"));
    }

    @Test
    void fighterStateShowsHealthArmorAndStacks() {
        FighterState state = new FighterState(34, 80, 12, 0, 0, 0, 0, 3, 4, 2, 0, 0, 0, 0, 0);

        assertEquals("❤34/80 ⛨12 · ✹3 ♨4 ☠2", FighterStateText.of(state));
    }

    @Test
    void almostExpiredStackIsHidden() {
        FighterState state = new FighterState(34, 80, 0, 0, 0, 0, 0, 0, 0.04, 0, 0, 0, 0, 0, 0);

        assertEquals("❤34/80", FighterStateText.of(state));
    }

    /** «Оружие 1» бьёт на 1, «Оружие 2» — на 2 и так далее. */
    private static CombatEvent[] hits(int count) {
        return IntStream.rangeClosed(1, count)
                .mapToObj(i -> event(ME, Type.HIT, "Оружие " + i, i))
                .toArray(CombatEvent[]::new);
    }
}
