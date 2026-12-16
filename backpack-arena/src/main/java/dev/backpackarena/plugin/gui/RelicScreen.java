package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.model.Rarity;
import dev.backpackarena.core.model.RelicDef;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.client.ZoneSet;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Выбор реликвии во весь экран: тот же фон и боковые панели, что у рюкзака ({@link BackpackScreen}). В окне —
 * три карточки (значок, под ним название цветом редкости; выбранная — в золотой рамке), разбор выбранной
 * (название, редкость, уровень и описание), ряд реликвий, которые ещё могут выпасть, и
 * золотая «Взять реликвию» (фон — compose_bg.py --relic). Без пака или без раскладки — обычное окно
 * ({@link RelicMenu}).
 */
final class RelicScreen {

    /** Приставка вариантов фона: "relic:" + id героя или "relic:none". */
    static final String SCREEN = "relic:";
    /** Карточек на выбор. */
    static final int CARDS = 3;
    /** Клеток в ряду «могут выпасть позже». */
    static final int LATER = 9;
    static final String SELECT = "relic_select";
    private static final int TAG_GAP = 6;
    private static final TextColor NAME = Palette.LEATHER_TEXT;
    private static final TextColor DESC = Palette.LEATHER_SOFT;
    private static final TextColor DIM = Palette.LEATHER_DIM;
    private static final TextColor TAKE = TextColor.color(0xFFE6A6);

    private RelicScreen() {
    }

    /** У игрока пак, и раскладка знает экран реликвий. */
    static boolean available(@NotNull Player viewer) {
        return GuiTheme.themed(viewer) && ScreenLayout.backpack().filter(RelicScreen::fits).isPresent();
    }

    static boolean fits(@NotNull ScreenLayout layout) {
        return layout.hasVariant(SCREEN + BackpackScreen.NO_PORTRAIT) && layout.hasSlot("relic_name")
                && layout.mark(SELECT).isPresent();
    }

    /** Заголовок-экран для игрока; пусто — нет пака или раскладки. */
    @NotNull
    static Optional<Component> title(@NotNull BackpackArenaPlugin plugin, @NotNull Player viewer,
                                     @NotNull PlayerSession session, int selected) {
        if (!GuiTheme.themed(viewer)) return Optional.empty();
        RunState run = session.run();
        return ScreenLayout.backpack().filter(RelicScreen::fits).map(layout ->
                render(layout, run, session.relicChoices(), selected, BackpackScreen.heroLevel(plugin, viewer, run),
                        BackpackScreen.opponent(session), TopBar.of(viewer, session, layout, null).orElse(null)));
    }

    /** Зоны полосы кнопок для игрока с модом. */
    @NotNull
    static Optional<ZoneSet> zones(@NotNull Player viewer, @NotNull PlayerSession session, int rows) {
        if (!GuiTheme.themed(viewer)) return Optional.empty();
        return ScreenLayout.backpack().filter(RelicScreen::fits)
                .filter(layout -> TopBar.of(viewer, session, layout, null).isPresent())
                .map(layout -> TopBar.zones(layout, session, rows));
    }

    /**
     * @param choices  реликвии на выбор (до трёх)
     * @param selected выбранная карточка; вне списка — ничего не выбрано
     * @param bar      полоса кнопок сверху (игроку с модом) или null
     */
    @NotNull
    static Component render(@NotNull ScreenLayout layout, @NotNull RunState run, @NotNull List<RelicDef> choices,
                            int selected, @NotNull BackpackScreen.HeroLevel level,
                            @NotNull BackpackScreen.Opponent opponent, @Nullable TopBar.State bar) {
        ScreenTitle title = BackpackScreen.start(layout, run, SCREEN, bar);
        BackpackScreen.panels(title, run, null, level, opponent);
        title.text("relic_round", "раунд " + run.round(), BackpackScreen.COUNT);
        for (int i = 0; i < choices.size() && i < CARDS; i++) {
            card(title, layout, i, choices.get(i));
        }

        Optional<RelicDef> current = selected >= 0 && selected < Math.min(choices.size(), CARDS)
                ? Optional.of(choices.get(selected)) : Optional.empty();
        current.ifPresentOrElse(relic -> {
            title.mark(SELECT, selected, 0);
            details(title, layout, relic, run.loadout().relicLevel(relic.id()));
        }, () -> title.text("relic_name", "Выберите реликвию", DIM));

        title.text("relic_take", current.map(relic -> take(layout, relic)).orElse("Сначала выберите карточку"),
                current.isPresent() ? TAKE : DIM);
        return title.line(BackpackScreen.HINT_SLOT, hints(layout)).build();
    }

    /** Название карточки под значком цветом редкости: в одну строку посередине или в две. */
    private static void card(ScreenTitle title, ScreenLayout layout, int index, RelicDef relic) {
        TextColor color = TextColor.color(relic.rarity().color());
        ScreenLayout.Slot slot = layout.slot("relic_card_" + index + "_m");
        List<String> lines = wrap(slot.sheet(), relic.name(), slot.maxWidth(), 2);
        if (lines.size() == 1) {
            title.text("relic_card_" + index + "_m", lines.get(0), color);
            return;
        }
        for (int line = 0; line < lines.size(); line++) {
            title.text("relic_card_" + index + "_" + line, lines.get(line), color);
        }
    }

    /** Название, справа редкость и уровень, ниже описание в две строки. */
    private static void details(ScreenTitle title, ScreenLayout layout, RelicDef relic, int level) {
        title.text("relic_name", relic.name(), NAME);
        title.line("relic_tag", tag(layout, relic, level));
        ScreenLayout.Slot slot = layout.slot("relic_desc_0");
        List<String> lines = wrap(slot.sheet(), printable(slot.sheet(), relic.description()), slot.maxWidth(), 2);
        for (int i = 0; i < lines.size(); i++) {
            title.text("relic_desc_" + i, lines.get(i), DESC);
        }
    }

    /** Редкость в роде реликвии: «Легендарная». */
    @NotNull
    static String rarity(@NotNull Rarity rarity) {
        return switch (rarity) {
            case COMMON -> "Обычная";
            case RARE -> "Редкая";
            case EPIC -> "Эпическая";
            case LEGENDARY -> "Легендарная";
            case MYTHIC -> "Мифическая";
            case UNIQUE -> "Уникальная";
        };
    }

    /**
     * Метка справа от названия: «эпическая · ур. 2»; не влезает рядом с названием — только редкость, потом
     * пусто (всё это и «только у героя …» есть в подсказке карточки).
     */
    @NotNull
    static List<ScreenTitle.Piece> tag(@NotNull ScreenLayout layout, @NotNull RelicDef relic, int level) {
        ScreenTitle.Piece rarity = new ScreenTitle.Piece(rarity(relic.rarity()).toLowerCase(Locale.ROOT),
                TextColor.color(relic.rarity().color()));
        String up = level > 1 ? " · ур. " + level : "";
        List<List<ScreenTitle.Piece>> variants = List.of(
                List.of(rarity, new ScreenTitle.Piece(up, BackpackScreen.COUNT)),
                List.of(rarity));
        ScreenLayout.Slot name = layout.slot("relic_name");
        int free = Math.min(layout.slot("relic_tag").maxWidth(),
                name.maxWidth() - name.sheet().width(relic.name()) - TAG_GAP);
        return variants.stream()
                .map(pieces -> pieces.stream().filter(piece -> !piece.text().isEmpty()).toList())
                .filter(pieces -> ScreenTitle.width(layout, "relic_tag", pieces) <= free)
                .findFirst()
                .orElse(List.of());
    }

    /** «Взять «Название»», не влезает — «Взять реликвию». */
    @NotNull
    static String take(@NotNull ScreenLayout layout, @NotNull RelicDef relic) {
        ScreenLayout.Slot slot = layout.slot("relic_take");
        String full = "Взять «" + relic.name() + "»";
        return slot.sheet().width(full) <= slot.maxWidth() ? full : "Взять реликвию";
    }

    /** Строки по словам не шире {@code maxWidth}; что не влезло в последнюю — дописано (обрежет многоточием). */
    @NotNull
    static List<String> wrap(@NotNull ScreenLayout.Sheet sheet, @NotNull String text, int maxWidth, int lines) {
        List<String> out = new ArrayList<>();
        String[] words = text.trim().split("\\s+");
        String line = "";
        for (int i = 0; i < words.length; i++) {
            String next = line.isEmpty() ? words[i] : line + " " + words[i];
            if (line.isEmpty() || sheet.width(next) <= maxWidth) {
                line = next;
                continue;
            }
            if (out.size() == lines - 1) {
                // последняя строка: остаток целиком — ScreenTitle обрежет его многоточием
                out.add(line + " " + String.join(" ", List.of(words).subList(i, words.length)));
                return out;
            }
            out.add(line);
            line = words[i];
        }
        if (!line.isEmpty()) out.add(line);
        return out;
    }

    /** Без символов, которых нет в шрифте строки (★ в описании): пустые скобки и двойные пробелы убраны. */
    @NotNull
    static String printable(@NotNull ScreenLayout.Sheet sheet, @NotNull String text) {
        StringBuilder out = new StringBuilder();
        text.codePoints().filter(sheet::has).forEach(out::appendCodePoint);
        return out.toString().replace("()", "").replaceAll(" {2,}", " ").replace(" .", ".").trim();
    }

    /** Реликвии, которые ещё могут выпасть: доступные герою, кроме своих и тех, что на выбор. Сначала — героя. */
    @NotNull
    static List<RelicDef> later(@NotNull RunState run, @NotNull List<RelicDef> choices) {
        Objects.requireNonNull(choices, "choices");
        Set<String> skip = new HashSet<>();
        run.relics().forEach(relic -> skip.add(relic.id()));
        choices.forEach(relic -> skip.add(relic.id()));
        List<RelicDef> hero = new ArrayList<>();
        List<RelicDef> common = new ArrayList<>();
        for (RelicDef relic : run.content().relics().values()) {
            if (!relic.availableFor(run.hero().id()) || skip.contains(relic.id())) continue;
            (relic.hero() != null ? hero : common).add(relic);
        }
        hero.addAll(common);
        return hero;
    }

    @NotNull
    static List<ScreenTitle.Piece> hints(@NotNull ScreenLayout layout) {
        List<List<ScreenTitle.Piece>> parts = new ArrayList<>();
        parts.add(BackpackScreen.key("ЛКМ", " по карточке — выбрать"));
        parts.add(BackpackScreen.key("Нижний ряд", " — что ещё может выпасть"));
        parts.add(BackpackScreen.key("Реликвия", " — до конца матча"));
        return BackpackScreen.fitted(layout, BackpackScreen.HINT_SLOT, parts);
    }
}
