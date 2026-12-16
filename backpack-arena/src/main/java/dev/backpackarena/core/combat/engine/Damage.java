package dev.backpackarena.core.combat.engine;

/** Урон по цели: всего, сколько из него ушло в броню и сколько отразила «Железная стойка». */
record Damage(double dealt, double absorbed, double reflected) {

    static final Damage NONE = new Damage(0, 0, 0);
}
