package dev.backpackarena.core.economy;

import dev.backpackarena.core.run.RunState;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/**
 * Награда за матч вне матча: опыт, самоцветы, карты, кирки. Бонус за полный забег — только если
 * игрок сам набрал победы до {@code wins-to-finish}; победа из-за выхода соперника его не даёт.
 */
public record MatchReward(int xp, int gems, int cards, int pickaxes, boolean fullRun) {

    @NotNull
    public static MatchReward of(@NotNull RunState run) {
        Objects.requireNonNull(run, "run");
        EconomyConfig economy = run.content().economy();
        EconomyConfig.Rewards rates = economy.rewards();
        int wins = run.wins();
        boolean fullRun = wins >= economy.winsToFinish();

        int xp = rates.xpPerMatch() + wins * rates.xpPerWin();
        int gems = wins * rates.gemsPerWin() + (fullRun ? rates.gemsForFullRun() : 0);
        int cards = rates.cardsPerMatch() + wins * rates.cardsPerWin() + (fullRun ? rates.cardsForFullRun() : 0);
        int pickaxes = run.content().collection().getPickaxes().forMatch(wins, fullRun);
        return new MatchReward(xp, gems, cards, pickaxes, fullRun);
    }

    /** Без потерь: полный забег и ни одного поражения. */
    public boolean flawless(@NotNull RunState run) {
        return fullRun && run.losses() == 0;
    }
}
