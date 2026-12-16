package dev.backpackarena.plugin.match.journal;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatResult;
import dev.backpackarena.core.combat.FighterState;
import dev.backpackarena.core.model.AbilityDef;
import dev.backpackarena.core.model.HeroDef;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Разбивка того же урона, который суммирует FightStats. Доли общего статуса пропорциональны стакам. */
public final class RoundDamage {
    private RoundDamage() {}

    public static List<String> lines(CombatResult fight, int side, HeroDef hero) {
        Map<String, Double> total = new LinkedHashMap<>();
        Pool burn = new Pool(), poison = new Pool(), thorns = new Pool();
        String ability = hero.ability().name();
        for (CombatEvent e : fight.events()) {
            FighterState enemy = e.state(1 - side);
            String source = e.source();
            if (source.equals("Пчела") && hero.ability().type() == AbilityDef.Type.SWARM
                    || source.equals("Стрела") && hero.ability().type() == AbilityDef.Type.VOLLEY
                    || e.type() == CombatEvent.Type.THORNS && source.equals("Отражение")) source = ability;
            boolean mine = e.side() == side;
            if (mine && e.dealsDamage() && e.amount() > 0) {
                Pool pool = switch (e.source()) {
                    case "Ожог" -> burn;
                    case "Яд" -> poison;
                    case "Шипы" -> thorns;
                    default -> null;
                };
                if (pool == null || !pool.distribute(e.amount(), total)) total.merge(source, e.amount(), Double::sum);
            }
            // Снимки записаны после события, в том числе после спада Ожога.
            burn.update(enemy.burn(), mine ? source : "Ожог");
            poison.update(enemy.poison(), mine ? source : "Яд");
            thorns.update(e.state(side).thorns(), mine && e.type() == CombatEvent.Type.BUFF ? source : "Шипы");
        }
        Double heroDamage = total.remove(ability);
        List<String> lines = new ArrayList<>();
        total.entrySet().stream().sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .forEach(e -> lines.add(e.getKey() + " · " + Math.round(e.getValue())));
        if (heroDamage != null) lines.add("Эффект героя · " + ability + " · " + Math.round(heroDamage));
        return lines.isEmpty() ? List.of("Урона не было") : lines;
    }

    private static final class Pool {
        private final Map<String, Double> shares = new LinkedHashMap<>();
        private double stacks;

        void update(double current, String source) {
            if (current == stacks) return;
            if (current == 0) shares.clear();
            else if (current < stacks) shares.replaceAll((key, value) -> value * current / stacks);
            else shares.merge(source, current - stacks, Double::sum);
            stacks = current;
        }

        boolean distribute(double damage, Map<String, Double> total) {
            if (stacks <= 0) return false;
            shares.forEach((source, amount) -> total.merge(source, damage * amount / stacks, Double::sum));
            return true;
        }
    }
}
