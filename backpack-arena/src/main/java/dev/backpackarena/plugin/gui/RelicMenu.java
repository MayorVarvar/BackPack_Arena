package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.economy.EconomyConfig;
import dev.backpackarena.core.model.RelicDef;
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

/**
 * Выбор реликвии (экран «5 · Выбор реликвии»): 3 карточки, отметка выбранной,
 * «Ваши реликвии», кнопка «Взять реликвию» и ряд со всеми реликвиями режима.
 * Закрыть без выбора нельзя — меню откроется снова.
 */
public final class RelicMenu extends Menu {

    // фон — relic_screen() в tools/gui_bg.py: полоса, три карточки, ваши реликвии, «Взять», все реликвии
    private static final int[] HEADER = {0, 1, 2, 3, 4, 5, 6, 7, 8};
    private static final int[] CHOICES = {20, 22, 24};
    private static final int OWNED_LABEL = 36;
    private static final int OWNED_FIRST = 37;
    private static final int[] CONFIRM = {42, 43, 44};
    private static final int ALL_LABEL = 45;
    private static final int ALL_FIRST = 46;

    private final BackpackArenaPlugin plugin;
    private final PlayerSession session;
    private int selected;

    public RelicMenu(BackpackArenaPlugin plugin, Player viewer, PlayerSession session) {
        super(viewer, 6, Component.text("Выберите реликвию", Palette.CYAN), GuiTheme.RELIC);
        this.plugin = plugin;
        this.session = session;
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        boolean themed = GuiTheme.themed(viewer);
        RunState run = session.run();
        EconomyConfig eco = run.content().economy();
        Palette.fill(inv, Palette.PANEL);

        // надпись «Реликвия» рисует фон
        Tiles.tile(inv, themed, ItemRenderer.button(Material.NETHER_STAR, "ВЫБЕРИТЕ РЕЛИКВИЮ", Palette.CYAN,
                "Раунд " + run.round() + " · особое событие",
                "Пассивный бонус на весь матч. Можно держать до " + eco.maxRelics() + " реликвий —",
                "место в рюкзаке они не занимают."), HEADER);

        List<RelicDef> choices = session.relicChoices();
        for (int i = 0; i < choices.size() && i < CHOICES.length; i++) {
            boolean sel = i == selected;
            inv.setItem(CHOICES[i], ItemCards.relic(choices.get(i), sel, sel ? "Выбрано" : "ЛКМ — выбрать"));
        }
        if (selected < choices.size()) {
            inv.setItem(CHOICES[selected] + 9, ItemRenderer.button("tile_check", Material.CYAN_STAINED_GLASS_PANE,
                    "Выбрано", Palette.CYAN, choices.get(selected).name()));
        }

        inv.setItem(OWNED_LABEL, ItemRenderer.button("tile_artifacts", Material.ITEM_FRAME, "Ваши реликвии", Palette.MUTED,
                run.relics().size() + " из " + eco.maxRelics()));
        for (int i = 0; i < eco.maxRelics() && i < 4; i++) {
            inv.setItem(OWNED_FIRST + i, i < run.relics().size()
                    ? ItemCards.relic(run.relics().get(i), false, null)
                    : Palette.pane(Palette.SLOT));
        }
        if (selected < choices.size()) {
            // надпись «Взять» рисует фон
            Tiles.tile(inv, themed, ItemRenderer.button(Material.GOLD_BLOCK, "ВЗЯТЬ РЕЛИКВИЮ", Palette.GOLD,
                    choices.get(selected).name() + " — " + choices.get(selected).description()), CONFIRM);
        }

        // только реликвии, которые могут выпасть этому герою: сначала его собственные, потом общие
        List<RelicDef> all = new ArrayList<>();
        for (RelicDef r : run.content().relics().values()) {
            if (r.availableFor(run.hero().id())) {
                all.add(r.hero() != null ? 0 : all.size(), r);
            }
        }
        inv.setItem(ALL_LABEL, ItemRenderer.button("tile_collections", Material.BOOK,
                "РЕЛИКВИИ ГЕРОЯ: " + all.size(), Palette.MUTED,
                "Общие и реликвии героя " + run.hero().name() + ".", "Реликвии других героев не выпадают."));
        for (int i = 0; i < all.size() && ALL_FIRST + i < 54; i++) {
            inv.setItem(ALL_FIRST + i, ItemCards.relic(all.get(i), false, null));
        }
        Controls.render(viewer, session);
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        List<RelicDef> choices = session.relicChoices();
        if (BigTiles.in(slot, CONFIRM) && selected < choices.size()) {
            plugin.matches().choices().relic(viewer, session, choices.get(selected));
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
        if (!session.relicChoices().isEmpty()) {
            plugin.matches().menus().openShop(viewer);
        }
    }
}
