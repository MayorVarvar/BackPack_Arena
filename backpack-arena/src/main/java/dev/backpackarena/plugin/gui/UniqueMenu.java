package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.economy.EconomyConfig;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.progression.ProgressionConfig;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * Выбор уникального предмета (раунд unique-round): 2 карточки, один платный реролл,
 * кнопка «Взять предмет». Закрыть без выбора нельзя — меню откроется снова.
 */
public final class UniqueMenu extends Menu {

    // фон — unique_screen() в tools/gui_bg.py: полоса и золото, две карточки (21, 23), «Обновить», «Взять»
    private static final int[] HEADER = {0, 1, 2, 3, 4, 5, 6, 7};
    private static final int GOLD = 8;
    private static final int[] CHOICES = {20, 22, 24};
    private static final int[] REROLL = {37, 38, 39};
    private static final int[] CONFIRM = {41, 42, 43};

    private final BackpackArenaPlugin plugin;
    private final PlayerSession session;
    private int selected;

    public UniqueMenu(BackpackArenaPlugin plugin, Player viewer, PlayerSession session) {
        super(viewer, 6, Component.text("Выберите уникальный предмет", Palette.GOLD), GuiTheme.UNIQUE);
        this.plugin = plugin;
        this.session = session;
    }

    /** Карточки по центру строки: 2 предмета (economy.yml unique-choices) — через одну клетку. */
    private int[] slots(int n) {
        return n == 2 ? new int[]{21, 23} : CHOICES;
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        boolean themed = GuiTheme.themed(viewer);
        RunState run = session.run();
        EconomyConfig eco = run.content().economy();
        ProgressionConfig.Upgrades upgrades = run.content().progression().upgrades();
        Palette.fill(inv, Palette.PANEL);

        // надпись «Уникальный предмет» рисует фон
        Tiles.tile(inv, themed, ItemRenderer.button(Material.NETHER_STAR, "УНИКАЛЬНЫЙ ПРЕДМЕТ", Palette.GOLD,
                "Раунд " + run.round() + " · особое событие",
                "Выберите один предмет — он попадёт в хранилище.",
                "В магазине уникальные предметы не продаются."), HEADER);
        ItemStack gold = ItemRenderer.button("tile_shop", Material.GOLD_INGOT, run.gold() + " золота", Palette.GOLD);
        gold.setAmount(Math.max(1, Math.min(99, run.gold())));
        inv.setItem(GOLD, gold);

        List<ItemDef> choices = run.uniqueChoices();
        if (selected >= choices.size()) {
            selected = 0;
        }
        int[] slots = slots(choices.size());
        for (int i = 0; i < choices.size() && i < slots.length; i++) {
            ItemDef def = choices.get(i);
            int level = run.loadout().itemLevel(def.id());
            List<String> hints = new ArrayList<>();
            if (level > 1) {
                hints.add("Ваш уровень предмета: " + level);
            }
            hints.add(i == selected ? "Выбрано" : "ЛКМ — выбрать");
            inv.setItem(slots[i], ItemRenderer.item(def.atLevel(level, upgrades.bonusPerLevel()), null, -1,
                    false, hints));
        }
        if (selected < choices.size()) {
            inv.setItem(slots[selected] + 9, ItemRenderer.button("tile_check", Material.YELLOW_STAINED_GLASS_PANE,
                    "Выбрано", Palette.GOLD, choices.get(selected).name()));
        }

        Tiles.cell(inv, themed, run.uniqueRerolled() ? "tile_check" : "tile_reroll", run.uniqueRerolled()
                ? ItemRenderer.button(Material.GRAY_DYE, "ВЫБОР УЖЕ ОБНОВЛЁН", Palette.MUTED, "Обновить можно один раз")
                : ItemRenderer.button(Material.SUNFLOWER, "ОБНОВИТЬ ВЫБОР · " + eco.uniqueRerollCost() + " ЗОЛ.",
                Palette.TEXT, "Один раз за матч: другие уникальные предметы"), REROLL);
        if (selected < choices.size()) {
            // надпись «Взять» рисует фон
            Tiles.tile(inv, themed, ItemRenderer.button(Material.GOLD_BLOCK, "ВЗЯТЬ ПРЕДМЕТ", Palette.GOLD,
                    choices.get(selected).name()), CONFIRM);
        }
        Controls.render(viewer, session);
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        List<ItemDef> choices = session.run().uniqueChoices();
        if (BigTiles.in(slot, CONFIRM) && selected < choices.size()) {
            plugin.matches().choices().unique(viewer, session, selected);
            return;
        }
        if (BigTiles.in(slot, REROLL)) {
            plugin.matches().choices().rerollUniques(viewer, session);
            selected = 0;
            render();
            return;
        }
        int[] slots = slots(choices.size());
        for (int i = 0; i < choices.size() && i < slots.length; i++) {
            if (slots[i] == slot) {
                selected = i;
                viewer.playSound(viewer.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.2f);
                render();
                return;
            }
        }
    }

    @Override
    public void onClose() {
        if (!session.run().uniqueChoices().isEmpty()) {
            plugin.matches().menus().openShop(viewer);
        }
    }
}
