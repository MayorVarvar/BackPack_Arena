package dev.backpackarena.plugin.match.journal;

import static dev.backpackarena.plugin.match.journal.Fights.ME;
import static dev.backpackarena.plugin.match.journal.Fights.end;
import static dev.backpackarena.plugin.match.journal.Fights.event;
import static dev.backpackarena.plugin.match.journal.Fights.plain;
import static dev.backpackarena.plugin.match.journal.Fights.quiet;
import static dev.backpackarena.plugin.match.journal.Fights.snapshot;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatEvent.Type;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.junit.jupiter.api.Test;

class CombatLogLineTest {

    private static final int OLDEST_AGE = 6;

    @Test
    void snapshotAndFightEndHaveNoLine() {
        assertTrue(CombatLog.line(snapshot(), 0).isEmpty());
        assertTrue(CombatLog.line(end(), 0).isEmpty());
    }

    @Test
    void eventAlreadyShownInTheHitLineHasNoLineOfItsOwn() {
        CombatEvent burn = quiet(event(ME, Type.STATUS, "Факел", 2, 0, "+2♨"));

        assertTrue(CombatLog.line(burn, 0).isEmpty());
    }

    @Test
    void hitLineShowsWeaponDamageAndWhatElseTheHitDid() {
        CombatEvent hit = event(ME, Type.HIT, "Меч", 12, 4, "+2♨");

        assertEquals("⚔ Меч  12  ⛨4 +2♨", plain(line(hit, 0)));
    }

    @Test
    void burnLineShowsItsStacks() {
        CombatEvent burn = event(ME, Type.DOT, "Ожог", 3, 0, "♨5");

        assertEquals("♨ Ожог ×5  3", plain(line(burn, 0)));
    }

    @Test
    void statusLineStartsWithItsGlyph() {
        CombatEvent poison = event(ME, Type.STATUS, "Кинжал", 2, 0, "+2☠");

        assertEquals("☠ Кинжал  +2☠", plain(line(poison, 0)));
    }

    @Test
    void longWeaponNameIsCut() {
        CombatEvent hit = event(ME, Type.HIT, "Двуручный меч рассвета", 12);

        assertEquals("⚔ Двуручный меч…  12", plain(line(hit, 0)));
    }

    @Test
    void olderLineIsDarker() {
        CombatEvent hit = event(ME, Type.HIT, "Меч", 12);

        TextColor fresh = line(hit, 0).color();
        TextColor old = line(hit, OLDEST_AGE).color();

        assertTrue(old.red() < fresh.red());
        assertTrue(old.green() < fresh.green());
        assertTrue(old.blue() < fresh.blue());
    }

    private static Component line(CombatEvent event, int age) {
        return CombatLog.line(event, age).orElseThrow();
    }
}
