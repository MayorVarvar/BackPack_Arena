package dev.backpackarena.plugin.gui;

import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.match.Match;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

/** «Играть»: тренировка, дуэль (или выход из очереди), обучение, просмотр боёв. */
public final class PlayMenu extends Menu {

    private static final int BACK = 45;

    private final BackpackArenaPlugin plugin;
    private final BigTiles.Tile training;
    private final BigTiles.Tile duel;
    private final BigTiles.Tile tutorial;
    private final BigTiles.Tile watch;
    private final List<BigTiles.Tile> tiles;

    public PlayMenu(BackpackArenaPlugin plugin, Player viewer) {
        super(viewer, 6, Component.text("Играть", Palette.GOLD), GuiTheme.PLAY);
        this.plugin = plugin;
        boolean queued = plugin.matches().inQueue(viewer);
        int live = plugin.matches().watchable().size();
        training = new BigTiles.Tile(0, 0, "tile_play", Material.IRON_SWORD, Material.LIME_STAINED_GLASS_PANE,
                "Тренировка", Palette.GREEN, List.of("Матч против бота", "ЛКМ — выбрать героя"));
        duel = new BigTiles.Tile(1, 0, "tile_arenas", Material.DIAMOND_SWORD, Material.RED_STAINED_GLASS_PANE,
                queued ? "В очереди дуэлей…" : "Дуэль", Palette.RED,
                queued ? List.of("Ждём соперника", "ЛКМ — выйти из очереди")
                        : List.of("1 на 1 против игрока", "ЛКМ — выбрать героя и встать в очередь"));
        tutorial = new BigTiles.Tile(2, 0, "tile_tutorial", Material.KNOWLEDGE_BOOK, Material.BLUE_STAINED_GLASS_PANE,
                "Обучение", Palette.BLUE, List.of("Первый матч пошагово, с подсказками"));
        watch = new BigTiles.Tile(1, 1, "tile_watch", Material.SPYGLASS, Material.GRAY_STAINED_GLASS_PANE,
                "Смотреть бои", Palette.TEXT, List.of(live == 0 ? "Сейчас боёв нет" : "Идёт матчей: " + live,
                "Встать у сцены и смотреть 3D-модели героев"));
        tiles = List.of(training, duel, tutorial, watch);
    }

    @Override
    protected void draw() {
        getInventory().clear();
        BigTiles.draw(getInventory(), GuiTheme.themed(viewer), tiles);
        getInventory().setItem(BACK, ItemRenderer.back());
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (slot == BACK) {
            new MainMenu(plugin, viewer).open();
            return;
        }
        BigTiles.Tile tile = BigTiles.at(tiles, slot);
        if (tile == null) return;
        viewer.playSound(viewer.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.3f);
        if (tile == training) {
            plugin.matches().openHeroSelect(viewer, Match.Mode.TRAINING);
        } else if (tile == duel) {
            if (plugin.matches().inQueue(viewer)) {
                plugin.matches().leave(viewer);
                new PlayMenu(plugin, viewer).open();
            } else {
                plugin.matches().openHeroSelect(viewer, Match.Mode.DUEL);
            }
        } else if (tile == tutorial) {
            viewer.closeInventory();
            plugin.tutorial().start(viewer);
        } else if (tile == watch) {
            new WatchMenu(plugin, viewer).open();
        }
    }
}
