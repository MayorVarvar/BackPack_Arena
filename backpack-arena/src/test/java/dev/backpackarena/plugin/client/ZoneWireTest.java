package dev.backpackarena.plugin.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Байты сообщений с модом: так их читает и пишет FriendlyByteBuf клиента. */
class ZoneWireTest {

    @Test
    void zonesAreWrittenFieldByField() {
        ZoneSet set = new ZoneSet(176, 222, List.of(
                new ScreenZone("SHOP", -98, -22, 52, 16, List.of("Магазин", "Золото: 12")),
                new ScreenZone("LEAVE", 293, -22, 17, 16, List.of())), List.of(81, 89, 300));
        ByteBuffer in = ByteBuffer.wrap(ZoneWire.zones(1234, set));

        assertEquals(ZoneWire.PROTOCOL, varint(in));
        assertEquals(1234, varint(in));
        assertEquals(176, in.getShort());
        assertEquals(222, in.getShort());
        assertEquals(2, varint(in));
        assertEquals("SHOP", string(in));
        assertEquals(-98, in.getShort());
        assertEquals(-22, in.getShort());
        assertEquals(52, in.getShort());
        assertEquals(16, in.getShort());
        assertEquals(2, varint(in));
        assertEquals("Магазин", string(in));
        assertEquals("Золото: 12", string(in));
        assertEquals("LEAVE", string(in));
        assertEquals(293, in.getShort());
        in.position(in.position() + 6);
        assertEquals(0, varint(in));
        List<Integer> hidden = new ArrayList<>();
        for (int n = varint(in); n > 0; n--) hidden.add(varint(in));
        assertEquals(List.of(81, 89, 300), hidden);
        assertFalse(in.hasRemaining());
    }

    @Test
    void clickRoundTrips() {
        ZoneClick click = new ZoneClick(70000, "FIGHT", ZoneClick.RIGHT, true);
        ZoneClick read = ZoneWire.click(ZoneWire.clickBytes(click));
        assertEquals(click, read);
        assertTrue(read.right());
        assertEquals(ZoneWire.PROTOCOL, ZoneWire.hello(ZoneWire.helloBytes(ZoneWire.PROTOCOL)));
    }

    @Test
    void brokenClicksAreRejected() {
        byte[] good = ZoneWire.clickBytes(new ZoneClick(5, "SHOP", ZoneClick.LEFT, false));
        byte[] cut = new byte[good.length - 1];
        System.arraycopy(good, 0, cut, 0, cut.length);
        assertThrows(IllegalArgumentException.class, () -> ZoneWire.click(cut));

        byte[] longer = new byte[good.length + 1];
        System.arraycopy(good, 0, longer, 0, good.length);
        assertThrows(IllegalArgumentException.class, () -> ZoneWire.click(longer));

        // строка id на 200 байт — длиннее любой зоны
        byte[] huge = new byte[205];
        huge[0] = 1;
        huge[1] = (byte) (200 | 0x80);
        huge[2] = 1;
        assertThrows(IllegalArgumentException.class, () -> ZoneWire.click(huge));
        assertThrows(IllegalArgumentException.class, () -> ZoneWire.hello(new byte[0]));
    }

    @Test
    void zonesCheckTheirShape() {
        assertThrows(IllegalArgumentException.class, () -> new ScreenZone("", 0, 0, 5, 5, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ScreenZone("A", 0, 0, 0, 5, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ZoneSet(0, 222, List.of(), List.of()));
    }

    private static int varint(ByteBuffer in) {
        int value = 0;
        for (int shift = 0; ; shift += 7) {
            byte b = in.get();
            value |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) return value;
        }
    }

    private static String string(ByteBuffer in) {
        byte[] bytes = new byte[varint(in)];
        in.get(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
