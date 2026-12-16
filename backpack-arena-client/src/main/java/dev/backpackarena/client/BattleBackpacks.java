package dev.backpackarena.client;

import dev.backpackarena.results.BattleHudState;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

final class BattleBackpacks {
    private record Icon(ResourceLocation texture, ItemStack fallback) {}
    private static final Map<String, Icon> icons = new HashMap<>();

    private BattleBackpacks() {}

    static void clear() { icons.clear(); }

    record Layout(int cell, int height, List<FormattedCharSequence> leftCaption,
                  List<FormattedCharSequence> rightCaption) {}

    static Layout layout(Font font, BattleHudState state, int width) {
        if (state.left().backpack() == null || state.right().backpack() == null) return null;
        int cell = Math.min(12, (width - 18) / 18);
        if (cell < 3) return null;
        var left = font.split(Component.literal(state.left().backpack().caption()), cell * 9);
        var right = font.split(Component.literal(state.right().backpack().caption()), cell * 9);
        // Две строки остаются под сеткой даже между срабатываниями, чтобы рюкзаки не прыгали.
        int rows = Math.max(2, Math.max(left.size(), right.size()));
        return new Layout(cell, 6 * cell + 18 + rows * font.lineHeight, left, right);
    }

    static void render(GuiGraphics g, Font font, BattleHudState state, Layout layout, int left, int width, int bottom) {
        if (layout == null) return;
        int cell = layout.cell();
        int panel = cell * 9 + 6;
        int x = left + (width - panel * 2 - 4) / 2;
        int y = bottom - layout.height();
        draw(g, font, state.left().backpack(), "Ваш рюкзак", BattlePanel.ALLY, x, y, layout, layout.leftCaption());
        draw(g, font, state.right().backpack(), "Соперник", BattlePanel.FOE, x + panel + 4, y, layout, layout.rightCaption());
    }

    private static void draw(GuiGraphics g, Font f, BattleHudState.Backpack bag, String title, int accent,
                             int x, int y, Layout layout, List<FormattedCharSequence> caption) {
        int cell = layout.cell();
        int width = 9 * cell;
        BattlePanel.frame(g, x, y, width + 6, layout.height());
        g.drawString(f, BattlePanel.fit(f, title, width), x + 3, y + 3, accent);
        x += 3;
        y += 14;
        g.fill(x, y, x + width, y + 6 * cell, 0xFF1E1A17);
        for (int slot : bag.cells()) fillCell(g, x, y, slot, cell, 0xFF634A33);
        for (var item : bag.items()) {
            if (item.cells().isEmpty()) continue;
            int color = switch (item.signal()) {
                case "failed" -> 0xFFB05E59;
                case "crit" -> 0xFFEAB748;
                case "support" -> 0xFF75B68C;
                case "active" -> 0xFF69A7C1;
                default -> 0xFF896C4A;
            };
            for (int slot : item.cells()) fillCell(g, x, y, slot, cell, color);
            int slot = item.cells().getFirst();
            Icon icon = icons.computeIfAbsent(item.icon(), unused -> load(item));
            int ix = x + slot % 9 * cell, iy = y + slot / 9 * cell;
            if (icon.texture() != null) {
                g.blit(RenderType::guiTextured, icon.texture(), ix, iy, 0, 0, cell, cell, cell, cell);
            } else {
                g.pose().pushPose();
                g.pose().translate(ix, iy, 0);
                g.pose().scale(cell / 16f, cell / 16f, 1);
                g.renderItem(icon.fallback(), 0, 0);
                g.pose().popPose();
            }
        }
        int captionY = y + 6 * cell + 1;
        for (var line : caption) {
            g.drawString(f, line, x, captionY, BattlePanel.INK);
            captionY += f.lineHeight;
        }
    }

    private static void fillCell(GuiGraphics g, int x, int y, int slot, int cell, int color) {
        if (slot < 0 || slot >= 54) return;
        int left = x + slot % 9 * cell, top = y + slot / 9 * cell;
        g.fill(left, top, left + cell - 1, top + cell - 1, color);
    }

    private static Icon load(BattleHudState.Item item) {
        ResourceLocation texture = ResourceLocation.tryParse("backpackarena:textures/item/" + item.icon() + ".png");
        if (texture != null && Minecraft.getInstance().getResourceManager().getResource(texture).isPresent()) {
            return new Icon(texture, ItemStack.EMPTY);
        }
        ResourceLocation material = ResourceLocation.tryParse(item.material().toLowerCase(Locale.ROOT));
        return new Icon(null, material == null ? ItemStack.EMPTY
                : BuiltInRegistries.ITEM.getValue(material).getDefaultInstance());
    }
}
