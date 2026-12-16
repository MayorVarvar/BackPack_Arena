package dev.backpackarena.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.Slot;

/** Постоянные подписи плиток ProfileMenu. Координаты отсчитываются от сетки контейнера. */
public final class ProfileCaptions {
    private record Tile(int first, int width, String label) {}

    private static final Tile[] TILES = {
            new Tile(0, 1, "Игрок"), new Tile(1, 3, "Кошелёк"), new Tile(4, 2, "Уровень"),
            new Tile(6, 1, "Арены"), new Tile(7, 2, "Награды"),
            new Tile(9, 1, "Итоги"), new Tile(10, 2, "Матчи"), new Tile(12, 2, "Бои"),
            new Tile(14, 2, "% побед"), new Tile(16, 2, "Без потерь"),
            new Tile(19, 4, "Победы"), new Tile(23, 4, "Поражения"),
            new Tile(27, 1, "Герои"), new Tile(28, 2, "Открыто"), new Tile(30, 2, "Уровни"),
            new Tile(32, 4, "Лучший герой"), new Tile(36, 3, "История матчей"),
            new Tile(39, 3, "Достижения"), new Tile(42, 3, "Сборки"),
            new Tile(45, 2, "Магазин"), new Tile(47, 2, "Коллекции"), new Tile(49, 1, "Домой"),
            new Tile(50, 2, "Профиль"), new Tile(52, 2, "События")
    };

    private ProfileCaptions() {}

    public static void positionIcon(GuiGraphics graphics, Slot slot) {
        // Уменьшаем вокруг центра ячейки и освобождаем нижнюю полосу для текста.
        graphics.pose().translate(slot.x + 8, slot.y + 5, 0);
        graphics.pose().scale(0.65f, 0.65f, 1);
        graphics.pose().translate(-slot.x - 8, -slot.y - 8, 0);
    }

    public static void draw(GuiGraphics graphics) {
        Minecraft game = Minecraft.getInstance();
        Font font = game.font;
        double guiScale = game.getWindow().getGuiScale();
        for (Tile tile : TILES) {
            int x = 7 + tile.first % 9 * 18;
            int y = 17 + tile.first / 9 * 18;
            int width = tile.width * 18;
            int textWidth = font.width(tile.label);
            // Целочисленный размер экранного пикселя оставляет кириллицу резкой.
            double fit = Math.min(0.7, (width - 1.0) / textWidth);
            float scale = (float) (Math.max(1, Math.floor(guiScale * fit)) / guiScale);
            if (textWidth * scale > width - 1) scale = (width - 1f) / textWidth;
            graphics.fill(x + 1, y + 10, x + width - 1, y + 17, 0xD91B1411);
            graphics.pose().pushPose();
            graphics.pose().translate(x + width / 2f, y + 13.5f - 4 * scale, 0);
            graphics.pose().scale(scale, scale, 1);
            graphics.drawString(font, tile.label, -textWidth / 2, 0, 0xFFFFECCB, false);
            graphics.pose().popPose();
        }
    }
}
