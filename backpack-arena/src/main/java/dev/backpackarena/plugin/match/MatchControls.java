package dev.backpackarena.plugin.match;

import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.economy.Shop;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.gui.BuildsMenu;
import dev.backpackarena.plugin.gui.Controls;
import dev.backpackarena.plugin.gui.StorageLid;
import dev.backpackarena.plugin.gui.HandCursor;
import dev.backpackarena.plugin.gui.Msg;
import dev.backpackarena.plugin.gui.Palette;
import dev.backpackarena.plugin.gui.RecipeMenu;
import dev.backpackarena.plugin.gui.RecipeScreenMenu;
import dev.backpackarena.plugin.session.PlayerSession;
import dev.backpackarena.plugin.tutorial.TutorialService;
import java.util.List;
import java.util.Objects;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Управление в матче: кнопки хотбара, хранилище в инвентаре, продажа и ускоренный крафт. */
public final class MatchControls {

    private static final int DEGREES_PER_ROTATION = 90;

    private final BackpackArenaPlugin plugin;
    private final MatchService matches;
    private final MatchMenus menus;

    MatchControls(@NotNull BackpackArenaPlugin plugin, @NotNull MatchService matches, @NotNull MatchMenus menus) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.matches = Objects.requireNonNull(matches, "matches");
        this.menus = Objects.requireNonNull(menus, "menus");
    }

    /** Клик по инвентарю игрока: хотбар — кнопки, основные слоты — хранилище. */
    public void clickInventory(
            @NotNull Player player, @Nullable PlayerSession session, int slot, @NotNull InventoryClickEvent event) {
        if (session == null || session.inBattle()) return;

        if (session.run().decisions().pending() != null) return;
        if (slot < Controls.STORAGE_FIRST_SLOT) {
            Controls.Control control = Controls.Control.bySlot(slot);
            if (control != null) use(player, session, control);
            return;
        }

        int index = slot - Controls.STORAGE_FIRST_SLOT;
        if (index >= Controls.STORAGE_SLOTS) return; // слоты брони и второй руки
        if (StorageLid.hidden(player, session)) return; // свёрнуто: открывается ярлыком или кликом по крышке

        clickStorage(player, session, index, event.isShiftClick());
        Controls.render(player, session);
    }

    public void use(@NotNull Player player, @Nullable PlayerSession session, @NotNull Controls.Control control) {
        if (session == null || session.inBattle()) return;

        if (session.run().decisions().pending() != null && control != Controls.Control.LEAVE) {
            menus.openShop(player);
            return;
        }
        switch (control) {
            case ROTATE -> rotateHand(player, session);
            case SELL -> sellHand(player, session);
            case SHOP -> {
                menus.openShop(player);
                return;
            }
            case BACKPACK -> {
                menus.openBackpack(player);
                return;
            }
            case RECIPES -> {
                menus.later(player, session, () -> openRecipes(player, session));
                return;
            }
            case BUILDS -> {
                menus.later(player, session, () -> BuildsMenu.open(plugin, player, session));
                return;
            }
            case FIGHT -> {
                matches.battles().ready(player);
                return;
            }
            case LEAVE -> {
                confirmLeave(player, session);
                return;
            }
        }
        menus.refresh(player, session);
    }

    /** Ускоренный крафт из магазина: все готовые рецепты рюкзака за золото. */
    public void craftNow(@NotNull Player player, @NotNull PlayerSession session) {
        if (session.run().decisions().pending() != null || session.ready() || session.inBattle()) return;
        RunState run = session.run();
        List<CraftingEngine.Match> ready = CraftingEngine.findMatches(run.grid(), run.recipes());
        if (ready.isEmpty()) {
            Msg.bar(player, "Нет готовых рецептов: положите ингредиенты рядом в рюкзаке", NamedTextColor.RED);
            return;
        }

        int cost = run.content().economy().craftHammerCost(run.hammerUses());
        if (!run.spend(cost)) {
            Msg.bar(player, "Не хватает золота (" + cost + ")", NamedTextColor.RED);
            return;
        }

        run.incrementHammerUses();
        for (CraftingEngine.Match match : ready) {
            if (run.decisions().reserveShield(match)) continue;
            ItemInstance created = CraftingEngine.apply(run, match);
            Msg.good(player, "Создано: " + created.def().name());
        }
        if (run.decisions().pending() != null) menus.openShop(player);
    }

    /** Клик мимо окна: предмет с курсора возвращается в хранилище. */
    public void putAway(@NotNull Player player, @Nullable PlayerSession session) {
        if (session == null || session.inBattle()) return;
        ItemInstance hand = session.hand();
        if (hand == null) return;

        session.stashHand();
        Msg.bar(player, "«" + hand.def().name() + "» — в хранилище", Palette.GOLD);
        player.playSound(player.getLocation(), Sound.ITEM_BUNDLE_INSERT, 0.6f, 0.8f);
        menus.refresh(player, session);
    }

    /** Окно закрыто: предмет с курсора уходит в хранилище, хотбар перерисуется на следующем тике. */
    public void closed(@NotNull Player player, @Nullable PlayerSession session) {
        if (session == null || session.hand() == null) return;

        session.stashHand();
        menus.later(player, session, () -> Controls.render(player, session));
    }

    private void clickStorage(Player player, PlayerSession session, int index, boolean shift) {
        List<ItemInstance> storage = session.run().storage();
        boolean occupied = index < storage.size();
        ItemInstance hand = session.hand();
        if (shift) {
            if (occupied) sell(player, session, storage.get(index));
            return;
        }

        if (hand != null) {
            // как в ванилле: на занятый слот — обмен, на пустой — положить
            session.setHand(occupied ? storage.set(index, hand) : null);
            if (!occupied) storage.add(hand);
            player.playSound(player.getLocation(), Sound.ITEM_BUNDLE_INSERT, 0.6f, 1f);
            return;
        }
        if (!occupied) return;

        ItemInstance taken = storage.remove(index);
        session.setHand(taken);
        player.playSound(player.getLocation(), Sound.ITEM_BUNDLE_REMOVE_ONE, 0.6f, 1f);
        if (HandCursor.visible(player)) {
            Msg.bar(player, "«" + taken.def().name() + "» на курсоре · кликните по клетке рюкзака", Palette.GOLD);
        } else {
            // в своём инвентаре (клавиша E) курсора с рукой нет — сразу открываем рюкзак
            menus.openBackpack(player);
        }
    }

    private void rotateHand(Player player, PlayerSession session) {
        ItemInstance hand = session.hand();
        if (hand == null) {
            Msg.bar(player, "Сначала возьмите предмет на курсор", NamedTextColor.RED);
            return;
        }
        if (!hand.rotate()) {
            Msg.bar(player, "Этот предмет нельзя поворачивать", NamedTextColor.RED);
            return;
        }

        Msg.bar(player, "«" + hand.def().name() + "»: " + hand.rotation() * DEGREES_PER_ROTATION
                + "° · блестят клетки, куда он встанет", Palette.GOLD);
        plugin.tutorial().on(player, TutorialService.Trigger.ROTATED);
    }

    private void sellHand(Player player, PlayerSession session) {
        ItemInstance hand = session.hand();
        if (hand == null) {
            Msg.bar(player, "Возьмите предмет на курсор и нажмите «Продать»", NamedTextColor.RED);
            return;
        }

        session.setHand(null);
        session.run().storage().add(hand);
        sell(player, session, hand);
    }

    private void sell(Player player, PlayerSession session, ItemInstance item) {
        int price = item.def().sellPrice(session.run().content().economy().sellRatio());
        Shop.Result result = session.run().shop().sell(item);
        if (result == Shop.Result.OK) {
            Msg.bar(player, "Продано: " + item.def().name() + " +" + price + " зол.", NamedTextColor.GOLD);
        } else {
            Msg.bar(player, result.message(), NamedTextColor.RED);
        }
    }

    private void openRecipes(Player player, PlayerSession session) {
        if (RecipeScreenMenu.available(player)) {
            new RecipeScreenMenu(plugin, player, session).open();
        } else {
            new RecipeMenu(plugin, player, session.run()).open();
        }
        plugin.tutorial().on(player, TutorialService.Trigger.RECIPES_OPENED);
    }

    private void confirmLeave(Player player, PlayerSession session) {
        if (session.confirmLeave()) {
            matches.leave(player);
        } else {
            Msg.bar(player, "Нажмите ещё раз, чтобы выйти из матча", NamedTextColor.YELLOW);
        }
    }
}
