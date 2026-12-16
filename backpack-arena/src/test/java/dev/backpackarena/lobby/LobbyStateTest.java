package dev.backpackarena.lobby;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class LobbyStateTest {

    private final LobbyState lobby = new LobbyState(42, "elma", "Эльма", 3, 8, 12, 36, 147,
            "Нерейтинговая", true, "Кузница", 2);

    @Test
    void roundTripsTheHeroModeQueueAndProgress() throws IOException {
        assertEquals(lobby, LobbyState.decode(lobby.encode()));
    }

    @Test
    void rejectsTruncatedAndExtendedPayloads() {
        byte[] encoded = lobby.encode();
        assertThrows(IOException.class, () -> LobbyState.decode(Arrays.copyOf(encoded, encoded.length - 1)));
        assertThrows(IOException.class, () -> LobbyState.decode(Arrays.copyOf(encoded, encoded.length + 1)));
    }

    @Test
    void refusesPayloadsOverTheChannelLimit() {
        assertThrows(IOException.class, () -> LobbyState.decode(new byte[LobbyState.MAX_BYTES + 1]));
    }
}
