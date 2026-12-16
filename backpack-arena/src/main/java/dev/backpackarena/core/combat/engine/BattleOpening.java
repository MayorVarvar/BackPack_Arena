package dev.backpackarena.core.combat.engine;

import dev.backpackarena.core.combat.CombatEvent.Type;
import dev.backpackarena.core.combat.CombatText;
import dev.backpackarena.core.combat.FighterSpec;
import dev.backpackarena.core.model.EffectDef;
import dev.backpackarena.core.model.EffectDef.Trigger;
import dev.backpackarena.core.model.ItemDef;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/**
 * Начало боя: мастерство героя, эффекты «в начале боя» предметов и дара — сначала вся левая сторона,
 * потом правая. В журнале они сводятся в одну строку на сторону: «+55⛨ +3✹ → +3♨» — что сторона
 * получила и что наложила на врага.
 */
final class BattleOpening {

    private static final String MASTERY = "Мастерство: ";
    private static final String SOURCE = "Начало боя";

    private record Delayed(Fighter owner, int index, ItemDef item, double time) {}
    private final List<Delayed> pending = new ArrayList<>();
    private final BattleState state;
    private final BattleJournal journal;
    private final EffectApplier effects;

    BattleOpening(@NotNull BattleState state, @NotNull BattleJournal journal, @NotNull EffectApplier effects) {
        this.state = Objects.requireNonNull(state, "state");
        this.journal = Objects.requireNonNull(journal, "journal");
        this.effects = Objects.requireNonNull(effects, "effects");
    }

    void open() {
        state.fighters().forEach(this::applyStartEffects);
        state.fighters().forEach(this::summarize);
        journal.snapshot();
    }

    private void applyStartEffects(Fighter fighter) {
        FighterSpec spec = fighter.spec();
        Fighter enemy = state.enemyOf(fighter);
        for (EffectDef effect : spec.startEffects()) {
            effects.apply(fighter, enemy, effect, MASTERY + spec.hero().name(), Origin.START, -1);
        }
        for (int index = 0; index < spec.items().size(); index++) {
            ItemDef item = spec.items().get(index);
            if (spec.delay(index) > 0) {
                if (item.effects().stream().anyMatch(effect -> effect.trigger() == Trigger.START))
                    pending.add(new Delayed(fighter, index, item, spec.delay(index)));
            } else {
                applyStartOnly(fighter, enemy, item.effects(), item.name(), index);
            }
        }
        if (spec.giftName() != null) applyStartOnly(fighter, enemy, spec.giftEffects(), spec.giftName(), -1);
    }

    void activateDelayed(Fighter fighter) {
        if (pending.isEmpty()) return;
        var iterator = pending.iterator();
        while (iterator.hasNext()) {
            var next = iterator.next();
            if (next.owner() != fighter || state.now() + 1e-8 < next.time()) continue;
            for (var effect : next.item().effects()) {
                if (effect.trigger() == Trigger.START)
                    effects.apply(fighter, state.enemyOf(fighter), effect, next.item().name(), Origin.TIMER, next.index());
            }
            iterator.remove();
        }
    }

    private void applyStartOnly(Fighter fighter, Fighter enemy, List<EffectDef> all, String source, int index) {
        for (EffectDef effect : all) {
            if (effect.trigger() == Trigger.START) effects.apply(fighter, enemy, effect, source, Origin.START, index);
        }
    }

    private void summarize(Fighter fighter) {
        List<String> self = new ArrayList<>();
        List<String> foe = new ArrayList<>();
        List<String> selfWords = new ArrayList<>();
        List<String> foeWords = new ArrayList<>();
        fighter.startGains().forEach((action, amount) -> {
            if (amount <= 0) return;

            boolean mine = action.targetsSelf();
            (mine ? self : foe).add(CombatText.token(action, amount));
            (mine ? selfWords : foeWords).add(CombatText.words(action, amount));
        });
        if (self.isEmpty() && foe.isEmpty()) return;

        Fighter enemy = state.enemyOf(fighter);
        String note = String.join(" ", self)
                + (foe.isEmpty() ? "" : (self.isEmpty() ? "" : " ") + "→ " + String.join(" ", foe));
        String text = fighter.name() + " в начале боя: " + String.join(", ", selfWords)
                + (foeWords.isEmpty() ? "" : (selfWords.isEmpty() ? "" : "; ") + "на " + enemy.name() + ": "
                + String.join(", ", foeWords));
        journal.record(fighter.side(), foe.isEmpty() ? fighter.side() : enemy.side(), Type.START, 0, 0, SOURCE, note,
                text, false);
    }
}
