package dev.backpackarena.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.bot.BotFactory;
import dev.backpackarena.core.combat.CombatResult;
import dev.backpackarena.core.combat.CombatSimulator;
import dev.backpackarena.core.combat.FighterSpec;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.Rarity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Баланс героев: боты одинаково проходят магазин разными героями, затем сражаются
 * на ранней, средней и поздней стадии. Отчёт печатается в вывод теста (build/test-results),
 * а тест падает, если какой-то герой выигрывает меньше 40% или больше 60% боёв.
 */
class BalanceTest {

    private static final int[] ROUNDS = {3, 6, 9};
    private static final int SEEDS = 60;

    private final GameContent content = TestContent.get();

    @Test
    void heroesWinBetween40And60Percent() {
        List<HeroDef> heroes = new ArrayList<>(content.heroes().values());
        int n = heroes.size();
        double[][] wins = new double[n][n];
        int[][] games = new int[n][n];
        double duration = 0;
        int fights = 0;
        for (int round : ROUNDS) {
            for (int s = 0; s < SEEDS; s++) {
                for (int a = 0; a < n; a++) {
                    for (int b = 0; b < n; b++) {
                        if (a == b) continue;
                        long seed = 1000L * round + s * 31L + a * 7L + b;
                        FighterSpec fa = FighterSpec.of(BotFactory.create(content, round, seed, heroes.get(a)));
                        FighterSpec fb = FighterSpec.of(BotFactory.create(content, round, seed ^ 0x9E37, heroes.get(b)));
                        CombatResult r = CombatSimulator.simulate(fa, fb, content.combat(), seed);
                        games[a][b]++;
                        wins[a][b] += r.isDraw() ? 0.5 : r.winner() == 0 ? 1 : 0;
                        duration += r.duration();
                        fights++;
                    }
                }
            }
        }
        StringBuilder report = new StringBuilder("\n=== Баланс героев (боты, раунды 3/6/9) ===\n");
        List<String> outside = new ArrayList<>();
        for (int a = 0; a < n; a++) {
            double total = 0;
            int count = 0;
            StringBuilder row = new StringBuilder();
            for (int b = 0; b < n; b++) {
                if (a == b) {
                    row.append(String.format(Locale.ROOT, "%10s", "—"));
                    continue;
                }
                // a атакует первым в половине боёв, во второй половине — b; учитываем обе
                double w = (wins[a][b] + (games[b][a] - wins[b][a])) / (games[a][b] + games[b][a]);
                row.append(String.format(Locale.ROOT, "%9.0f%%", w * 100));
                total += w;
                count++;
            }
            double rate = total / count;
            report.append(String.format(Locale.ROOT, "%-10s %5.1f%% |%s%n", heroes.get(a).name(), rate * 100, row));
            if (rate < 0.40 || rate > 0.60) {
                outside.add(heroes.get(a).name() + " " + Math.round(rate * 100) + "%");
            }
        }
        report.append(String.format(Locale.ROOT, "Средняя длительность боя: %.1f с%n", duration / fights));
        report.append(itemReport());
        System.out.println(report);
        assertTrue(outside.isEmpty(), "Герои вне 40–60%: " + outside + report);
    }

    /** DPS за золото по редкостям и выбросы среди оружия. */
    private String itemReport() {
        StringBuilder sb = new StringBuilder("--- Оружие: DPS / золото ---\n");
        Map<Rarity, List<ItemDef>> byRarity = new EnumMap<>(Rarity.class);
        for (ItemDef d : content.allItems()) {
            if (d.weapon() != null) {
                byRarity.computeIfAbsent(d.rarity(), r -> new ArrayList<>()).add(d);
            }
        }
        byRarity.forEach((rarity, list) -> {
            list.sort(Comparator.comparingDouble((ItemDef d) -> d.weapon().dps() / d.price()).reversed());
            for (ItemDef d : list) {
                sb.append(String.format(Locale.ROOT, "%-11s %-22s цена %2d  DPS %5.2f  DPS/зол %.2f%n",
                        rarity, d.name(), d.price(), d.weapon().dps(), d.weapon().dps() / d.price()));
            }
        });
        return sb.toString();
    }
}
