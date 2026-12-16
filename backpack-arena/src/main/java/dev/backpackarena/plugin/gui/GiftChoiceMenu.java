package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.model.GiftDef;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;

/**
 * Выбор дара сезона в начале матча: три карточки (уровень звёздами, что дар делает сейчас и на
 * следующем уровне), отметка выбранного, «Взять дар». Уровни растут за жетоны испытаний сезона
 * (меню «Дары»). Закрыть без выбора нельзя — меню откроется снова.
 * Фон — gift_choice_screen() в tools/gui_bg.py.
 */
public final class GiftChoiceMenu extends Menu {

    private static final int[] HEADER = {0, 1, 2, 3, 4, 5, 6, 7, 8};
    private static final int[] CHOICES = {20, 22, 24};
    private static final int[] INFO = {36, 37, 38};
    private static final int[] CONFIRM = {42, 43, 44};

    private final BackpackArenaPlugin plugin;
    private final PlayerSession session;
    private int selected;

    public GiftChoiceMenu(BackpackArenaPlugin plugin, Player viewer, PlayerSession session) {
        super(viewer, 6, Component.text("Выберите дар сезона", Palette.GOLD), GuiTheme.GIFT_CHOICE);
        this.plugin = plugin;
        this.session = session;
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        boolean themed = GuiTheme.themed(viewer);
        RunState run = session.run();
        Palette.fill(inv, Palette.PANEL);

        // надпись «Дар сезона» рисует фон
        Tiles.tile(inv, themed, ItemRenderer.button(Material.CHEST, "ДАР СЕЗОНА", Palette.GOLD,
                "Выберите один дар — он действует весь матч:",
                "в магазине каждый раунд или в каждом бою.",
                "Уровни даров растут за жетоны испытаний сезона."), HEADER);

        List<GiftDef> choices = run.giftChoices();
        for (int i = 0; i < choices.size() && i < CHOICES.length; i++) {
            GiftDef g = choices.get(i);
            boolean sel = i == selected;
            inv.setItem(CHOICES[i], ItemCards.gift(g, run.loadout().giftLevel(g.id()), sel,
                    sel ? "Выбрано" : "ЛКМ — выбрать"));
        }
        if (selected < choices.size()) {
            GiftDef g = choices.get(selected);
            inv.setItem(CHOICES[selected] + 9, ItemRenderer.button("tile_check", Material.LIME_STAINED_GLASS_PANE,
                    "Выбрано", Palette.GOLD, g.name()));
            // надпись «Взять» рисует фон
            Tiles.tile(inv, themed, ItemRenderer.button(Material.GOLD_BLOCK, "ВЗЯТЬ ДАР", Palette.GOLD,
                    g.name() + " · уровень " + Math.min(g.maxLevel(), run.loadout().giftLevel(g.id()))), CONFIRM);
        }
        Tiles.tile(inv, themed, ItemRenderer.button("gift_token", Material.SUNFLOWER, "Жетоны даров", Palette.GOLD,
                "Испытания сезона дают жетоны:",
                "1 жетон — дар на уровень выше.",
                "Главное меню → События → Дары."), INFO);
        Controls.render(viewer, session);
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        List<GiftDef> choices = session.run().giftChoices();
        if (BigTiles.in(slot, CONFIRM) && selected < choices.size()) {
            plugin.matches().choices().gift(viewer, session, selected);
            return;
        }
        for (int i = 0; i < choices.size() && i < CHOICES.length; i++) {
            if (CHOICES[i] == slot) {
                selected = i;
                viewer.playSound(viewer.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.2f);
                render();
                return;
            }
        }
    }

    @Override
    public void onClose() {
        if (!session.run().giftChoices().isEmpty()) {
            plugin.matches().menus().openShop(viewer);
        }
    }
}
