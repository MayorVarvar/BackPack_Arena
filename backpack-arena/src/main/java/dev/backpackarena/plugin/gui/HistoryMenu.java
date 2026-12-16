package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.match.Match;
import dev.backpackarena.plugin.storage.Database;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;

/** История матчей: последние 27, новые первыми; герой, режим, счёт и итог. */
public final class HistoryMenu extends Menu {

    private static final int FIRST = 9;
    private static final int SLOTS = 27;
    private static final int[] BACK = {45, 46};

    private final BackpackArenaPlugin plugin;
    private final List<Database.MatchRow> history;

    public HistoryMenu(BackpackArenaPlugin plugin, Player viewer, List<Database.MatchRow> history) {
        super(viewer, 6, Component.text("История матчей · " + history.size(), Palette.GOLD), GuiTheme.HISTORY);
        this.plugin = plugin;
        this.history = history;
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        Palette.fill(inv, Palette.PANEL);
        for (int i = FIRST; i < FIRST + SLOTS; i++) {
            inv.setItem(i, Palette.pane(Palette.SLOT));
        }
        SimpleDateFormat date = new SimpleDateFormat("dd.MM HH:mm", Locale.ROOT);
        int toFinish = plugin.content().economy().winsToFinish();
        for (int i = 0; i < history.size() && i < SLOTS; i++) {
            Database.MatchRow row = history.get(i);
            HeroDef hero = plugin.content().hero(row.hero());
            String mode = switch (row.mode()) {
                case "DUEL" -> Match.Mode.DUEL.displayName();
                case "UNRANKED" -> Match.Mode.UNRANKED.displayName();
                default -> "Тренировка с ботом";
            };
            inv.setItem(FIRST + i, ItemRenderer.button(
                    hero != null ? "hero_" + hero.id() : null,
                    hero != null ? ItemRenderer.material(hero.material()) : Material.PAPER,
                    date.format(new Date(row.finishedAt())) + " · " + mode, Palette.TEXT,
                    "Герой: " + (hero != null ? hero.name() : row.hero()),
                    "Счёт " + row.wins() + " — " + row.losses(),
                    row.wins() >= toFinish ? "Забег пройден" : "Поражение"));
        }
        BigTiles.wide(inv, GuiTheme.themed(viewer), ItemRenderer.button(Material.ARROW, "← Профиль", Palette.TEXT,
                history.isEmpty() ? "Пока пусто — сыграйте тренировку" : "Показано " + Math.min(SLOTS, history.size())
                        + " из " + history.size()), BACK);
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (BigTiles.in(slot, BACK)) {
            ProfileMenu.open(plugin, viewer);
        }
    }
}
