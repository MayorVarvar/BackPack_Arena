package dev.backpackarena.plugin.gui;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Заголовок окна, который рисует весь экран: плитки фона, строки, полоски и значки — глифы шрифтов
 * пака, расставленные символами-пробелами ({@link ScreenLayout}).
 *
 * Курсор считается в px GUI холста так же, как в клиенте: каждый символ сдвигает его на свою ширину,
 * поэтому перед каждой строкой и значком он переводится ровно в нужный x. Картинки идут белым —
 * заголовок окна иначе тонирует их в серый.
 */
final class ScreenTitle {

    /** Кусок строки своим цветом ({@link #line}). */
    record Piece(@NotNull String text, @NotNull TextColor color) {

        Piece {
            Objects.requireNonNull(text, "text");
            Objects.requireNonNull(color, "color");
        }
    }

    private static final String ELLIPSIS = "…";
    private static final String UNKNOWN = "?";

    private final ScreenLayout layout;
    private final TextComponent.Builder out = Component.text();
    private final StringBuilder run = new StringBuilder();
    private Key runFont;
    private TextColor runColor;
    private int cursor;

    ScreenTitle(@NotNull ScreenLayout layout) {
        this.layout = Objects.requireNonNull(layout, "layout");
        this.cursor = layout.titleX();
    }

    /** Фон варианта (герой с портретом или общий). Строка фона возвращает курсор к началу заголовка. */
    @NotNull
    ScreenTitle background(@NotNull String variant) {
        append(layout.backgroundFont(), layout.background(variant), NamedTextColor.WHITE);
        return this;
    }

    /** Текст в строке экрана; не влезает — обрезается с многоточием, символы без глифа — «?». */
    @NotNull
    ScreenTitle text(@NotNull String slotName, @NotNull String value, @NotNull TextColor color) {
        ScreenLayout.Slot slot = layout.slot(slotName);
        return text(slot, value, color, slot.maxWidth());
    }

    ScreenTitle text(ScreenLayout.Slot slot, String value, TextColor color, int maxWidth) {
        String fitted = fit(slot.sheet(), value, maxWidth);
        if (fitted.isEmpty()) return this;
        int width = slot.sheet().width(fitted);
        moveTo(start(slot, width));
        append(slot.font(), slot.sheet().kerned(fitted), color);
        cursor += width;
        return this;
    }

    /**
     * Строка из кусков разного цвета выравнивается и ограничивается шириной как единое целое.
     */
    @NotNull
    ScreenTitle line(@NotNull String slotName, @NotNull List<Piece> pieces) {
        ScreenLayout.Slot slot = layout.slot(slotName);
        ScreenLayout.Sheet sheet = slot.sheet();
        List<Piece> known = pieces.stream().map(piece -> new Piece(known(sheet, piece.text()), piece.color())).toList();
        String full = known.stream().map(Piece::text).collect(Collectors.joining());
        // Отсечение до расчёта кернинга сохраняет координату следующего элемента заголовка.
        full = fitKnown(sheet, full, slot.maxWidth());
        if (full.isBlank()) return this;
        int width = sheet.width(full);
        moveTo(start(slot, width));
        // сдвиг между буквами на стыке кусков уходит в кусок слева
        int[] cps = full.codePoints().toArray();
        int at = 0;
        for (Piece piece : known) {
            StringBuilder text = new StringBuilder();
            for (int left = piece.text().codePointCount(0, piece.text().length()); left > 0 && at < cps.length; left--, at++) {
                text.appendCodePoint(cps[at]).append(sheet.kernChar().repeat(sheet.kerns(cps, at)));
            }
            if (!text.isEmpty()) append(slot.font(), text.toString(), piece.color());
        }
        cursor += width;
        return this;
    }

    /** Ширина строки из кусков в своём месте экрана — чтобы собрать её под ширину места. */
    static int width(@NotNull ScreenLayout layout, @NotNull String slotName, @NotNull List<Piece> pieces) {
        ScreenLayout.Sheet sheet = layout.slot(slotName).sheet();
        return sheet.width(pieces.stream().map(piece -> known(sheet, piece.text())).collect(Collectors.joining()));
    }

    private static int start(ScreenLayout.Slot slot, int width) {
        long start = switch (slot.align()) {
            case LEFT -> Math.round(slot.x());
            case CENTER -> Math.round(slot.x() - width / 2.0);
            case RIGHT -> Math.round(slot.x() - width);
        };
        return (int) start;
    }

    /** Полоска, заполненная на {@code fraction} (0..1), поверх своей подложки, если она есть. */
    @NotNull
    ScreenTitle bar(@NotNull String name, double fraction) {
        ScreenLayout.Bar bar = layout.bar(name);
        if (!bar.track().isEmpty()) {
            glyph(bar.font(), bar.x(), bar.track(), bar.advance(bar.track()));
        }
        int fill = (int) Math.round(Math.max(0, Math.min(1, fraction)) * bar.width());
        int x = bar.x();
        for (Map.Entry<Integer, String> segment : bar.segments().descendingMap().entrySet()) {
            while (fill >= segment.getKey()) {
                glyph(bar.font(), x, segment.getValue(), bar.advance(segment.getValue()));
                x += segment.getKey();
                fill -= segment.getKey();
            }
        }
        return this;
    }

    /** Значки реликвий по клеткам; лишние не рисуются. */
    @NotNull
    ScreenTitle relics(@NotNull List<String> relicIds) {
        ScreenLayout.Relics relics = layout.relics();
        for (int i = 0; i < Math.min(relicIds.size(), relics.cells().size()); i++) {
            String glyph = relics.glyph(relicIds.get(i));
            glyph(relics.font(), relics.cells().get(i), glyph, relics.advance(glyph));
        }
        return this;
    }

    /** Рамка {@code name} вокруг слота окна в колонке {@code column} и ряду {@code row}; нет рамки или ряда — ничего. */
    @NotNull
    ScreenTitle mark(@NotNull String name, int column, int row) {
        layout.mark(name).filter(mark -> row >= 0 && row < mark.rows().size())
                .ifPresent(mark -> glyph(mark.rows().get(row), mark.x() + column * mark.step(), mark.glyph(), mark.advance()));
        return this;
    }

    /** Кнопка полосы сверху в состоянии {@code state} (normal, active, ready) — плашка без подписи. */
    @NotNull
    ScreenTitle button(@NotNull ScreenLayout.ButtonBar bar, @NotNull ScreenLayout.Button button, @NotNull String state) {
        glyph(bar.font(), button.x(), button.glyph(state), button.advance());
        return this;
    }

    /** Ряд хотбара внизу окна без клеток: им закрываются кнопки, которые у игрока с модом сверху. */
    @NotNull
    ScreenTitle cover(@NotNull ScreenLayout.ButtonBar bar) {
        glyph(bar.coverFont(), bar.coverX(), bar.cover(), bar.coverAdvance());
        return this;
    }

    /**
     * Крышка хранилища: {@code cover} — сколько кадров она выдвинута (0 — хранилище открыто, крышки нет),
     * и стрелка ярлыка: ▼ у открытого (свернуть), ▲ у закрытого или закрывающегося (открыть).
     */
    @NotNull
    ScreenTitle lid(@NotNull ScreenLayout.Lid lid, int cover) {
        if (cover > 0) {
            ScreenLayout.Frame frame = lid.frames().get(Math.min(cover, lid.frames().size()) - 1);
            glyph(lid.font(), lid.x(), frame.glyphs(), frame.advance());
        }
        glyph(lid.font(), lid.arrowX(), cover > 0 ? lid.up() : lid.down(), lid.arrowAdvance());
        return this;
    }

    @NotNull
    Component build() {
        flush();
        return out.build();
    }

    /** x курсора после всего добавленного — для тестов. */
    int cursor() {
        return cursor;
    }

    /**
     * Текст, который поместится в {@code maxWidth}: символы без глифа заменяются на «?» (или
     * выпадают, если «?» в листе нет), лишнее срезается с конца с многоточием.
     */
    @NotNull
    static String fit(@NotNull ScreenLayout.Sheet sheet, @NotNull String value, int maxWidth) {
        return fitKnown(sheet, known(sheet, value).strip(), maxWidth);
    }

    private static String fitKnown(ScreenLayout.Sheet sheet, String text, int maxWidth) {
        if (sheet.width(text) <= maxWidth) return text;
        String tail = sheet.has(ELLIPSIS.codePointAt(0)) ? ELLIPSIS : "";
        int end = text.length();
        while (end > 0) {
            end = text.offsetByCodePoints(end, -1);
            String cut = text.substring(0, end).stripTrailing() + tail;
            if (sheet.width(cut) <= maxWidth) return cut;
        }
        return "";
    }

    /** Символы без глифа в листе — «?», а если нет и его, то выпадают. */
    @NotNull
    private static String known(ScreenLayout.Sheet sheet, String value) {
        StringBuilder known = new StringBuilder();
        value.codePoints().forEach(cp -> {
            if (sheet.has(cp)) {
                known.appendCodePoint(cp);
            } else if (sheet.has(UNKNOWN.codePointAt(0))) {
                known.append(UNKNOWN);
            }
        });
        return known.toString();
    }

    private void glyph(Key font, int x, String glyph, int advance) {
        moveTo(x);
        append(font, glyph, NamedTextColor.WHITE);
        cursor += advance;
    }

    private void moveTo(int x) {
        int dx = x - cursor;
        if (dx == 0) return;
        append(layout.spaceFont(), layout.spaces(dx), null);
        cursor = x;
    }

    /** Подряд идущие символы одного шрифта и цвета — одним компонентом. */
    private void append(Key font, String text, @Nullable TextColor color) {
        if (!font.equals(runFont) || !Objects.equals(color, runColor)) {
            flush();
            runFont = font;
            runColor = color;
        }
        run.append(text);
    }

    private void flush() {
        if (run.isEmpty()) return;
        out.append(Component.text(run.toString(), runColor).font(runFont));
        run.setLength(0);
    }
}


