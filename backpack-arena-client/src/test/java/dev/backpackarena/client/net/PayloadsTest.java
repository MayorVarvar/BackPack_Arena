package dev.backpackarena.client.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.results.BattleHudState;
import dev.backpackarena.client.Zone;
import dev.backpackarena.client.ZoneMap;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Set;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/**
 * Пакеты с сервером: зоны читаются так, как их пишет ZoneWire плагина, и пакет всегда читается до
 * конца — лишние байты клиент считает ошибкой и отключается от сервера.
 */
class PayloadsTest {

    @Test
    void battleHudConsumesTheSnapshotAndAnEmptyPacketClosesIt() {
        var side = new BattleHudState.Side("Эльма", "elma", "Вы", 21.5, 65, 4, 3, 5, 8, 20,
                "", "♨2", List.of("Посох пламени"));
        var state = new BattleHudState(side, side);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            BattleHudPacket.CODEC.encode(buf, new BattleHudPacket(state));
            assertEquals(state, BattleHudPacket.CODEC.decode(buf).state());
            assertEquals(0, buf.readableBytes());
            BattleHudPacket.CODEC.encode(buf, new BattleHudPacket(null));
            org.junit.jupiter.api.Assertions.assertNull(BattleHudPacket.CODEC.decode(buf).state());
        } finally {
            buf.release();
        }
    }

    @Test
    void zonesRoundTrip() {
        ZoneMap map = new ZoneMap(1234, 176, 222, List.of(
                new Zone("SHOP", -98, -22, 52, 16, List.of("Магазин", "Золото: 12")),
                new Zone("LEAVE", 293, -22, 17, 16, List.of())), Set.of(81, 89));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        new ZonesPayload(map).write(buf);
        ZonesPayload read = ZonesPayload.read(buf);
        assertEquals(map, read.zones().orElseThrow());
        assertEquals(0, buf.readableBytes());
    }

    /** Байты из теста плагина (ZoneWireTest): тот же набор в формате сервера. */
    @Test
    void readsServerBytes() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(1);
        buf.writeVarInt(5);
        buf.writeShort(176);
        buf.writeShort(222);
        buf.writeVarInt(1);
        buf.writeVarInt(4);
        buf.writeBytes("SELL".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        buf.writeShort(84);
        buf.writeShort(-22);
        buf.writeShort(17);
        buf.writeShort(16);
        buf.writeVarInt(0);
        buf.writeVarInt(1);
        buf.writeVarInt(81);
        ZoneMap map = ZonesPayload.read(buf).zones().orElseThrow();
        assertEquals(5, map.seq());
        assertEquals(new Zone("SELL", 84, -22, 17, 16, List.of()), map.zones().get(0));
        assertTrue(map.hides(81));
    }

    @Test
    void foreignOrBrokenZonesAreSkippedWhole() {
        FriendlyByteBuf other = new FriendlyByteBuf(Unpooled.buffer());
        other.writeVarInt(Channels.PROTOCOL + 1);
        other.writeBytes(new byte[]{1, 2, 3, 4, 5});
        assertTrue(ZonesPayload.read(other).zones().isEmpty());
        assertEquals(0, other.readableBytes());

        FriendlyByteBuf cut = new FriendlyByteBuf(Unpooled.buffer());
        cut.writeVarInt(Channels.PROTOCOL);
        cut.writeVarInt(3);
        cut.writeShort(176);
        assertTrue(ZonesPayload.read(cut).zones().isEmpty());
        assertEquals(0, cut.readableBytes());
    }

    @Test
    void clickIsWrittenLikeServerReadsIt() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        new ClickPayload(70000, "FIGHT", 1, true).write(buf);
        assertEquals(70000, buf.readVarInt());
        assertEquals("FIGHT", buf.readUtf());
        assertEquals(1, buf.readByte());
        assertTrue(buf.readBoolean());
        assertEquals(0, buf.readableBytes());
    }
}
