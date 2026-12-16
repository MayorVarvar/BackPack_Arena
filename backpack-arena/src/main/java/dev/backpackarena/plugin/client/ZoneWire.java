package dev.backpackarena.plugin.client;

import java.io.ByteArrayOutputStream;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/**
 * Байты сообщений между плагином и клиентским модом — так же, как их пишет FriendlyByteBuf клиента:
 * целые — varint, координаты — short (big-endian), строки — varint-длина байтов UTF-8 и сами байты.
 *
 * <pre>
 * zones (сервер → мод): varint протокол, varint seq, short ширина окна, short высота окна,
 *                       varint число зон, на каждую: строка id, short x, y, ширина, высота,
 *                                                     varint число строк подсказки, строки;
 *                       varint число скрытых слотов, varint номера слотов
 * click (мод → сервер): varint seq, строка id зоны, byte кнопка мыши, boolean shift
 * hello (мод → сервер): varint протокол
 * </pre>
 */
public final class ZoneWire {

    /** Версия формата: мод другой версии сервер не слушает, а мод не рисует чужие зоны. */
    public static final int PROTOCOL = 1;
    private static final int MAX_STRING_BYTES = 4 * 1024;

    private ZoneWire() {
    }

    @NotNull
    public static byte[] zones(int seq, @NotNull ZoneSet set) {
        Objects.requireNonNull(set, "set");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        varint(out, PROTOCOL);
        varint(out, seq);
        shortValue(out, set.windowWidth());
        shortValue(out, set.windowHeight());
        varint(out, set.zones().size());
        for (ScreenZone zone : set.zones()) {
            string(out, zone.id());
            shortValue(out, zone.x());
            shortValue(out, zone.y());
            shortValue(out, zone.width());
            shortValue(out, zone.height());
            varint(out, zone.lines().size());
            zone.lines().forEach(line -> string(out, line));
        }
        varint(out, set.hiddenSlots().size());
        set.hiddenSlots().forEach(slot -> varint(out, slot));
        return out.toByteArray();
    }

    /** Клик из мода; испорченный пакет — {@link IllegalArgumentException}. */
    @NotNull
    public static ZoneClick click(@NotNull byte[] data) {
        ByteBuffer in = ByteBuffer.wrap(Objects.requireNonNull(data, "data"));
        try {
            int seq = readVarint(in);
            String id = readString(in, ScreenZone.MAX_ID_LENGTH);
            int button = in.get();
            boolean shift = in.get() != 0;
            if (in.hasRemaining()) throw new IllegalArgumentException("лишние байты в клике");
            return new ZoneClick(seq, id, button, shift);
        } catch (BufferUnderflowException e) {
            throw new IllegalArgumentException("клик обрезан", e);
        }
    }

    /** Версия протокола из приветствия мода. */
    public static int hello(@NotNull byte[] data) {
        ByteBuffer in = ByteBuffer.wrap(Objects.requireNonNull(data, "data"));
        try {
            return readVarint(in);
        } catch (BufferUnderflowException e) {
            throw new IllegalArgumentException("приветствие обрезано", e);
        }
    }

    /** Приветствие мода — для тестов и для мода той же версии. */
    @NotNull
    public static byte[] helloBytes(int protocol) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        varint(out, protocol);
        return out.toByteArray();
    }

    /** Клик так, как его пишет мод, — для тестов. */
    @NotNull
    public static byte[] clickBytes(@NotNull ZoneClick click) {
        Objects.requireNonNull(click, "click");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        varint(out, click.seq());
        string(out, click.zoneId());
        out.write(click.button());
        out.write(click.shift() ? 1 : 0);
        return out.toByteArray();
    }

    private static void varint(ByteArrayOutputStream out, int value) {
        int v = value;
        while ((v & ~0x7F) != 0) {
            out.write((v & 0x7F) | 0x80);
            v >>>= 7;
        }
        out.write(v);
    }

    private static void shortValue(ByteArrayOutputStream out, int value) {
        if (value < Short.MIN_VALUE || value > Short.MAX_VALUE) throw new IllegalArgumentException("не short: " + value);
        out.write((value >> 8) & 0xFF);
        out.write(value & 0xFF);
    }

    private static void string(ByteArrayOutputStream out, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_STRING_BYTES) throw new IllegalArgumentException("слишком длинная строка");
        varint(out, bytes.length);
        out.writeBytes(bytes);
    }

    private static int readVarint(ByteBuffer in) {
        int value = 0;
        for (int shift = 0; shift < 35; shift += 7) {
            byte b = in.get();
            value |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) return value;
        }
        throw new IllegalArgumentException("varint длиннее 5 байт");
    }

    private static String readString(ByteBuffer in, int maxChars) {
        int length = readVarint(in);
        if (length < 0 || length > maxChars * 4) throw new IllegalArgumentException("строка длиной " + length);
        byte[] bytes = new byte[length];
        in.get(bytes);
        String value = new String(bytes, StandardCharsets.UTF_8);
        if (value.length() > maxChars) throw new IllegalArgumentException("строка длиннее " + maxChars);
        return value;
    }
}
