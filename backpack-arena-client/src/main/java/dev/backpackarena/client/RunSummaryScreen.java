package dev.backpackarena.client;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import dev.backpackarena.client.mixin.BookViewAccess;
import dev.backpackarena.results.RunSummary;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

public final class RunSummaryScreen extends Screen {
    private static final Gson JSON = new Gson();
    private final RunSummary summary;
    private int x, y, w;

    private RunSummaryScreen(RunSummary summary) {
        super(Component.literal("Итоги забега"));
        this.summary = summary;
    }

    public static Screen replace(Screen screen) {
        if (!(screen instanceof BookViewScreen original)) return screen;
        var book = ((BookViewAccess) original).backpackarena$pages();
        if (book == null || book.getPageCount() == 0) return screen;
        Optional<String> json = book.getPage(0).visit((style, text) -> {
            String tag = style.getInsertion();
            return tag != null && tag.startsWith(RunSummary.MARKER)
                    ? Optional.of(tag.substring(RunSummary.MARKER.length())) : Optional.empty();
        }, Style.EMPTY);
        if (json.isEmpty()) return screen;
        try {
            var summary = JSON.fromJson(json.get(), RunSummary.class);
            if (summary != null && summary.hero() != null && summary.mode() != null) return new RunSummaryScreen(summary);
        } catch (JsonParseException ignored) {
            // Книгу всё ещё можно прочитать, если версии клиента и сервера различаются.
        }
        return screen;
    }

    @Override protected void init() {
        w = Math.min(290, width - 12);
        x = (width - w) / 2;
        y = (height - 150) / 2;
        addRenderableWidget(Button.builder(Component.literal("Закрыть"), button -> onClose())
                .bounds(x + (w - 86) / 2, y + 125, 86, 18).build());
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0x660C100F);
        BattlePanel.frame(g, x, y, w, 150);
        g.drawString(font, title, x + 12, y + 11, BattlePanel.GOLD);
        g.drawString(font, BattlePanel.fit(font, summary.hero() + " · " + summary.mode(), w - 24), x + 12, y + 28, BattlePanel.INK);
        row(g, 50, "Сыграно раундов", summary.rounds(), BattlePanel.INK);
        row(g, 73, "Победы", summary.wins(), BattlePanel.ALLY);
        row(g, 96, "Поражения", summary.losses(), BattlePanel.FOE);
        super.render(g, mx, my, delta);
    }

    private void row(GuiGraphics g, int offset, String label, int value, int ink) {
        int top = y + offset;
        g.fill(x + 10, top, x + w - 10, top + 20, CatalogueArt.DEEP);
        g.drawString(font, label, x + 16, top + 6, BattlePanel.MUTED);
        String number = Integer.toString(value);
        g.drawString(font, number, x + w - 16 - font.width(number), top + 6, ink);
    }
}
