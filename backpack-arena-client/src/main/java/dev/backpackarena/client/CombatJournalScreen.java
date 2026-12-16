package dev.backpackarena.client;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import dev.backpackarena.client.mixin.BookViewAccess;
import dev.backpackarena.results.JournalOverview;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** Представление книги арены. Оригинальные страницы сохраняют подсказки и хронологию сервера. */
public final class CombatJournalScreen extends Screen {
    private static final Gson JSON = new Gson();
    private static final String[] TABS = {"Обзор", "Урон", "Эффекты", "Ход боя"};
    private final BookViewScreen.BookAccess book;
    private final JournalOverview overview;
    private final RoundResultsScreen results;
    private record JournalLine(FormattedCharSequence text, String side, String time, Style detail) {}
    private static final class BookRow {
        final MutableComponent text = Component.empty();
        String side = "", time = "";
        Style detail = Style.EMPTY;
    }
    private final List<JournalLine> lines = new ArrayList<>();
    private int x, y, w, h, tab, page;
    private Button prev, next;

    private CombatJournalScreen(BookViewScreen.BookAccess book, JournalOverview overview, RoundResultsScreen results) {
        super(Component.literal("Журнал боя"));
        this.book = book;
        this.overview = overview;
        this.results = results;
    }

    public static Screen replace(Screen screen) {
        if (!(screen instanceof BookViewScreen original)) return screen;
        var book = ((BookViewAccess)original).backpackarena$pages();
        if (book == null || book.getPageCount() < 4) return screen;
        Optional<String> data = book.getPage(0).visit((style, text) -> {
            String marker = style.getInsertion();
            return marker != null && marker.startsWith(JournalOverview.MARKER)
                    ? Optional.of(marker.substring(JournalOverview.MARKER.length())) : Optional.empty();
        }, Style.EMPTY);
        if (data.isEmpty()) return screen;
        try {
            var info = JSON.fromJson(data.get(), JournalOverview.class);
            if (info == null || info.rows() == null || info.rows().size() != 7) return screen;
            Screen previous = Minecraft.getInstance().screen;
            return new CombatJournalScreen(book, info, previous instanceof RoundResultsScreen result ? result : null);
        } catch (JsonParseException badData) {
            return screen;
        }
    }

    @Override protected void init() {
        w = Math.min(384, width - 12);
        h = Math.min(242, height - 10);
        x = (width - w) / 2;
        y = (height - h) / 2;
        int tabWidth = (w - 16) / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            final int section = i;
            button(TABS[i], x + 8 + i * tabWidth, y + 32, tabWidth - 2, 18, i, () -> {
                tab = section;
                page = 0;
                loadLines();
            });
        }
        prev = button("‹", x + 9, y + h - 23, 24, 16, -1, () -> turn(-1));
        next = button("›", x + 76, y + h - 23, 24, 16, -1, () -> turn(1));
        String close = results == null ? "Закрыть" : "К итогам";
        button(close, x + w - 85, y + h - 24, 76, 18, -1, this::onClose);
        loadLines();
    }

    private Button button(String name, int bx, int by, int bw, int bh, int section, Runnable press) {
        return addRenderableWidget(new Button(bx, by, bw, bh, Component.literal(name), b -> press.run(), message -> message.get()) {
            @Override protected void renderWidget(GuiGraphics g, int mx, int my, float tick) {
                boolean selected = section >= 0 && tab == section;
                int border = isHoveredOrFocused() ? BattlePanel.GOLD : selected ? 0xFFBA9257 : 0xFF80664A;
                g.fill(getX(), getY(), getRight(), getBottom(), border);
                g.fill(getX() + 1, getY() + 1, getRight() - 1, getBottom() - 1,
                        selected ? 0xFF37513E : isHoveredOrFocused() ? 0xFF604A36 : 0xFF3B3027);
                g.drawCenteredString(font, getMessage(), getX() + getWidth()/2, getY() + (getHeight()-8)/2,
                        active ? BattlePanel.INK : 0xFFAE9F90);
            }
        });
    }

    private void loadLines() {
        lines.clear();
        int start = switch (tab) { case 1 -> 1; case 2 -> 3; case 3 -> 4; default -> 0; };
        int end = switch (tab) { case 1 -> 3; case 2 -> 4; case 3 -> book.getPageCount(); default -> 0; };
        for (int i = start; i < end; i++) {
            List<BookRow> rows = new ArrayList<>();
            rows.add(new BookRow());
            book.getPage(i).visit((style, text) -> {
                String[] pieces = text.split("\n", -1);
                for (int j = 0; j < pieces.length; j++) {
                    if (j > 0) rows.add(new BookRow());
                    String part = pieces[j];
                    if (part.isEmpty()) continue;
                    BookRow row = rows.getLast();
                    String marker = style.getInsertion();
                    if (JournalOverview.MINE.equals(marker) || JournalOverview.ENEMY.equals(marker) || JournalOverview.END.equals(marker)) {
                        row.side = JournalOverview.MINE.equals(marker) ? "Вы" : JournalOverview.ENEMY.equals(marker) ? "Соперник" : "Итог";
                        row.time = part.trim();
                        row.detail = style;
                    } else {
                        if (marker != null && marker.startsWith(JournalOverview.SOURCE)) {
                            part = marker.substring(JournalOverview.SOURCE.length()) + (part.endsWith(" ") ? " " : "");
                        }
                        row.text.append(Component.literal(part).withStyle(light(style)));
                    }
                }
                return Optional.empty();
            }, Style.EMPTY);
            int first = tab == 3 || tab == 2 ? 1 : 0;
            for (int j = first; j < rows.size(); j++) {
                BookRow row = rows.get(j);
                if (row.text.getString().isBlank()) continue;
                boolean firstLine = true;
                for (var line : font.split(row.text, w - (tab == 3 ? 127 : 40))) {
                    lines.add(new JournalLine(line, firstLine ? row.side : "", firstLine ? row.time : "", row.detail));
                    firstLine = false;
                }
            }
        }
        turn(0);
    }

    private static Style light(Style style) {
        if (style.getColor() == null) return style.withColor(BattlePanel.INK);
        int color = switch (style.getColor().getValue()) {
            case 0x00AA00 -> BattlePanel.ALLY;
            case 0xAA0000 -> BattlePanel.FOE;
            case 0x0000AA -> BattlePanel.GOLD;
            case 0x555555 -> BattlePanel.MUTED;
            case 0xAA00AA -> 0xFFD5ACDF;
            default -> BattlePanel.INK;
        };
        return style.withColor(color & 0xFFFFFF);
    }

    private int pageSize() { return Math.max(1, (h - (tab == 3 ? 102 : 88)) / 13); }
    private int pages() { return Math.max(1, (lines.size() + pageSize() - 1) / pageSize()); }
    private void turn(int delta) {
        page = Math.clamp(page + delta, 0, pages() - 1);
        prev.visible = next.visible = pages() > 1;
        prev.active = page > 0;
        next.active = page + 1 < pages();
    }

    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (dy == 0) return false;
        turn(dy > 0 ? -1 : 1);
        return true;
    }

    @Override public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == 266 || key == 267) { turn(key == 266 ? -1 : 1); return true; }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override public void onClose() {
        if (results != null && minecraft.player != null && minecraft.player.containerMenu == results.getMenu()) minecraft.setScreen(results);
        else super.onClose();
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float tick) {}

    @Override public boolean isPauseScreen() { return false; }

    @Override public void render(GuiGraphics g, int mx, int my, float tick) {
        g.fill(0, 0, width, height, 0x780E1014);
        BattlePanel.frame(g, x, y, w, h);
        BattlePanel.icon(g, "collections", x + 8, y + 5, 22);
        g.drawString(font, title, x + 36, y + 7, BattlePanel.GOLD);
        g.drawString(font, "Раунд " + overview.round() + "   ·   " + overview.duration(), x + 36, y + 19, BattlePanel.MUTED);
        int verdict = switch (overview.outcome()) { case "Победа" -> BattlePanel.ALLY; case "Поражение" -> BattlePanel.FOE; default -> BattlePanel.GOLD; };
        g.drawString(font, overview.outcome(), x + w - 12 - font.width(overview.outcome()), y + 13, verdict);
        Style hover = null;
        if (tab == 0) {
            int mineX = x + w * 57 / 100, foeX = x + w * 83 / 100;
            g.drawString(font, "Показатель", x + 16, y + 66, BattlePanel.MUTED);
            g.drawCenteredString(font, "Вы", mineX, y + 57, BattlePanel.ALLY);
            g.drawCenteredString(font, "Соперник", foeX, y + 57, BattlePanel.FOE);
            int span = w * 24 / 100;
            g.drawCenteredString(font, BattlePanel.fit(font, overview.mine(), span), mineX, y + 69, BattlePanel.INK);
            g.drawCenteredString(font, BattlePanel.fit(font, overview.enemy(), span), foeX, y + 69, BattlePanel.INK);
            int rowH = Math.max(10, Math.min(19, (h - 111) / 7));
            int index = 0;
            for (var row : overview.rows()) {
                int ry = y + 83 + index++ * rowH;
                boolean hit = mx >= x + 8 && mx < x + w - 8 && my >= ry && my < ry + rowH;
                g.fill(x + 8, ry, x + w - 8, ry + rowH - 1, hit ? 0xFF514336 : 0xB62E241C);
                int baseline = ry + (rowH - 8) / 2;
                g.drawString(font, row.label(), x + 16, baseline, BattlePanel.INK);
                g.drawCenteredString(font, row.mine(), mineX, baseline, BattlePanel.ALLY);
                g.drawCenteredString(font, row.enemy(), foeX, baseline, BattlePanel.FOE);
                if (hit) hover = Style.EMPTY.withHoverEvent(new net.minecraft.network.chat.HoverEvent(
                        net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, Component.literal(row.hint())));
            }
        } else {
            int start = page * pageSize(), end = Math.min(start + pageSize(), lines.size());
            int bodyX = x + (tab == 3 ? 110 : 15);
            if (tab == 3) {
                g.drawString(font, "Сторона", x + 15, y + 57, BattlePanel.MUTED);
                g.drawString(font, "Сек.", x + 73, y + 57, BattlePanel.MUTED);
                g.drawString(font, "Действие", bodyX, y + 57, BattlePanel.MUTED);
            }
            for (int i = start; i < end; i++) {
                int ry = y + (tab == 3 ? 72 : 58) + (i - start) * 13;
                var line = lines.get(i);
                g.fill(x + 8, ry - 2, x + w - 8, ry + 10, i % 2 == 0 ? 0xAA30251D : 0x991E1915);
                if (tab == 3) {
                    int color = "Вы".equals(line.side()) ? BattlePanel.ALLY : "Соперник".equals(line.side()) ? BattlePanel.FOE : BattlePanel.GOLD;
                    g.drawString(font, line.side(), x + 15, ry, color);
                    g.drawString(font, line.time(), x + 73, ry, BattlePanel.MUTED);
                }
                g.drawString(font, line.text(), bodyX, ry, BattlePanel.INK);
                if (my >= ry - 2 && my < ry + 11 && mx >= x + 8 && mx < x + w - 8) {
                    hover = tab == 3 ? line.detail() : font.getSplitter().componentStyleAtWidth(line.text(), mx - bodyX);
                }
            }
            if (lines.isEmpty()) g.drawString(font, "Событий нет", x + 16, y + 66, BattlePanel.MUTED);
        }
        if (pages() > 1) g.drawCenteredString(font, (page + 1) + "/" + pages(), x + 54, y + h - 19, BattlePanel.MUTED);
        super.render(g, mx, my, tick);
        if (hover != null) g.renderComponentHoverEffect(font, hover, mx, my);
    }
}
