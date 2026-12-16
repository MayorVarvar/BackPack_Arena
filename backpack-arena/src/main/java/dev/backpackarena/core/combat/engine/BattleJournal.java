package dev.backpackarena.core.combat.engine;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatEvent.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** Журнал боя: у каждого события — время и состояние обеих сторон сразу после него. */
final class BattleJournal {

    /** Вместо стороны: событие системное или у него нет цели. */
    static final int NOBODY = -1;
    /** Вместо номера события: журнал переполнен, событие в него не попало. */
    static final int NOT_LOGGED = -1;

    private final BattleState state;
    private final List<CombatEvent> events = new ArrayList<>();

    BattleJournal(@NotNull BattleState state) {
        this.state = Objects.requireNonNull(state, "state");
    }

    /** Пишет событие; возвращает его номер или {@link #NOT_LOGGED}. Конец боя пишется всегда. */
    int record(int side, int target, @NotNull Type type, double amount, double absorbed, @NotNull String source,
               @NotNull String note, @NotNull String text, boolean quiet) {
        return recordItem(-1, side, target, type, amount, absorbed, source, note, text, quiet);
    }

    int recordItem(int itemIndex, int side, int target, Type type, double amount, double absorbed,
                   String source, String note, String text, boolean quiet) {
        if (events.size() >= state.config().maxLoggedEvents() && type != Type.END) return NOT_LOGGED;

        events.add(new CombatEvent(state.now(), side, target, type, amount, absorbed, source, note, text, quiet,
                state.fighter(BattleState.LEFT).state(), state.fighter(BattleState.RIGHT).state(), itemIndex));
        return events.size() - 1;
    }

    /** Снимок состояния сторон: панели видят реген выносливости и маны и спад статусов. */
    void snapshot() {
        record(NOBODY, NOBODY, Type.STATE, 0, 0, "", "", "", true);
    }

    /** Дописывает событию пометку и фразу — когда известно всё, что сделал удар или способность. */
    void amend(int index, @NotNull String note, @NotNull String text) {
        if (index == NOT_LOGGED) return;

        events.set(index, events.get(index).withNote(note, text));
    }

    @NotNull
    List<CombatEvent> events() {
        return List.copyOf(events);
    }
}
