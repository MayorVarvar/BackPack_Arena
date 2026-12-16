package dev.backpackarena.core.combat.engine;

import dev.backpackarena.core.combat.CombatConfig;
import org.jetbrains.annotations.NotNull;

/** Статусы бойца, которые копятся стаками. */
enum Status {
    THORNS,
    BURN,
    POISON,
    CHILL,
    STUN,
    HASTE,
    EMPOWER,
    LIFESTEAL;

    /** Больше этого не накопить; оглушение считается в секундах. */
    double cap(@NotNull CombatConfig config) {
        return switch (this) {
            case THORNS -> config.thornsCap();
            case BURN -> config.burnCap();
            case POISON -> config.poisonCap();
            case CHILL -> config.chillCap();
            case STUN -> config.stunCap() * config.stunSeconds();
            case HASTE -> config.hasteCap();
            case EMPOWER -> config.empowerCap();
            case LIFESTEAL -> config.lifestealCap();
        };
    }
}
