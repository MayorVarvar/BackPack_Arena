package dev.backpackarena.client;

import dev.backpackarena.results.BattleHudState;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

public final class CombatOverlay {
    private static final DecimalFormat NUMBER = new DecimalFormat("0.#", DecimalFormatSymbols.getInstance(Locale.forLanguageTag("ru")));
    private static BattleHudState state;
    private CombatOverlay() {}

    public static void update(BattleHudState value) {
        state = value;
        if (value == null) BattleBackpacks.clear();
    }

    public static boolean active() { return state != null; }

    public static int chatLift() {
        Minecraft client = Minecraft.getInstance();
        if (state == null || client.screen != null) return 0;
        var window = client.getWindow();
        int scale = displayScale();
        Layout layout = layout(client.font, window.getWidth() / scale);
        int reserve = state.left().events().isEmpty() && state.right().events().isEmpty() ? 0 : 72;
        if (layout.backpacks() != null) {
            reserve = Math.max(reserve, layout.backpackInset() + layout.backpacks().height() + 4);
        }
        // Ванильный чат привязан на 40 GUI-единиц выше низа, под ним бывает строка очереди.
        return Math.max(0, (int)Math.ceil(reserve * scale / window.getGuiScale()) - 30);
    }

    private record Layout(int margin, int card, int centerLeft, int centerWidth, BattleBackpacks.Layout backpacks) {
        int backpackInset() { return margin + 12; }
    }

    private static Layout layout(Font font, int width) {
        int margin = width < 420 ? 5 : 10;
        int middle = state.left().backpack() == null ? Math.max(52, width / 5) : Math.min(252, width * 2 / 5);
        int card = Math.min(170, (width - middle - margin * 2) / 2);
        int centerLeft = margin + card + 3;
        int centerWidth = width - 2 * centerLeft;
        return new Layout(margin, card, centerLeft, centerWidth, BattleBackpacks.layout(font, state, centerWidth));
    }

    private static int displayScale() {
        var window = Minecraft.getInstance().getWindow();
        return Math.clamp(Math.min(window.getWidth() / 400, window.getHeight() / 255), 1, 3);
    }

    public static void render(GuiGraphics g) {
        Minecraft client = Minecraft.getInstance();
        if (state == null || client.player == null || client.screen != null || client.options.hideGui) return;
        var window = client.getWindow();
        int scale = displayScale();
        int w = window.getWidth() / scale, h = window.getHeight() / scale;
        Layout layout = layout(client.font, w);
        int margin = layout.margin(), card = layout.card();
        double uiScale = window.getGuiScale();
        float unit = (float)(scale / uiScale);
        int top = w - 2 * (card + margin) >= 188 * uiScale / scale ? margin : (int)Math.ceil(25 / unit);
        g.pose().pushPose();
        g.pose().scale(unit, unit, 1);
        side(g, client.font, state.left(), margin, top, card, h - margin, true);
        side(g, client.font, state.right(), w - margin - card, top, card, h - margin, false);
        BattleBackpacks.render(g, client.font, state, layout.backpacks(), layout.centerLeft(), layout.centerWidth(),
                h - layout.backpackInset());
        g.pose().popPose();
    }

    private static void side(GuiGraphics g, Font f, BattleHudState.Side side, int x, int y, int w, int bottom, boolean ally) {
        int accent = ally ? BattlePanel.ALLY : BattlePanel.FOE;
        boolean mana = side.maxMana() > 0;
        int height = mana ? 111 : 96;
        BattlePanel.frame(g, x, y, w, height);
        g.fill(x + 2, y + 2, x + w - 2, y + 25, ally ? 0xFF2C4035 : 0xFF51352F);
        BattlePanel.icon(g, "hero_" + side.portrait(), x + 4, y + 2, 22);
        g.drawString(f, BattlePanel.fit(f, side.hero(), w - 34), x + 30, y + 4, BattlePanel.INK);
        g.drawString(f, BattlePanel.fit(f, side.player(), w - 34), x + 30, y + 15, accent);
        meter(g, f, x + 6, y + 30, w - 12, "Здоровье", side.health(), side.maxHealth(), accent);
        meter(g, f, x + 6, y + 46, w - 12, "Выносливость", side.stamina(), side.maxStamina(), BattlePanel.GOLD);
        int effects = y + 63;
        if (mana) {
            meter(g, f, x + 6, y + 62, w - 12, "Мана", side.mana(), side.maxMana(), 0xFF94B2EC);
            effects += 15;
        }
        status(g, f, x + 6, effects, w - 12, "Броня", NUMBER.format(side.armor()), BattlePanel.MUTED);
        status(g, f, x + 6, effects + 10, w - 12, "Усиления", side.buffs(), BattlePanel.ALLY);
        status(g, f, x + 6, effects + 20, w - 12, "Ослабления", side.debuffs(), BattlePanel.FOE);
        if (side.events().isEmpty()) return;
        int availableRows = (bottom - (y + height + 5) - 20) / 12;
        int rows = Math.min(availableRows, Math.min(BattleHudState.EVENT_COUNT, side.events().size()));
        if (rows < 1) return;
        int feedY = bottom - 20 - rows * 12;
        BattlePanel.frame(g, x, feedY, w, bottom - feedY);
        g.drawString(f, BattlePanel.fit(f, ally ? "Ваши действия" : "Действия соперника", w - 12), x + 6, feedY + 5, accent);
        for (int i = 0; i < rows; i++) {
            String line = BattlePanel.fit(f, side.events().get(i), w - 12);
            g.drawString(f, line, x + 6, feedY + 18 + i * 12, i == 0 ? BattlePanel.INK : BattlePanel.MUTED);
        }
    }

    private static void meter(GuiGraphics g, Font f, int x, int y, int w, String label, double value, double max, int color) {
        String numbers = NUMBER.format(Math.max(0, value)) + "/" + NUMBER.format(max);
        status(g, f, x, y, w, label, numbers, color);
        int fill = max > 0 ? (int)Math.round(w * Math.clamp(value / max, 0, 1)) : 0;
        g.fill(x, y + 10, x + w, y + 13, 0xFF504438);
        g.fill(x, y + 10, x + fill, y + 13, color);
    }

    private static void status(GuiGraphics g, Font f, int x, int y, int w, String label, String value, int color) {
        int labelSpace = Math.min(w / 2, f.width(label));
        String shown = BattlePanel.fit(f, value.isEmpty() ? "—" : value, w - labelSpace - 4);
        int valueWidth = f.width(shown);
        g.drawString(f, BattlePanel.fit(f, label, Math.max(0, w - valueWidth - 4)), x, y, BattlePanel.MUTED);
        g.drawString(f, shown, x + w - valueWidth, y, color);
    }
}
