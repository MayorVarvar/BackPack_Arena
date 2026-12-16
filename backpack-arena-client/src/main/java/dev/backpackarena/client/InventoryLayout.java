package dev.backpackarena.client;

/** Координаты содержимого слотов InventoryMenu в пикселях GUI. Номера слотов остаются серверными. */
public final class InventoryLayout {
    public static final int WIDTH = 372, HEIGHT = 224;
    public static final int SLOT_COUNT = 46;
    public static final int FIRST_ITEM = 9, FIRST_HOTBAR = 36, OFFHAND = 45;

    public record Point(int x, int y) {}

    private static final Point[] POINTS = new Point[SLOT_COUNT];

    static {
        POINTS[0] = new Point(213, 181);
        for (int i = 0; i < 4; i++) {
            POINTS[1 + i] = new Point(142 + i % 2 * 22, 170 + i / 2 * 22);
            POINTS[5 + i] = new Point(18, 63 + i * 24);
        }
        for (int i = 0; i < 36; i++) {
            POINTS[FIRST_ITEM + i] = new Point(142 + i % 9 * 24, i < 27 ? 56 + i / 9 * 23 : 139);
        }
        POINTS[OFFHAND] = new Point(102, 135);
    }

    private InventoryLayout() {}

    public static Point slot(int index) {
        return index >= 0 && index < SLOT_COUNT ? POINTS[index] : null;
    }
}
