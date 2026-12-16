package dev.backpackarena.plugin.match.stage;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatText;
import dev.backpackarena.plugin.gui.Palette;
import java.util.Objects;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.jetbrains.annotations.NotNull;

/** Анимация событий боя: что делают модели и какие эффекты появляются у героев. */
final class BattleAnimator {

    private static final String BURN_SOURCE = "Ожог";
    private static final String POISON_SOURCE = "Яд";
    private static final TextColor THORNS_COLOR = TextColor.color(0xC8F0A0);
    private static final int THORNS_DUST = 0x5FAF3A;
    private static final int POISON_DUST = 0x4CC34A;
    private static final float HIT_VOLUME = 0.6f;
    private static final float ABILITY_VOLUME = 0.5f;
    private static final float ABILITY_PITCH = 1.6f;
    private static final float NORMAL_PITCH = 1f;

    private final HeroModels models;
    private final StageEffects effects;

    BattleAnimator(@NotNull HeroModels models, @NotNull StageEffects effects) {
        this.models = Objects.requireNonNull(models, "models");
        this.effects = Objects.requireNonNull(effects, "effects");
    }

    /**
     * @param side   сторона, совершившая действие
     * @param target сторона, на которую оно направлено
     * @param hp     здоровье сторон после события
     */
    void play(@NotNull CombatEvent event, int side, int target, double[] hp) {
        switch (event.type()) {
            case HIT, CRIT -> hit(event, side, target);
            case BLOCK -> block(event, side);
            case THORNS -> {
                effects.popup(target, minus(event), THORNS_COLOR, false);
                effects.dust(target, 10, THORNS_DUST, 1.2f);
            }
            case HEAL -> {
                effects.popup(side, "+" + CombatText.fmt(event.amount()), Palette.LIME, false);
                effects.particles(side, Particle.HEART, 3);
            }
            case DOT -> damageOverTime(event, target);
            case STATUS -> statusApplied(event.note(), target);
            case BUFF -> {
                if (!event.quiet()) effects.popup(side, event.note(), Palette.CYAN, false);
                effects.particles(side, Particle.HAPPY_VILLAGER, 6);
            }
            case START -> {
                effects.popup(side, event.note(), Palette.GOLD, false);
                effects.particles(side, Particle.ENCHANT, 24);
            }
            case ABILITY -> {
                models.pulse(side);
                effects.particles(side, Particle.ENCHANT, 40);
                effects.sound(side, Sound.BLOCK_BEACON_ACTIVATE, ABILITY_VOLUME, ABILITY_PITCH);
            }
            case FATIGUE -> {
                effects.popup(side, minus(event), Palette.MANA, false);
                effects.particles(side, Particle.SOUL, 4);
            }
            case MISS -> effects.popup(target, "промах", Palette.MUTED, false);
            case NO_STAMINA -> effects.popup(side, CombatText.STAMINA + " нет сил", Palette.MUTED, false);
            case NO_MANA -> effects.popup(side, CombatText.MANA + " нет маны", Palette.MANA, false);
            case END -> end(hp);
            default -> {
            }
        }
    }

    private void hit(CombatEvent event, int side, int target) {
        if (!event.quiet()) models.lunge(side); // стрелы залпа летят без выпада
        effects.fly(side, target, event.source());
        if (models.has(target)) {
            models.hurt(target);
            effects.particles(target, Particle.DAMAGE_INDICATOR, 3);
        }

        boolean crit = event.type() == CombatEvent.Type.CRIT;
        String text = (crit ? "КРИТ " : "") + minus(event);
        effects.popup(target, text, crit ? Palette.GOLD : Palette.RED, crit);
        if (crit) effects.particles(target, Particle.CRIT, 16);

        Sound sound = crit ? Sound.ENTITY_PLAYER_ATTACK_CRIT : Sound.ENTITY_PLAYER_ATTACK_STRONG;
        effects.sound(target, sound, HIT_VOLUME, NORMAL_PITCH);
    }

    private void block(CombatEvent event, int side) {
        effects.popup(side, "БЛОК " + CombatText.fmt(event.amount()), Palette.ARMOR, false);
        effects.particles(side, Particle.ENCHANTED_HIT, 8);
        effects.sound(side, Sound.ITEM_SHIELD_BLOCK, HIT_VOLUME, NORMAL_PITCH);
    }

    /** Урон Ожога, Яда или эффекта по таймеру. */
    private void damageOverTime(CombatEvent event, int target) {
        switch (event.source()) {
            case BURN_SOURCE -> {
                effects.popup(target, minus(event), Palette.CRIT, false);
                effects.particles(target, Particle.FLAME, 10);
            }
            case POISON_SOURCE -> {
                effects.popup(target, minus(event), Palette.POISON, false);
                effects.dust(target, 12, POISON_DUST, 1.1f);
            }
            default -> {
                effects.popup(target, minus(event), Palette.RED, false);
                effects.particles(target, Particle.DAMAGE_INDICATOR, 3);
            }
        }
    }

    /** Наложенный статус: частицы на цели по значку в пометке события. */
    private void statusApplied(String note, int target) {
        if (note.contains(CombatText.BURN)) {
            effects.particles(target, Particle.SMALL_FLAME, 10);
        } else if (note.contains(CombatText.POISON)) {
            effects.dust(target, 10, POISON_DUST, 1f);
        } else if (note.contains(CombatText.CHILL)) {
            effects.particles(target, Particle.SNOWFLAKE, 12);
        } else if (note.contains(CombatText.STUN)) {
            effects.particles(target, Particle.WAX_OFF, 10);
        }
    }

    /** Итог боя: проигравший падает, победитель подпрыгивает. */
    private void end(double[] hp) {
        for (int side = 0; side < StageLayout.SIDES; side++) {
            if (!models.has(side)) continue;

            if (hp[side] <= 0) {
                models.fall(side);
                effects.particles(side, Particle.POOF, 20);
            } else {
                models.cheer(side);
                effects.particles(side, Particle.TOTEM_OF_UNDYING, 30);
            }
        }
    }

    private static String minus(CombatEvent event) {
        return "−" + CombatText.fmt(event.amount());
    }
}
