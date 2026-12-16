package dev.backpackarena.client.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/** Приветствие при входе на сервер: varint версия формата — сервер узнаёт, что мод есть. */
public record HelloPayload(int protocol) implements CustomPacketPayload {

    public static final Type<HelloPayload> TYPE = new Type<>(Channels.HELLO);
    public static final StreamCodec<FriendlyByteBuf, HelloPayload> CODEC =
            CustomPacketPayload.codec(HelloPayload::write, HelloPayload::read);

    void write(@NotNull FriendlyByteBuf buf) {
        buf.writeVarInt(protocol);
    }

    @NotNull
    static HelloPayload read(@NotNull FriendlyByteBuf buf) {
        return new HelloPayload(buf.readVarInt());
    }

    @Override
    @NotNull
    public Type<HelloPayload> type() {
        return TYPE;
    }
}
