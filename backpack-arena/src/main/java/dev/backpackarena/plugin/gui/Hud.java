package dev.backpackarena.plugin.gui;

import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.storage.PlayerProfile;
import java.util.UUID;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

/**
 * Общие части экранов вкладок: верхняя полоса (уровень и опыт игрока, кубки, монеты, самоцветы)
 * и нижний ряд вкладок «Магазин · Коллекции · Битва · Профиль · События». Подложку рисует фон
 * экрана (hud() в tools/gui_bg.py), здесь — иконки и подсказки.
 *
 * <pre>
 * [ур][опыт опыт опыт][кирки][кубки][монеты монеты][самоцв]
 * ...
 * [магазин ×2][коллекции ×2][битва][профиль ×2][события ×2]
 * </pre>
 */
public final class Hud {

    public enum Tab {
        SHOP("Магазин", "tile_shop", Material.GOLD_INGOT, 45, 46),
        COLLECTIONS("Коллекции", "tile_collections", Material.BOOK, 47, 48),
        BATTLE("Битва", "tile_play", Material.IRON_SWORD, 49),
        PROFILE("Профиль", "tile_profile", Material.PLAYER_HEAD, 50, 51),
        EVENTS("События", "tile_quests", Material.PAPER, 52, 53);

        private final String label;
        private final String icon;
        private final Material fallback;
        private final int[] slots;

        Tab(String label, String icon, Material fallback, int... slots) {
            this.label = label;
            this.icon = icon;
            this.fallback = fallback;
            this.slots = slots;
        }
    }

    public static final int LEVEL = 0;
    public static final int[] XP = {1, 2, 3};
    public static final int PICKAXES = 4;
    public static final int TROPHIES = 5;
    public static final int[] COINS = {6, 7};
    public static final int GEMS = 8;

    private Hud() {
    }

    /** Верхняя полоса: уровень, опыт, кубки, монеты, самоцветы. */
    public static void top(BackpackArenaPlugin plugin, Inventory inv, boolean themed, PlayerProfile profile) {
        top(plugin, inv, themed, profile, 0);
    }

    static void top(BackpackArenaPlugin plugin, Inventory inv, boolean themed, PlayerProfile profile, int offset) {
        int perLevel = plugin.getConfig().getInt("xp-per-level", 100);
        int level = profile.level(perLevel);
        int into = profile.xp() % Math.max(1, perLevel);
        String xpLine = into + " / " + perLevel + " опыта до " + (level + 1) + " уровня";
        ItemStack lvl = ItemRenderer.button("menu_profile", Material.EXPERIENCE_BOTTLE, "Уровень " + level,
                Palette.BLUE, xpLine, "Опыт — за каждый матч и за победы");
        lvl.setAmount(Math.max(1, Math.min(99, level)));
        inv.setItem(offset + LEVEL, lvl);
        ItemStack xp = ItemRenderer.button(Material.EXPERIENCE_BOTTLE, "Опыт: " + into + " / " + perLevel, Palette.BLUE,
                xpLine);
        Tiles.bar(inv, themed, xp, (double) into / Math.max(1, perLevel), "blue", offset + XP[0], offset + XP[1], offset + XP[2]);
        int picks = profile.vault().getPickaxes();
        ItemStack pick = ItemRenderer.button(Material.IRON_PICKAXE, picks + " кирок", Palette.CYAN,
                "Кирки — добыча артефактов: «Коллекции → Артефакты»",
                "Даются за матчи и победы, продаются в «Предложениях дня»", "ЛКМ — артефакты");
        ItemRenderer.amount(pick, picks);
        inv.setItem(offset + PICKAXES, pick);
        inv.setItem(offset + TROPHIES, ItemRenderer.button("tile_trophy", Material.GOLDEN_HELMET,
                profile.wallet().trophies() + " кубков", Palette.GOLD, "Кубки — за победы и полный забег в рейтинговой игре",
                "Открывают арены · ЛКМ — арены"));
        ItemStack coins = ItemRenderer.button("ui_gold", Material.GOLD_NUGGET, profile.wallet().coins() + " монет",
                Palette.GOLD, "Монеты — за матчи, победы, сундуки и достижения", "Тратятся в «Магазине»");
        Tiles.tile(inv, themed, coins, offset + COINS[0], new int[]{offset + COINS[1]});
        inv.setItem(offset + GEMS, ItemRenderer.button("tile_gems", Material.EMERALD, profile.gems() + " самоцветов",
                Palette.GREEN, "Сундуки в «Магазине», новые герои", "Самоцветы — за победы, трофеи и сезон"));
    }

    /** Нижний ряд вкладок; {@code active} подсвечен фоном экрана. */
    public static void nav(Inventory inv, boolean themed, Tab active) {
        for (Tab t : Tab.values()) {
            String hint = t == active ? "Вы здесь" : "ЛКМ — открыть";
            String icon = t.slots.length == 2 ? t.icon + "_w2" : t.icon;
            ItemStack item = ItemRenderer.button(icon, t.fallback, t.label, t == active ? Palette.GOLD : Palette.TEXT, hint);
            if (t == active) {
                ItemMeta meta = item.getItemMeta();
                meta.setEnchantmentGlintOverride(true);
                item.setItemMeta(meta);
            }
            Tiles.tile(inv, themed, item, t.slots[0], t.slots);
        }
    }

    /**
     * Клик по верхней полосе или вкладкам. true — обработан (открыто другое меню или клик по
     * текущей вкладке).
     */
    public static boolean click(BackpackArenaPlugin plugin, Player viewer, int slot, Tab active) {
        if (slot == TROPHIES) {
            ArenasMenu.open(plugin, viewer);
            return true;
        }
        if (slot == PICKAXES) {
            CollectionsMenu.open(plugin, viewer, CollectionsMenu.View.RELICS);
            return true;
        }
        if (slot == GEMS && active != Tab.SHOP) {
            MetaShopMenu.open(plugin, viewer);
            return true;
        }
        return navClick(plugin, viewer, slot, active) || slot < 9;
    }

    /** Клик по нижним вкладкам — для экранов без верхней полосы. */
    public static boolean navClick(BackpackArenaPlugin plugin, Player viewer, int slot, Tab active) {
        for (Tab t : Tab.values()) {
            if (!BigTiles.in(slot, t.slots)) continue;
            if (t != active) {
                viewer.playSound(viewer.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.3f);
                open(plugin, viewer, t);
            }
            return true;
        }
        return false;
    }

    public static void open(BackpackArenaPlugin plugin, Player viewer, Tab tab) {
        switch (tab) {
            case SHOP -> MetaShopMenu.open(plugin, viewer);
            case COLLECTIONS -> CollectionsMenu.open(plugin, viewer, CollectionsMenu.View.ITEMS);
            case BATTLE -> MainMenu.open(plugin, viewer);
            case PROFILE -> ProfileMenu.open(plugin, viewer);
            case EVENTS -> QuestsMenu.open(plugin, viewer);
        }
    }

    /** Голова игрока; у игрока онлайн — со скином. */
    public static ItemStack head(UUID uuid, String name, String title, TextColor color, String... lore) {
        ItemStack stack = ItemRenderer.button(Material.PLAYER_HEAD, title, color, lore);
        SkullMeta meta = (SkullMeta) stack.getItemMeta();
        Player online = Bukkit.getPlayer(uuid);
        meta.setPlayerProfile(online != null ? online.getPlayerProfile() : Bukkit.createProfile(uuid, name));
        stack.setItemMeta(meta);
        return stack;
    }

}
