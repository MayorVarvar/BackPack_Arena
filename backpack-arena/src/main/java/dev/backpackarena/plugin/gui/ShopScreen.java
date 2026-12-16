package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.economy.Buyback;
import dev.backpackarena.core.economy.EconomyConfig;
import dev.backpackarena.core.economy.Shop;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.model.Rarity;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.client.ZoneSet;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Магазин во весь экран: тот же фон и боковые панели, что у рюкзака ({@link BackpackScreen}), в окне —
 * витрина из пяти карточек, строка шансов редкостей и плашки «Обновить», «Крафт», «Изгнание», «Выкуп»
 * с ценами (фон — compose_bg.py --shop). Без пака или без раскладки магазина — обычное окно
 * ({@link ShopMenu}).
 */
final class ShopScreen {

    /** Приставка вариантов фона магазина: "shop:" + id героя или "shop:none". */
    static final String SCREEN = "shop:";
    private static final TextColor NAME = Palette.LEATHER_TEXT;
    private static final TextColor DIM = Palette.LEATHER_DIM;
    private static final TextColor SHORT = TextColor.color(0xE2705F);
    private static final TextColor FREE = TextColor.color(0x7FD98B);
    private static final String ODDS = "shop_odds";
    private static final int HINT_ITEM_WIDTH = 110;

    private ShopScreen() {
    }

    /** У игрока пак, и раскладка знает экран магазина. */
    static boolean available(@NotNull Player viewer) {
        return GuiTheme.themed(viewer) && ScreenLayout.backpack().filter(ShopScreen::fits).isPresent();
    }

    static boolean fits(@NotNull ScreenLayout layout) {
        return layout.hasVariant(SCREEN + BackpackScreen.NO_PORTRAIT) && layout.hasSlot("shop_reroll");
    }

    /** Заголовок-экран для игрока; пусто — нет пака или раскладки магазина. */
    @NotNull
    static Optional<Component> title(@NotNull BackpackArenaPlugin plugin, @NotNull Player viewer,
                                     @NotNull PlayerSession session, boolean banishArmed) {
        if (!GuiTheme.themed(viewer)) return Optional.empty();
        RunState run = session.run();
        return ScreenLayout.backpack().filter(ShopScreen::fits).map(layout ->
                render(layout, run, session.hand(), banishArmed, BackpackScreen.heroLevel(plugin, viewer, run),
                        BackpackScreen.opponent(session),
                        TopBar.of(viewer, session, layout, Controls.Control.SHOP).orElse(null)));
    }

    /** Зоны полосы кнопок для игрока с модом. */
    @NotNull
    static Optional<ZoneSet> zones(@NotNull Player viewer, @NotNull PlayerSession session, int rows) {
        if (!GuiTheme.themed(viewer)) return Optional.empty();
        return ScreenLayout.backpack().filter(ShopScreen::fits)
                .filter(layout -> TopBar.of(viewer, session, layout, Controls.Control.SHOP).isPresent())
                .map(layout -> TopBar.zones(layout, session, rows));
    }

    /**
     * @param banishArmed нажато «Изгнание»: следующий клик по товару убирает его
     * @param bar         полоса кнопок сверху (игроку с модом) или null
     */
    @NotNull
    static Component render(@NotNull ScreenLayout layout, @NotNull RunState run, @Nullable ItemInstance hand,
                            boolean banishArmed, @NotNull BackpackScreen.HeroLevel level,
                            @NotNull BackpackScreen.Opponent opponent, @Nullable TopBar.State bar) {
        ScreenTitle title = BackpackScreen.start(layout, run, SCREEN, bar);
        BackpackScreen.panels(title, run, hand, level, opponent);
        title.text("shop_round", "раунд " + run.round(), BackpackScreen.COUNT)
                .line(ODDS, odds(layout, run));
        plates(title, layout, run, banishArmed);
        return title.line(BackpackScreen.HINT_SLOT, hints(layout, run, hand, banishArmed)).build();
    }

    /**
     * Шансы редкостей в этом раунде, каждая своим цветом. Не влезает — названия сокращаются, потом
     * пропадает «Шансы:», потом остаются точки с процентами.
     */
    @NotNull
    static List<ScreenTitle.Piece> odds(@NotNull ScreenLayout layout, @NotNull RunState run) {
        Map<Rarity, Double> weights = run.content().economy().weightsFor(run.round());
        double total = Math.max(1e-9, weights.values().stream().mapToDouble(Double::doubleValue).sum());
        int maxWidth = layout.slot(ODDS).maxWidth();
        List<ScreenTitle.Piece> line = List.of();
        for (int style = 0; style < 4; style++) {
            List<ScreenTitle.Piece> pieces = new ArrayList<>();
            if (style < 2) pieces.add(new ScreenTitle.Piece("Шансы: ", BackpackScreen.HINT_TEXT));
            for (Rarity rarity : Rarity.values()) {
                double weight = weights.getOrDefault(rarity, 0.0);
                if (weight <= 0) continue;
                if (pieces.size() > (style < 2 ? 1 : 0)) {
                    pieces.add(new ScreenTitle.Piece(" · ", BackpackScreen.HINT_DOT));
                }
                String percent = Math.round(weight * 100 / total) + "%";
                String name = switch (style) {
                    case 0 -> rarity.displayName();
                    case 1, 2 -> shortName(rarity.displayName());
                    default -> "•";
                };
                pieces.add(new ScreenTitle.Piece(name + " " + percent, TextColor.color(rarity.color())));
            }
            line = pieces;
            if (ScreenTitle.width(layout, ODDS, pieces) <= maxWidth) return pieces;
        }
        return line;
    }

    /** «Легендарный» → «Лег.». */
    private static String shortName(String name) {
        return name.length() <= 4 ? name : name.substring(0, 3) + ".";
    }

    /** Плашки: название, правее — цена (красная, если золота не хватает); недоступное — тусклое. */
    private static void plates(ScreenTitle title, ScreenLayout layout, RunState run, boolean banishArmed) {
        Shop shop = run.shop();
        EconomyConfig economy = run.content().economy();
        int gold = run.gold();
        if (shop.freeRerolls() > 0) {
            plate(title, layout, "shop_reroll", "Обновить", NAME, "0", FREE);
        } else {
            int cost = shop.nextRerollCost();
            plate(title, layout, "shop_reroll", "Обновить", NAME, String.valueOf(cost), cost(cost, gold));
        }

        boolean ready = !CraftingEngine.findMatches(run.grid(), run.recipes()).isEmpty();
        int hammer = economy.craftHammerCost(run.hammerUses());
        plate(title, layout, "shop_hammer", "Крафт", ready ? NAME : DIM, String.valueOf(hammer), cost(hammer, gold));

        if (!run.banishUnlocked()) {
            plate(title, layout, "shop_banish", "Изгнание", DIM, null, null);
        } else if (banishArmed) {
            plate(title, layout, "shop_banish", "Отмена", SHORT, null, null);
        } else {
            int cost = run.nextBanishCost();
            plate(title, layout, "shop_banish", "Изгнание", NAME, String.valueOf(cost), cost(cost, gold));
        }

        Buyback.Entry last = shop.buyback().last();
        if (last == null) {
            plate(title, layout, "shop_buyback", "Выкуп", DIM, null, null);
        } else {
            plate(title, layout, "shop_buyback", "Выкуп", NAME, String.valueOf(last.getPrice()),
                    cost(last.getPrice(), gold));
        }
    }

    private static TextColor cost(int cost, int gold) {
        return cost > gold ? SHORT : BackpackScreen.COUNT;
    }

    private static void plate(ScreenTitle title, ScreenLayout layout, String slot, String name, TextColor nameColor,
                              @Nullable String cost, @Nullable TextColor costColor) {
        List<ScreenTitle.Piece> pieces = new ArrayList<>();
        pieces.add(new ScreenTitle.Piece(name, nameColor));
        if (cost != null && costColor != null) {
            pieces.add(new ScreenTitle.Piece(" " + cost, costColor));
            if (ScreenTitle.width(layout, slot, pieces) > layout.slot(slot).maxWidth()) pieces.remove(1);
        }
        title.line(slot, pieces);
    }

    /** Строка подсказок внизу: что сейчас делают клики в магазине. */
    @NotNull
    static List<ScreenTitle.Piece> hints(@NotNull ScreenLayout layout, @NotNull RunState run,
                                         @Nullable ItemInstance hand, boolean banishArmed) {
        List<List<ScreenTitle.Piece>> parts = new ArrayList<>();
        if (banishArmed) {
            parts.add(List.of(new ScreenTitle.Piece("Изгнание:", SHORT),
                    new ScreenTitle.Piece(" ЛКМ по товару — убрать до конца матча", BackpackScreen.HINT_TEXT)));
            parts.add(BackpackScreen.key("«Отмена»", " — передумать"));
        } else if (hand != null) {
            String name = "«" + ScreenTitle.fit(layout.slot(BackpackScreen.HINT_SLOT).sheet(), hand.def().name(),
                    HINT_ITEM_WIDTH) + "»";
            int price = hand.def().sellPrice(run.content().economy().sellRatio());
            parts.add(List.of(new ScreenTitle.Piece(name, BackpackScreen.COUNT),
                    new ScreenTitle.Piece(" на курсоре", BackpackScreen.HINT_TEXT)));
            parts.add(BackpackScreen.key("«Рюкзак»", " — положить в сумку"));
            parts.add(BackpackScreen.key("«Продать»", " — +" + price + " зол."));
            parts.add(BackpackScreen.key("ЛКМ", " по хранилищу — оставить там"));
        } else {
            parts.add(BackpackScreen.key("ЛКМ", " — купить"));
            parts.add(BackpackScreen.key("ПКМ", " — в резерв"));
            parts.add(BackpackScreen.key("Shift+клик", " в хранилище — продать"));
        }
        return BackpackScreen.fitted(layout, BackpackScreen.HINT_SLOT, parts);
    }

    /** Подсказка «Обновить»: обновлений, бесплатных, шансы и доход следующего раунда. */
    @NotNull
    static List<String> rerollLore(@NotNull RunState run) {
        Shop shop = run.shop();
        EconomyConfig economy = run.content().economy();
        List<String> lore = new ArrayList<>();
        lore.add("Пять новых товаров; резерв останется");
        lore.add("Обновлений в этом раунде: " + shop.rerollsThisRound()
                + (shop.freeRerolls() > 0 ? " · бесплатных от дара: " + shop.freeRerolls() : ""));
        List<String> odds = new ArrayList<>();
        Map<Rarity, Double> weights = economy.weightsFor(run.round());
        double total = Math.max(1e-9, weights.values().stream().mapToDouble(Double::doubleValue).sum());
        weights.forEach((rarity, w) -> {
            if (w > 0) odds.add(rarity.displayName().toLowerCase(Locale.ROOT) + " " + Math.round(w * 100 / total) + "%");
        });
        lore.add("Шансы: " + String.join(", ", odds));
        lore.add("Золото в следующем раунде: " + economy.income(run.round() + 1, false, 0)
                + " (с победой " + economy.income(run.round() + 1, true, run.streak() + 1) + ")");
        return lore;
    }
}
