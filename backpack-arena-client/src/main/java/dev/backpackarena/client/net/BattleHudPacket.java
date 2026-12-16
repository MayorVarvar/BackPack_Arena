package dev.backpackarena.client.net;

import com.google.gson.Gson;
import dev.backpackarena.results.BattleHudState;
import java.nio.charset.StandardCharsets;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record BattleHudPacket(BattleHudState state) implements CustomPacketPayload {
    private static final Gson JSON = new Gson();
    public static final Type<BattleHudPacket> TYPE = new Type<>(ResourceLocation.parse(BattleHudState.CHANNEL));
    public static final StreamCodec<FriendlyByteBuf, BattleHudPacket> CODEC =
            CustomPacketPayload.codec(BattleHudPacket::write, BattleHudPacket::read);

    private static BattleHudPacket read(FriendlyByteBuf buffer) {
        if (buffer.readableBytes() > 32768) throw new IllegalArgumentException("Размер боевой панели");
        return new BattleHudPacket(buffer.isReadable()
                ? JSON.fromJson(buffer.readCharSequence(buffer.readableBytes(), StandardCharsets.UTF_8).toString(), BattleHudState.class) : null);
    }

    private void write(FriendlyByteBuf buffer) {
        if (state != null) buffer.writeCharSequence(JSON.toJson(state), StandardCharsets.UTF_8);
    }

    @Override public Type<BattleHudPacket> type() { return TYPE; }
}
