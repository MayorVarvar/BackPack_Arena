package dev.backpackarena.plugin.match.replay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

class BattleClockTest {

    private static final double FATIGUE_START = 30;
    private static final double NORMAL_SPEED = 1;

    private final BattleClock clock = new BattleClock(FATIGUE_START);

    @Test
    void fightStartsAtDawn() {
        assertEquals(BattleClock.Phase.DAWN, clock.read(0, NORMAL_SPEED).phase());
    }

    @Test
    void nightFallsWhenFatigueStarts() {
        assertEquals(BattleClock.Phase.DUSK, clock.read(FATIGUE_START - 0.1, NORMAL_SPEED).phase());
        assertEquals(BattleClock.Phase.NIGHT, clock.read(FATIGUE_START, NORMAL_SPEED).phase());
    }

    @Test
    void nightLastsUntilTheFightEnds() {
        BattleClock.Reading reading = clock.read(FATIGUE_START * 10, NORMAL_SPEED);

        assertEquals(BattleClock.Phase.NIGHT, reading.phase());
        assertEquals(1f, reading.progress());
    }

    @Test
    void reportsPhaseChangeOnlyOnce() {
        assertTrue(clock.read(0, NORMAL_SPEED).phaseChanged());
        assertFalse(clock.read(5, NORMAL_SPEED).phaseChanged());
        assertTrue(clock.read(10, NORMAL_SPEED).phaseChanged());
        assertFalse(clock.read(11, NORMAL_SPEED).phaseChanged());
    }

    @Test
    void titleShowsPhaseTimeAndSpeed() {
        BattleClock.Reading reading = clock.read(72.5, 2);

        assertEquals("НОЧЬ · УСТАЛОСТЬ  1:12.5   ⏩ ×2",
                PlainTextComponentSerializer.plainText().serialize(reading.title()));
    }

    @Test
    void phaseIsNeverShorterThanASecond() {
        BattleClock quick = new BattleClock(0);

        assertEquals(BattleClock.Phase.DAWN, quick.read(0.9, NORMAL_SPEED).phase());
        assertEquals(BattleClock.Phase.DAY, quick.read(1, NORMAL_SPEED).phase());
    }
}
