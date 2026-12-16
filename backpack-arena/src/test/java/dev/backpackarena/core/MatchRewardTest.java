package dev.backpackarena.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.economy.EconomyConfig;
import dev.backpackarena.core.economy.MatchReward;
import dev.backpackarena.core.run.RunState;
import java.util.Random;
import org.junit.jupiter.api.Test;

class MatchRewardTest {

    private final GameContent content = TestContent.get();
    private final EconomyConfig.Rewards rates = content.economy().rewards();

    @Test
    void givesBaseRewardForMatchWithoutWins() {
        RunState run = newRun();

        MatchReward reward = MatchReward.of(run);

        assertEquals(rates.xpPerMatch(), reward.xp());
        assertEquals(0, reward.gems());
        assertEquals(rates.cardsPerMatch(), reward.cards());
        assertEquals(content.collection().getPickaxes().forMatch(0, false), reward.pickaxes());
        assertFalse(reward.fullRun());
    }

    @Test
    void paysForEveryWin() {
        RunState run = newRun();
        win(run, 3);

        MatchReward reward = MatchReward.of(run);

        assertEquals(rates.xpPerMatch() + 3 * rates.xpPerWin(), reward.xp());
        assertEquals(3 * rates.gemsPerWin(), reward.gems());
        assertEquals(rates.cardsPerMatch() + 3 * rates.cardsPerWin(), reward.cards());
    }

    @Test
    void addsFullRunBonusOnlyAfterReachingWinsToFinish() {
        RunState run = newRun();
        int wins = content.economy().winsToFinish();
        win(run, wins);

        MatchReward reward = MatchReward.of(run);

        assertTrue(reward.fullRun());
        assertEquals(wins * rates.gemsPerWin() + rates.gemsForFullRun(), reward.gems());
        assertEquals(rates.cardsPerMatch() + wins * rates.cardsPerWin() + rates.cardsForFullRun(), reward.cards());
        assertTrue(reward.flawless(run));
    }

    @Test
    void fullRunWithLossIsNotFlawless() {
        RunState run = newRun();
        run.finishRound(RunState.Outcome.LOSS);
        win(run, content.economy().winsToFinish());

        MatchReward reward = MatchReward.of(run);

        assertTrue(reward.fullRun());
        assertFalse(reward.flawless(run));
    }

    private RunState newRun() {
        return new RunState("t", content.hero("bastion"), content, new Random(1));
    }

    private static void win(RunState run, int times) {
        for (int i = 0; i < times; i++) {
            run.finishRound(RunState.Outcome.WIN);
        }
    }
}
