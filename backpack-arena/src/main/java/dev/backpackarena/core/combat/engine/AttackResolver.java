package dev.backpackarena.core.combat.engine;

import static dev.backpackarena.core.combat.CombatText.fmt;

import dev.backpackarena.core.combat.CombatEvent.Type;
import dev.backpackarena.core.combat.CombatText;
import dev.backpackarena.core.model.EffectDef;
import dev.backpackarena.core.model.EffectDef.Action;
import dev.backpackarena.core.model.WeaponStats;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jetbrains.annotations.NotNull;

/**
 * Удар оружием или питомцем: выносливость → меткость → урон и крит → защита цели → урон через броню →
 * шипы, вампиризм, стихия мага и эффекты «при попадании». Всё, что удар сделал сверх урона, сводится
 * в пометку его строки в журнале.
 */
final class AttackResolver {

    private static final String THORNS = "Шипы";
    private static final String LIFESTEAL = "Вампиризм";

    /** Урон после щитов цели и сколько щиты заблокировали. */
    private record Defended(double damage, double blocked) {
    }

    private final BattleState state;
    private final BattleJournal journal;
    private final DamageDealer damage;
    private final EffectApplier effects;
    private final Abilities abilities;

    AttackResolver(@NotNull BattleState state, @NotNull BattleJournal journal, @NotNull DamageDealer damage,
                   @NotNull EffectApplier effects, @NotNull Abilities abilities) {
        this.state = Objects.requireNonNull(state, "state");
        this.journal = Objects.requireNonNull(journal, "journal");
        this.damage = Objects.requireNonNull(damage, "damage");
        this.effects = Objects.requireNonNull(effects, "effects");
        this.abilities = Objects.requireNonNull(abilities, "abilities");
    }

    void attack(@NotNull Fighter attacker, @NotNull Attacker with) {
        Fighter target = state.enemyOf(attacker);
        WeaponStats weapon = with.weapon();
        if (!payStamina(attacker, with)) return;
        if (state.roll() >= weapon.accuracy() + attacker.stats().accuracyBonus()) {
            journal.recordItem(with.itemIndex(), attacker.side(), target.side(), Type.MISS, 0, 0, with.name(), "",
                    with.name() + " → " + target.name() + ": промах", false);
            return;
        }

        double rolled = rollDamage(attacker, weapon);
        boolean crit = state.roll() < weapon.critChance() + attacker.stats().critChance();
        if (crit) rolled *= attacker.stats().critMultiplier();

        Defended defended = defend(target, attacker, with, rolled);
        Damage dealt = damage.deal(target, defended.damage(), attacker);
        // строка удара идёт до его последствий; пометку и фразу она получит, когда они будут известны
        int hitIndex = journal.recordItem(with.itemIndex(), attacker.side(), target.side(), crit ? Type.CRIT : Type.HIT, dealt.dealt(),
                dealt.absorbed(), with.name(), "", "", false);
        damage.logReflection(target, attacker, dealt);
        prick(attacker, target, weapon);

        List<String> extras = new ArrayList<>();
        drainLife(attacker, dealt).ifPresent(extras::add);
        if (!weapon.pet()) abilities.infuse(attacker, target).ifPresent(extras::add);
        applyAll(with.onHit(), attacker, target, with, extras);
        if (crit) applyAll(with.onCrit(), attacker, target, with, extras);

        String note = String.join(" ", extras);
        journal.amend(hitIndex, note, describe(with, target, crit, dealt, defended.blocked(), note));
    }

    /** По правилам: без выносливости урона нет, она не тратится, а перезарядка оружия начинается заново. */
    private boolean payStamina(Fighter attacker, Attacker with) {
        WeaponStats weapon = with.weapon();
        if (weapon.pet() || weapon.stamina() <= 0) return true;

        if (attacker.hasStamina(weapon.stamina())) {
            attacker.spendStamina(weapon.stamina());
            return true;
        }
        journal.recordItem(with.itemIndex(), attacker.side(), BattleJournal.NOBODY, Type.NO_STAMINA, weapon.stamina(), 0, with.name(), "",
                with.name() + ": не хватает выносливости (" + fmt(attacker.stamina()) + " из "
                        + fmt(weapon.stamina()) + ")", false);
        return false;
    }

    private double rollDamage(Fighter attacker, WeaponStats weapon) {
        double rolled = weapon.minDamage() + state.roll() * (weapon.maxDamage() - weapon.minDamage());
        rolled += attacker.status(Status.EMPOWER) * state.config().empowerDamage();
        if (weapon.pet()) rolled *= attacker.stats().petDamageMultiplier();
        return rolled;
    }

    /** Защита цели: щиты блокируют часть урона, остальные эффекты «когда вас атакуют» срабатывают. */
    private Defended defend(Fighter target, Fighter attacker, Attacker with, double incoming) {
        double remaining = incoming;
        double blocked = 0;
        for (SourcedEffect guard : target.arsenal().onAttacked()) {
            if (state.now() + 1e-8 < target.spec().delay(guard.itemIndex())) continue;
            EffectDef effect = guard.effect();
            if (effect.action() != Action.BLOCK) {
                effects.apply(target, attacker, effect, guard.source(), Origin.ATTACKED, guard.itemIndex());
                continue;
            }
            if (state.roll() >= effect.chance()) continue;

            double block = Math.min(remaining, effect.amount());
            if (block <= 0) continue;

            remaining -= block;
            blocked += block;
            journal.recordItem(guard.itemIndex(), target.side(), attacker.side(), Type.BLOCK, block, 0, guard.source(), "",
                    guard.source() + " блокирует " + fmt(block) + " урона («" + with.name() + "»)", false);
        }
        return new Defended(remaining, blocked);
    }

    /** Шипы цели ранят того, кто бьёт вблизи; стрелков и питомцев они не достают. */
    private void prick(Fighter attacker, Fighter target, WeaponStats weapon) {
        double thorns = target.status(Status.THORNS);
        if (weapon.ranged() || weapon.pet() || thorns <= 0) return;

        attacker.loseHealth(thorns);
        journal.record(target.side(), attacker.side(), Type.THORNS, thorns, 0, THORNS, "",
                "Шипы " + target.name() + " ранят " + attacker.name() + ": " + fmt(thorns) + " урона", false);
    }

    private Optional<String> drainLife(Fighter attacker, Damage dealt) {
        double lifesteal = attacker.status(Status.LIFESTEAL);
        if (lifesteal <= 0 || dealt.dealt() <= 0) return Optional.empty();

        double healed = attacker.heal(lifesteal);
        if (healed <= 0) return Optional.empty();

        String token = "+" + fmt(healed) + CombatText.HEAL;
        journal.record(attacker.side(), attacker.side(), Type.HEAL, healed, 0, LIFESTEAL, token,
                "Вампиризм: " + attacker.name() + " +" + fmt(healed) + " здоровья", true);
        return Optional.of(token);
    }

    private void applyAll(List<EffectDef> onHit, Fighter attacker, Fighter target, Attacker with,
                          List<String> extras) {
        for (EffectDef effect : onHit) {
            effects.apply(attacker, target, effect, with.name(), Origin.HIT, with.itemIndex()).ifPresent(extras::add);
        }
    }

    /** «Меч → Эльма: КРИТ 12 урона (4 в броню, щит −3) · +2♨». */
    private static String describe(Attacker with, Fighter target, boolean crit, Damage dealt, double blocked,
                                   String note) {
        List<String> details = new ArrayList<>();
        if (dealt.absorbed() > 0) details.add(fmt(dealt.absorbed()) + " в броню");
        if (blocked > 0) details.add("щит −" + fmt(blocked));
        return with.name() + " → " + target.name() + ": " + (crit ? "КРИТ " : "") + fmt(dealt.dealt()) + " урона"
                + (details.isEmpty() ? "" : " (" + String.join(", ", details) + ")")
                + (note.isEmpty() ? "" : " · " + note);
    }
}
