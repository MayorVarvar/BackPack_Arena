package dev.backpackarena.client;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jetbrains.annotations.NotNull;

/**
 * Зоны одного окна от сервера: номер набора (с ним уходят клики), размер окна, к которому они
 * относятся, кликабельные места и слоты окна, которые мод не рисует и не даёт навести.
 */
public record ZoneMap(int seq, int windowWidth, int windowHeight, @NotNull List<Zone> zones,
                      @NotNull Set<Integer> hiddenSlots) {

    public ZoneMap {
        zones = List.copyOf(Objects.requireNonNull(zones, "zones"));
        hiddenSlots = Set.copyOf(Objects.requireNonNull(hiddenSlots, "hiddenSlots"));
    }

    /** Набор ничего не меняет: сервер так убирает зоны окна. */
    public boolean empty() {
        return zones.isEmpty() && hiddenSlots.isEmpty();
    }

    /** Зоны для окна этого размера (иначе они пришли к другому окну). */
    public boolean fits(int width, int height) {
        return width == windowWidth && height == windowHeight;
    }

    /** Зона под точкой (px GUI от угла окна); последняя в списке — сверху. */
    @NotNull
    public Optional<Zone> at(double relX, double relY) {
        for (int i = zones.size() - 1; i >= 0; i--) {
            if (zones.get(i).contains(relX, relY)) return Optional.of(zones.get(i));
        }
        return Optional.empty();
    }

    public boolean hides(int slotIndex) {
        return hiddenSlots.contains(slotIndex);
    }

    /** Высота нижней части текстуры сундука: хранилище матча остаётся видимым до ряда хотбара. */
    public int inventoryBackgroundHeight(int rows, int originalHeight) {
        int first = rows * 9;
        if (!allHidden(first + 27, first + 36)) return originalHeight;
        return allHidden(first, first + 27) ? 0 : Math.min(originalHeight, 71);
    }

    private boolean allHidden(int start, int end) {
        for (int slot = start; slot < end; slot++) {
            if (!hides(slot)) return false;
        }
        return true;
    }
}
