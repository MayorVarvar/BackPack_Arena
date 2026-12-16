package dev.backpackarena.core.combat;

import dev.backpackarena.core.model.EffectDef.Action;
import java.util.Locale;
import org.jetbrains.annotations.NotNull;

/**
 * Значки и числа журнала боя — общие для симулятора (короткие пометки событий) и экранов
 * (панель баффов и дебаффов, журнал). Все значки — из основного шрифта Minecraft.
 */
public final class CombatText {

    public static final String HIT = "⚔";
    public static final String CRIT = "✦";
    public static final String MISS = "✗";
    public static final String BLOCK = "⛨";
    public static final String ARMOR = "⛨";
    public static final String THORNS = "✹";
    public static final String HEAL = "✚";
    public static final String HASTE = "»";
    public static final String EMPOWER = "▲";
    public static final String LIFESTEAL = "♥";
    public static final String MANA = "◈";
    public static final String STAMINA = "⚡";
    public static final String BURN = "♨";
    public static final String POISON = "☠";
    public static final String CHILL = "❄";
    public static final String STUN = "✪";
    public static final String FATIGUE = "☾";
    public static final String ABILITY = "★";
    public static final String REFLECT = "↩";
    public static final String START = "▶";

    private static final double TENTHS = 10.0;
    private static final int PERCENT = 100;

    private CombatText() {
    }

    /** Значок действия эффекта. */
    @NotNull
    public static String glyph(@NotNull Action action) {
        return switch (action) {
            case ARMOR -> ARMOR;
            case THORNS -> THORNS;
            case HEAL -> HEAL;
            case HASTE -> HASTE;
            case EMPOWER -> EMPOWER;
            case LIFESTEAL -> LIFESTEAL;
            case MANA -> MANA;
            case STAMINA -> STAMINA;
            case BLOCK -> BLOCK;
            case BURN -> BURN;
            case POISON -> POISON;
            case CHILL -> CHILL;
            case STUN -> STUN;
            case DAMAGE -> HIT;
        };
    }

    /** Короткая пометка: «+2♨», «✪0,5с», «3⚔». */
    @NotNull
    public static String token(@NotNull Action action, double amount) {
        return switch (action) {
            case STUN -> STUN + fmt(amount) + "с";
            case DAMAGE -> fmt(amount) + HIT;
            default -> "+" + fmt(amount) + glyph(action);
        };
    }

    /** Словами: «Ожог +2», «Оглушение 0,5 с». */
    @NotNull
    public static String words(@NotNull Action action, double amount) {
        return switch (action) {
            case STUN -> action.displayName() + " " + fmt(amount) + " с";
            case DAMAGE -> fmt(amount) + " урона";
            default -> action.displayName() + " +" + fmt(amount);
        };
    }

    /** Число с одним знаком после запятой, без «,0». */
    @NotNull
    public static String fmt(double value) {
        double rounded = Math.round(value * TENTHS) / TENTHS;
        if (rounded == Math.floor(rounded)) return String.valueOf((long) rounded);

        return String.format(Locale.ROOT, "%.1f", rounded).replace('.', ',');
    }

    /** Доля процентами: 0,25 → «25%». */
    @NotNull
    public static String pct(double share) {
        return Math.round(share * PERCENT) + "%";
    }
}
