package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.client.ZoneSet;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Рецепты во весь экран: тот же фон и боковые панели, что у рюкзака ({@link BackpackScreen}), в окне —
 * пять строк «ингредиенты → результат» с названием и состоянием (готовые и начатые — первыми) и ряд
 * «« Назад · готово · Дальше »» (фон — compose_bg.py --recipes). Без пака или без раскладки рецептов —
 * обычное окно ({@link RecipeMenu}).
 */
final class RecipeScreen {

    /** Приставка вариантов фона рецептов: "recipes:" + id героя или "recipes:none". */
    static final String SCREEN = "recipes:";
    /** Рецептов на странице. */
    static final int ROWS = 5;
    private static final TextColor NAME = Palette.LEATHER_TEXT;
    private static final TextColor DIM = Palette.LEATHER_DIM;

    private RecipeScreen() {
    }

    /** У игрока пак, и раскладка знает экран рецептов. */
    static boolean available(@NotNull Player viewer) {
        return GuiTheme.themed(viewer) && ScreenLayout.backpack().filter(RecipeScreen::fits).isPresent();
    }

    static boolean fits(@NotNull ScreenLayout layout) {
        return layout.hasVariant(SCREEN + BackpackScreen.NO_PORTRAIT) && layout.hasSlot("recipes_name_0");
    }

    static int pages(int recipes) {
        return Math.max(1, (recipes + ROWS - 1) / ROWS);
    }

    /** Заголовок-экран для игрока; пусто — нет пака или раскладки рецептов. */
    @NotNull
    static Optional<Component> title(@NotNull BackpackArenaPlugin plugin, @NotNull Player viewer,
                                     @NotNull PlayerSession session, int page) {
        if (!GuiTheme.themed(viewer)) return Optional.empty();
        RunState run = session.run();
        return ScreenLayout.backpack().filter(RecipeScreen::fits).map(layout ->
                render(layout, run, page, BackpackScreen.heroLevel(plugin, viewer, run), BackpackScreen.opponent(session),
                        TopBar.of(viewer, session, layout, Controls.Control.RECIPES).orElse(null)));
    }

    /** Зоны полосы кнопок для игрока с модом. */
    @NotNull
    static Optional<ZoneSet> zones(@NotNull Player viewer, @NotNull PlayerSession session, int rows) {
        if (!GuiTheme.themed(viewer)) return Optional.empty();
        return ScreenLayout.backpack().filter(RecipeScreen::fits)
                .filter(layout -> TopBar.of(viewer, session, layout, Controls.Control.RECIPES).isPresent())
                .map(layout -> TopBar.zones(layout, session, rows));
    }

    /**
     * @param page страница с нуля; больше последней — последняя
     * @param bar  полоса кнопок сверху (игроку с модом) или null
     */
    @NotNull
    static Component render(@NotNull ScreenLayout layout, @NotNull RunState run, int page,
                            @NotNull BackpackScreen.HeroLevel level, @NotNull BackpackScreen.Opponent opponent,
                            @Nullable TopBar.State bar) {
        List<RecipeBook.Entry> entries = RecipeBook.entries(run.content(), run, true);
        int pages = pages(entries.size());
        int shown = Math.max(0, Math.min(page, pages - 1));
        ScreenTitle title = BackpackScreen.start(layout, run, SCREEN, bar);
        BackpackScreen.panels(title, run, null, level, opponent);
        title.text("recipes_page", "стр. " + (shown + 1) + "/" + pages, BackpackScreen.COUNT);

        if (entries.isEmpty()) {
            title.text("recipes_name_0", "Рецептов нет", DIM);
        }
        for (int row = 0; row < ROWS; row++) {
            int index = shown * ROWS + row;
            if (index >= entries.size()) break;
            RecipeBook.Entry entry = entries.get(index);
            title.text("recipes_name_" + row, RecipeHints.resultName(run.content(), entry.recipe(), true), NAME)
                    .line("recipes_state_" + row, state(entry));
        }

        long ready = entries.stream().filter(e -> e.level() == CraftingEngine.HintLevel.READY).count();
        title.text("recipes_prev", "« Назад", shown > 0 ? NAME : DIM)
                .text("recipes_ready", ready > 0 ? "готово: " + ready : "готовых нет", ready > 0 ? RecipeHints.GREEN : DIM)
                .text("recipes_next", "Дальше »", shown < pages - 1 ? NAME : DIM);
        return title.line(BackpackScreen.HINT_SLOT, hints(layout)).build();
    }

    /** Строка состояния под названием: точка цвета индикатора рецептов и коротко, что с ним. */
    @NotNull
    static List<ScreenTitle.Piece> state(@NotNull RecipeBook.Entry entry) {
        return switch (entry.level()) {
            case READY -> List.of(new ScreenTitle.Piece("• готов — после боя", RecipeHints.GREEN));
            case PARTIAL -> List.of(new ScreenTitle.Piece(entry.have() == entry.total() ? "• сложите рядом"
                    : "• есть " + entry.have() + " из " + entry.total(), RecipeHints.YELLOW));
            case POSSIBLE -> List.of(new ScreenTitle.Piece("• ", RecipeHints.WHITE),
                    new ScreenTitle.Piece("нет ингредиентов", DIM));
        };
    }

    /** Строка подсказок внизу: как собирается рецепт. */
    @NotNull
    static List<ScreenTitle.Piece> hints(@NotNull ScreenLayout layout) {
        List<List<ScreenTitle.Piece>> parts = new ArrayList<>();
        parts.add(BackpackScreen.key("Ингредиенты", " — в рюкзак рядом, касаясь сторонами"));
        parts.add(BackpackScreen.key("Готовые", " объединятся после боя"));
        parts.add(BackpackScreen.key("«Крафт»", " в магазине — сразу"));
        return BackpackScreen.fitted(layout, BackpackScreen.HINT_SLOT, parts);
    }
}
