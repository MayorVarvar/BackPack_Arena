package dev.backpackarena.client.net;

import dev.backpackarena.client.Zone;
import dev.backpackarena.client.ZoneMap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Зоны открытого окна от сервера (формат — ZoneWire плагина): varint протокол, varint seq, short
 * размер окна, зоны (id, x, y, ширина, высота, строки подсказки) и номера скрытых слотов.
 *
 * Набор другой версии протокола или испорченный не рисуется, но байты читаются до конца: лишние
 * байты в пакете клиент считает ошибкой и отключается от сервера.
 */
public record ZonesPayload(@Nullable ZoneMap map) implements CustomPacketPayload {

    public static final Type<ZonesPayload> TYPE = new Type<>(Channels.ZONES);
    public static final StreamCodec<FriendlyByteBuf, ZonesPayload> CODEC =
            CustomPacketPayload.codec(ZonesPayload::write, ZonesPayload::read);
    private static final int MAX_ZONES = 64;
    private static final int MAX_LINES = 32;
    private static final int MAX_HIDDEN = 128;
    private static final int MAX_STRING = 1024;

    /** Набор, если он нашей версии и прочитался. */
    @NotNull
    public Optional<ZoneMap> zones() {
        return Optional.ofNullable(map);
    }

    @NotNull
    static ZonesPayload read(@NotNull FriendlyByteBuf buf) {
        try {
            if (buf.readVarInt() != Channels.PROTOCOL) return new ZonesPayload(null);
            int seq = buf.readVarInt();
            int width = buf.readShort();
            int height = buf.readShort();
            List<Zone> zones = new ArrayList<>();
            int count = limit(buf.readVarInt(), MAX_ZONES);
            for (int i = 0; i < count; i++) {
                String id = buf.readUtf(MAX_STRING);
                int x = buf.readShort();
                int y = buf.readShort();
                int w = buf.readShort();
                int h = buf.readShort();
                List<String> lines = new ArrayList<>();
                int lineCount = limit(buf.readVarInt(), MAX_LINES);
                for (int j = 0; j < lineCount; j++) lines.add(buf.readUtf(MAX_STRING));
                zones.add(new Zone(id, x, y, w, h, lines));
            }
            Set<Integer> hidden = new HashSet<>();
            int hiddenCount = limit(buf.readVarInt(), MAX_HIDDEN);
            for (int i = 0; i < hiddenCount; i++) hidden.add(buf.readVarInt());
            return new ZonesPayload(new ZoneMap(seq, width, height, zones, hidden));
        } catch (RuntimeException e) {
            return new ZonesPayload(null);
        } finally {
            buf.skipBytes(buf.readableBytes());
        }
    }

    private static int limit(int count, int max) {
        if (count < 0 || count > max) throw new IllegalArgumentException("слишком много: " + count);
        return count;
    }

    /** Сервер этот пакет не принимает; запись — для тестов. */
    void write(@NotNull FriendlyByteBuf buf) {
        Objects.requireNonNull(buf, "buf");
        ZoneMap m = Objects.requireNonNull(map, "пустой набор не пишется");
        buf.writeVarInt(Channels.PROTOCOL);
        buf.writeVarInt(m.seq());
        buf.writeShort(m.windowWidth());
        buf.writeShort(m.windowHeight());
        buf.writeVarInt(m.zones().size());
        for (Zone zone : m.zones()) {
            buf.writeUtf(zone.id());
            buf.writeShort(zone.x());
            buf.writeShort(zone.y());
            buf.writeShort(zone.width());
            buf.writeShort(zone.height());
            buf.writeVarInt(zone.lines().size());
            zone.lines().forEach(buf::writeUtf);
        }
        buf.writeVarInt(m.hiddenSlots().size());
        m.hiddenSlots().forEach(buf::writeVarInt);
    }

    @Override
    @NotNull
    public Type<ZonesPayload> type() {
        return TYPE;
    }
}
