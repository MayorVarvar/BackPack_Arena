package dev.backpackarena.core.combat.engine;

import static dev.backpackarena.core.combat.CombatText.fmt;

import dev.backpackarena.core.combat.CombatEvent.Type;
import dev.backpackarena.core.combat.CombatText;
import dev.backpackarena.core.model.EffectDef;
import java.util.Objects;
import java.util.Optional;
import org.jetbrains.annotations.NotNull;

/**
 * Применяет эффекты предметов, даров и мастерства и пишет их в журнал. Эффекты не запускают другие
 * эффекты, поэтому бесконечных цепочек активаций быть не может.
 */
final class EffectApplier {

    /** Что эффект сделал: вид события, его сила и урон, если эффект бил. */
    private record Outcome(Type type, double amount, Damage hit) {

        static Optional<Outcome> of(Type type, double amount) {
            return Optional.of(new Outcome(type, amount, Damage.NONE));
        }

        /** Эффект, которому нечего прибавить (здоровье или запас полный), не срабатывает. */
        static Optional<Outcome> ifGained(Type type, double amount) {
            return amount <= 0 ? Optional.empty() : of(type, amount);
        }

        static Optional<Outcome> ofHit(Damage hit) {
            return Optional.of(new Outcome(Type.DOT, hit.dealt(), hit));
        }
    }

    private final BattleState state;
    private final BattleJournal journal;
    private final DamageDealer damage;

    EffectApplier(@NotNull BattleState state, @NotNull BattleJournal journal, @NotNull DamageDealer damage) {
        this.state = Objects.requireNonNull(state, "state");
        this.journal = Objects.requireNonNull(journal, "journal");
        this.damage = Objects.requireNonNull(damage, "damage");
    }

    /**
     * Применяет эффект и пишет его в журнал. Возвращает короткую пометку («+2♨»); её нет, если эффект
     * не сработал: не выпал шанс, не хватило маны, нечего лечить.
     */
    @NotNull
    Optional<String> apply(@NotNull Fighter owner, @NotNull Fighter enemy, @NotNull EffectDef effect,
                           @NotNull String source, @NotNull Origin origin, int itemIndex) {
        if (effect.chance() < 1 && state.roll() >= effect.chance()) return Optional.empty();
        if (!payMana(owner, effect, source, origin, itemIndex)) return Optional.empty();

        Optional<Outcome> performed = perform(owner, enemy, effect);
        if (performed.isEmpty()) return Optional.empty();

        Outcome outcome = performed.get();
        String token = CombatText.token(effect.action(), outcome.amount());
        if (origin == Origin.START) owner.noteStartGain(effect.action(), outcome.amount());

        Fighter target = effect.action().targetsSelf() ? owner : enemy;
        String manaNote = effect.manaCost() > 0 ? " −" + effect.manaCost() + CombatText.MANA : "";
        double absorbed = outcome.hit().absorbed();
        String text = source + ": " + CombatText.words(effect.action(), outcome.amount())
                + (target == owner ? "" : " → " + enemy.name())
                + (absorbed > 0 ? " (" + fmt(absorbed) + " в броню)" : "")
                + (manaNote.isEmpty() ? "" : " (" + manaNote.trim() + ")");
        journal.recordItem(itemIndex, owner.side(), target.side(), outcome.type(), outcome.amount(), absorbed, source,
                token + manaNote, text, origin.quiet());
        damage.logReflection(enemy, owner, outcome.hit());
        return Optional.of(token);
    }

    /** Списывает ману эффекта; false — маны не хватило (эффект по таймеру пишет об этом в журнал). */
    private boolean payMana(Fighter owner, EffectDef effect, String source, Origin origin, int itemIndex) {
        int cost = effect.manaCost();
        if (cost <= 0) return true;

        if (owner.hasMana(cost)) {
            owner.spendMana(cost);
            return true;
        }
        if (origin == Origin.TIMER) {
            journal.recordItem(itemIndex, owner.side(), BattleJournal.NOBODY, Type.NO_MANA, cost, 0, source, "",
                    source + ": не хватает маны (" + fmt(owner.mana()) + " из " + cost + ")", false);
        }
        return false;
    }

    private Optional<Outcome> perform(Fighter owner, Fighter enemy, EffectDef effect) {
        double amount = effect.amount();
        FighterStats stats = owner.stats();
        return switch (effect.action()) {
            case ARMOR -> Outcome.of(Type.BUFF, owner.gainArmor(amount));
            case THORNS -> Outcome.of(Type.BUFF, owner.addStatus(Status.THORNS, amount));
            case HASTE -> Outcome.of(Type.BUFF, owner.addStatus(Status.HASTE, amount));
            case EMPOWER -> Outcome.of(Type.BUFF, owner.addStatus(Status.EMPOWER, amount));
            case LIFESTEAL -> Outcome.of(Type.BUFF, owner.addStatus(Status.LIFESTEAL, amount));
            case MANA -> Outcome.of(Type.BUFF, owner.restoreMana(amount));
            case HEAL -> Outcome.ifGained(Type.HEAL, owner.heal(amount));
            case STAMINA -> Outcome.ifGained(Type.BUFF, owner.restoreStamina(amount));
            case BURN -> Outcome.of(Type.STATUS, enemy.addStatus(Status.BURN, amount + stats.burnBonus()));
            case POISON -> Outcome.of(Type.STATUS, enemy.addStatus(Status.POISON, amount + stats.poisonBonus()));
            case CHILL -> Outcome.of(Type.STATUS, enemy.addStatus(Status.CHILL, amount + stats.chillBonus()));
            case STUN -> Outcome.of(Type.STATUS, enemy.addStatus(Status.STUN, amount * state.config().stunSeconds()));
            case DAMAGE -> Outcome.ofHit(damage.deal(enemy, amount, owner));
            // блок считается при атаке — см. AttackResolver
            case BLOCK -> Optional.empty();
        };
    }
}
