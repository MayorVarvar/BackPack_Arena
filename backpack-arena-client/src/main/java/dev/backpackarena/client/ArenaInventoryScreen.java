package dev.backpackarena.client;

import dev.backpackarena.client.net.LobbyPackets;
import dev.backpackarena.lobby.LobbyAction;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;

/** Личный инвентарь. Все клики, переносы, крафт и закрытие обрабатывает стандартный InventoryMenu. */
public final class ArenaInventoryScreen extends AbstractContainerScreen<InventoryMenu> {
    private static final ResourceLocation PANEL = texture("inventory/panel");
    private static final ResourceLocation CAMP = texture("lobby/lobby-camp");
    private static final ResourceLocation BAG = texture("lobby/great_backpack");
    private static final ResourceLocation FIRE = texture("lobby/campfire");
    private static final ResourceLocation HEART = texture("lobby/ui_heart");
    private static final ResourceLocation ARMOR = texture("lobby/reinforced_shield");
    private static final ResourceLocation CRAFT = texture("lobby/ui_craft");
    private static final int CREAM = 0xFFFFF1D9, GOLD = 0xFFFFD68A, TEAL = 0xFF91E5C7;
    private static final String[] EMPTY = {
            "Результат крафта", "Крафт", "Крафт", "Крафт", "Крафт",
            "Шлем", "Нагрудник", "Поножи", "Ботинки"
    };

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath("backpackarena_client", "textures/gui/" + name + ".png");
    }

    public ArenaInventoryScreen(Player player) {
        super(player.inventoryMenu, player.getInventory(), Component.literal("Инвентарь"));
        imageWidth = InventoryLayout.WIDTH;
        imageHeight = InventoryLayout.HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(new Action(268, 10, 68, 17, "Лагерь", FIRE, button -> {
            onClose();
            LobbyPackets.send(0, LobbyAction.OPEN);
        }));
        addRenderableWidget(new Action(341, 10, 19, 17, "×", null, button -> onClose()))
                .setTooltip(Tooltip.create(Component.literal("Закрыть")));
        addRenderableWidget(new Action(251, 189, 101, 17, "Обычный вид", null, button -> {
            if (menu.getCarried().isEmpty()) minecraft.setScreen(new InventoryScreen(minecraft.player));
        })).setTooltip(Tooltip.create(Component.literal("Инвентарь Minecraft и книга рецептов")));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float tick) {
        double scale = Math.max(width / 1536.0, height / 1024.0);
        int w = (int) Math.ceil(1536 * scale), h = (int) Math.ceil(1024 * scale);
        g.blit(RenderType::guiTextured, CAMP, (width-w)/2, (height-h)/2, 0, 0, w, h, 1536, 1024, 1536, 1024);
        g.fill(0, 0, width, height, 0x9E0B1018);
        renderBg(g, tick, mx, my);
    }

    @Override
    protected void renderBg(GuiGraphics g, float tick, int mx, int my) {
        int x = leftPos, y = topPos;
        var player = minecraft.player;
        g.fill(x + 4, y + 6, x + imageWidth - 4, y + imageHeight + 4, 0x860B090D);
        int w = imageWidth * 2, h = imageHeight * 2;
        g.blit(RenderType::guiTextured, PANEL, x, y, 0, 0, imageWidth, imageHeight, w, h, w, h);
        icon(g, BAG, x + 12, y + 6, 25);
        g.pose().pushPose();
        g.pose().translate(x + 41, y + 13, 0);
        g.pose().scale(1.45f, 1.45f, 1);
        g.drawString(font, title, 0, 0, GOLD);
        g.pose().popPose();
        g.drawCenteredString(font, BattlePanel.fit(font, player.getName().getString(), 88), x + 68, y + 41, CREAM);
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, x + 35, y + 54, x + 101, y + 156,
                44, .0625F, x + 68 + Math.clamp((mx - x - 68) * .35f, -23, 23),
                y + 105 + Math.clamp((my - y - 105) * .24f, -12, 12), player);

        meter(g, HEART, "Здоровье", 170, (int) Math.ceil(player.getHealth()),
                (int) Math.ceil(player.getMaxHealth()), 0xFFE46057);
        meter(g, ARMOR, "Броня", 191, player.getArmorValue(), 20, 0xFF67C9D3);

        g.drawString(font, "Предметы", x + 140, y + 42, CREAM);
        int occupied = 0;
        for (int i = InventoryLayout.FIRST_ITEM; i < InventoryLayout.FIRST_HOTBAR; i++) {
            if (menu.getSlot(i).hasItem()) occupied++;
        }
        String count = occupied + " / 27";
        g.drawString(font, count, x + 352 - font.width(count), y + 42, TEAL);
        g.drawString(font, "Быстрый доступ", x + 140, y + 126, GOLD);
        int selected = player.getInventory().selected;
        if (selected >= 0 && selected < 9) {
            var p = InventoryLayout.slot(InventoryLayout.FIRST_HOTBAR + selected);
            g.renderOutline(x + p.x() - 3, y + p.y() - 3, 22, 22, 0xFFFFD573);
            g.fill(x + p.x() + 5, y + p.y() + 18, x + p.x() + 11, y + p.y() + 20, GOLD);
        }
        icon(g, CRAFT, x + 253, y + 167, 19);
        g.drawString(font, "Крафт  2 × 2", x + 278, y + 173, GOLD);
    }

    private void meter(GuiGraphics g, ResourceLocation icon, String name, int row, int value, int max, int color) {
        int x = leftPos + 34, y = topPos + row;
        icon(g, icon, x - 19, y - 2, 16);
        String label = value + "/" + max;
        g.drawString(font, BattlePanel.fit(font, name, 80 - font.width(label)), x, y, CREAM);
        g.drawString(font, label, leftPos + 119 - font.width(label), y, GOLD);
        g.fill(x, y + 10, x + 85, y + 15, 0xFF140F15);
        g.fill(x + 1, y + 11, x + 84, y + 14, 0xFF543632);
        int amount = Math.clamp(Math.round(83f * value / Math.max(1, max)), 0, 83);
        g.fill(x + 1, y + 11, x + 1 + amount, y + 14, color);
        g.fill(x + 1, y + 11, x + 1 + amount, y + 12, 0x55FFFFFF);
    }

    private static void icon(GuiGraphics g, ResourceLocation resource, int x, int y, int size) {
        g.blit(RenderType::guiTextured, resource, x, y, 0, 0, size, size, 64, 64, 64, 64);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        // Заголовки уже нарисованы на фоне. Курсор Minecraft должен оставаться поверх них.
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float tick) {
        super.render(g, mx, my, tick);
        renderTooltip(g, mx, my);
        if (hoveredSlot == null || hoveredSlot.hasItem() || !menu.getCarried().isEmpty()) return;
        int id = hoveredSlot.index;
        String tip = id >= 0 && id < EMPTY.length ? EMPTY[id] : id == InventoryLayout.OFFHAND ? "Вторая рука" : null;
        if (tip != null) g.renderTooltip(font, Component.literal(tip), mx, my);
    }

    private final class Action extends Button {
        private final ResourceLocation image;

        Action(int x, int y, int w, int h, String label, ResourceLocation icon, OnPress press) {
            super(leftPos + x, topPos + y, w, h, Component.literal(label), press, DEFAULT_NARRATION);
            image = icon;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float tick) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean focus = isHoveredOrFocused();
            boolean close = w < 20;
            g.fill(x-1, y-1, x+w+1, y+h+1, 0xFF1F1111);
            g.fillGradient(x, y, x + w, y + h, close ? 0xFF993F2C : image != null ? 0xFF357263 : 0xFF785036,
                    close ? 0xFF57221C : image != null ? 0xFF183D3B : 0xFF42291D);
            g.renderOutline(x, y, w, h, focus ? CREAM : 0xFFBA8855);
            if (focus) g.fill(x+1, y+1, x+w-1, y+h-1, 0x27FFF4C8);
            if (image != null) icon(g, image, x + 5, y, 16);
            g.drawCenteredString(font, getMessage(), x + w/2 + (image == null ? 0 : 8), y + 5, focus ? GOLD : CREAM);
        }
    }
}
