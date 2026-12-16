package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.collection.CardDrops;
import dev.backpackarena.core.meta.MetaConfig;
import dev.backpackarena.core.meta.MetaWallet;
import dev.backpackarena.core.meta.Reward;
import dev.backpackarena.core.quest.QuestConfig;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.storage.PlayerProfile;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Сундуки (главное меню → «Сундуки»):
 * <pre>
 * Бесплатный · Путь побед · Трофеи        — большие плитки
 * Мои | бронзовый серебряный золотой ежедневные…  — неоткрытые сундуки, ЛКМ — открыть
 * ─ Ежедневные трофеи ─
 *      6 этапов: 0 · 12 · 24 · 36 · 48 · 60 кубков за день, ЛКМ — забрать
 * Назад
 * </pre>
 * Фон — chests_screen() в tools/gui_bg.py.
 */
public final class ChestsMenu extends Menu {

    /** Порядок сундуков в ряду «Мои сундуки». */
    private static final List<String> STORED = List.of("bronze", "silver", "gold", "daily_bronze", "daily_silver", "daily_gold");
    private static final int STORED_FIRST = 20;
    private static final int[] MINE_LABEL = {18, 19};
    private static final int DAILY_FIRST = 37;
    private static final int[] BACK = {45, 46};

    private final BackpackArenaPlugin plugin;
    private final PlayerProfile profile;
    private final BigTiles.Tile free;
    private final List<BigTiles.Tile> tiles;

    private ChestsMenu(BackpackArenaPlugin plugin, Player viewer, PlayerProfile profile) {
        super(viewer, 6, Component.text("Сундуки", Palette.GOLD), GuiTheme.CHESTS);
        this.plugin = plugin;
        this.profile = profile;
        MetaConfig meta = plugin.content().meta();
        MetaWallet w = profile.wallet();
        long now = System.currentTimeMillis();
        free = new BigTiles.Tile(0, 0, "chest_free", Material.CHEST, Material.LIME_STAINED_GLASS_PANE,
                w.freeChestReady(now) ? "Бесплатный сундук — готов!" : "Бесплатный сундук", Palette.GREEN,
                List.of(w.freeChestReady(now) ? "ЛКМ — открыть" : "Будет через " + duration(w.freeChestIn(now)),
                        "Раз в " + fmt(meta.freeChestHours()) + " ч"));
        List<String> road = new ArrayList<>();
        road.add("Побед в боях: " + w.winProgress() + " из " + meta.winCycle());
        for (MetaConfig.WinStep step : meta.winRoad()) {
            MetaConfig.ChestDef d = meta.chest(step.chest());
            road.add((w.winProgress() >= step.wins() ? "✔ " : "· ") + step.wins() + " побед — "
                    + (d != null ? d.name() : step.chest()));
        }
        road.add("После последнего этапа путь начинается заново");
        BigTiles.Tile wins = new BigTiles.Tile(1, 0, "tile_play", Material.IRON_SWORD, Material.ORANGE_STAINED_GLASS_PANE,
                "Путь побед · " + w.winProgress() + "/" + meta.winCycle(), Palette.GOLD, road);
        String today = LocalDate.now().toString();
        BigTiles.Tile trophies = new BigTiles.Tile(2, 0, "tile_trophy", Material.GOLDEN_HELMET,
                Material.PURPLE_STAINED_GLASS_PANE, "Кубки сегодня: " + w.dailyTrophies(today), Palette.PURPLE,
                List.of("Всего кубков: " + w.trophies(), "Кубки дают за победы в боях и полный забег",
                        "Этапы ежедневных трофеев — ниже"));
        tiles = List.of(free, wins, trophies);
    }

    public static void open(BackpackArenaPlugin plugin, Player viewer) {
        plugin.database().loadProfile(viewer.getUniqueId(), viewer.getName(), profile -> {
            if (viewer.isOnline()) {
                new ChestsMenu(plugin, viewer, profile).open();
            }
        });
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        inv.clear();
        boolean themed = GuiTheme.themed(viewer);
        BigTiles.draw(inv, themed, tiles);
        MetaConfig meta = plugin.content().meta();
        MetaWallet w = profile.wallet();

        BigTiles.wide(inv, themed, ItemRenderer.button(Material.CHEST, "Мои сундуки", Palette.TEXT,
                "Сундуки с пути побед и ежедневных трофеев", "ЛКМ по сундуку — открыть"), MINE_LABEL);
        for (int i = 0; i < STORED.size(); i++) {
            String id = STORED.get(i);
            MetaConfig.ChestDef d = meta.chest(id);
            int n = w.chestCount(id);
            if (d == null) continue;
            ItemStack stack = ItemRenderer.button(n > 0 ? "chest_" + id : null, n > 0 ? Material.CHEST : Material.GRAY_DYE,
                    d.name() + (n > 0 ? " ×" + n : ""), n > 0 ? Palette.GOLD : Palette.MUTED,
                    "Монеты: " + d.minCoins() + "–" + d.maxCoins() + " · карточки: " + d.minCards() + "–" + d.maxCards(),
                    d.gemChance() > 0 ? "Шанс " + Math.round(d.gemChance() * 100) + "%: +" + d.gems() + " самоцветов" : "",
                    n > 0 ? "ЛКМ — открыть" : "Пока нет");
            stack.setAmount(Math.max(1, Math.min(64, n)));
            inv.setItem(STORED_FIRST + i, stack);
        }

        String today = LocalDate.now().toString();
        int got = w.dailyTrophies(today);
        BigTiles.wide(inv, themed, ItemRenderer.button(Material.GOLDEN_HELMET, "Ежедневные трофеи", Palette.PURPLE,
                "Кубков за сегодня: " + got, "Каждый этап забирается кнопкой, сброс в полночь"),
                27, 28, 29, 30, 31, 32, 33, 34, 35);
        List<MetaConfig.DailyStage> daily = meta.daily();
        for (int i = 0; i < daily.size() && i < 6; i++) {
            MetaConfig.DailyStage s = daily.get(i);
            boolean claimed = w.dailyClaimed(i);
            boolean ready = !claimed && got >= s.trophies();
            MetaConfig.ChestDef d = s.chest() != null ? meta.chest(s.chest()) : null;
            String prize = d != null ? d.name() : "+" + s.gems() + " самоцвет" + (s.gems() == 1 ? "" : "ов");
            ItemStack stack = ItemRenderer.button(d != null ? "chest_" + s.chest() : "tile_gems",
                    d != null ? Material.CHEST : Material.EMERALD,
                    "Этап " + (i + 1) + " · " + s.trophies() + " кубков", claimed ? Palette.MUTED : ready ? Palette.GREEN : Palette.TEXT,
                    prize, claimed ? "✔ Забрано" : ready ? "ЛКМ — забрать" : "Ещё " + (s.trophies() - got) + " кубков");
            if (ready) {
                ItemMeta m = stack.getItemMeta();
                m.setEnchantmentGlintOverride(true);
                stack.setItemMeta(m);
            }
            inv.setItem(DAILY_FIRST + i, stack);
        }
        BigTiles.wide(inv, themed, ItemRenderer.button(Material.ARROW, "← Главное меню", Palette.TEXT), BACK);
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        MetaConfig meta = plugin.content().meta();
        MetaWallet w = profile.wallet();
        if (BigTiles.in(slot, BACK)) {
            new MainMenu(plugin, viewer).open();
            return;
        }
        BigTiles.Tile tile = BigTiles.at(tiles, slot);
        if (tile == free) {
            Reward r = w.claimFree(meta, System.currentTimeMillis(), ThreadLocalRandom.current());
            if (r == null) {
                Msg.bar(viewer, "Бесплатный сундук будет через " + duration(w.freeChestIn(System.currentTimeMillis())),
                        Palette.RED);
                return;
            }
            reveal("chest_free", meta.chest("free").name(), r);
            return;
        }
        int stored = slot - STORED_FIRST;
        if (stored >= 0 && stored < STORED.size()) {
            String id = STORED.get(stored);
            Reward r = w.openChest(meta, id, ThreadLocalRandom.current());
            if (r != null) {
                reveal("chest_" + id, meta.chest(id).name(), r);
            }
            return;
        }
        int stage = slot - DAILY_FIRST;
        if (stage >= 0 && stage < meta.daily().size() && stage < 6) {
            MetaWallet.Result res = w.claimDaily(meta, stage, LocalDate.now().toString());
            switch (res) {
                case OK -> {
                    MetaConfig.DailyStage s = meta.daily().get(stage);
                    if (s.gems() > 0) {
                        profile.addGems(s.gems());
                    }
                    plugin.database().saveProfile(profile);
                    viewer.playSound(viewer.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.4f);
                    Msg.bar(viewer, s.chest() != null ? "Сундук добавлен в «Мои сундуки»" : "+" + s.gems() + " самоцветов",
                            Palette.LIME);
                    render();
                }
                case ALREADY_CLAIMED -> Msg.bar(viewer, "Этот этап уже забран сегодня", Palette.MUTED);
                case NOT_READY -> Msg.bar(viewer, "Нужно больше кубков за сегодня", Palette.RED);
                default -> {
                }
            }
        }
    }

    private void reveal(String icon, String name, Reward r) {
        profile.apply(r);
        if (r.cards() > 0) {
            Msg.info(viewer, "Карты: " + CardDrops.describe(profile.lastCards()));
        }
        profile.quests().record(plugin.content().quests(), QuestConfig.Event.OPEN_CHEST, 1,
                LocalDate.now().toString(), profile.questSalt());
        plugin.database().saveProfile(profile);
        new ChestOpenMenu(plugin, viewer, icon, name, r, () -> open(plugin, viewer)).open();
    }

    private static String duration(long ms) {
        long minutes = (ms + 59_999) / 60_000;
        return minutes >= 60 ? (minutes / 60) + " ч " + (minutes % 60) + " мин" : minutes + " мин";
    }

    private static String fmt(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
}
