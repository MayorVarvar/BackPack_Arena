package dev.backpackarena.core.combat.engine;

/** Перезарядка: копит время и срабатывает раз в период; остаток переходит на следующий период. */
final class Cooldown {

    private double elapsed;

    /** Прибавляет время; true — период прошёл. */
    boolean advance(double seconds, double period) {
        elapsed += seconds;
        if (elapsed < period) return false;

        elapsed -= period;
        return true;
    }
}
