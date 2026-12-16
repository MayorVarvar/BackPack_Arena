package dev.backpackarena.lobby;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** Снимок лагеря для отдельного экрана Fabric. Канал lobby_v1 независим от протокола зон матча. */
public record LobbyState(int revision, String hero, String heroName, int heroLevel, int playerLevel,
                         int gems, int coins, int trophies, String mode, boolean queued, String arena,
                         int readyQuests) {
    public static final String STATE_CHANNEL = "backpackarena:lobby_v1";
    public static final String ACTION_CHANNEL = "backpackarena:lobby_action_v1";
    public static final int MAX_BYTES = 4096;

    public byte[] encode() {
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            out.writeInt(revision);
            out.writeUTF(hero);
            out.writeUTF(heroName);
            out.writeInt(heroLevel);
            out.writeInt(playerLevel);
            out.writeInt(gems);
            out.writeInt(coins);
            out.writeInt(trophies);
            out.writeUTF(mode);
            out.writeBoolean(queued);
            out.writeUTF(arena);
            out.writeInt(readyQuests);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return bytes.toByteArray();
    }

    public static LobbyState decode(byte[] bytes) throws IOException {
        if (bytes.length > MAX_BYTES) throw new IOException("Слишком большой снимок лагеря");
        try (var in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            var state = new LobbyState(in.readInt(), in.readUTF(), in.readUTF(), in.readInt(), in.readInt(),
                    in.readInt(), in.readInt(), in.readInt(), in.readUTF(), in.readBoolean(), in.readUTF(), in.readInt());
            if (in.available() != 0) throw new IOException("Лишние байты снимка лагеря");
            return state;
        }
    }
}
