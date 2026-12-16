package dev.backpackarena.results;

import java.util.List;

/** Снимок завершённого раунда. Передаётся вместе с заголовком того же окна. */
public record RoundSummary(int round, String outcome, Side mine, Side enemy, int coins, int lives,
                           Integer trophies, String next, List<String> crafted, Fishing fishing) {
    public record Fishing(String icon, String label, int chance) {}

    public static final String MARKER = "backpackarena:results/1 ";

    public record Side(String portrait, String hero, String player, long damage, long block, long healing,
                       List<String> sources) {}
}
