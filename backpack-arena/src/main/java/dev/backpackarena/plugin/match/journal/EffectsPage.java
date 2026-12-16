package dev.backpackarena.plugin.match.journal;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatResult;
import dev.backpackarena.core.combat.CombatText;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.jetbrains.annotations.NotNull;

/** Что стороны наложили на врага и получили сами, и сколько поглотили их щиты. */
final class EffectsPage {

    private static final String NOTHING = "—";
    private static final String OTHER_STATUS = "другое";
    private static final Map<Character, String> STATUS_NAMES = Map.ofEntries(
            Map.entry('♨', "Ожог"), Map.entry('☠', "Яд"), Map.entry('❄', "Холод"), Map.entry('✪', "Оглушение, с"),
            Map.entry('⛨', "Броня"), Map.entry('✹', "Шипы"), Map.entry('»', "Ускорение"), Map.entry('▲', "Усиление"),
            Map.entry('♥', "Вампиризм"), Map.entry('◈', "Мана"));

    private EffectsPage() {
    }

    @NotNull
    static Component of(@NotNull CombatResult result, int me) {
        return Component.text()
                .append(Component.text("Эффекты\n", JournalInk.HEAD).decorate(TextDecoration.BOLD))
                .append(side(result, me, true))
                .append(side(result, 1 - me, false))
                .build();
    }

    private static Component side(CombatResult result, int side, boolean mine) {
        Map<String, Double> onEnemy = new LinkedHashMap<>();
        Map<String, Double> onSelf = new LinkedHashMap<>();
        double blocked = 0;
        int blocks = 0;
        for (CombatEvent event : result.events()) {
            if (event.side() != side) continue;

            switch (event.type()) {
                case STATUS -> onEnemy.merge(statusName(event.note()), event.amount(), Double::sum);
                case BUFF -> onSelf.merge(statusName(event.note()), event.amount(), Double::sum);
                case BLOCK -> {
                    blocked += event.amount();
                    blocks++;
                }
                default -> {
                }
            }
        }

        TextColor color = JournalInk.side(mine);
        String shields = blocks == 0 ? NOTHING : blocks + " раз, " + JournalInk.rounded(blocked) + " урона";
        return Component.text()
                .append(Component.text("\n" + (mine ? "Вы" : "Соперник") + "\n", color).decorate(TextDecoration.BOLD))
                .append(Component.text(mine ? "на врага: " : "на вас: ", JournalInk.DIM))
                .append(Component.text(list(onEnemy) + "\n", JournalInk.INK))
                .append(Component.text("себе: ", JournalInk.DIM))
                .append(Component.text(list(onSelf) + "\n", JournalInk.INK))
                .append(Component.text("щиты: ", JournalInk.DIM))
                .append(Component.text(shields + "\n", JournalInk.INK))
                .build();
    }

    /** Имя статуса по значку в пометке события («+2♨» → «Ожог»). */
    private static String statusName(String note) {
        for (int i = 0; i < note.length(); i++) {
            String name = STATUS_NAMES.get(note.charAt(i));
            if (name != null) return name;
        }
        return OTHER_STATUS;
    }

    /** «Ожог 6, Яд 3». */
    private static String list(Map<String, Double> amounts) {
        if (amounts.isEmpty()) return NOTHING;

        List<String> parts = new ArrayList<>();
        amounts.forEach((name, amount) -> parts.add(name + " " + CombatText.fmt(amount)));
        return String.join(", ", parts);
    }
}
