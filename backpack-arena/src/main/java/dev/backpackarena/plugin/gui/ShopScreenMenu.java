package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.economy.EconomyConfig;
import dev.backpackarena.core.economy.Shop;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.client.ZoneSet;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Магазин во весь экран ({@link ShopScreen}) — для игроков с паком. Окно того же размера, что рюкзак;
 * переходы (рюкзак, рецепты, сборки, в бой) — на кнопках хотбара или, с модом, на полосе сверху.
 *
 * <pre>
 * [т1] .  [т2] .  [т3] .  [т4] .  [т5]   ← товар
 * [ц1] .  [ц2] .  [ц3] .  [ц4] .  [ц5]   ← ценник: цвет редкости, число — цена
 * [р1] .  [р2] .  [р3] .  [р4] .  [р5]   ← метка рецепта
 *              шансы редкостей
 * [⟳ Обновить  ]  .  [⚒ Крафт       ]
 * [✕ Изгнание  ]  .  [⤺ Выкуп       ]
 * </pre>
 * ЛКМ по товару — купить (предмет — на курсор), ПКМ — резерв; «Изгнание», затем товар — убрать его
 * до конца матча. Плашка кликается целиком, подсказка — у всех её слотов.
 */
public final class ShopScreenMenu extends Menu {

    private static final int OFFERS = 5;
    private static final int PRICE_ROW = 1;
    private static final int HINT_ROW = 2;
    private static final int[] REROLL = Tiles.rect(0, 4, 3, 4);
    private static final int[] HAMMER = Tiles.rect(5, 4, 8, 4);
    private static final int[] BANISH = Tiles.rect(0, 5, 3, 5);
    private static final int[] BUYBACK = Tiles.rect(5, 5, 8, 5);

    private final BackpackArenaPlugin plugin;
    private final PlayerSession session;
    private final ShopInfo info;
    private final ShopActions actions;
    /** Нажато «Изгнание»: следующий клик по товару убирает его. */
    private boolean banishArmed;

    public ShopScreenMenu(BackpackArenaPlugin plugin, Player viewer, PlayerSession session) {
        super(viewer, 6, Component.text("Магазин · раунд " + session.run().round(), Palette.GOLD), null,
                ShopScreen.title(plugin, viewer, session, false).orElse(null));
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.session = Objects.requireNonNull(session, "session");
        this.info = new ShopInfo(plugin, viewer, session);
        this.actions = new ShopActions(plugin, viewer, session);
    }

    /** У игрока пак, и раскладка знает экран магазина; иначе — обычное окно {@link ShopMenu}. */
    public static boolean available(@NotNull Player viewer) {
        return ShopScreen.available(viewer);
    }

    /** Слот товара {@code index} в ряду {@code row} (0 — товар, 1 — ценник, 2 — метка рецепта). */
    static int offerSlot(int index, int row) {
        return row * 9 + index * 2;
    }

    /** Номер товара по слоту; не карточка — -1. */
    static int offerAt(int slot) {
        int col = slot % 9;
        int row = slot / 9;
        return row <= HINT_ROW && col % 2 == 0 ? col / 2 : -1;
    }

    @Override
    protected void draw() {
        RunState run = session.run();
        Shop shop = run.shop();
        Inventory inv = getInventory();
        ItemStack blank = GuiTheme.blank();
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, blank);
        }

        List<Shop.Offer> offers = shop.offers();
        for (int i = 0; i < OFFERS; i++) {
            card(inv, run, shop, i < offers.size() ? offers.get(i) : null, i);
        }

        Tiles.tile(inv, true, ItemRenderer.button("ui_reroll", Material.SUNFLOWER,
                shop.freeRerolls() > 0 ? "Обновить · бесплатно (" + shop.freeRerolls() + ")"
                        : "Обновить · " + shop.nextRerollCost() + " зол.", Palette.TEXT,
                ShopScreen.rerollLore(run).toArray(String[]::new)), REROLL[0], REROLL);

        EconomyConfig economy = run.content().economy();
        int ready = CraftingEngine.findMatches(run.grid(), run.recipes()).size();
        Tiles.tile(inv, true, ItemRenderer.button("ui_craft", Material.ANVIL,
                "Ускоренный крафт · " + economy.craftHammerCost(run.hammerUses()) + " зол.", Palette.TEXT,
                "Объединить готовые рецепты сейчас, не дожидаясь боя",
                ready > 0 ? "Готово рецептов: " + ready : "Готовых рецептов нет"), HAMMER[0], HAMMER);

        Tiles.tile(inv, true, banishItem(run), BANISH[0], BANISH);
        Tiles.tile(inv, true, info.buyback(shop), BUYBACK[0], BUYBACK);

        Controls.render(viewer, session);
    }

    private void card(Inventory inv, RunState run, Shop shop, Shop.Offer offer, int index) {
        int[] slots = {offerSlot(index, 0), offerSlot(index, PRICE_ROW), offerSlot(index, HINT_ROW)};
        if (offer == null) {
            Tiles.tile(inv, true, ItemRenderer.button("tile_check", Material.LIGHT_GRAY_STAINED_GLASS_PANE, "Куплено",
                    Palette.MUTED, "Новый товар — после обновления или в следующем раунде"), slots[0], slots);
            return;
        }
        ShopActions.Card card = ShopActions.card(run, shop, offer, banishArmed);
        inv.setItem(slots[0], card.item());
        inv.setItem(slots[1], card.price());
        if (card.hint() != null) {
            inv.setItem(slots[2], card.hint());
        } else {
            Tiles.tile(inv, true, card.item(), slots[2]);
        }
    }

    /** «Изгнание» с иконкой камня; взведено — с блеском. */
    private ItemStack banishItem(RunState run) {
        return Icons.icon(info.banish(run, banishArmed), "tile_banish");
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        int offer = offerAt(slot);
        if (offer >= 0) {
            boolean banish = banishArmed;
            banishArmed = false;
            actions.offer(offer, event.isRightClick(), banish);
        } else if (BigTiles.in(slot, REROLL)) {
            actions.reroll();
        } else if (BigTiles.in(slot, HAMMER)) {
            actions.craftNow();
        } else if (BigTiles.in(slot, BANISH)) {
            banishArmed = actions.toggleBanish(banishArmed);
        } else if (BigTiles.in(slot, BUYBACK)) {
            actions.buyBack();
        } else {
            return;
        }
        render();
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
    protected Optional<Component> screenTitle() {
        return ShopScreen.title(plugin, viewer, session, banishArmed);
    }

    /** Игроку с модом — кнопки полосы сверху, ряд хотбара в окне спрятан. */
    @Override
    protected Optional<ZoneSet> zones() {
        return ShopScreen.zones(viewer, session, rows());
    }

    @Override
    protected void clickZone(String zoneId, boolean right, boolean shift) {
        TopBar.click(plugin, viewer, session, zoneId, right, Controls.Control.SHOP);
    }

    @Override
    boolean showsHand() {
        return true;
    }
}
