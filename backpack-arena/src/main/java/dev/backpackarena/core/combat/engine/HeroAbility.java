package dev.backpackarena.core.combat.engine;

import org.jetbrains.annotations.NotNull;

/** Способность героя: срабатывает сама, по своей перезарядке (heroes.yml: ability.cooldown). */
interface HeroAbility {

    void cast(@NotNull Fighter owner);
}
