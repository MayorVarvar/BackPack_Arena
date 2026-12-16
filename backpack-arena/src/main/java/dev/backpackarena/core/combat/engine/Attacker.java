package dev.backpackarena.core.combat.engine;

import dev.backpackarena.core.model.EffectDef;
import dev.backpackarena.core.model.WeaponStats;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** Оружие или питомец бойца: бьёт по своей перезарядке. Пчёлы роя живут недолго — до {@code expiresAt}. */
final class Attacker {

    private static final double NEVER = Double.MAX_VALUE;

    private final int itemIndex;
    private final String name;
    private final WeaponStats weapon;
    private final double expiresAt;
    private final List<EffectDef> onHit = new ArrayList<>();
    private final List<EffectDef> onCrit = new ArrayList<>();
    private final Cooldown cooldown = new Cooldown();

    private Attacker(int itemIndex, String name, WeaponStats weapon, double expiresAt) {
        this.itemIndex = itemIndex;
        this.name = Objects.requireNonNull(name, "name");
        this.weapon = Objects.requireNonNull(weapon, "weapon");
        this.expiresAt = expiresAt;
    }

    @NotNull
    static Attacker permanent(int itemIndex, @NotNull String name, @NotNull WeaponStats weapon) {
        return new Attacker(itemIndex, name, weapon, NEVER);
    }

    @NotNull
    static Attacker temporary(@NotNull String name, @NotNull WeaponStats weapon, double expiresAt) {
        return new Attacker(-1, name, weapon, expiresAt);
    }

    int itemIndex() { return itemIndex; }

    @NotNull
    String name() {
        return name;
    }

    @NotNull
    WeaponStats weapon() {
        return weapon;
    }

    @NotNull
    List<EffectDef> onHit() {
        return Collections.unmodifiableList(onHit);
    }

    @NotNull
    List<EffectDef> onCrit() {
        return Collections.unmodifiableList(onCrit);
    }

    void addOnHit(@NotNull EffectDef effect) {
        onHit.add(Objects.requireNonNull(effect, "effect"));
    }

    void addOnCrit(@NotNull EffectDef effect) {
        onCrit.add(Objects.requireNonNull(effect, "effect"));
    }

    boolean expired(double now) {
        return now >= expiresAt;
    }

    /** Прибавляет время к перезарядке; true — пора бить. */
    boolean ready(double seconds) {
        return cooldown.advance(seconds, weapon.cooldown());
    }
}
