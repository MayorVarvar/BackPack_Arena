package dev.backpackarena.plugin.match.journal;

import static dev.backpackarena.plugin.match.journal.Fights.FOE;
import static dev.backpackarena.plugin.match.journal.Fights.ME;
import static dev.backpackarena.plugin.match.journal.Fights.draw;
import static dev.backpackarena.plugin.match.journal.Fights.end;
import static dev.backpackarena.plugin.match.journal.Fights.event;
import static dev.backpackarena.plugin.match.journal.Fights.fight;
import static dev.backpackarena.plugin.match.journal.Fights.plain;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.TestContent;
import dev.backpackarena.core.bot.BotFactory;
import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatEvent.Type;
import dev.backpackarena.core.combat.CombatResult;
import dev.backpackarena.core.combat.CombatSimulator;
import dev.backpackarena.core.combat.FighterSpec;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.run.RunState;
import java.util.List;
import java.util.stream.IntStream;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

class CombatJournalTest {

    private static final int ROUND = 3;
    private static final int BOOK_PAGE_LIMIT = 100;
    private static final int LONG_FIGHT_EVENTS = 1000;
    private static final int BOT_FIGHTS = 12;

    @Test
    void bookOpensWithSummaryThenDamageEffectsAndTimeline() {
        CombatResult result = fight(event(ME, Type.HIT, "Меч", 10), end());

        List<Component> pages = pages(result, ME);

        assertEquals(5, pages.size());
        assertTrue(plain(pages.get(0)).startsWith("ЖУРНАЛ БОЯ\nРаунд 3 · победа\nБастион ❤34/80\nЭльма ❤0/70\n"));
        assertTrue(plain(pages.get(1)).startsWith("Ваш урон\nвсего 10\n"));
        assertTrue(plain(pages.get(2)).startsWith("Урон соперника\nвсего 0\n"));
        assertTrue(plain(pages.get(3)).startsWith("Эффекты\n"));
        assertTrue(plain(pages.get(4)).startsWith("Ход боя · 1,5 с\n"));
    }

    @Test
    void loserReadsDefeat() {
        CombatResult result = fight(event(ME, Type.HIT, "Меч", 10), end());

        assertTrue(plain(pages(result, FOE).get(0)).contains("Раунд 3 · поражение\nЭльма ❤0/70\nБастион ❤34/80\n"));
    }

    @Test
    void drawIsADrawForBothSides() {
        CombatResult result = draw(end());

        assertTrue(plain(pages(result, ME).get(0)).contains("Раунд 3 · ничья\n"));
        assertTrue(plain(pages(result, FOE).get(0)).contains("Раунд 3 · ничья\n"));
    }

    @Test
    void summaryComparesBothSides() {
        CombatResult result = fight(
                event(ME, Type.HIT, "Меч", 10),
                event(FOE, Type.HIT, "Лук", 7),
                event(FOE, Type.MISS, "Лук", 0),
                end());

        String summary = plain(pages(result, ME).get(0));

        assertTrue(summary.contains("Урон: 10 / 7\n"));
        assertTrue(summary.contains("Удары: 1 / 1\n"));
        assertTrue(summary.contains("Промахи: 0 / 1\n"));
    }

    @Test
    void bookNeverHasMorePagesThanTheGameShows() {
        CombatEvent[] events = IntStream.range(0, LONG_FIGHT_EVENTS)
                .mapToObj(i -> event(ME, Type.HIT, "Меч", 1))
                .toArray(CombatEvent[]::new);

        List<Component> pages = pages(fight(events), ME);

        assertEquals(BOOK_PAGE_LIMIT, pages.size());
        assertTrue(plain(pages.get(BOOK_PAGE_LIMIT - 1)).endsWith("…и ещё 425 событий"));
    }

    @Test
    void everyBotFightMakesABookForBothSides() {
        GameContent content = TestContent.get();
        List<String> heroes = List.copyOf(content.heroes().keySet());
        for (int i = 0; i < BOT_FIGHTS; i++) {
            RunState left = BotFactory.create(content, 3 + i % 8, i, content.hero(heroes.get(i % heroes.size())));
            RunState right = BotFactory.create(content, 3 + i % 8, i + 100L,
                    content.hero(heroes.get((i + 1) % heroes.size())));
            CombatResult result = CombatSimulator.simulate(FighterSpec.of(left), FighterSpec.of(right),
                    content.combat(), i);

            for (int side : new int[]{ME, FOE}) {
                List<Component> pages = pages(result, side);

                assertTrue(pages.size() <= BOOK_PAGE_LIMIT);
                assertFalse(plain(pages.get(pages.size() - 1)).isEmpty());
            }
        }
    }

    @Test
    void rejectsFightWithoutResult() {
        assertThrows(NullPointerException.class, () -> new CombatJournal.Fight(null, ME, ROUND));
    }

    private static List<Component> pages(CombatResult result, int side) {
        return CombatJournal.book(new CombatJournal.Fight(result, side, ROUND)).pages();
    }
}
