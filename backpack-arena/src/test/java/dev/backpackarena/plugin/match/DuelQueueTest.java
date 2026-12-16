package dev.backpackarena.plugin.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.TestContent;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.progression.Loadout;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DuelQueueTest {

    private final GameContent content = TestContent.get();
    private final DuelQueue queue = new DuelQueue();
    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();
    private final UUID third = UUID.randomUUID();

    @Test
    void returnsNothingWhenNobodyIsWaiting() {
        assertTrue(queue.pollOpponent(first, id -> true).isEmpty());
    }

    @Test
    void doesNotPairPlayerWithHimself() {
        queue.join(first, pick("bastion"));

        assertTrue(queue.pollOpponent(first, id -> true).isEmpty());
        assertTrue(queue.contains(first));
    }

    @Test
    void rankedAndUnrankedPlayersWaitForTheirOwnMode() {
        queue.join(first, pick("bastion"), Match.Mode.DUEL);
        queue.join(second, pick("elma"), Match.Mode.UNRANKED);

        assertEquals(second, queue.pollOpponent(third, Match.Mode.UNRANKED, id -> true).orElseThrow().player());
        assertTrue(queue.contains(first));
        assertTrue(queue.pollOpponent(third, Match.Mode.UNRANKED, id -> true).isEmpty());
        assertEquals(first, queue.pollOpponent(third, Match.Mode.DUEL, id -> true).orElseThrow().player());
    }

    @Test
    void pairsWithTheLongestWaitingPlayerAndRemovesBoth() {
        queue.join(first, pick("bastion"));
        queue.join(second, pick("elma"));
        queue.join(third, pick("bastion"));

        Optional<DuelQueue.Opponent> opponent = queue.pollOpponent(third, id -> true);

        assertTrue(opponent.isPresent());
        assertEquals(first, opponent.get().player());
        assertEquals("bastion", opponent.get().pick().hero().id());
        assertFalse(queue.contains(first));
        assertFalse(queue.contains(third));
        assertTrue(queue.contains(second));
    }

    @Test
    void dropsWaitingPlayersThatCannotPlay() {
        queue.join(first, pick("bastion"));
        queue.join(second, pick("elma"));

        Optional<DuelQueue.Opponent> opponent = queue.pollOpponent(third, id -> !id.equals(first));

        assertEquals(second, opponent.orElseThrow().player());
        assertFalse(queue.contains(first));
    }

    @Test
    void leaveReportsWhetherPlayerWasQueued() {
        queue.join(first, pick("bastion"));

        assertTrue(queue.leave(first));
        assertFalse(queue.leave(first));
    }

    @Test
    void rejectsMissingHero() {
        assertThrows(NullPointerException.class, () -> new HeroPick(null, loadout(), "training"));
    }

    private HeroPick pick(String heroId) {
        return new HeroPick(content.hero(heroId), loadout(), "training");
    }

    private static Loadout loadout() {
        return new Loadout(1, Map.of(), 1, Set.of());
    }
}
