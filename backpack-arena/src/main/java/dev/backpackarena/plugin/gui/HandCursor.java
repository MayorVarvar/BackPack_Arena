package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.List;
import java.util.Objects;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Предмет «в руке» ({@link PlayerSession#hand()}) на курсоре мыши. Курсор только рисует руку:
 * клики отменяет {@link MenuListener}, а сам предмет хранит сессия.
 *
 * <p>Рука видна только в окнах, где заняты все слоты ({@link Menu#showsHand()}): перетаскивание
 * на один пустой слот ванилла выполняет как обычный клик, и Paper не присылает о нём событий.
 * Поэтому в матче нижний инвентарь всегда заполнен ({@link Controls#render}).
 */
public final class HandCursor {

    private static NamespacedKey key;

    private HandCursor() {
    }

    static void init(@NotNull Plugin plugin) {
        key = new NamespacedKey(Objects.requireNonNull(plugin, "plugin"), "hand");
    }

    /** Рисует руку на курсоре или убирает её, если руки нет или окно её не показывает. */
    static void show(@NotNull Player player, @NotNull PlayerSession session) {
        ItemInstance hand = session.hand();
        ItemStack wanted = hand != null && visible(player) ? display(player, session.run(), hand) : null;
        ItemStack current = player.getItemOnCursor();

        if (wanted == null ? isHand(current) : !wanted.equals(current)) {
            player.setItemOnCursor(wanted);
        }
    }

    /** Убирает руку с курсора: при закрытии окна ванилла вернула бы её в инвентарь или бросила на землю. */
    static void hide(@NotNull Player player) {
        if (isHand(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
        }
    }

    /** Открытое окно показывает руку на курсоре. */
    public static boolean visible(@NotNull Player player) {
        return player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu menu && menu.showsHand();
    }

    private static boolean isHand(@Nullable ItemStack stack) {
        return stack != null && stack.hasItemMeta()
                && stack.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    private static ItemStack display(Player player, RunState run, ItemInstance hand) {
        // в паке — картинка во всю форму предмета: под мышью его левая верхняя клетка
        ItemStack stack = CellLook.cursor(hand).apply(ItemRenderer.item(run.effective(hand), hand, -1, false, List.of()));
        ItemMeta meta = stack.getItemMeta();
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        stack.setItemMeta(meta);
        Icons.adapt(player, stack);
        return stack;
    }
}
