package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.collection.CardDrops;
import dev.backpackarena.core.meta.MetaConfig;
import dev.backpackarena.core.meta.Reward;
import dev.backpackarena.core.quest.QuestConfig;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.storage.PlayerProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;

/**
 * Вкладка «Магазин»: три сундука за самоцветы (открываются сразу), товары за монеты,
 * «Предложения дня» (свой набор карт и кирок, обновляется в полночь, 3 реролла за самоцветы),
 * обмен самоцвета на монеты и вход в карты редкостей. Цены — meta.yml (shop, gem-shop) и
 * collection.yml (daily-offers). Фон — meta_shop_screen() в tools/gui_bg.py.
 *
 * <pre>
 * [верхняя полоса]
 * [бронзовый ×3][серебряный ×3][золотой ×3]   (2 строки)
 * [карты ×2][ящик ×2][бокс ×2][мегабокс ×3]
 * [предложения дня ×4][обмен ×2][карты и улучшения ×3]
 * [вкладки]
 * </pre>
 */
public final class MetaShopMenu extends Menu {

    private static final String[] GEM_CHESTS = {"bronze", "silver", "gold"};
    private static final int[][] CHEST_SLOTS = {Tiles.rect(0, 1, 2, 2), Tiles.rect(3, 1, 5, 2), Tiles.rect(6, 1, 8, 2)};
    private static final String[] OFFERS = {"cards_small", "cards_big", "box_small", "box_big"};
    private static final int[][] OFFER_SLOTS = {{27, 28}, {29, 30}, {31, 32}, {33, 34, 35}};
    private static final int[] DEAL = {36, 37, 38, 39};
    private static final int[] EXCHANGE = {40, 41};
    private static final int[] UPGRADES = {42, 43, 44};

    private final BackpackArenaPlugin plugin;
    private final PlayerProfile profile;

    private MetaShopMenu(BackpackArenaPlugin plugin, Player viewer, PlayerProfile profile) {
        super(viewer, 6, Component.text("Магазин", Palette.GOLD), GuiTheme.META_SHOP);
        this.plugin = plugin;
        this.profile = profile;
    }

    public static void open(BackpackArenaPlugin plugin, Player viewer) {
        plugin.database().loadProfile(viewer.getUniqueId(), viewer.getName(), profile -> {
            if (viewer.isOnline()) {
                new MetaShopMenu(plugin, viewer, profile).open();
            }
        });
    }

    private static String today() {
        return QuestTexts.today();
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        boolean themed = GuiTheme.themed(viewer);
        Palette.fill(inv, Palette.PANEL);
        Hud.top(plugin, inv, themed, profile);
        MetaConfig meta = plugin.content().meta();

        for (int i = 0; i < GEM_CHESTS.length; i++) {
            String id = GEM_CHESTS[i];
            MetaConfig.ChestDef d = meta.chest(id);
            Integer price = meta.market().gemChests().get(id);
            if (d == null || price == null) continue;
            List<String> lore = contents(d);
            boolean can = profile.gems() >= price;
            lore.add("Цена: " + price + " самоцветов" + (can ? " · ЛКМ — купить и открыть"
                    : " · не хватает " + (price - profile.gems())));
            int[] slots = CHEST_SLOTS[i];
            Tiles.tile(inv, themed, ItemRenderer.button("chest_" + id + "_l", Material.CHEST, d.name(),
                    can ? Palette.GOLD : Palette.MUTED, lore.toArray(String[]::new)), slots[1], slots);
        }

        for (int i = 0; i < OFFERS.length; i++) {
            MetaConfig.ShopOffer o = meta.shop().get(OFFERS[i]);
            if (o == null) continue;
            List<String> lore = offerLines(o);
            boolean can = profile.wallet().coins() >= o.price();
            lore.add("Цена: " + o.price() + " монет" + (can ? " · ЛКМ — купить" : " · не хватает "
                    + (o.price() - profile.wallet().coins())));
            Tiles.cell(inv, themed, icon(o), ItemRenderer.button(Material.CHEST, o.name(),
                    can ? Palette.TEXT : Palette.MUTED, lore.toArray(String[]::new)), OFFER_SLOTS[i]);
        }

        Tiles.cell(inv, themed, "tile_quests", Material.CLOCK, "Предложения дня", Palette.GREEN, DEAL,
                DailyOffersMenu.summary(plugin, profile).toArray(String[]::new));

        int rate = meta.market().coinsPerGem();
        if (rate > 0) {
            Tiles.cell(inv, themed, "tile_gems", Material.EMERALD, "Обмен: 1 самоцвет → " + rate + " монет", Palette.CYAN,
                    EXCHANGE, "У вас " + profile.gems() + " самоцветов", "ЛКМ — обменять 1 · Shift+ЛКМ — 10");
        }
        Tiles.cell(inv, themed, "tile_cards", Material.PAPER, "Карты и улучшения", Palette.PURPLE, UPGRADES,
                "Карты редкостей + монеты → уровни предметов", "У вас " + profile.cards() + " карт, "
                        + profile.wallet().coins() + " монет", "ЛКМ — карты: что можно улучшить");
        Hud.nav(inv, themed, Hud.Tab.SHOP);
    }

    private static String icon(MetaConfig.ShopOffer o) {
        return o.lootbox() != null ? o.id() : "tile_cards";
    }

    private static List<String> contents(MetaConfig.ChestDef d) {
        List<String> lore = new ArrayList<>();
        lore.add("Монеты: " + d.minCoins() + "–" + d.maxCoins() + " · карты: " + d.minCards() + "–" + d.maxCards());
        if (d.gemChance() > 0) {
            lore.add("Шанс " + Math.round(d.gemChance() * 100) + "%: +" + d.gems() + " самоцветов");
        }
        return lore;
    }

    private static List<String> offerLines(MetaConfig.ShopOffer o) {
        return o.lootbox() != null ? contents(o.lootbox())
                : new ArrayList<>(List.of("+" + o.cards() + " карт случайных редкостей для улучшений"));
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (Hud.click(plugin, viewer, slot, Hud.Tab.SHOP)) return;
        MetaConfig meta = plugin.content().meta();
        for (int i = 0; i < GEM_CHESTS.length; i++) {
            if (BigTiles.in(slot, CHEST_SLOTS[i])) {
                buyChest(meta, GEM_CHESTS[i]);
                return;
            }
        }
        for (int i = 0; i < OFFERS.length; i++) {
            if (BigTiles.in(slot, OFFER_SLOTS[i]) && meta.shop().containsKey(OFFERS[i])) {
                MetaConfig.ShopOffer o = meta.shop().get(OFFERS[i]);
                reveal(o, profile.wallet().buy(o, ThreadLocalRandom.current()), o.price());
                return;
            }
        }
        if (BigTiles.in(slot, DEAL)) {
            viewer.playSound(viewer.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.3f);
            DailyOffersMenu.open(plugin, viewer);
        } else if (BigTiles.in(slot, EXCHANGE)) {
            int n = Math.min(event.isShiftClick() ? 10 : 1, profile.gems());
            int rate = meta.market().coinsPerGem();
            if (n <= 0 || rate <= 0 || !profile.spendGems(n)) {
                Msg.bar(viewer, "Нет самоцветов для обмена", Palette.RED);
                viewer.playSound(viewer.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
                return;
            }
            profile.wallet().addCoins(n * rate);
            plugin.database().saveProfile(profile);
            viewer.playSound(viewer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.2f);
            Msg.bar(viewer, "−" + n + " самоцветов, +" + n * rate + " монет", Palette.LIME);
            render();
        } else if (BigTiles.in(slot, UPGRADES)) {
            RarityCardsMenu.open(plugin, viewer, profile);
        }
    }

    private void buyChest(MetaConfig meta, String id) {
        Integer price = meta.market().gemChests().get(id);
        MetaConfig.ChestDef d = meta.chest(id);
        if (price == null || d == null) return;
        if (!profile.spendGems(price)) {
            Msg.bar(viewer, "Не хватает самоцветов: нужно " + price, Palette.RED);
            viewer.playSound(viewer.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
            return;
        }
        profile.wallet().addChest(id);
        Reward r = profile.wallet().openChest(meta, id, ThreadLocalRandom.current());
        profile.apply(r);
        if (r.cards() > 0) {
            Msg.info(viewer, "Карты: " + CardDrops.describe(profile.lastCards()));
        }
        profile.quests().record(plugin.content().quests(), QuestConfig.Event.OPEN_CHEST, 1, today(), profile.questSalt());
        plugin.database().saveProfile(profile);
        new ChestOpenMenu(plugin, viewer, "chest_" + id, d.name(), r, () -> open(plugin, viewer)).open();
    }

    private void reveal(MetaConfig.ShopOffer offer, Reward reward, int price) {
        if (reward == null) {
            Msg.bar(viewer, "Не хватает монет: нужно " + price, Palette.RED);
            viewer.playSound(viewer.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
            return;
        }
        profile.apply(reward);
        if (reward.cards() > 0) {
            Msg.info(viewer, "Карты: " + CardDrops.describe(profile.lastCards()));
        }
        plugin.database().saveProfile(profile);
        new ChestOpenMenu(plugin, viewer, icon(offer), offer.name(), reward, () -> open(plugin, viewer)).open();
    }
}
