package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.quest.QuestConfig;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.storage.Database;
import dev.backpackarena.plugin.storage.PlayerProfile;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Таблица лидеров: сезон и сортировка (кубки или уровень), пьедестал 1–3, места 4–21 головами
 * игроков, своё место и фильтр «Все / Онлайн». Фон — leaders_screen() в tools/gui_bg.py.
 *
 * <pre>
 * [   сезон ×5   ][по кубкам ×2][по уровню ×2]
 * [ ][ #2 ×2 ][  #1 ×3  ][ #3 ×2 ][ ]
 * [         места 4–21 ×18         ]
 * [     вы: #N ×5    ][все ×2][онлайн ×2]
 * [вкладки]
 * </pre>
 */
public final class LeadersMenu extends Menu {

    private static final int LIMIT = 21;
    private static final int[] SEASON = {0, 1, 2, 3, 4};
    private static final int[] BY_TROPHIES = {5, 6};
    private static final int[] BY_LEVEL = {7, 8};
    /** Пьедестал: место → слоты плитки и слот головы. */
    private static final int[][] PODIUM = {{12, 13, 14}, {10, 11}, {15, 16}};
    private static final int[] PODIUM_HEAD = {13, 11, 15};
    private static final int FIRST = 18;
    private static final int[] ME = {36, 37, 38, 39, 40};
    private static final int[] ALL = {41, 42};
    private static final int[] ONLINE = {43, 44};

    private final BackpackArenaPlugin plugin;
    private final PlayerProfile me;
    private final List<Database.LeaderRow> rows;
    private final int place;
    private final boolean byXp;
    private final boolean online;

    private LeadersMenu(BackpackArenaPlugin plugin, Player viewer, PlayerProfile me, List<Database.LeaderRow> rows,
                        int place, boolean byXp, boolean online) {
        super(viewer, 6, Component.text("Таблица лидеров", Palette.GOLD), GuiTheme.LEADERS);
        this.plugin = plugin;
        this.me = me;
        this.rows = rows;
        this.place = place;
        this.byXp = byXp;
        this.online = online;
    }

    public static void open(BackpackArenaPlugin plugin, Player viewer) {
        open(plugin, viewer, false, false);
    }

    private static void open(BackpackArenaPlugin plugin, Player viewer, boolean byXp, boolean online) {
        // свежие кубки и опыт игроков онлайн — в базе, поэтому сначала сохраняется свой профиль
        plugin.database().loadProfile(viewer.getUniqueId(), viewer.getName(), me -> {
            plugin.database().saveProfile(me);
            if (online) {
                List<Database.LeaderRow> list = onlineRows(plugin);
                Comparator<Database.LeaderRow> order = byXp
                        ? Comparator.comparingInt(Database.LeaderRow::xp).thenComparingInt(Database.LeaderRow::trophies)
                        : Comparator.comparingInt(Database.LeaderRow::trophies).thenComparingInt(Database.LeaderRow::xp);
                list.sort(order.reversed());
                int place = 1 + (int) list.stream().takeWhile(r -> !r.uuid().equals(viewer.getUniqueId())).count();
                new LeadersMenu(plugin, viewer, me, list.subList(0, Math.min(LIMIT, list.size())), place, byXp, true).open();
                return;
            }
            plugin.database().loadLeaders(viewer.getUniqueId(), LIMIT, byXp, (rows, place) -> {
                if (viewer.isOnline()) {
                    new LeadersMenu(plugin, viewer, me, rows, place, byXp, false).open();
                }
            });
        });
    }

    /** Игроки онлайн с профилем в кеше базы. */
    private static List<Database.LeaderRow> onlineRows(BackpackArenaPlugin plugin) {
        List<Database.LeaderRow> list = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            PlayerProfile profile = plugin.database().cached(p.getUniqueId());
            if (profile != null) {
                list.add(new Database.LeaderRow(p.getUniqueId(), p.getName(), profile.wallet().trophies(), profile.xp(),
                        favourite(plugin, profile)));
            }
        }
        return list;
    }

    private static String favourite(BackpackArenaPlugin plugin, PlayerProfile profile) {
        String best = null;
        for (HeroDef h : plugin.content().heroes().values()) {
            if (best == null || profile.heroXp(h.id()) > profile.heroXp(best)) {
                best = h.id();
            }
        }
        return best;
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        boolean themed = GuiTheme.themed(viewer);
        Palette.fill(inv, Palette.PANEL);
        QuestConfig.Season season = plugin.content().quests().season();
        Tiles.tile(inv, themed, ItemRenderer.button("season_star", Material.NETHER_STAR, season.name(), Palette.PURPLE,
                season.ends().isEmpty() ? "Сезон без даты окончания" : "Сезон идёт до " + season.ends(),
                "Места — по кубкам: их дают победы в боях"), SEASON[2], SEASON);
        toggle(inv, themed, BY_TROPHIES, "tile_trophy", Material.GOLDEN_HELMET, "По кубкам", !byXp);
        toggle(inv, themed, BY_LEVEL, "tile_profile", Material.EXPERIENCE_BOTTLE, "По уровню", byXp);

        TextColor[] medal = {Palette.GOLD, Palette.SOFT, Palette.CRIT};
        for (int i = 0; i < PODIUM.length; i++) {
            if (i < rows.size()) {
                ItemStack head = head(rows.get(i), i + 1, medal[i]);
                Tiles.tile(inv, themed, head, PODIUM_HEAD[i], PODIUM[i]);
            } else {
                Tiles.tile(inv, themed, ItemRenderer.button(Material.GRAY_DYE, "#" + (i + 1) + " · свободно", Palette.MUTED),
                        PODIUM[i]);
            }
        }
        for (int i = 3; i < LIMIT; i++) {
            inv.setItem(FIRST + i - 3, i < rows.size() ? head(rows.get(i), i + 1, Palette.TEXT) : Palette.pane(Palette.SLOT));
        }

        String unit = byXp ? " опыта" : " кубков";
        int mine = byXp ? me.xp() : me.wallet().trophies();
        List<String> lore = new ArrayList<>();
        lore.add(mine + unit);
        if (place > 1 && place - 2 < rows.size()) {
            Database.LeaderRow above = rows.get(place - 2);
            lore.add("До #" + (place - 1) + " — " + Math.max(1, value(above) - mine) + unit);
        }
        lore.add(online ? "Среди игроков онлайн" : "Среди всех игроков сервера");
        Tiles.tile(inv, themed, Hud.head(viewer.getUniqueId(), viewer.getName(), place > 0 ? "Вы: #" + place
                : "Вы ещё не в таблице", Palette.GREEN, lore.toArray(String[]::new)), ME[2], ME);
        toggle(inv, themed, ALL, "tile_collections", Material.BOOK, "Все", !online);
        toggle(inv, themed, ONLINE, "tile_play", Material.LIME_DYE, "Онлайн · " + Bukkit.getOnlinePlayers().size(), online);
        Hud.nav(inv, themed, Hud.Tab.BATTLE);
    }

    private int value(Database.LeaderRow r) {
        return byXp ? r.xp() : r.trophies();
    }

    private ItemStack head(Database.LeaderRow r, int place, TextColor color) {
        int perLevel = plugin.getConfig().getInt("xp-per-level", 100);
        HeroDef hero = r.hero() != null ? plugin.content().hero(r.hero()) : null;
        ItemStack head = Hud.head(r.uuid(), r.name(), "#" + place + " " + r.name(), color,
                r.trophies() + " кубков · уровень " + (1 + r.xp() / Math.max(1, perLevel)),
                hero != null ? "Любимый герой: " + hero.name() : "",
                Bukkit.getPlayer(r.uuid()) != null ? "● в сети" : "");
        if (r.uuid().equals(viewer.getUniqueId())) {
            ItemMeta meta = head.getItemMeta();
            meta.setEnchantmentGlintOverride(true);
            head.setItemMeta(meta);
        }
        return head;
    }

    private static void toggle(Inventory inv, boolean themed, int[] slots, String icon, Material fallback, String name,
                               boolean on) {
        ItemStack item = ItemRenderer.button(fallback, name, on ? Palette.GOLD : Palette.TEXT, on ? "Выбрано" : "ЛКМ — выбрать");
        if (on) {
            ItemMeta meta = item.getItemMeta();
            meta.setEnchantmentGlintOverride(true);
            item.setItemMeta(meta);
        }
        Tiles.cell(inv, themed, icon, item, slots);
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (Hud.navClick(plugin, viewer, slot, null)) return;
        boolean xp = BigTiles.in(slot, BY_LEVEL) || (!BigTiles.in(slot, BY_TROPHIES) && byXp);
        boolean on = BigTiles.in(slot, ONLINE) || (!BigTiles.in(slot, ALL) && online);
        if (xp != byXp || on != online) {
            viewer.playSound(viewer.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.3f);
            open(plugin, viewer, xp, on);
        }
    }
}
