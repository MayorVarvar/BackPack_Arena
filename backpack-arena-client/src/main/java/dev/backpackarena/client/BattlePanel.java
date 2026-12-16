package dev.backpackarena.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

final class BattlePanel {
    static final int INK = 0xFFFFF1D9, GOLD = 0xFFF3CF83, MUTED = 0xFFD2C2A8;
    static final int ALLY = 0xFFA1D3AF, FOE = 0xFFF2AE9A;
    private static final ResourceLocation WOOD = ResourceLocation.withDefaultNamespace("textures/block/dark_oak_planks.png");

    private BattlePanel() {}

    static void frame(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF21180F);
        g.fill(x, y, x + w, y + h, 0xFF977448);
        for (int dy = 1; dy < h - 1; dy += 32) {
            for (int dx = 1; dx < w - 1; dx += 32) {
                int tw = Math.min(32, w - 1 - dx), th = Math.min(32, h - 1 - dy);
                g.blit(RenderType::guiTextured, WOOD, x + dx, y + dy, 0, 0, tw, th, 32, 32);
            }
        }
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xBC201911);
    }

    static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) return text;
        int suffix = font.width("…");
        return width < suffix ? "" : font.plainSubstrByWidth(text, width - suffix) + "…";
    }

    static void icon(GuiGraphics g, String name, int x, int y, int size) {
        ResourceLocation id = ResourceLocation.tryParse("backpackarena:textures/item/tile_" + name + ".png");
        if (id != null) drawIcon(g, id, x, y, size);
    }

    static void drawIcon(GuiGraphics g, ResourceLocation id, int x, int y, int size) {
        int side = Math.max(1, Math.round(size * .75f));
        int inset = (size - side) / 2;
        g.blit(RenderType::guiTextured, id, x + inset, y + inset, 0, 0, side, side, side, side);
    }
}
