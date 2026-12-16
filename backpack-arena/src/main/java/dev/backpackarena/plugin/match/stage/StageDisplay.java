package dev.backpackarena.plugin.match.stage;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.FighterState;
import java.util.Optional;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Как сцена показывает стороны: подписи над героями общей сцены ({@link SharedLabels}) или панели
 * личного экрана с камерой ({@link PersonalHud}).
 */
interface StageDisplay {

    /** Герой стороны появился на сцене или сменился. */
    void heroChanged(int side, @NotNull SideState state);

    void health(int side, @NotNull SideState state, double hp, double armor);

    /** Статус стороны между боями изменился. */
    void status(int side, @NotNull SideState state);

    /** Выносливость, мана, баффы и дебаффы бойца; null — бой не идёт. */
    void fighter(int side, @Nullable FighterState fighter);

    /** Событие боя в журнале стороны; приходят только события, которые идут отдельной строкой. */
    void log(int side, @NotNull SideState state, @NotNull CombatEvent event);

    /** Начало боя: здоровье полное, журнал чистый. */
    void battleStart(int side, @NotNull SideState state);

    void introCamera();

    void resetCamera();

    /** Камера, на которую переключается игрок; у общей сцены её нет. */
    @NotNull
    Optional<Entity> camera();
}
