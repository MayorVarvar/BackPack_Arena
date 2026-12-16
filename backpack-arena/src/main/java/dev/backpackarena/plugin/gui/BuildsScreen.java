package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.build.SavedBuild;
import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.ItemInstance;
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
 * Сборки во весь экран: тот же фон и боковые панели, что у рюкзака ({@link BackpackScreen}). В окне —
 * две строки карточек (выбранная в рамке), разбор выбранной (название, есть ли её предметы, дата и
 * состав), её предметы, кнопки «Разложить», «Посмотреть», «Удалить» и «Сохранить текущую» (фон —
 * compose_bg.py --builds). Просмотр сборки — экран рюкзака с её раскладкой и характеристиками
 * (compose_bg.py --view). Без пака или без раскладки сборок — обычные окна ({@link BuildsMenu}).
 */
final class BuildsScreen {

    /** Приставка вариантов фона списка сборок: "builds:" + id героя или "builds:none". */
    static final String SCREEN = "builds:";
    /** Приставка вариантов фона просмотра сборки (фон рюкзака с надписью «СБОРКА»). */
    static final String VIEW = "build:";
    /** Карточек в окне: две строки по девять. */
    static final int CARDS = 18;
    static final String SELECT = "build_select";
    private static final TextColor NAME = Palette.LEATHER_TEXT;
    private static final TextColor DIM = Palette.LEATHER_DIM;
    private static final TextColor WARN = TextColor.color(0xE2705F);

    private BuildsScreen() {
    }

    /** У игрока пак, и раскладка знает экраны сборок. */
    static boolean available(@NotNull Player viewer) {
        return GuiTheme.themed(viewer) && ScreenLayout.backpack().filter(BuildsScreen::fits).isPresent();
    }

    static boolean fits(@NotNull ScreenLayout layout) {
        return layout.hasVariant(SCREEN + BackpackScreen.NO_PORTRAIT) && layout.hasVariant(VIEW + BackpackScreen.NO_PORTRAIT)
                && layout.hasSlot("builds_name") && layout.mark(SELECT).isPresent();
    }

    /** Что показать в списке: сборки, выбранная, взведено ли удаление, сколько всего можно сохранить. */
    record Page(@NotNull List<SavedBuild> builds, int selected, boolean deleteArmed, int max) {

        Page {
            builds = List.copyOf(builds);
        }

        @NotNull
        Optional<SavedBuild> current() {
            return selected >= 0 && selected < Math.min(builds.size(), CARDS)
                    ? Optional.of(builds.get(selected)) : Optional.empty();
        }
    }

    /** Заголовок-экран списка сборок; пусто — нет пака или раскладки. */
    @NotNull
    static Optional<Component> title(@NotNull BackpackArenaPlugin plugin, @NotNull Player viewer,
                                     @NotNull PlayerSession session, @NotNull Page page) {
        if (!GuiTheme.themed(viewer)) return Optional.empty();
        RunState run = session.run();
        return ScreenLayout.backpack().filter(BuildsScreen::fits).map(layout ->
                render(layout, run, session.hand(), page, BackpackScreen.heroLevel(plugin, viewer, run),
                        BackpackScreen.opponent(session),
                        TopBar.of(viewer, session, layout, Controls.Control.BUILDS).orElse(null)));
    }

    /** Заголовок-экран просмотра сборки {@code build} по забегу-копии {@code view} ({@link BuildInfo#view}). */
    @NotNull
    static Optional<Component> viewTitle(@NotNull BackpackArenaPlugin plugin, @NotNull Player viewer,
                                         @NotNull PlayerSession session, @NotNull SavedBuild build,
                                         @NotNull RunState view) {
        if (!GuiTheme.themed(viewer)) return Optional.empty();
        boolean sameHero = session.run().hero().id().equals(build.hero());
        return ScreenLayout.backpack().filter(BuildsScreen::fits).map(layout ->
                renderView(layout, view, build.name(), sameHero, BackpackScreen.heroLevel(plugin, viewer, view),
                        BackpackScreen.opponent(session),
                        TopBar.of(viewer, session, layout, Controls.Control.BUILDS).orElse(null)));
    }

    /** Зоны полосы кнопок для игрока с модом (и в списке, и в просмотре). */
    @NotNull
    static Optional<ZoneSet> zones(@NotNull Player viewer, @NotNull PlayerSession session, int rows) {
        if (!GuiTheme.themed(viewer)) return Optional.empty();
        return ScreenLayout.backpack().filter(BuildsScreen::fits)
                .filter(layout -> TopBar.of(viewer, session, layout, Controls.Control.BUILDS).isPresent())
                .map(layout -> TopBar.zones(layout, session, rows));
    }

    /**
     * @param hand предмет на курсоре: тоже считается своим, когда сборку раскладывают
     * @param bar  полоса кнопок сверху (игроку с модом) или null
     */
    @NotNull
    static Component render(@NotNull ScreenLayout layout, @NotNull RunState run, @Nullable ItemInstance hand,
                            @NotNull Page page, @NotNull BackpackScreen.HeroLevel level,
                            @NotNull BackpackScreen.Opponent opponent, @Nullable TopBar.State bar) {
        ScreenTitle title = BackpackScreen.start(layout, run, SCREEN, bar);
        BackpackScreen.panels(title, run, hand, level, opponent);
        title.text("builds_count", page.builds().size() + "/" + page.max(), BackpackScreen.COUNT);
        if (page.current().isPresent()) {
            title.mark(SELECT, page.selected() % 9, page.selected() / 9);
        }

        Optional<SavedBuild> current = page.current();
        if (current.isEmpty()) {
            title.text("builds_name", "Сборок пока нет", DIM)
                    .text("builds_meta", "Сохраните рюкзак кнопкой ниже", DIM);
        } else {
            SavedBuild build = current.get();
            BuildInfo.Owned owned = BuildInfo.owned(build, run, hand);
            title.text("builds_name", build.name(), NAME)
                    .line("builds_state", state(owned))
                    .text("builds_meta", meta(layout, build), BackpackScreen.HINT_TEXT);
        }

        boolean apply = current.isPresent() && BuildInfo.owned(current.get(), run, hand).sameHero();
        title.text("builds_apply", "Разложить", apply ? NAME : DIM)
                .text("builds_view", "Смотреть", current.isPresent() ? NAME : DIM)
                .text("builds_delete", page.deleteArmed() ? "Точно?" : "Удалить",
                        page.deleteArmed() ? WARN : current.isPresent() ? NAME : DIM);
        boolean full = page.builds().size() >= page.max();
        boolean empty = run.grid().items().isEmpty();
        title.text("builds_save", full ? "Мест нет — удалите старую" : "Сохранить текущую",
                full ? WARN : empty ? DIM : NAME);
        return title.line(BackpackScreen.HINT_SLOT, hints(layout, current.isPresent(), apply)).build();
    }

    /** Состояние выбранной: другой герой — серым, всё есть — зелёным, иначе «есть 5 из 7». */
    @NotNull
    static List<ScreenTitle.Piece> state(@NotNull BuildInfo.Owned owned) {
        if (!owned.sameHero()) return List.of(new ScreenTitle.Piece("другой герой", DIM));
        if (owned.all()) return List.of(new ScreenTitle.Piece("• всё есть", RecipeHints.GREEN));
        return List.of(new ScreenTitle.Piece("• есть " + owned.have() + " из " + owned.total(), RecipeHints.YELLOW));
    }

    /**
     * «12.11 14:30 · предметов 8 · реликвий 2» (сумки — в подсказке карточки); не влезает — без времени,
     * потом без реликвий.
     */
    @NotNull
    static String meta(@NotNull ScreenLayout layout, @NotNull SavedBuild build) {
        String date = BuildInfo.date(build);
        String parts = " · предметов " + build.items().size();
        String relics = build.relics().isEmpty() ? "" : " · реликвий " + build.relics().size();
        List<String> variants = List.of(date + parts + relics, date.substring(0, 5) + parts + relics, date + parts);
        ScreenLayout.Slot slot = layout.slot("builds_meta");
        for (String variant : variants) {
            if (slot.sheet().width(variant) <= slot.maxWidth()) return variant;
        }
        return variants.get(variants.size() - 1);
    }

    @NotNull
    static List<ScreenTitle.Piece> hints(@NotNull ScreenLayout layout, boolean any, boolean apply) {
        List<List<ScreenTitle.Piece>> parts = new ArrayList<>();
        if (any) parts.add(BackpackScreen.key("ЛКМ", " по сборке — выбрать"));
        if (apply) parts.add(BackpackScreen.key("«Разложить»", " — ваши предметы по её местам"));
        parts.add(BackpackScreen.key("Сборка", " ничего не покупает"));
        return BackpackScreen.fitted(layout, BackpackScreen.HINT_SLOT, parts);
    }

    /** Просмотр: экран рюкзака с раскладкой сборки, её характеристиками и реликвиями. */
    @NotNull
    static Component renderView(@NotNull ScreenLayout layout, @NotNull RunState view, @NotNull String name,
                                boolean sameHero, @NotNull BackpackScreen.HeroLevel level,
                                @NotNull BackpackScreen.Opponent opponent, @Nullable TopBar.State bar) {
        ScreenTitle title = BackpackScreen.start(layout, view, VIEW, bar);
        BackpackScreen.panels(title, view, null, level, opponent);
        BackpackGrid grid = view.grid();
        title.text("bag_count", Controls.usedCells(grid) + "/" + Controls.bagCells(grid), BackpackScreen.COUNT);
        List<List<ScreenTitle.Piece>> parts = new ArrayList<>();
        parts.add(List.of(new ScreenTitle.Piece("«" + ScreenTitle.fit(layout.slot(BackpackScreen.HINT_SLOT).sheet(), name, 110)
                + "»", BackpackScreen.COUNT), new ScreenTitle.Piece(" — просмотр", BackpackScreen.HINT_TEXT)));
        parts.add(BackpackScreen.key("ЛКМ", " — к сборкам"));
        parts.add(sameHero ? BackpackScreen.key("ПКМ", " — разложить так")
                : List.of(new ScreenTitle.Piece("сборка другого героя", BackpackScreen.HINT_TEXT)));
        return title.line(BackpackScreen.HINT_SLOT, BackpackScreen.fitted(layout, BackpackScreen.HINT_SLOT, parts)).build();
    }
}
