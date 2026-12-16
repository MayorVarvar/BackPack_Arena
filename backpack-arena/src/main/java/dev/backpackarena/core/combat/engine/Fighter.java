package dev.backpackarena.core.combat.engine;

import dev.backpackarena.core.combat.CombatConfig;
import dev.backpackarena.core.combat.FighterSpec;
import dev.backpackarena.core.combat.FighterState;
import dev.backpackarena.core.model.AbilityDef;
import dev.backpackarena.core.model.EffectDef.Action;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** Сторона боя: здоровье, броня, выносливость, мана и стаки статусов — всё, что меняется по ходу боя. */
final class Fighter {

    private static final double NOT_REFLECTING = -1;

    private final int side;
    private final FighterSpec spec;
    private final CombatConfig config;
    private final FighterStats stats;
    private final Arsenal arsenal;
    private final Map<Status, Double> statuses = new EnumMap<>(Status.class);
    /** Что дали эффекты начала боя — для сводной строки START. */
    private final Map<Action, Double> startGains = new EnumMap<>(Action.class);
    private final Cooldown abilityCooldown = new Cooldown();
    private double health;
    private double armor;
    private double stamina;
    private double mana;
    /** Стихия мага: огонь (удары дают Ожог) или лёд (Холод). */
    private boolean fire = true;
    private double reflectUntil = NOT_REFLECTING;

    Fighter(int side, @NotNull FighterSpec spec, @NotNull CombatConfig config) {
        this.side = side;
        this.spec = Objects.requireNonNull(spec, "spec");
        this.config = Objects.requireNonNull(config, "config");
        this.stats = FighterStats.of(spec);
        this.arsenal = new Arsenal(spec);
        this.health = stats.maxHealth();
        this.armor = stats.startArmor();
        this.stamina = stats.maxStamina();
        for (Status status : Status.values()) {
            statuses.put(status, 0.0);
        }
        addStatus(Status.LIFESTEAL, stats.lifesteal());
        addStatus(Status.THORNS, stats.thorns());
    }

    int side() {
        return side;
    }

    @NotNull
    String name() {
        return spec.name();
    }

    @NotNull
    FighterSpec spec() {
        return spec;
    }

    @NotNull
    AbilityDef ability() {
        return spec.hero().ability();
    }

    @NotNull
    FighterStats stats() {
        return stats;
    }

    @NotNull
    Arsenal arsenal() {
        return arsenal;
    }

    boolean alive() {
        return health > 0;
    }

    /** Здоровье для итога боя: не меньше нуля. */
    double remainingHealth() {
        return Math.max(0, health);
    }

    double healthShare() {
        return health / stats.maxHealth();
    }

    double stamina() {
        return stamina;
    }

    double mana() {
        return mana;
    }

    double status(@NotNull Status status) {
        return statuses.get(status);
    }

    /** Добавляет стаки с учётом лимита; возвращает, насколько значение изменилось на самом деле. */
    double addStatus(@NotNull Status status, double amount) {
        double before = statuses.get(status);
        double after = Math.max(0, Math.min(status.cap(config), before + amount));
        statuses.put(status, after);
        return after - before;
    }

    boolean stunned() {
        return status(Status.STUN) > 0;
    }

    /** Оглушение проходит со временем: боец пропускает ход. */
    void sitOutStun(double seconds) {
        statuses.put(Status.STUN, Math.max(0, status(Status.STUN) - seconds));
    }

    /** Множитель скорости таймеров и атак: Ускорение разгоняет, Холод замедляет. */
    double speed() {
        double speed = 1 + status(Status.HASTE) * config.hasteSpeed() - status(Status.CHILL) * config.chillSlow();
        return Math.max(config.minSpeed(), Math.min(config.maxSpeed(), speed));
    }

    void regenerate(double seconds) {
        stamina = Math.min(stats.maxStamina(), stamina + stats.staminaRegen() * seconds);
        mana = Math.min(stats.maxMana(), mana + stats.manaRegen() * seconds);
    }

    /** Урон мимо брони: яд, шипы, усталость, отражение. */
    void loseHealth(double amount) {
        health -= amount;
    }

    /** Урон через броню; возвращает, сколько из него броня поглотила. */
    double takeHit(double amount) {
        double absorbed = Math.min(armor, amount);
        armor -= absorbed;
        health -= amount - absorbed;
        return absorbed;
    }

    /** Лечит не выше максимума; возвращает, сколько здоровья прибавилось. */
    double heal(double amount) {
        double before = health;
        health = Math.min(stats.maxHealth(), health + amount);
        return Math.max(0, health - before);
    }

    /** Добавляет броню до общего лимита; возвращает прибавку. */
    double gainArmor(double amount) {
        double before = armor;
        armor = Math.min(config.armorCap(), armor + amount);
        return armor - before;
    }

    boolean hasStamina(double cost) {
        return stamina + 1e-9 >= cost;
    }

    void spendStamina(double cost) {
        stamina = Math.max(0, stamina - cost);
    }

    /** Восстанавливает выносливость до запаса героя; возвращает прибавку. */
    double restoreStamina(double amount) {
        double before = stamina;
        stamina = Math.min(stats.maxStamina(), stamina + amount);
        return stamina - before;
    }

    boolean hasMana(double cost) {
        return mana >= cost;
    }

    void spendMana(double cost) {
        mana -= cost;
    }

    /** Восстанавливает ману до запаса героя; возвращает прибавку. */
    double restoreMana(double amount) {
        double before = mana;
        mana = Math.min(stats.maxMana(), mana + amount);
        return mana - before;
    }

    /** Прибавляет время к перезарядке способности; true — пора её применить. */
    boolean abilityReady(double seconds) {
        return abilityCooldown.advance(seconds, ability().cooldown());
    }

    boolean fire() {
        return fire;
    }

    void switchElement() {
        fire = !fire;
    }

    /** «Железная стойка»: до этого времени поглощённый бронёй урон отражается в атакующего. */
    void reflectUntil(double time) {
        reflectUntil = time;
    }

    boolean reflects(double now) {
        return now <= reflectUntil;
    }

    void noteStartGain(@NotNull Action action, double amount) {
        startGains.merge(action, amount, Double::sum);
    }

    @NotNull
    Map<Action, Double> startGains() {
        return Collections.unmodifiableMap(startGains);
    }

    @NotNull
    FighterState state() {
        return new FighterState(remainingHealth(), stats.maxHealth(), armor, stamina, stats.maxStamina(), mana,
                stats.maxMana(), status(Status.THORNS), status(Status.BURN), status(Status.POISON),
                status(Status.CHILL), status(Status.STUN), status(Status.HASTE), status(Status.EMPOWER),
                status(Status.LIFESTEAL));
    }
}
