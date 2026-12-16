package dev.backpackarena.client.net;

import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * Клик по зоне: varint seq набора зон, строка id, byte кнопка мыши (0 — левая, 1 — правая),
 * boolean shift.
 */
public record ClickPayload(int seq, @NotNull String zoneId, int button, boolean shift) implements CustomPacketPayload {

    public static final Type<ClickPayload> TYPE = new Type<>(Channels.CLICK);
    public static final StreamCodec<FriendlyByteBuf, ClickPayload> CODEC =
            CustomPacketPayload.codec(ClickPayload::write, ClickPayload::read);

    public ClickPayload {
        Objects.requireNonNull(zoneId, "zoneId");
    }

    void write(@NotNull FriendlyByteBuf buf) {
        buf.writeVarInt(seq);
        buf.writeUtf(zoneId);
        buf.writeByte(button);
        buf.writeBoolean(shift);
    }

    @NotNull
    static ClickPayload read(@NotNull FriendlyByteBuf buf) {
        return new ClickPayload(buf.readVarInt(), buf.readUtf(), buf.readByte(), buf.readBoolean());
    }

    @Override
    @NotNull
    public Type<ClickPayload> type() {
        return TYPE;
    }
}
