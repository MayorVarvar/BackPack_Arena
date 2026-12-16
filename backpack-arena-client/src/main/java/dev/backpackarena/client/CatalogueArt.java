package dev.backpackarena.client;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

final class CatalogueArt {
    static final int EDGE = 0xFF746958, GOLD = 0xFFD5BA86, INK = 0xFFE8E0D0, MUTED = 0xFFC5BDAD;
    static final int DEEP = 0xFF211D19, CARD = 0xFF393126, SELECTED = 0xFF304741, MINT = 0xFFB8D7C1;
    private static final ResourceLocation CAMP = ResourceLocation.parse("backpackarena_client:textures/gui/lobby/lobby-camp.png");
    private CatalogueArt() {}

    record Rect(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        boolean has(double mx, double my) { return mx >= x && mx < right() && my >= y && my < bottom(); }
    }

    static void scene(GuiGraphics g, int width, int height, String key) {
        ResourceLocation tex = switch (key) {
            case "" -> CAMP;
            case "market" -> ResourceLocation.parse("backpackarena_client:textures/gui/arena_surround.png");
            default -> ResourceLocation.parse("backpackarena_client:textures/gui/sections/" + key + ".png");
        };
        double cover = Math.max(width / 1280.0, height / 720.0);
        int w = (int)Math.ceil(1280 * cover), h = (int)Math.ceil(720 * cover);
        g.blit(RenderType::guiTextured, tex, (width - w)/2, (height - h)/2, 0, 0, w, h, 1280, 720, 1280, 720);
        g.fill(0, 0, width, height, 0x710D1112);
    }

    static void box(GuiGraphics g, Rect r, int border, int fill) {
        g.fill(r.x, r.y, r.right(), r.bottom(), border);
        g.fill(r.x + 1, r.y + 1, r.right() - 1, r.bottom() - 1, fill);
    }

    static String fit(Font font, String text, int pixels) {
        if (font.width(text) <= pixels) return text;
        if (pixels < font.width("…")) return "";
        return font.plainSubstrByWidth(text, pixels - font.width("…")).stripTrailing() + "…";
    }

    static void icon(GuiGraphics g, ItemStack stack, int x, int y, int size) {
        if (stack.isEmpty()) return;
        g.enableScissor(x, y, x + size, y + size);
        g.pose().pushPose();
        int side = Math.max(1, Math.round(size * .75f));
        g.pose().translate(x + (size - side) / 2f, y + (size - side) / 2f, 0);
        float scale = side / 16f;
        g.pose().scale(scale, scale, 1f);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
        g.disableScissor();
    }

    static List<FormattedCharSequence> wrap(Font font, String value, int width) {
        return font.split(Component.literal(value), Math.max(1, width));
    }
}

