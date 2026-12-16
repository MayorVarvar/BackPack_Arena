package dev.backpackarena.plugin.gui;

import dev.backpackarena.plugin.client.ModChannel;
import dev.backpackarena.plugin.client.ZoneClick;
import dev.backpackarena.plugin.client.ZoneSet;
import java.util.Objects;
import java.util.OptionalInt;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * Клиентский мод у игроков — для меню: есть ли он у игрока, зоны окна ему, а его клики и приветствие —
 * в открытое меню ({@link Menu}). Канал задаётся при старте плагина; без него мода «нет» ни у кого.
 */
public final class ClientMod {

    private static ModChannel channel;

    private ClientMod() {
    }

    public static void init(@NotNull ModChannel modChannel) {
        channel = Objects.requireNonNull(modChannel, "modChannel");
    }

    /** Что делать с сообщениями мода: приветствие перерисовывает открытое меню, клики идут в него. */
    @NotNull
    public static ModChannel.Handler handler() {
        return new ModChannel.Handler() {
            @Override
            public void hello(@NotNull Player player) {
                Menu.modArrived(player);
            }

            @Override
            public void clicked(@NotNull Player player, @NotNull ZoneClick click) {
                Menu.zoneClicked(player, click);
            }
        };
    }

    static boolean present(@NotNull Player player) {
        return channel != null && channel.present(player);
    }

    /** Шлёт зоны открытого окна; номер набора — с ним придут клики. Мода нет — пусто. */
    @NotNull
    static OptionalInt send(@NotNull Player player, @NotNull ZoneSet zones) {
        if (!present(player)) return OptionalInt.empty();
        return OptionalInt.of(channel.send(player, zones));
    }
}
