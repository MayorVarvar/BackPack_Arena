package dev.backpackarena.core.combat.engine;

import dev.backpackarena.core.combat.FighterSpec;
import dev.backpackarena.core.model.EffectDef;
import dev.backpackarena.core.model.ItemDef;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Чем боец воюет: оружие и питомцы, эффекты по таймеру и защита «когда вас атакуют». */
final class Arsenal {

    private final List<Attacker> attackers = new ArrayList<>();
    private final List<TimedEffect> timers = new ArrayList<>();
    private final List<SourcedEffect> onAttacked = new ArrayList<>();
    private int rangedWeapons;

    Arsenal(@NotNull FighterSpec spec) {
        for (int index = 0; index < spec.items().size(); index++) {
            ItemDef item = spec.items().get(index);
            Attacker attacker = item.weapon() == null ? null : wield(index, item);
            for (EffectDef effect : item.effects()) {
                register(index, item.name(), effect, attacker);
            }
        }
        if (spec.giftName() == null) return;

        // дар — как предмет без оружия: таймеры и «когда вас атакуют»
        for (EffectDef effect : spec.giftEffects()) {
            register(-1, spec.giftName(), effect, null);
        }
    }

    @NotNull
    List<TimedEffect> timers() {
        return Collections.unmodifiableList(timers);
    }

    @NotNull
    List<SourcedEffect> onAttacked() {
        return Collections.unmodifiableList(onAttacked);
    }

    /** Оружие дальнего боя среди предметов рюкзака: усиливает «Залп». */
    int rangedWeapons() {
        return rangedWeapons;
    }

    void add(@NotNull Attacker attacker) {
        attackers.add(Objects.requireNonNull(attacker, "attacker"));
    }

    /** Кто бьёт в этот тик; те, чьё время вышло (пчёлы роя), покидают бой. */
    @NotNull
    List<Attacker> active(double now) {
        attackers.removeIf(attacker -> attacker.expired(now));
        return List.copyOf(attackers);
    }

    private Attacker wield(int index, ItemDef item) {
        Attacker attacker = Attacker.permanent(index, item.name(), item.weapon());
        attackers.add(attacker);
        if (item.weapon().ranged()) rangedWeapons++;
        return attacker;
    }

    private void register(int index, String source, EffectDef effect, @Nullable Attacker attacker) {
        switch (effect.trigger()) {
            case TIMER -> timers.add(new TimedEffect(index, source, effect));
            case ON_ATTACKED -> onAttacked.add(new SourcedEffect(index, source, effect));
            case ON_HIT -> {
                if (attacker != null) attacker.addOnHit(effect);
            }
            case ON_CRIT -> {
                if (attacker != null) attacker.addOnCrit(effect);
            }
            case START -> {
                // применяется в начале боя
            }
        }
    }
}
