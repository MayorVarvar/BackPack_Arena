package dev.backpackarena.plugin.match;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class MatchIdTest {

    @Test
    void twoMatchesNeverShareAnId() {
        assertNotEquals(MatchId.random(), MatchId.random());
    }

    @Test
    void idsWithTheSameValueAreEqual() {
        UUID value = UUID.randomUUID();

        assertEquals(new MatchId(value), new MatchId(value));
    }

    @Test
    void rejectsMissingValue() {
        assertThrows(NullPointerException.class, () -> new MatchId(null));
    }
}
