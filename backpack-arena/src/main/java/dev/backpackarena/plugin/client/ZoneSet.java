package dev.backpackarena.plugin.client;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.IntStream;
import org.jetbrains.annotations.NotNull;

/**
 * Всё, что мод должен знать об открытом окне: размер окна (по нему он проверяет, что зоны пришли к
 * тому окну), кликабельные места и слоты окна, которые он не рисует и не даёт навести.
 *
 * @param hiddenSlots номера слотов в окне (как у клиента: сначала слоты сундука, потом инвентарь)
 */
public record ZoneSet(int windowWidth, int windowHeight, @NotNull List<ScreenZone> zones,
                      @NotNull List<Integer> hiddenSlots) {

    public ZoneSet {
        if (windowWidth <= 0 || windowHeight <= 0) throw new IllegalArgumentException("окно " + windowWidth + "x" + windowHeight);
        zones = List.copyOf(Objects.requireNonNull(zones, "zones"));
        hiddenSlots = List.copyOf(Objects.requireNonNull(hiddenSlots, "hiddenSlots"));
    }

    @NotNull
    public static ZoneSet menuOnly(int rows, List<ScreenZone> zones) {
        int firstPlayerSlot = rows * 9;
        return new ZoneSet(176, 114 + rows * 18, zones,
                IntStream.range(firstPlayerSlot, firstPlayerSlot + 36).boxed().toList());
    }

    @NotNull
    public Optional<ScreenZone> zone(@NotNull String id) {
        Objects.requireNonNull(id, "id");
        return zones.stream().filter(zone -> zone.id().equals(id)).findFirst();
    }
}
