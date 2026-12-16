package dev.backpackarena.plugin.client;

import java.util.List;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/**
 * Место на экране, которое кликается у игрока с клиентским модом: прямоугольник в px GUI от левого
 * верхнего угла окна (выше и левее окна — отрицательные) и подсказка при наведении.
 *
 * @param id    что нажато — сервер узнаёт кнопку по нему
 * @param lines подсказка: первая строка — название, остальные — описание; пусто — без подсказки
 */
public record ScreenZone(@NotNull String id, int x, int y, int width, int height, @NotNull List<String> lines) {

    /** Длиннее id не бывает: клик с таким id — испорченный пакет. */
    public static final int MAX_ID_LENGTH = 32;

    public ScreenZone {
        Objects.requireNonNull(id, "id");
        if (id.isEmpty() || id.length() > MAX_ID_LENGTH) throw new IllegalArgumentException("id зоны: " + id);
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("пустая зона " + id);
        lines = List.copyOf(Objects.requireNonNull(lines, "lines"));
    }
}
