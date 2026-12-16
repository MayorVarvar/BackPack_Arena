package dev.backpackarena.plugin.match.stage;

import java.util.ArrayDeque;
import java.util.Deque;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

/** Числа одной стороны занимают общую подпись из двух строк над головным убором. */
final class HudPopups {
    private static final int COLUMNS = 13;
    private static final int MAX_ROWS = 2;
    private static final int SPACE = 2;

    private record Entry(String text, TextColor color, boolean critical, int expires) {}
    private final Deque<Entry> entries = new ArrayDeque<>();
    private int tick;
    private int longest;

    void push(String text, TextColor color, boolean critical, int lifetime) {
        if (!text.isBlank()) entries.addLast(new Entry(text, color, critical, tick + lifetime));
    }

    boolean advance() {
        tick++;
        if (entries.isEmpty() || entries.getFirst().expires() > tick) return false;
        while (!entries.isEmpty() && entries.getFirst().expires() <= tick) entries.removeFirst();
        return true;
    }

    void clear() {
        entries.clear();
    }

    float size() {
        return 1.2f * COLUMNS / Math.max(longest, COLUMNS);
    }

    Component text() {
        // Сначала размещаем свежие события. Старые никогда не вытесняют новый удар.
        var rows = new ArrayDeque<Component>();
        var line = Component.empty();
        int width = 0;
        longest = 0;
        var it = entries.descendingIterator();
        while (it.hasNext()) {
            Entry entry = it.next();
            int length = entry.text().codePointCount(0, entry.text().length()) + (entry.critical() ? 1 : 0);
            if (width > 0 && width + SPACE + length > COLUMNS) {
                rows.addFirst(line);
                width = 0;
                if (rows.size() == MAX_ROWS) break;
            }
            var value = Component.text(entry.text(), entry.color());
            if (entry.critical()) value = value.decorate(TextDecoration.BOLD);
            line = width == 0 ? value : value.append(Component.text("  ")).append(line);
            width += (width > 0 ? SPACE : 0) + length;
            longest = Math.max(longest, width);
        }
        if (width > 0) rows.addFirst(line);
        return Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(), rows);
    }
}
