package dev.backpackarena.client;

import java.util.List;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/**
 * Место экрана, которое кликается: прямоугольник в px GUI от левого верхнего угла окна (выше и левее
 * окна — отрицательные) и подсказка при наведении (первая строка — название).
 */
public record Zone(@NotNull String id, int x, int y, int width, int height, @NotNull List<String> lines) {

    public Zone {
        Objects.requireNonNull(id, "id");
        lines = List.copyOf(Objects.requireNonNull(lines, "lines"));
    }

    /** Точка (px GUI от угла окна) внутри зоны. */
    public boolean contains(double relX, double relY) {
        return relX >= x && relX < x + width && relY >= y && relY < y + height;
    }
}
