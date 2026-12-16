package dev.backpackarena.plugin.match.journal;

import static dev.backpackarena.plugin.match.journal.Fights.FOE;
import static dev.backpackarena.plugin.match.journal.Fights.ME;
import static dev.backpackarena.plugin.match.journal.Fights.event;
import static dev.backpackarena.plugin.match.journal.Fights.fight;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.backpackarena.core.combat.CombatEvent.Type;
import dev.backpackarena.core.combat.CombatResult;
import org.junit.jupiter.api.Test;

class FightStatsTest {

    @Test
    void countsHitsCritsAndTheStrongestHit() {
        CombatResult result = fight(
                event(ME, Type.HIT, "Меч", 10),
                event(ME, Type.CRIT, "Меч", 25),
                event(FOE, Type.HIT, "Лук", 7));

        FightStats stats = FightStats.of(result, ME);

        assertEquals(35, stats.dealt());
        assertEquals(25, stats.maxHit());
        assertEquals(2, stats.hits());
        assertEquals(1, stats.crits());
    }

    @Test
    void burnAndThornsAreDealtDamageButNotHits() {
        CombatResult result = fight(
                event(ME, Type.DOT, "Ожог", 6),
                event(ME, Type.THORNS, "Шипы", 4));

        FightStats stats = FightStats.of(result, ME);

        assertEquals(10, stats.dealt());
        assertEquals(6, stats.dot());
        assertEquals(4, stats.thorns());
        assertEquals(0, stats.hits());
    }

    @Test
    void armorCountsForTheSideThatWasHit() {
        CombatResult result = fight(event(FOE, Type.HIT, "Лук", 10, 4, ""));

        assertEquals(4, FightStats.of(result, ME).absorbed());
        assertEquals(0, FightStats.of(result, FOE).absorbed());
    }

    @Test
    void defendedIsShieldsPlusArmor() {
        CombatResult result = fight(
                event(ME, Type.BLOCK, "Щит", 8),
                event(FOE, Type.HIT, "Лук", 10, 4, ""));

        assertEquals(12, FightStats.of(result, ME).defended());
    }

    @Test
    void missesAndEmptyStaminaAreCountedApart() {
        CombatResult result = fight(
                event(ME, Type.MISS, "Меч", 0),
                event(ME, Type.MISS, "Меч", 0),
                event(ME, Type.NO_STAMINA, "Меч", 0));

        FightStats stats = FightStats.of(result, ME);

        assertEquals(2, stats.misses());
        assertEquals(1, stats.noStamina());
        assertEquals(0, stats.dealt());
    }

    @Test
    void resultTooltipSortsItemsAndKeepsHeroReflectionSeparate() {
        var hero = dev.backpackarena.core.TestContent.get().hero("bastion");
        CombatResult result = fight(event(ME, Type.HIT, "Меч", 5), event(ME, Type.HIT, "Топор", 14),
                event(ME, Type.CRIT, "Меч", 6), event(ME, Type.THORNS, "Отражение", 18),
                event(FOE, Type.HIT, "Лук", 90));
        assertEquals(java.util.List.of("Топор · 14", "Меч · 11", "Эффект героя · " + hero.ability().name() + " · 18"),
                RoundDamage.lines(result, ME, hero));
    }

    @Test
    void ignoresWhatTheOtherSideDid() {
        CombatResult result = fight(
                event(FOE, Type.HIT, "Лук", 7),
                event(FOE, Type.HEAL, "Зелье", 5),
                event(FOE, Type.STATUS, "Факел", 2));

        FightStats stats = FightStats.of(result, ME);

        assertEquals(0, stats.dealt());
        assertEquals(0, stats.healed());
        assertEquals(0, stats.statuses());
    }
}
