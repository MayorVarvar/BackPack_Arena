package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.meta.ArenaDef;
import dev.backpackarena.core.meta.Arenas;
import dev.backpackarena.core.meta.MetaConfig;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.plugin.BackpackArenaPlugin;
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
 * Арены (главное меню → «Арены»): шесть больших плиток по arenas.yml, полоса кубков, «Назад».
 * ЛКМ по арене — её предметы. Открытая арена показывает свою иконку, закрытая — замок.
 * Фон — arenas_screen() в tools/gui_bg.py (подписи плиток = short из arenas.yml).
 */
public final class ArenasMenu extends Menu {

    private static final int TROPHIES = 40;
    private static final int[] STRIP = {36, 37, 38, 39, 41, 42, 43, 44};
    private static final int[] BACK = {45, 46};

    private final BackpackArenaPlugin plugin;
    private final int trophies;
    private final List<BigTiles.Tile> tiles = new ArrayList<>();

    private ArenasMenu(BackpackArenaPlugin plugin, Player viewer, int trophies) {
        super(viewer, 6, Component.text("Арены", Palette.GOLD), GuiTheme.ARENAS);
        this.plugin = plugin;
        this.trophies = trophies;
        Arenas arenas = plugin.content().arenas();
        int current = arenas.current(trophies);
        List<ArenaDef> list = arenas.list();
        for (int i = 0; i < list.size() && i < 6; i++) {
            ArenaDef a = list.get(i);
            boolean open = trophies >= a.trophies();
            List<String> lore = new ArrayList<>();
            lore.add(open ? (i == current ? "Ваша арена" : "Открыта") : "Откроется на " + a.trophies() + " кубках");
            lore.add("Предметов: " + a.items().size());
            if (a.rewardChest() != null) {
                MetaConfig.ChestDef chest = plugin.content().meta().chest(a.rewardChest());
                lore.add("Награда за открытие: " + (chest != null ? chest.name() : a.rewardChest()));
            }
            lore.add("ЛКМ — предметы арены");
            tiles.add(new BigTiles.Tile(i % 3, i / 3, open ? "arena_" + a.id() : "tile_lock",
                    open ? Material.GRASS_BLOCK : Material.IRON_BARS, open ? Material.LIME_STAINED_GLASS_PANE
                    : Material.GRAY_STAINED_GLASS_PANE, a.name() + (open ? "" : " 🔒"),
                    open ? Palette.GREEN : Palette.MUTED, lore));
        }
    }

    public static void open(BackpackArenaPlugin plugin, Player viewer) {
        plugin.database().loadProfile(viewer.getUniqueId(), viewer.getName(), profile -> {
            if (viewer.isOnline()) {
                new ArenasMenu(plugin, viewer, profile.wallet().trophies()).open();
            }
        });
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        boolean themed = GuiTheme.themed(viewer);
        Palette.fill(inv, Palette.PANEL);
        BigTiles.draw(inv, themed, tiles);
        Arenas arenas = plugin.content().arenas();
        List<ArenaDef> list = arenas.list();
        int idx = arenas.current(trophies);
        ArenaDef next = idx + 1 < list.size() ? list.get(idx + 1) : null;
        String[] lore = next == null
                ? new String[]{"Открыты все арены", "Кубки — за победы и полный забег в рейтинговой игре"}
                : new String[]{"До арены «" + next.name() + "»: " + (next.trophies() - trophies) + " кубков",
                "Кубки — за победы и полный забег в рейтинговой игре"};
        ItemStack info = ItemRenderer.button("tile_trophy", Material.GOLDEN_HELMET, "Кубки: " + trophies, Palette.GOLD, lore);
        Tiles.tile(inv, themed, info, TROPHIES, STRIP);
        BigTiles.wide(inv, themed, ItemRenderer.button(Material.ARROW, "← Главное меню", Palette.TEXT), BACK);
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (BigTiles.in(slot, BACK)) {
            new MainMenu(plugin, viewer).open();
            return;
        }
        BigTiles.Tile tile = BigTiles.at(tiles, slot);
        if (tile == null) return;
        viewer.playSound(viewer.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.3f);
        ArenaDef arena = plugin.content().arenas().list().get(tiles.indexOf(tile));
        new ArenaItemsMenu(plugin, viewer, arena, trophies).open();
    }

    /** Предметы одной арены (фон как у коллекции артефактов: три ряда клеток). */
    static final class ArenaItemsMenu extends Menu {

        private static final int ICON = 4;
        private static final int FIRST = 9;
        private static final int PER_PAGE = 27;
        private static final int PREV = 52;
        private static final int NEXT = 53;

        private final BackpackArenaPlugin plugin;
        private final ArenaDef arena;
        private final int trophies;
        private final List<ItemDef> shown = new ArrayList<>();
        private int page;

        ArenaItemsMenu(BackpackArenaPlugin plugin, Player viewer, ArenaDef arena, int trophies) {
            super(viewer, 6, Component.text(arena.name(), Palette.GOLD), GuiTheme.ARENA_ITEMS);
            this.plugin = plugin;
            this.arena = arena;
            this.trophies = trophies;
        }

        @Override
        protected void draw() {
            Inventory inv = getInventory();
            Palette.fill(inv, Palette.PANEL);
            boolean open = trophies >= arena.trophies();
            inv.setItem(ICON, ItemRenderer.button(open ? "arena_" + arena.id() : "tile_lock", Material.GRASS_BLOCK,
                    arena.name(), open ? Palette.GREEN : Palette.MUTED,
                    open ? "Арена открыта — предметы есть в магазине матча"
                            : "Откроется на " + arena.trophies() + " кубках (у вас " + trophies + ")"));
            for (int i = FIRST; i < FIRST + 27; i++) {
                inv.setItem(i, Palette.pane(Palette.SLOT));
            }
            List<ItemDef> all = new ArrayList<>();
            for (String id : arena.items()) {
                ItemDef def = plugin.content().items().get(id);
                if (def != null) {
                    all.add(def);
                }
            }
            int pages = Math.max(1, (all.size() + PER_PAGE - 1) / PER_PAGE);
            page = Math.min(page, pages - 1);
            shown.clear();
            shown.addAll(all.subList(page * PER_PAGE, Math.min(all.size(), (page + 1) * PER_PAGE)));
            for (int i = 0; i < shown.size(); i++) {
                ItemDef def = shown.get(i);
                inv.setItem(FIRST + i, ItemRenderer.item(def, null, def.price(), false,
                        List.of(open ? "Открыт" : "🔒 Закрыт до " + arena.trophies() + " кубков",
                                "ЛКМ — карточка предмета")));
            }
            if (page > 0) {
                inv.setItem(PREV, ItemRenderer.button(Material.ARROW, "← Назад", Palette.TEXT, "Страница " + page + " из " + pages));
            }
            if (page < pages - 1) {
                inv.setItem(NEXT, ItemRenderer.button(Material.ARROW, "Дальше →", Palette.TEXT,
                        "Страница " + (page + 2) + " из " + pages));
            }
            BigTiles.wide(inv, GuiTheme.themed(viewer), ItemRenderer.button(Material.ARROW, "← Арены", Palette.TEXT), BACK);
        }

        @Override
        public void clickTop(int slot, InventoryClickEvent event) {
            if (BigTiles.in(slot, BACK)) {
                ArenasMenu.open(plugin, viewer);
                return;
            }
            if (slot == PREV && page > 0) {
                page--;
                render();
                return;
            }
            if (slot == NEXT) {
                page++;
                render();
                return;
            }
            int i = slot - FIRST;
            if (i >= 0 && i < shown.size()) {
                new ItemCardMenu(plugin, viewer, shown.get(i)).open();
            }
        }
    }
}
