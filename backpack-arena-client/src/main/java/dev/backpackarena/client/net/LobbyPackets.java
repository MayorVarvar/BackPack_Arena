package dev.backpackarena.client.net;

import dev.backpackarena.lobby.LobbyAction;
import dev.backpackarena.lobby.LobbyState;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public final class LobbyPackets {
    private LobbyPackets() {}

    public record State(LobbyState value) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(ResourceLocation.parse(LobbyState.STATE_CHANNEL));
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = CustomPacketPayload.codec(State::write, State::read);

        private static State read(FriendlyByteBuf in) {
            if (in.readableBytes() > LobbyState.MAX_BYTES) throw new IllegalArgumentException("Длина пакета лагеря");
            byte[] bytes = new byte[in.readableBytes()];
            in.readBytes(bytes);
            try {
                return new State(LobbyState.decode(bytes));
            } catch (IOException e) {
                throw new IllegalArgumentException("Неполный снимок лагеря", e);
            }
        }

        private void write(FriendlyByteBuf out) { out.writeBytes(value.encode()); }
        @Override public Type<State> type() { return TYPE; }
    }

    public record Action(int revision, LobbyAction action) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(ResourceLocation.parse(LobbyState.ACTION_CHANNEL));
        public static final StreamCodec<FriendlyByteBuf, Action> CODEC = CustomPacketPayload.codec(Action::write, Action::read);

        private void write(FriendlyByteBuf out) {
            out.writeInt(revision);
            out.writeCharSequence(action.name(), StandardCharsets.US_ASCII);
        }

        private static Action read(FriendlyByteBuf in) {
            int revision = in.readInt();
            return new Action(revision, LobbyAction.valueOf(in.readCharSequence(in.readableBytes(),
                    StandardCharsets.US_ASCII).toString()));
        }

        @Override public Type<Action> type() { return TYPE; }
    }

    public static void send(int revision, LobbyAction action) {
        ClientPlayNetworking.send(new Action(revision, action));
    }
}
