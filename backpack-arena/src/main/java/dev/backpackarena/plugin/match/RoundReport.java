package dev.backpackarena.plugin.match;

import dev.backpackarena.core.run.Fishing;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.match.journal.FightStats;
import java.util.List;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/**
 * Итог одного раунда для экрана «Итоги раунда».
 *
 * @param round     номер сыгранного раунда
 * @param me        итоги боя игрока; {@code enemy} — соперника
 * @param goldBase  базовый доход следующего раунда; goldWin/goldStreak — бонусы за победу и серию
 * @param crafted   что собралось из предметов после боя: «Меч + Камень → Каменный меч»
 */
public record RoundReport(int round, @NotNull RunState.Outcome outcome, @NotNull String opponent,
                          @NotNull String opponentHero, double duration, @NotNull FightStats me,
                          @NotNull FightStats enemy, double hpLeft, double maxHp, int streak, int goldBase,
                          int goldWin, int goldStreak, @NotNull List<String> crafted, Fishing.Result fishing) {

    public RoundReport {
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(opponent, "opponent");
        Objects.requireNonNull(opponentHero, "opponentHero");
        Objects.requireNonNull(me, "me");
        Objects.requireNonNull(enemy, "enemy");
        crafted = List.copyOf(crafted);
    }

    public static String fishingLabel(Fishing.Result result) {
        if (result == null) return "";
        if (result.catchItem() == null) return "Не клюнуло · +25 п.п. к шансу";
        return result.catchItem().name() + (result.autoPlaced() ? " → рюкзак" : " → хранилище");
    }

    public int goldTotal() {
        return goldBase + goldWin + goldStreak;
    }
}
