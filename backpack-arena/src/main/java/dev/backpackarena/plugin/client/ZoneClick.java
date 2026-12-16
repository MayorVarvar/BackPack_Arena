package dev.backpackarena.plugin.client;

import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/**
 * Клик по месту экрана из мода.
 *
 * @param seq    номер набора зон, по которому кликнули ({@link ModChannel#send})
 * @param button кнопка мыши: 0 — левая, 1 — правая
 */
public record ZoneClick(int seq, @NotNull String zoneId, int button, boolean shift) {

    public static final int LEFT = 0;
    public static final int RIGHT = 1;

    public ZoneClick {
        Objects.requireNonNull(zoneId, "zoneId");
    }

    public boolean right() {
        return button == RIGHT;
    }
}
