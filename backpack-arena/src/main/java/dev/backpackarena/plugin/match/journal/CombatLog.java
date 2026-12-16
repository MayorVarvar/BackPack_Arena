package dev.backpackarena.plugin.match.journal;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatText;
import dev.backpackarena.plugin.gui.Palette;
import java.util.Objects;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Строки журнала боя для панелей личного экрана и книги журнала: значок, источник (оружие, щит,
 * эффект), число и пометка — что ещё сделал удар («⛨4 +2♨ +2✚»: 4 урона ушло в броню, наложен Ожог,
 * вампиризм вылечил). Панель стороны — всё, что сделала она сама: удары, блоки её щитов, её шипы,
 * её Ожог и Яд на враге, её лечение. Чем старше строка, тем она темнее.
 */
public final class CombatLog {

    private static final int MAX_SOURCE = 14;
    private static final int MAX_NOTE = 16;
    private static final int MAX_START_NOTE = 22;
    private static final String STATUS_GLYPHS = "♨☠❄✪⛨✹»▲♥◈✚⚔";
    private static final String UNKNOWN_GLYPH = "✧";
    private static final String BURN_NAME = "Ожог";
    private static final String POISON_NAME = "Яд";
    private static final String REFLECT_NAME = "Отражение";
    /** Каждая строка старше — на 9 % темнее, но не темнее 45 % яркости: седьмая вдвое тусклее новой. */
    private static final double DIM_PER_LINE = 0.09;
    private static final double MIN_BRIGHTNESS = 0.45;

    /** Части строки: значок, подпись, значение, пометка и цвет значка и значения. */
    record Parts(@NotNull String icon, @NotNull String label, @NotNull String value, @NotNull String note,
                 @NotNull TextColor color) {
    }

    private CombatLog() {
    }

    /** Идёт ли событие отдельной строкой: тихие (уже в строке удара), снимки и конец боя — нет. */
    public static boolean shown(@NotNull CombatEvent event) {
        return !event.quiet() && event.side() >= 0
                && event.type() != CombatEvent.Type.STATE && event.type() != CombatEvent.Type.END;
    }

    /** Строка события для экрана боя; её нет, если отдельной строкой событие не идёт. */
    @NotNull
    public static Optional<Component> line(@NotNull CombatEvent event, int age) {
        Objects.requireNonNull(event, "event");
        if (!shown(event)) return Optional.empty();

        return parts(event).map(parts -> render(parts, age));
    }

    /** Части строки события (для экрана боя и книги журнала); у снимков и конца боя их нет. */
    @NotNull
    static Optional<Parts> parts(@NotNull CombatEvent event) {
        return Optional.ofNullable(describe(event));
    }

    /** Обрезает длинную подпись до {@code max} знаков с «…»; null — пустая строка. */
    @NotNull
    static String cut(@Nullable String text, int max) {
        if (text == null) return "";

        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    @Nullable
    private static Parts describe(CombatEvent event) {
        String source = cut(event.source(), MAX_SOURCE);
        String note = cut(event.note(), MAX_NOTE);
        String amount = CombatText.fmt(event.amount());
        String armor = event.absorbed() > 0 ? CombatText.ARMOR + CombatText.fmt(event.absorbed()) : "";
        return switch (event.type()) {
            case HIT -> new Parts(CombatText.HIT, source, amount, join(armor, note), Palette.TEXT);
            case CRIT -> new Parts(CombatText.CRIT, source, "КРИТ " + amount, join(armor, note), Palette.GOLD);
            case MISS -> new Parts(CombatText.MISS, source, "промах", "", Palette.MUTED);
            case NO_STAMINA -> new Parts(CombatText.STAMINA, source, "нет сил", "", Palette.MUTED);
            case NO_MANA -> new Parts(CombatText.MANA, source, "нет маны", "", Palette.MUTED);
            case BLOCK -> new Parts(CombatText.BLOCK, source, "блок " + amount, "", Palette.ARMOR);
            case THORNS -> new Parts(REFLECT_NAME.equals(event.source()) ? CombatText.REFLECT : CombatText.THORNS,
                    source, amount, "", Palette.LIME);
            case STATUS -> new Parts(glyph(event.note()), source, note, "", Palette.PURPLE);
            case BUFF -> new Parts(glyph(event.note()), source, note, "", Palette.CYAN);
            case DOT -> damageOverTime(event, source, amount, armor);
            case HEAL -> new Parts(CombatText.HEAL, source, "+" + amount, "", Palette.GREEN);
            case FATIGUE -> new Parts(CombatText.FATIGUE, "Усталость", "−" + amount, "", Palette.MANA);
            case ABILITY -> new Parts(CombatText.ABILITY, source, note, "", Palette.CYAN);
            case START -> new Parts(CombatText.START, "Начало боя", cut(event.note(), MAX_START_NOTE), "",
                    Palette.GOLD);
            case STATE, END -> null;
        };
    }

    private static Parts damageOverTime(CombatEvent event, String source, String amount, String armor) {
        return switch (event.source()) {
            case BURN_NAME -> new Parts(CombatText.BURN, BURN_NAME + " ×" + stacks(event.note()), amount, armor, Palette.CRIT);
            case POISON_NAME -> new Parts(CombatText.POISON, POISON_NAME + " ×" + stacks(event.note()), amount, "",
                    Palette.POISON);
            default -> new Parts(CombatText.HIT, source, amount, armor, Palette.RED);
        };
    }

    private static Component render(Parts parts, int age) {
        Component line = Component.text(parts.icon() + " ", dim(parts.color(), age))
                .append(Component.text(parts.label(), dim(Palette.TEXT, age)));
        if (!parts.value().isEmpty()) {
            line = line.append(Component.text("  " + parts.value(), dim(parts.color(), age)));
        }
        if (!parts.note().isEmpty()) {
            line = line.append(Component.text("  " + parts.note(), dim(Palette.LIME, age)));
        }
        return line;
    }

    /** Первый значок статуса в пометке («+2♨ −2◈» → ♨). */
    private static String glyph(String note) {
        for (int i = 0; i < note.length(); i++) {
            if (STATUS_GLYPHS.indexOf(note.charAt(i)) >= 0) return String.valueOf(note.charAt(i));
        }
        return UNKNOWN_GLYPH;
    }

    /** Стаки Ожога/Яда из пометки «♨5». */
    private static String stacks(String note) {
        return note.length() > 1 ? note.substring(1) : note;
    }

    private static String join(String first, String second) {
        if (first.isEmpty()) return second;

        return second.isEmpty() ? first : first + " " + second;
    }

    private static TextColor dim(TextColor color, int age) {
        double brightness = Math.max(MIN_BRIGHTNESS, 1 - age * DIM_PER_LINE);
        return TextColor.color((int) (color.red() * brightness), (int) (color.green() * brightness),
                (int) (color.blue() * brightness));
    }
}
