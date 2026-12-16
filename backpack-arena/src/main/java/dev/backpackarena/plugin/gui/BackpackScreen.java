package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.combat.FighterSpec;
import dev.backpackarena.core.combat.engine.BuildSummary;
import dev.backpackarena.core.crafting.RecipeProgress;
import dev.backpackarena.core.economy.EconomyConfig;
import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.RelicDef;
import dev.backpackarena.core.progression.ProgressionConfig;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.client.ZoneSet;
import dev.backpackarena.plugin.match.Match;
import dev.backpackarena.plugin.session.PlayerSession;
import dev.backpackarena.plugin.storage.PlayerProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Рюкзак во весь экран по картинке-примеру (design/reference/backpack_reference_clean.png): фон с
 * панелями и портретом героя, поверх — живые данные игрока. Всё рисует заголовок окна
 * ({@link ScreenTitle}). Игроку с клиентским модом сверху — полоса кнопок ({@link TopBar}), и ряд
 * хотбара в окне закрыт; без мода переходы остаются на кнопках хотбара.
 * Без пака у игрока или без раскладки — пусто, и меню берёт обычный заголовок.
 */
final class BackpackScreen {

    /** Уровень героя и доля опыта до следующего (на максимальном уровне — 1). */
    record HeroLevel(int level, double progress) {
    }

    /** Карточка «Следующий бой»: имя, уровень и строка под ними. */
    record Opponent(@NotNull String name, @NotNull String level, @NotNull String line) {

        static final Opponent NONE = new Opponent("—", "", "");

        Opponent {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(level, "level");
            Objects.requireNonNull(line, "line");
        }
    }

    private static final int RECIPES = 3;
    /** Вариант фона без портрета — для героев, у которых своего ещё нет. */
    static final String NO_PORTRAIT = "none";
    static final TextColor VALUE = NamedTextColor.WHITE;
    static final TextColor COUNT = TextColor.color(0xF2CF7A);
    static final TextColor MUTED = TextColor.color(0xE3D2B4);
    private static final TextColor PILL = TextColor.color(0xF7EBD3);
    // строка подсказок: клавиши ярче, описания в тон картинке-примеру, точки-разделители тусклее
    static final TextColor HINT_KEY = TextColor.color(0xFFF1D6);
    static final TextColor HINT_TEXT = TextColor.color(0xDDC39C);
    static final TextColor HINT_DOT = TextColor.color(0xA27A50);
    static final String HINT_SLOT = "hint";
    private static final String HINT_SEPARATOR = "  •  ";
    /** Длинное имя предмета в подсказке режется, чтобы осталось место для клавиш. */
    private static final int HINT_ITEM_WIDTH = 110;

    private BackpackScreen() {
    }

    /**
     * Заголовок-экран для игрока; пусто — у него нет пака или раскладка не загрузилась.
     *
     * @param blocked предмет с курсора только что не встал: на поле след формы с красными клетками
     */
    @NotNull
    static Optional<Component> title(@NotNull BackpackArenaPlugin plugin, @NotNull Player viewer,
                                     @NotNull PlayerSession session, boolean blocked) {
        if (!GuiTheme.themed(viewer)) return Optional.empty();
        RunState run = session.run();
        return ScreenLayout.backpack().map(layout ->
                render(layout, run, session.hand(), blocked, heroLevel(plugin, viewer, run), opponent(session),
                        TopBar.of(viewer, session, layout, Controls.Control.BACKPACK).orElse(null)).insertion("ba.backpack"));
    }

    /** Зоны полосы кнопок для игрока с модом; пусто — мода нет или раскладка не загрузилась. */
    @NotNull
    static Optional<ZoneSet> zones(@NotNull Player viewer, @NotNull PlayerSession session, int rows) {
        if (!GuiTheme.themed(viewer)) return Optional.empty();
        return ScreenLayout.backpack()
                .filter(layout -> TopBar.of(viewer, session, layout, Controls.Control.BACKPACK).isPresent())
                .map(layout -> TopBar.zones(layout, session, rows));
    }

    @NotNull
    static Component render(@NotNull ScreenLayout layout, @NotNull RunState run, @Nullable ItemInstance hand,
                            boolean blocked, @NotNull HeroLevel level, @NotNull Opponent opponent) {
        return render(layout, run, hand, blocked, level, opponent, null);
    }

    /** @param bar полоса кнопок сверху (игроку с модом) или null */
    @NotNull
    static Component render(@NotNull ScreenLayout layout, @NotNull RunState run, @Nullable ItemInstance hand,
                            boolean blocked, @NotNull HeroLevel level, @NotNull Opponent opponent,
                            @Nullable TopBar.State bar) {
        ScreenTitle title = start(layout, run, "", bar);
        panels(title, run, hand, level, opponent);
        BackpackGrid grid = run.grid();
        return title.text("bag_count", Controls.usedCells(grid) + "/" + Controls.bagCells(grid), COUNT)
                .line(HINT_SLOT, hints(layout, run, hand, blocked))
                .build();
    }

    /**
     * Фон экрана ({@code screen} — "" для рюкзака, "shop:" для магазина) с портретом героя, если он
     * есть, и полоса кнопок сверху для игрока с модом.
     */
    @NotNull
    static ScreenTitle start(@NotNull ScreenLayout layout, @NotNull RunState run, @NotNull String screen,
                             @Nullable TopBar.State bar) {
        String hero = screen + run.hero().id();
        ScreenTitle title = new ScreenTitle(layout).background(layout.hasVariant(hero) ? hero : screen + NO_PORTRAIT);
        if (bar != null) {
            TopBar.draw(title, layout, bar);
            if (StorageLid.closed(layout, bar.storage()) && layout.hasSlot(StorageLid.COUNT_SLOT)) {
                title.text(StorageLid.COUNT_SLOT, StorageLid.count(run.storage().size()), COUNT);
            }
        }
        return title;
    }

    /** Общее у экранов матча: характеристики, реликвии, рецепты, карточка героя, соперник и плашки сверху. */
    static void panels(@NotNull ScreenTitle title, @NotNull RunState run, @Nullable ItemInstance hand,
                       @NotNull HeroLevel level, @NotNull Opponent opponent) {
        HeroDef hero = run.hero();
        EconomyConfig economy = run.content().economy();

        BuildSummary summary = BuildSummary.of(FighterSpec.of(run));
        title.text("stat_damage", number(summary.damage()), VALUE)
                .text("stat_defense", number(summary.defense()), VALUE)
                .text("stat_block", number(summary.block()), VALUE)
                .text("stat_heal", number(summary.heal()), VALUE)
                .text("stat_stamina", number(summary.stamina()), VALUE)
                .text("stat_crit", percent(summary.crit()), VALUE);

        title.text("relic_count", run.relics().size() + "/" + economy.maxRelics(), COUNT)
                .relics(run.relics().stream().map(RelicDef::id).toList());
        recipes(title, run, hand);

        title.text("level", String.valueOf(level.level()), VALUE)
                .text("hero_name", hero.name(), VALUE)
                .text("hero_title", hero.role().isBlank() ? hero.title() : hero.role(), PILL)
                .text("xp_percent", percent(level.progress()), MUTED)
                .bar("xp", level.progress());

        title.text("opponent_name", opponent.name(), VALUE)
                .text("opponent_level", opponent.level(), COUNT)
                .text("opponent_line", opponent.line(), MUTED);

        title.text("chip_wins", run.wins() + "/" + economy.winsToFinish(), VALUE)
                .text("chip_lives", String.valueOf(run.lives()), VALUE)
                .text("chip_gold", String.valueOf(run.gold()), COUNT);
    }

    /** Рецепты, близкие к крафту: название результата, «есть / нужно» и полоска. */
    private static void recipes(ScreenTitle title, RunState run, @Nullable ItemInstance hand) {
        List<RecipeProgress> closest = RecipeProgress.closest(run, hand == null ? List.of() : List.of(hand), RECIPES);
        if (closest.isEmpty()) {
            title.text("recipe_0", "Нет начатых рецептов", MUTED);
            return;
        }
        for (int i = 0; i < closest.size(); i++) {
            RecipeProgress progress = closest.get(i);
            title.text("recipe_" + i, run.content().item(progress.recipe().result()).name(), VALUE)
                    .text("recipe_count_" + i, progress.owned() + "/" + progress.total(), COUNT)
                    .bar("recipe_" + i, progress.fraction());
        }
    }

    /**
     * Строка подсказок внизу: что сейчас делают клики. С пустой рукой — как брать и поворачивать,
     * с предметом на курсоре — как поставить и почём продать, после неудачной попытки — куда дальше
     * (что мешает, видно по красным клеткам на поле). Части идут по важности: не влезает — отбрасываются
     * последние.
     */
    @NotNull
    static List<ScreenTitle.Piece> hints(@NotNull ScreenLayout layout, @NotNull RunState run,
                                         @Nullable ItemInstance hand, boolean blocked) {
        List<List<ScreenTitle.Piece>> parts = new ArrayList<>();
        if (hand == null) {
            parts.add(key("ЛКМ", " — взять"));
            parts.add(key("ПКМ", " — повернуть"));
            parts.add(key("Shift+ЛКМ", " — запрет крафта"));
            parts.add(key("Shift+клик", " в хранилище — продать"));
        } else {
            String name = "«" + ScreenTitle.fit(layout.slot(HINT_SLOT).sheet(), hand.def().name(), HINT_ITEM_WIDTH)
                    + "»";
            boolean rotatable = hand.def().rotatable();
            if (blocked) {
                parts.add(List.of(new ScreenTitle.Piece(name, COUNT), new ScreenTitle.Piece(" не встаёт", HINT_TEXT)));
                parts.add(key("ЛКМ", " — в другое место"));
                if (rotatable) parts.add(key("ПКМ", " — повернуть"));
            } else {
                int price = hand.def().sellPrice(run.content().economy().sellRatio());
                parts.add(List.of(new ScreenTitle.Piece(name, COUNT), new ScreenTitle.Piece(" на курсоре", HINT_TEXT)));
                parts.add(key("ЛКМ", " — поставить"));
                if (rotatable) parts.add(key("ПКМ", " — повернуть"));
                parts.add(key("«Продать»", " — +" + price + " зол."));
            }
        }
        return fitted(layout, HINT_SLOT, parts);
    }

    /** Части строки через точку; не влезают в строку {@code slotName} — отбрасываются последние. */
    @NotNull
    static List<ScreenTitle.Piece> fitted(@NotNull ScreenLayout layout, @NotNull String slotName,
                                          @NotNull List<List<ScreenTitle.Piece>> parts) {
        List<List<ScreenTitle.Piece>> kept = new ArrayList<>(parts);
        int maxWidth = layout.slot(slotName).maxWidth();
        List<ScreenTitle.Piece> line = joined(kept);
        while (kept.size() > 1 && ScreenTitle.width(layout, slotName, line) > maxWidth) {
            kept.remove(kept.size() - 1);
            line = joined(kept);
        }
        return line;
    }

    static List<ScreenTitle.Piece> key(String key, String action) {
        return List.of(new ScreenTitle.Piece(key, HINT_KEY), new ScreenTitle.Piece(action, HINT_TEXT));
    }

    static List<ScreenTitle.Piece> joined(List<List<ScreenTitle.Piece>> parts) {
        List<ScreenTitle.Piece> line = new ArrayList<>();
        for (List<ScreenTitle.Piece> part : parts) {
            if (!line.isEmpty()) line.add(new ScreenTitle.Piece(HINT_SEPARATOR, HINT_DOT));
            line.addAll(part);
        }
        return line;
    }

    static HeroLevel heroLevel(BackpackArenaPlugin plugin, Player viewer, RunState run) {
        PlayerProfile profile = plugin.database().cached(viewer.getUniqueId());
        if (profile == null) return new HeroLevel(run.loadout().heroLevel(), 0);
        ProgressionConfig progression = run.content().progression();
        return new HeroLevel(progression.heroLevel(profile.heroXp(run.hero().id())),
                HeroCard.progress(profile, run.hero(), progression));
    }

    /** Соперник по дуэли; в тренировке — бот раунда. */
    static Opponent opponent(PlayerSession session) {
        Match match = session.match();
        if (match == null) return Opponent.NONE;
        Optional<PlayerSession> other = match.opponentOf(session);
        if (other.isPresent()) {
            RunState them = other.get().run();
            return new Opponent(them.hero().name(), "Ур. " + them.loadout().heroLevel(),
                    them.wins() + " " + plural(them.wins(), "победа", "победы", "побед") + " • "
                            + them.lives() + " " + plural(them.lives(), "жизнь", "жизни", "жизней"));
        }
        if (match.mode() == Match.Mode.TRAINING) {
            int round = session.run().round();
            return new Opponent("Бот-тренер", "", "Тренировка • раунд " + round);
        }
        return Opponent.NONE;
    }

    /** Число для панели: до сотни — с одним знаком после запятой, лишний ноль не пишется. */
    @NotNull
    static String number(double value) {
        if (Math.abs(value) >= 100) return String.valueOf(Math.round(value));
        double rounded = Math.round(value * 10) / 10.0;
        if (rounded == Math.rint(rounded)) return String.valueOf((long) rounded);
        return String.format(Locale.ROOT, "%.1f", rounded).replace('.', ',');
    }

    @NotNull
    static String percent(double fraction) {
        return Math.round(fraction * 100) + "%";
    }

    /** 1 победа, 2 победы, 5 побед. */
    @NotNull
    static String plural(int n, @NotNull String one, @NotNull String few, @NotNull String many) {
        int mod100 = Math.abs(n) % 100;
        int mod10 = mod100 % 10;
        if (mod100 >= 11 && mod100 <= 14) return many;
        if (mod10 == 1) return one;
        if (mod10 >= 2 && mod10 <= 4) return few;
        return many;
    }
}
