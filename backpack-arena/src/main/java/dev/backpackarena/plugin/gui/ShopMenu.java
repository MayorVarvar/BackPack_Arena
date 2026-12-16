package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.economy.EconomyConfig;
import dev.backpackarena.core.economy.Shop;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.RelicDef;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.client.ZoneSet;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.List;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * Магазин матча (макет «5. Игровой процесс»). Фон — shop_screen() в tools/gui_bg.py.
 *
 * <pre>
 * [герой][жизни][победы][обзор ×2][соперник ×2][золото ×2]
 * [обновить][т1][т2][т3][т4][т5][ в бой! ]   ← товар
 * [  2×2   ][ц1][ц2][ц3][ц4][ц5][  2×2   ]   ← ценник: цвет редкости, число — цена
 * [кузнец ×2][р1][р2][р3][р4][р5][изгнание ×2] ← метка рецепта
 * [рецепты ×2][реликвии ×5][сборки ×2]
 * [                рюкзак                 ]
 * </pre>
 * ЛКМ по карточке — купить (предмет — на курсор, {@link HandCursor}), ПКМ — резерв; «Изгнание», затем
 * карточка — убрать товар до конца матча. Хранилище и кнопки хотбара — {@link Controls}.
 */
public final class ShopMenu extends Menu {

    private static final int HERO = 0;
    private static final int LIVES = 1;
    private static final int WINS = 2;
    private static final int[] OVERVIEW = {3, 4};
    private static final int[] OPPONENT = {5, 6};
    private static final int[] GOLD = {7, 8};
    private static final int[] REROLL = {9, 10, 18, 19};
    private static final int FIRST_OFFER = 11;
    private static final int FIRST_PRICE = 20;
    private static final int FIRST_HINT = 29;
    private static final int OFFERS = 5;
    private static final int[] FIGHT = {16, 17, 25, 26};
    private static final int[] HAMMER = {27, 28};
    private static final int[] BANISH = {34, 35};
    private static final int[] RECIPES = {36, 37};
    private static final int FIRST_RELIC = 38;
    /** Последний слот ряда реликвий — «Выкуп» проданного (реликвий не больше четырёх). */
    private static final int BUYBACK = 42;
    private static final int[] BUILDS = {43, 44};
    private static final int[] BACKPACK = {45, 46, 47, 48, 49, 50, 51, 52, 53};

    private final BackpackArenaPlugin plugin;
    private final PlayerSession session;
    private final ShopInfo info;
    private final ShopActions actions;
    /** Нажато «Изгнание»: следующий клик по карточке убирает товар. */
    private boolean banishArmed;

    public ShopMenu(BackpackArenaPlugin plugin, Player viewer, PlayerSession session) {
        super(viewer, 6, Component.text("Магазин · раунд " + session.run().round() + " · "
                + session.run().hero().name(), Palette.GOLD), GuiTheme.SHOP, Layout.CUSTOM);
        this.plugin = plugin;
        this.session = session;
        this.info = new ShopInfo(plugin, viewer, session);
        this.actions = new ShopActions(plugin, viewer, session);
    }

    @Override
    protected void draw() {
        RunState run = session.run();
        Shop shop = run.shop();
        Inventory inv = getInventory();
        boolean themed = GuiTheme.themed(viewer);
        EconomyConfig eco = run.content().economy();
        Palette.fill(inv, Palette.PANEL);

        HeroDef hero = run.hero();
        ItemStack heroItem = ItemRenderer.button(Material.ARMOR_STAND, hero.name(), TextColor.color(hero.color()),
                hero.title(), "Здоровье " + ShopInfo.fmt(hero.maxHp()) + " · выносливость +"
                        + ShopInfo.fmt(hero.staminaRegen()) + "/с");
        inv.setItem(HERO, Icons.icon(Icons.icon(heroItem, "hero_" + hero.id()), "tile_hero_" + hero.id()));
        ItemStack lives = ItemRenderer.button("tile_heart", Material.RED_DYE,
                run.lives() + " / " + run.maxLives() + " жизни", Palette.HP,
                "Поражение в бою — минус жизнь", "Жизни кончились — матч окончен");
        lives.setAmount(Math.max(1, run.lives()));
        inv.setItem(LIVES, lives);
        ItemStack wins = ItemRenderer.button("tile_trophy", Material.NETHER_STAR,
                run.wins() + " / " + eco.winsToFinish() + " побед", Palette.GOLD,
                "Матч кончается на " + eco.winsToFinish() + " победах" + (run.streak() > 1 ? " · серия " + run.streak() : ""));
        wins.setAmount(Math.max(1, Math.min(99, run.wins())));
        inv.setItem(WINS, wins);
        Tiles.cell(inv, themed, "tile_quests", info.overview(run), OVERVIEW);
        RunState enemy = info.enemy(run);
        Tiles.cell(inv, themed, enemy != null ? "tile_hero_" + enemy.hero().id() : "tile_play", info.opponent(run, enemy),
                OPPONENT);
        ItemStack gold = ItemRenderer.button("tile_shop", Material.GOLD_INGOT, run.gold() + " золота", Palette.GOLD,
                "Покупки, обновление магазина, ускоренный крафт",
                "Продажа: Shift+клик по предмету в хранилище");
        gold.setAmount(Math.max(1, Math.min(99, run.gold())));
        Tiles.tile(inv, themed, gold, GOLD[0], GOLD);

        List<Shop.Offer> offers = shop.offers();
        for (int i = 0; i < OFFERS; i++) {
            card(inv, themed, run, shop, i < offers.size() ? offers.get(i) : null, i);
        }

        Tiles.tile(inv, themed, ItemRenderer.button("tile_reroll_c", Material.SUNFLOWER,
                shop.freeRerolls() > 0 ? "Обновить · бесплатно (" + shop.freeRerolls() + ")"
                        : "Обновить · " + shop.nextRerollCost() + " зол.", Palette.TEXT,
                "Пять новых товаров; резерв останется", "Обновлений в этом раунде: " + shop.rerollsThisRound()
                        + (shop.freeRerolls() > 0 ? " · бесплатных от дара: " + shop.freeRerolls() : "")),
                REROLL[0], REROLL);
        Tiles.tile(inv, themed, ItemRenderer.button("tile_play_l_w2", Material.IRON_SWORD,
                session.ready() ? "Ждём соперника…" : "В бой!", Palette.GREEN, info.fightLore(run)), FIGHT[0], FIGHT);

        int ready = CraftingEngine.findMatches(run.grid(), run.recipes()).size();
        Tiles.cell(inv, themed, "tile_recipes", Material.ANVIL,
                "Ускоренный крафт · " + eco.craftHammerCost(run.hammerUses()) + " зол.", Palette.TEXT, HAMMER,
                "Объединить готовые рецепты сейчас, не дожидаясь боя",
                ready > 0 ? "Готово рецептов: " + ready : "Готовых рецептов нет");
        Tiles.cell(inv, themed, "tile_banish", info.banish(run, banishArmed), BANISH);

        Tiles.cell(inv, themed, "tile_collections", Material.KNOWLEDGE_BOOK, "Рецепты", Palette.TEXT, RECIPES,
                "Все рецепты и что для них уже есть",
                "● белый — возможно · ● жёлтый — часть есть · ● зелёный — готов");
        List<RelicDef> relics = run.relics();
        for (int i = 0; i < OFFERS - 1; i++) {
            if (i < relics.size()) {
                inv.setItem(FIRST_RELIC + i, ItemCards.relic(relics.get(i), false, null));
            } else {
                Tiles.tile(inv, themed, ItemRenderer.button(Material.GRAY_DYE, "Реликвий пока нет", Palette.MUTED,
                        "Реликвию выбирают по ходу матча, после боя"), FIRST_RELIC + i);
            }
        }
        inv.setItem(BUYBACK, info.buyback(shop));
        Tiles.cell(inv, themed, "tile_items", Material.WRITABLE_BOOK, "Сборки", Palette.TEXT, BUILDS,
                "Сохранить рюкзак: сумки, предметы, расположение, реликвии",
                "или разложить рюкзак по сохранённой сборке");
        // надпись «Рюкзак» рисует фон
        Tiles.tile(inv, themed, ItemRenderer.button(Material.CHEST, "Рюкзак · занято " + Controls.usedCells(run.grid())
                + " из " + Controls.bagCells(run.grid()) + " клеток", Palette.GOLD,
                "Разложить купленные предметы по сумкам",
                "Купленный предмет на курсоре — нажмите сюда и положите его в сумку"), BACKPACK);

        Controls.render(viewer, session);
    }

    /** Карточка товара: предмет, ценник цвета редкости (число — цена), метка рецепта. */
    private void card(Inventory inv, boolean themed, RunState run, Shop shop, Shop.Offer offer, int i) {
        int[] card = {FIRST_OFFER + i, FIRST_PRICE + i, FIRST_HINT + i};
        if (offer == null) {
            Tiles.tile(inv, themed, ItemRenderer.button("tile_check", Material.LIGHT_GRAY_STAINED_GLASS_PANE, "Куплено",
                    Palette.MUTED, "Новый товар — после обновления или в следующем раунде"), card[0], card);
            return;
        }
        ShopActions.Card c = ShopActions.card(run, shop, offer, banishArmed);
        inv.setItem(card[0], c.item());
        inv.setItem(card[1], c.price());
        if (c.hint() != null) {
            inv.setItem(card[2], c.hint());
        } else {
            Tiles.tile(inv, themed, c.item(), card[2]);
        }
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        int col = slot % 9;
        int row = slot / 9;
        if (col >= 2 && col < 2 + OFFERS && row >= 1 && row <= 3) {
            boolean banish = banishArmed;
            banishArmed = false;
            actions.offer(col - 2, event.isRightClick(), banish);
        } else if (BigTiles.in(slot, REROLL)) {
            actions.reroll();
        } else if (BigTiles.in(slot, FIGHT)) {
            if (event.isRightClick()) {
                plugin.matches().speed().change(viewer, null);
            } else {
                plugin.matches().battles().ready(viewer);
            }
            return;
        } else if (BigTiles.in(slot, HAMMER)) {
            actions.craftNow();
        } else if (BigTiles.in(slot, BANISH)) {
            banishArmed = actions.toggleBanish(banishArmed);
        } else if (BigTiles.in(slot, RECIPES)) {
            plugin.matches().controls().use(viewer, session, Controls.Control.RECIPES);
            return;
        } else if (slot == BUYBACK) {
            actions.buyBack();
        } else if (BigTiles.in(slot, BUILDS)) {
            plugin.matches().controls().use(viewer, session, Controls.Control.BUILDS);
            return;
        } else if (BigTiles.in(slot, BACKPACK)) {
            plugin.matches().menus().openBackpack(viewer);
            return;
        } else {
            return;
        }
        render();
    }

    @Override
    protected Optional<ZoneSet> zones() {
        // В магазине без полноэкранного фона нижние слоты служат хранилищем и навигацией матча.
        return Optional.empty();
    }

    @Override
    public void clickBottom(int slot, InventoryClickEvent event) {
        plugin.matches().controls().clickInventory(viewer, session, slot, event);
        render();
    }

    @Override
    protected void opened() {
        HandCursor.show(viewer, session);
    }

    @Override
    boolean showsHand() {
        return true;
    }
}
