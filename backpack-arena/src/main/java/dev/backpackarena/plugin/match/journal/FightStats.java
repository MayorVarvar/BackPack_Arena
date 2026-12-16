package dev.backpackarena.plugin.match.journal;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatResult;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/**
 * Итоги боя одной стороны по журналу боя — для «Итогов раунда» и книги журнала.
 * Урон — удары, Ожог/Яд и урон эффектов, шипы и отражение; защита — щиты и броня.
 */
public record FightStats(double dealt, double maxHit, int hits, int crits, int misses, int noStamina,
                         double blocked, double absorbed, double healed, double dot, double thorns,
                         int statuses, int abilities) {

    @NotNull
    public static FightStats of(@NotNull CombatResult result, int side) {
        Objects.requireNonNull(result, "result");
        Tally tally = new Tally(side);
        result.events().forEach(tally::add);
        return tally.stats();
    }

    /** Урон, который не дошёл до здоровья: щиты и броня. */
    public double defended() {
        return blocked + absorbed;
    }

    /** Строки подсказки: урон, удары, эффекты, защита. */
    @NotNull
    public String[] lines() {
        return new String[]{
                "Урон " + rounded(dealt) + " · самый сильный удар " + rounded(maxHit),
                "Попаданий " + hits + " · критов " + crits + " · промахов " + misses,
                "Ожог, яд, эффекты: " + rounded(dot) + " · шипы и отражение: " + rounded(thorns),
                "Щиты: " + rounded(blocked) + " · в броню: " + rounded(absorbed) + " · лечение: " + rounded(healed),
                "Без выносливости: " + noStamina + " · эффектов наложено: " + statuses
                        + " · способность: " + abilities};
    }

    private static String rounded(double value) {
        return String.valueOf(Math.round(value));
    }

    /** Счётчики стороны, пока журнал читается событие за событием. */
    private static final class Tally {

        private final int side;
        private double dealt;
        private double maxHit;
        private int hits;
        private int crits;
        private int misses;
        private int noStamina;
        private double blocked;
        private double absorbed;
        private double healed;
        private double dot;
        private double thorns;
        private int statuses;
        private int abilities;

        private Tally(int side) {
            this.side = side;
        }

        private void add(CombatEvent event) {
            // урон по этой стороне, ушедший в её броню
            if (event.target() == side && event.side() != side && event.dealsDamage()) absorbed += event.absorbed();
            if (event.side() != side) return;

            double amount = event.amount();
            switch (event.type()) {
                case HIT, CRIT -> hit(event);
                case DOT -> {
                    dealt += amount;
                    dot += amount;
                }
                case THORNS -> {
                    dealt += amount;
                    thorns += amount;
                }
                case MISS -> misses++;
                case NO_STAMINA -> noStamina++;
                case BLOCK -> blocked += amount;
                case HEAL -> healed += amount;
                case STATUS -> statuses++;
                case ABILITY -> abilities++;
                default -> {
                }
            }
        }

        private void hit(CombatEvent event) {
            dealt += event.amount();
            maxHit = Math.max(maxHit, event.amount());
            hits++;
            if (event.type() == CombatEvent.Type.CRIT) crits++;
        }

        private FightStats stats() {
            return new FightStats(dealt, maxHit, hits, crits, misses, noStamina, blocked, absorbed, healed, dot,
                    thorns, statuses, abilities);
        }
    }
}
