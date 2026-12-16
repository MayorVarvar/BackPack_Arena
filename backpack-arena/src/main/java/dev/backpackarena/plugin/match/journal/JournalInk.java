package dev.backpackarena.plugin.match.journal;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.jetbrains.annotations.NotNull;

/** Цвета книги журнала — тёмные: страницы книги светлые. */
final class JournalInk {

    static final TextColor ME = NamedTextColor.DARK_GREEN;
    static final TextColor FOE = NamedTextColor.DARK_RED;
    static final TextColor INK = NamedTextColor.BLACK;
    static final TextColor DIM = NamedTextColor.DARK_GRAY;
    static final TextColor HEAD = NamedTextColor.DARK_BLUE;
    static final TextColor NOTE = NamedTextColor.DARK_PURPLE;
    static final String HEART = "❤";

    private static final TextColor HINT = NamedTextColor.GRAY;

    private JournalInk() {
    }

    @NotNull
    static TextColor side(boolean mine) {
        return mine ? ME : FOE;
    }

    /** Подсказка при наведении на строку. */
    @NotNull
    static HoverEvent<Component> hint(@NotNull String text) {
        return HoverEvent.showText(Component.text(text, HINT));
    }

    /** Число без дробной части. */
    @NotNull
    static String rounded(double value) {
        return String.valueOf(Math.round(value));
    }
}
