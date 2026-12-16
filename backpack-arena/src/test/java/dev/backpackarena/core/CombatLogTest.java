package dev.backpackarena.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.bot.BotFactory;
import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatEvent.Type;
import dev.backpackarena.core.combat.CombatResult;
import dev.backpackarena.core.combat.CombatSimulator;
import dev.backpackarena.core.combat.CombatText;
import dev.backpackarena.core.combat.FighterSpec;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.model.EffectDef.Action;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Журнал боя: кто действует и по кому, снимки состояния, сводка начала, конец боя. */
class CombatLogTest {

    private final GameContent content = TestContent.get();

    private List<CombatResult> fights() {
        List<String> heroes = List.copyOf(content.heroes().keySet());
        return java.util.stream.IntStream.range(0, 24).mapToObj(i -> {
            var a = BotFactory.create(content, 3 + i % 8, i, content.hero(heroes.get(i % heroes.size())));
            var b = BotFactory.create(content, 3 + i % 8, i * 7 + 1, content.hero(heroes.get((i + 1) % heroes.size())));
            return CombatSimulator.simulate(FighterSpec.of(a), FighterSpec.of(b), content.combat(), i);
        }).toList();
    }

    @Test
    void sidesTargetsAndSnapshots() {
        for (CombatResult r : fights()) {
            List<CombatEvent> ev = r.events();
            assertEquals(Type.END, ev.get(ev.size() - 1).type(), "бой всегда заканчивается событием END");
            CombatEvent first = ev.stream().filter(e -> e.type() == Type.STATE).findFirst().orElseThrow();
            assertEquals(0.0, first.time(), 1e-9, "снимок состояния в начале боя");
            for (CombatEvent e : ev) {
                assertNotNull(e.s0());
                assertNotNull(e.s1());
                switch (e.type()) {
                    case HIT, CRIT, MISS -> {
                        assertTrue(e.side() == 0 || e.side() == 1, e.text());
                        assertEquals(1 - e.side(), e.target(), "удар — по противнику: " + e.text());
                    }
                    case DOT -> assertEquals(1 - e.target(), e.side(), "урон от статуса — на стороне наложившего");
                    case BLOCK -> assertEquals(1 - e.side(), e.target(), "блок защитника против атакующего");
                    default -> {
                    }
                }
                if (e.dealsDamage()) {
                    assertTrue(e.amount() >= 0 && e.absorbed() >= 0, e.text());
                }
            }
            CombatEvent end = ev.get(ev.size() - 1);
            assertEquals(r.finalHp()[0], Math.max(0, end.s0().hp()), 1e-6);
            assertEquals(r.finalHp()[1], Math.max(0, end.s1().hp()), 1e-6);
        }
    }

    @Test
    void startSummaryAndQuietEffects() {
        boolean summary = false;
        for (CombatResult r : fights()) {
            for (CombatEvent e : r.events()) {
                if (e.type() == Type.START && !e.quiet()) {
                    summary = true;
                    assertTrue(!e.note().isBlank(), "сводка начала боя с пометками");
                }
                if (e.type() == Type.STATE) {
                    assertTrue(e.quiet(), "снимки состояния не идут строкой в журнал");
                }
            }
        }
        assertTrue(summary, "хотя бы в одном бою есть сводка начала боя");
    }

    @Test
    void shortTokens() {
        assertEquals("+2" + CombatText.BURN, CombatText.token(Action.BURN, 2));
        assertEquals(CombatText.STUN + "0,5с", CombatText.token(Action.STUN, 0.5));
        assertEquals("3" + CombatText.HIT, CombatText.token(Action.DAMAGE, 3));
        assertEquals("12,5", CombatText.fmt(12.46));
        assertEquals("7", CombatText.fmt(7.0));
    }
}
