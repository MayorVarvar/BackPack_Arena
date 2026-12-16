package dev.backpackarena.core.combat;

/**
 * Состояние бойца сразу после события боя: здоровье, броня, выносливость, мана и стаки статусов.
 * По нему экран боя рисует полосы и панель баффов и дебаффов каждой стороны.
 */
public record FighterState(double hp, double maxHp, double armor, double stamina, double maxStamina,
                           double mana, double maxMana, double thorns, double burn, double poison, double chill,
                           double stun, double haste, double empower, double lifesteal) {

    public static final FighterState EMPTY = new FighterState(0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    /** Есть ли у бойца хоть один бафф (шипы, ускорение, усиление, вампиризм). */
    public boolean hasBuffs() {
        return thorns > 0 || haste > 0 || empower > 0 || lifesteal > 0;
    }

    /** Есть ли хоть один дебафф (ожог, яд, холод, оглушение). */
    public boolean hasDebuffs() {
        return burn > 0 || poison > 0 || chill > 0 || stun > 0;
    }
}
