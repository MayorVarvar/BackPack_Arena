package dev.backpackarena.plugin.match.journal;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatResult;
import dev.backpackarena.core.combat.FighterState;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/** Бои для тестов журнала: события заданы вручную, состояние бойцов пустое. */
final class Fights {

    static final int ME = 0;
    static final int FOE = 1;
    static final double EVENT_TIME = 1.5;
    static final double DURATION = 12.5;

    private static final int DRAW = -1;
    private static final int NOBODY = -1;

    private Fights() {
    }

    /** Бой, который выиграла сторона {@link #ME}. */
    static CombatResult fight(CombatEvent... events) {
        return fight(ME, events);
    }

    static CombatResult draw(CombatEvent... events) {
        return fight(DRAW, events);
    }

    static CombatResult fight(int winner, CombatEvent... events) {
        return new CombatResult(winner, DURATION, List.of(events), new double[]{34, 0}, new double[]{80, 70},
                new String[]{"Бастион", "Эльма"});
    }

    static CombatEvent event(int side, CombatEvent.Type type, String source, double amount) {
        return event(side, type, source, amount, 0, "");
    }

    /** Событие стороны по её противнику. */
    static CombatEvent event(int side, CombatEvent.Type type, String source, double amount, double absorbed,
                             String note) {
        return new CombatEvent(EVENT_TIME, side, 1 - side, type, amount, absorbed, source, note,
                source + " бьёт на " + amount, false, FighterState.EMPTY, FighterState.EMPTY);
    }

    /** То же событие, но уже показанное в строке удара. */
    static CombatEvent quiet(CombatEvent event) {
        return new CombatEvent(event.time(), event.side(), event.target(), event.type(), event.amount(),
                event.absorbed(), event.source(), event.note(), event.text(), true, event.s0(), event.s1());
    }

    static CombatEvent snapshot() {
        return system(CombatEvent.Type.STATE, EVENT_TIME, "");
    }

    static CombatEvent end() {
        return system(CombatEvent.Type.END, DURATION, "Бой окончен");
    }

    static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    private static CombatEvent system(CombatEvent.Type type, double time, String text) {
        return new CombatEvent(time, NOBODY, NOBODY, type, 0, 0, "", "", text, false, FighterState.EMPTY,
                FighterState.EMPTY);
    }
}
