package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.economy.Buyback;
import dev.backpackarena.core.economy.Shop;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.session.PlayerSession;
import dev.backpackarena.plugin.tutorial.TutorialService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Что делают кнопки магазина — одинаково в обычном окне ({@link ShopMenu}) и во весь экран
 * ({@link ShopScreenMenu}): покупка (предмет — на курсор), резерв, изгнание, обновление, ускоренный
 * крафт и выкуп проданного. Плюс карточка товара: предмет, ценник и метка рецепта.
 */
final class ShopActions {

    /** Карточка товара: предмет с подсказкой, ценник цвета редкости (число — цена), метка рецепта или null. */
    record Card(@NotNull ItemStack item, @NotNull ItemStack price, @Nullable ItemStack hint) {
    }

    private final BackpackArenaPlugin plugin;
    private final Player viewer;
    private final PlayerSession session;

    ShopActions(@NotNull BackpackArenaPlugin plugin, @NotNull Player viewer, @NotNull PlayerSession session) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.viewer = Objects.requireNonNull(viewer, "viewer");
        this.session = Objects.requireNonNull(session, "session");
    }

    /** Карточка товара; {@code banishArmed} — подсказка «изгнать» вместо «купить». */
    @NotNull
    static Card card(@NotNull RunState run, @NotNull Shop shop, @NotNull Shop.Offer offer, boolean banishArmed) {
        ItemDef def = offer.item();
        int price = shop.priceOf(offer);
        List<String> hints = new ArrayList<>();
        if (offer.onSale()) {
            hints.add("Скидка: было " + def.price() + " зол.");
        }
        if (offer.reserved()) {
            hints.add("В резерве — останется при обновлении");
        }
        int level = run.loadout().itemLevel(def.id());
        if (level > 1) {
            hints.add("Ваш уровень предмета: " + level);
        }
        hints.add(banishArmed ? "ЛКМ — изгнать до конца матча"
                : "ЛКМ — купить · ПКМ — " + (offer.reserved() ? "снять резерв" : "в резерв"));
        CraftingEngine.Hint hint = CraftingEngine.hint(run, def, null);
        ItemStack item = RecipeHints.apply(ItemRenderer.item(def, null, price, false, hints), run.content(), hint);

        ItemStack tag = noGlint(item.withType(Material.GOLD_NUGGET));
        tag.setAmount(Math.max(1, Math.min(99, price)));
        ItemStack priceTag = Icons.icon(tag, "price_" + def.rarity().name().toLowerCase(Locale.ROOT)
                + (offer.reserved() ? "_lock" : offer.onSale() ? "_sale" : ""));
        ItemStack mark = hint == null ? null : Icons.icon(noGlint(item.withType(Material.PAPER)),
                "hint_" + hint.level().name().toLowerCase(Locale.ROOT));
        return new Card(item, priceTag, mark);
    }

    private static ItemStack noGlint(ItemStack stack) {
        ItemMeta meta = stack.getItemMeta();
        meta.setEnchantmentGlintOverride(false);
        stack.setItemMeta(meta);
        return stack;
    }

    /**
     * Клик по товару {@code index}: при взведённом изгнании — изгнать, ПКМ — резерв, иначе купить.
     */
    void offer(int index, boolean right, boolean banish) {
        Shop shop = session.run().shop();
        if (index >= shop.offers().size() || shop.offers().get(index) == null) return;
        Shop.Offer offer = shop.offers().get(index);
        if (banish) {
            int cost = session.run().nextBanishCost();
            Shop.Result r = shop.banish(index);
            if (r == Shop.Result.LOCKED) {
                banishLocked();
            } else {
                feedback(r, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, "Изгнано: " + offer.item().name() + " за " + cost + " зол.");
            }
        } else if (right) {
            boolean wasReserved = offer.reserved();
            feedback(shop.toggleReserve(index), Sound.UI_BUTTON_CLICK,
                    wasReserved ? "Резерв снят" : "В резерве: " + offer.item().name() + " — останется при обновлении");
        } else {
            buy(shop, index, offer);
        }
    }

    private void buy(Shop shop, int index, Shop.Offer offer) {
        int price = shop.priceOf(offer);
        Shop.Result r = shop.buy(index);
        feedback(r, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, String.format(Locale.ROOT,
                "Куплено: %s за %d зол. — на курсоре: «Рюкзак» → клик по клетке сумки", offer.item().name(), price));
        if (r != Shop.Result.OK) return;

        // купленное легло последним в хранилище: берём его на курсор, а прежний предмет с курсора — в хранилище
        List<ItemInstance> storage = session.run().storage();
        ItemInstance bought = storage.remove(storage.size() - 1);
        session.stashHand();
        session.setHand(bought);
        plugin.tutorial().on(viewer, TutorialService.Trigger.BOUGHT);
    }

    void reroll() {
        Shop shop = session.run().shop();
        int cost = shop.nextRerollCost();
        feedback(shop.reroll(), Sound.UI_BUTTON_CLICK, cost == 0 ? "Бесплатное обновление от дара. Резерв сохранён."
                : "Обновлено за " + cost + " зол. Резерв сохранён.");
    }

    void craftNow() {
        plugin.matches().controls().craftNow(viewer, session);
    }

    /** «Изгнание»: взвести или снять; камень ещё не открыт — остаётся как было. */
    boolean toggleBanish(boolean armed) {
        if (!session.run().banishUnlocked()) {
            banishLocked();
            return false;
        }
        boolean next = !armed;
        viewer.playSound(viewer.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, next ? 0.8f : 1.3f);
        Msg.bar(viewer, next ? "Выберите товар, который убрать до конца матча" : "Изгнание отменено", Palette.GOLD);
        return next;
    }

    void buyBack() {
        Shop shop = session.run().shop();
        Buyback.Entry last = shop.buyback().last();
        if (last == null) {
            Msg.bar(viewer, "Выкупать нечего: в этом раунде ничего не продано", Palette.MUTED);
            return;
        }
        feedback(shop.buyBack(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP,
                "Выкуплено: " + last.getItem().def().name() + " за " + last.getPrice() + " зол. — в хранилище");
    }

    private void banishLocked() {
        Msg.bar(viewer, "Камень изгнания открывается на " + session.run().content().progression().banishLevel()
                + " уровне аккаунта", Palette.RED);
    }

    private void feedback(Shop.Result r, Sound sound, String success) {
        if (r == Shop.Result.OK) {
            viewer.playSound(viewer.getLocation(), sound, 0.7f, 1.2f);
            Msg.bar(viewer, success, Palette.LIME);
        } else {
            Msg.bar(viewer, r.message(), Palette.RED);
            viewer.playSound(viewer.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
        }
    }
}
