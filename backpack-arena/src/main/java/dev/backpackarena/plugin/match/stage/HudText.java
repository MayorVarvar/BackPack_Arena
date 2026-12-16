package dev.backpackarena.plugin.match.stage;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatText;
import dev.backpackarena.core.combat.FighterState;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.plugin.gui.Palette;
import dev.backpackarena.plugin.match.journal.CombatLog;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.TextColor;
import org.jetbrains.annotations.NotNull;

/** Тексты панелей личного экрана: имя, здоровье, состояние бойца и журнал стороны. */
final class HudText {

    /** Строк журнала на панели: панель не прыгает, сколько бы событий ни было. */
    static final int LOG_LINES = 7;

    private static final String YOU = "ВЫ";
    private static final String BOT = "БОТ";
    /** Имя не длиннее 12 знаков: строка панели не уходит за край экрана. */
    private static final int MAX_NAME = 12;
    private static final int METER_CELLS = 6;
    private static final String CELL = "■";
    private static final double MIN_SHOWN_STACK = 0.05;
    /** Нижняя строка журнала из пробелов держит ширину панели постоянной (160 px). */
    private static final String LOG_WIDTH = " ".repeat(48);

    private record Stack(String glyph, double value, TextColor color) {

        boolean active() {
            return value > MIN_SHOWN_STACK;
        }

        Component text() {
            return Component.text(glyph + CombatText.fmt(value), color);
        }
    }

    private HudText() {
    }

    /** «ВЫ · Бастион», «БОТ · Эльма» или имя соперника. */
    @NotNull
    static Component name(@NotNull SideState state, @NotNull HeroDef hero, boolean viewer) {
        String who = viewer ? YOU : state.isBot() ? BOT : state.name();
        String shown = who.length() > MAX_NAME ? who.substring(0, MAX_NAME - 1) + "…" : who;
        return Component.text(shown, Palette.TEXT).append(Component.text(" · " + hero.name(), TextColor.color(hero.color())));
    }

    /** «37,5 / 60   ⛨ 4». */
    @NotNull
    static Component health(double hp, double maxHp, double armor) {
        Component value = Component.text(CombatText.fmt(Math.max(0, hp)) + " / " + CombatText.fmt(Math.round(maxHp)),
                Palette.TEXT);
        if (armor <= 0) return value;

        return value.append(Component.text("   " + CombatText.ARMOR + " " + CombatText.fmt(armor), Palette.ARMOR));
    }

    /** Между боями: подсказка, что появится на панели состояния. */
    @NotNull
    static Component idleState() {
        return Component.join(JoinConfiguration.newlines(),
                Component.text(CombatText.STAMINA + " выносливость  " + CombatText.MANA + " мана", Palette.MUTED),
                Component.text("Баффы: —", Palette.MUTED),
                Component.text("Дебаффы: —", Palette.MUTED));
    }

    /** «⚡ ■■■■□□ 6/8  ◈ ■□□□□□ 2/10», баффы («✹3 »2 ▲1 ♥2») и дебаффы («♨4 ☠2 ❄3 ✪0,5»). */
    @NotNull
    static Component state(@NotNull FighterState fighter) {
        Component meters = meter(CombatText.STAMINA, fighter.stamina(), fighter.maxStamina(), Palette.GOLD);
        if (fighter.maxMana() > 0) {
            meters = meters.append(Component.text("   "))
                    .append(meter(CombatText.MANA, fighter.mana(), fighter.maxMana(), Palette.MANA));
        }
        Component buffs = stacks("Баффы:", Palette.GREEN, List.of(
                new Stack(CombatText.THORNS, fighter.thorns(), Palette.LIME),
                new Stack(CombatText.HASTE, fighter.haste(), Palette.GOLD),
                new Stack(CombatText.EMPOWER, fighter.empower(), Palette.CRIT),
                new Stack(CombatText.LIFESTEAL, fighter.lifesteal(), Palette.HP)));
        Component debuffs = stacks("Дебаффы:", Palette.RED, List.of(
                new Stack(CombatText.BURN, fighter.burn(), Palette.CRIT),
                new Stack(CombatText.POISON, fighter.poison(), Palette.POISON),
                new Stack(CombatText.CHILL, fighter.chill(), Palette.CYAN),
                new Stack(CombatText.STUN, fighter.stun(), Palette.GOLD)));
        return Component.join(JoinConfiguration.newlines(), meters, buffs, debuffs);
    }

    /**
     * Журнал стороны: новые строки сверху, всегда {@link #LOG_LINES} строк. Между боями первая строка —
     * статус стороны («готовится к раунду…», «готов к бою»). Чем старше событие, тем строка темнее.
     */
    @NotNull
    static Component log(@NotNull String status, @NotNull Collection<CombatEvent> newestFirst) {
        List<Component> lines = new ArrayList<>();
        if (!status.isEmpty()) lines.add(Component.text("● " + status, Palette.GOLD));

        int age = 0;
        for (CombatEvent event : newestFirst) {
            if (lines.size() >= LOG_LINES) break;

            CombatLog.line(event, age++).ifPresent(lines::add);
        }
        while (lines.size() < LOG_LINES) {
            lines.add(Component.empty());
        }
        lines.add(Component.text(LOG_WIDTH));
        return Component.join(JoinConfiguration.newlines(), lines);
    }

    private static Component meter(String icon, double value, double max, TextColor color) {
        int filled = max <= 0 ? 0 : (int) Math.round(METER_CELLS * Math.max(0, Math.min(1, value / max)));
        return Component.text(icon + " ", color)
                .append(Component.text(CELL.repeat(filled), color))
                .append(Component.text(CELL.repeat(METER_CELLS - filled), Palette.EMPTY_BAR))
                .append(Component.text(" " + CombatText.fmt(value) + "/" + CombatText.fmt(max), Palette.TEXT));
    }

    private static Component stacks(String label, TextColor color, List<Stack> stacks) {
        Component line = Component.text(label, color);
        List<Stack> active = stacks.stream().filter(Stack::active).toList();
        if (active.isEmpty()) return line.append(Component.text(" —", Palette.MUTED));

        for (Stack stack : active) {
            line = line.append(Component.text(" ")).append(stack.text());
        }
        return line;
    }
}
