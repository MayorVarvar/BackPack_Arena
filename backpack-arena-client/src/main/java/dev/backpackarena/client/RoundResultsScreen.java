package dev.backpackarena.client;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import dev.backpackarena.results.RoundSummary;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;

/** Итоги остаются тем же серверным окном: кнопки используют его containerId и обычные клики. */
public final class RoundResultsScreen extends AbstractContainerScreen<ChestMenu> {
    private static final Gson JSON = new Gson();
    private static final int HEIGHT = 199;
    private static final int GOLD = 0xFFFFDC85, INK = 0xFFFFEDD4, MUTED = 0xFFD5C3A6;
    private static final ResourceLocation WOOD = ResourceLocation.withDefaultNamespace("textures/block/dark_oak_planks.png");
    private final RoundSummary report;
    private int x, y, w, mid;
    private List<Component> tip = List.of();

    private RoundResultsScreen(ContainerScreen original, RoundSummary report) {
        super(original.getMenu(), Minecraft.getInstance().player.getInventory(), Component.literal("Итоги раунда"));
        this.report = report;
    }

    public static Screen replace(Screen next) {
        if (!(next instanceof ContainerScreen chest) || chest.getMenu().getRowCount() != 6
                || !net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(
                        dev.backpackarena.client.net.LobbyPackets.Action.TYPE)) return next;
        Optional<String> data = chest.getTitle().visit((style, text) -> {
            String value = style.getInsertion();
            return value != null && value.startsWith(RoundSummary.MARKER)
                    ? Optional.of(value.substring(RoundSummary.MARKER.length())) : Optional.empty();
        }, Style.EMPTY);
        if (data.isEmpty()) return next;
        try {
            RoundSummary report = JSON.fromJson(data.get(), RoundSummary.class);
            if (report == null || report.mine() == null || report.enemy() == null || report.next() == null
                    || report.mine().sources() == null || report.enemy().sources() == null) return next;
            return new RoundResultsScreen(chest, report);
        } catch (JsonParseException invalid) {
            return next;
        }
    }

    @Override
    protected void init() {
        super.init();
        w = Math.min(width - 8, Math.max(178, Math.min(268, Math.min(width * 54 / 100, height * 62 / 100))));
        mid = width / 2;
        x = mid - w / 2;
        y = (height - HEIGHT) / 2;
    }

    @Override
    protected void renderBg(GuiGraphics g, float tick, int mx, int my) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float tick) {
        tip = List.of();
        g.fill(0, 0, width, height, 0x490D1014);
        g.fill(x - 2, y - 2, x + w + 2, y + HEIGHT + 2, 0xFF201711);
        g.fill(x, y, x + w, y + HEIGHT, 0xFF9D784B);
        for (int yy = y + 2; yy < y + HEIGHT - 2; yy += 32) {
            for (int xx = x + 2; xx < x + w - 2; xx += 32) {
                int tw = Math.min(32, x + w - 2 - xx), th = Math.min(32, y + HEIGHT - 2 - yy);
                g.blit(RenderType::guiTextured, WOOD, xx, yy, 0, 0, tw, th, 32, 32);
            }
        }
        g.fill(x + 2, y + 2, x + w - 2, y + HEIGHT - 2, 0xA321160E);
        centered(g, "Раунд " + report.round(), mid, y + 7, GOLD);
        boolean win = "WIN".equals(report.outcome()), loss = "LOSS".equals(report.outcome());
        String verdict = win ? "Победа!" : loss ? "Поражение" : "Ничья";
        int ribbon = win ? 0xFF27513B : loss ? 0xFF6E3037 : 0xFF3B5367;
        int glyphX = mid - font.width(verdict) / 2 - 18;
        g.fill(x + 7, y + 20, x + w - 7, y + 42, 0xFFAC8951);
        g.fill(x + 8, y + 21, x + w - 8, y + 41, ribbon);
        if (win || loss) {
            icon(g, win ? "tile_trophy" : "tile_shield", glyphX, y + 24, 14);
            if (loss) {
                g.fill(glyphX + 7, y + 26, glyphX + 9, y + 30, 0xFF34282C);
                g.fill(glyphX + 5, y + 30, glyphX + 8, y + 32, 0xFF34282C);
                g.fill(glyphX + 6, y + 32, glyphX + 8, y + 36, 0xFF34282C);
            }
        } else {
            icon(g, "tile_shield", glyphX - 6, y + 26, 10);
            centered(g, "=", glyphX + 7, y + 27, INK);
            icon(g, "tile_shield", glyphX + 10, y + 26, 10);
        }
        centered(g, verdict, mid + 7, y + 27, INK);
        fighter(g, report.mine(), x + 7, mid - 2, mx, my);
        fighter(g, report.enemy(), mid + 2, x + w - 7, mx, my);
        row(g, 0, "Урон", report.mine().damage(), report.enemy().damage(), mx, my);
        row(g, 1, "Блок", report.mine().block(), report.enemy().block(), mx, my);
        row(g, 2, "Лечение", report.mine().healing(), report.enemy().healing(), mx, my);
        String rewards = "Монеты +" + report.coins() + "   ·   Жизни " + report.lives()
                + (report.trophies() == null ? "" : "   ·   Кубки +" + report.trophies());
        var fishing = report.fishing();
        centered(g, rewards, mid, y + (fishing == null ? 151 : 139), GOLD);
        if (fishing != null) {
            String label = fishing.label();
            int available = w - 36;
            float scale = Math.clamp((float) available / Math.max(1, font.width(label)), .75f, 1f);
            int limit = (int) (available / scale);
            if (font.width(label) > limit) label = font.plainSubstrByWidth(label, limit - font.width("…")) + "…";
            g.fill(x + 8, y + 148, x + w - 8, y + 163, 0xC5163844);
            icon(g, fishing.icon(), mid - Math.round(font.width(label) * scale / 2) - 8, y + 148, 14);
            g.pose().pushPose();
            g.pose().translate(mid + 8, y + 156, 0);
            g.pose().scale(scale, scale, 1);
            centered(g, label, 0, -4, 0xFF9AF3F2);
            g.pose().popPose();
            if (over(mx, my, x + 8, y + 148, x + w - 8, y + 163)) {
                lines("Рыбалка · шанс " + fishing.chance() + "%", List.of(fishing.label()));
            }
        }
        boolean hover = nextHit(mx, my);
        int half = nextHalf();
        g.fill(mid - half, y + 165, mid + half, y + 193, hover ? GOLD : 0xFFAA844E);
        g.fillGradient(mid - half + 1, y + 166, mid + half - 1, y + 192, hover ? 0xFF477153 : 0xFF355641, 0xFF23382D);
        centered(g, "Дальше", mid, y + 169, INK);
        centered(g, report.next(), mid, y + 181, 0xFFD7E4CC);
        icon(g, "tile_collections", x + 8, y + 174, 14);
        if (over(mx, my, x + 6, y + 168, x + 25, y + 192)) hint("Журнал боя");
        int rewardsTop = fishing == null ? 148 : 136;
        if (over(mx, my, x + 6, y + rewardsTop, x + w - 6, y + rewardsTop + 12) && !report.crafted().isEmpty()) {
            lines("Крафт после боя", report.crafted());
        }
        if (!tip.isEmpty()) g.renderComponentTooltip(font, tip, mx, my);
    }

    private void fighter(GuiGraphics g, RoundSummary.Side side, int left, int right, int mx, int my) {
        g.fill(left, y + 45, right, y + 83, 0xAF221A16);
        int center = (left + right) / 2;
        int nameWidth = font.width(side.hero());
        icon(g, "tile_hero_" + side.portrait(), center - (nameWidth + 23) / 2, y + 47, 21);
        centered(g, side.hero(), center + 12, y + 54, INK);
        int space = right - left - 4;
        String player = side.player();
        String label = font.width(player) <= space ? player : font.plainSubstrByWidth(player, space - font.width("…")) + "…";
        if (!label.equals(player) && player.equals("Тренировочный бот")) {
            centered(g, "Тренировочный", center, y + 64, MUTED);
            centered(g, "бот", center, y + 74, MUTED);
        } else {
            centered(g, label, center, y + 71, MUTED);
        }
        if (!label.equals(player) && over(mx, my, left, y + 45, right, y + 83)) hint(player);
    }

    private void row(GuiGraphics g, int i, String label, long mine, long enemy, int mx, int my) {
        int top = y + (report.fishing() == null ? 86 + i * 20 : 84 + i * 18);
        int left = x + 10, right = x + w - 10;
        int span = mid - 26 - left;
        g.fill(left - 2, top, right + 2, top + 18, 0xAE181310);
        centered(g, label, mid, top + 5, MUTED);
        centered(g, Long.toString(mine), left + span / 2, top + 2, INK);
        centered(g, Long.toString(enemy), right - span / 2, top + 2, INK);
        long max = Math.max(1, Math.max(mine, enemy));
        int baseline = top + 13;
        g.fill(left, baseline, left + span, baseline + 3, 0xFF4D4034);
        g.fill(right - span, baseline, right, baseline + 3, 0xFF4D4034);
        g.fill(left + span - (int) (span * mine / max), baseline, left + span, baseline + 3, 0xFF86BB89);
        g.fill(right - span, baseline, right - span + (int) (span * enemy / max), baseline + 3, 0xFFC98363);
        if (i == 0 && over(mx, my, left, top, left + span, top + 18)) lines("Ваш урон", report.mine().sources());
        if (i == 0 && over(mx, my, right - span, top, right, top + 18)) lines("Урон соперника", report.enemy().sources());
    }

    private void lines(String header, List<String> values) {
        List<Component> items = new ArrayList<>();
        items.add(Component.literal(header).withColor(GOLD));
        for (String line : values) items.add(Component.literal(line));
        tip = items;
    }

    private void hint(String text) { tip = List.of(Component.literal(text)); }

    private static boolean over(double mx, double my, int l, int t, int r, int b) {
        return mx >= l && mx < r && my >= t && my < b;
    }

    private int nextHalf() { return Math.min(w / 2 - 25, Math.max(56, font.width(report.next()) / 2 + 6)); }
    private boolean nextHit(double mx, double my) { return over(mx, my, mid - nextHalf(), y + 165, mid + nextHalf(), y + 193); }

    private void centered(GuiGraphics g, String text, int center, int top, int color) {
        g.drawCenteredString(font, text, center, top, color);
    }

    private static void icon(GuiGraphics g, String id, int left, int top, int size) {
        ResourceLocation tex = ResourceLocation.tryParse("backpackarena:textures/item/" + id + ".png");
        if (tex != null) BattlePanel.drawIcon(g, tex, left, top, size);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && nextHit(mx, my)) send(49);
        else if (button == 0 && over(mx, my, x + 6, y + 168, x + 25, y + 192)) send(13);
        return true;
    }

    private void send(int slot) {
        if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryMouseClick(menu.containerId, slot, 0, ClickType.PICKUP, minecraft.player);
    }
}
