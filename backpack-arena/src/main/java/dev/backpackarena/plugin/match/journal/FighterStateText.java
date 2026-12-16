package dev.backpackarena.plugin.match.journal;

import dev.backpackarena.core.combat.CombatText;
import dev.backpackarena.core.combat.FighterState;
import org.jetbrains.annotations.NotNull;

/** «❤34/80 ⛨12 · ✹3 »2 ♨4 ☠2» — здоровье, броня и стаки бойца сразу после события. */
final class FighterStateText {

    /** Стаки меньше этого не показываются: это остаток почти истёкшего эффекта. */
    private static final double MIN_STACK = 0.05;

    private FighterStateText() {
    }

    @NotNull
    static String of(@NotNull FighterState state) {
        StringBuilder text = new StringBuilder(JournalInk.HEART)
                .append(CombatText.fmt(state.hp())).append('/').append(CombatText.fmt(state.maxHp()));
        if (state.armor() > 0) text.append(' ').append(CombatText.ARMOR).append(CombatText.fmt(state.armor()));

        String stacks = stacks(state);
        if (!stacks.isEmpty()) text.append(" ·").append(stacks);
        return text.toString();
    }

    private static String stacks(FighterState state) {
        StringBuilder stacks = new StringBuilder();
        stack(stacks, CombatText.THORNS, state.thorns());
        stack(stacks, CombatText.HASTE, state.haste());
        stack(stacks, CombatText.EMPOWER, state.empower());
        stack(stacks, CombatText.LIFESTEAL, state.lifesteal());
        stack(stacks, CombatText.BURN, state.burn());
        stack(stacks, CombatText.POISON, state.poison());
        stack(stacks, CombatText.CHILL, state.chill());
        stack(stacks, CombatText.STUN, state.stun());
        return stacks.toString();
    }

    private static void stack(StringBuilder stacks, String glyph, double amount) {
        if (amount <= MIN_STACK) return;

        stacks.append(' ').append(glyph).append(CombatText.fmt(amount));
    }
}
