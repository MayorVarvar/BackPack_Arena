package dev.backpackarena.plugin.match.journal;

import com.google.gson.Gson;
import dev.backpackarena.core.combat.CombatResult;
import dev.backpackarena.core.combat.CombatText;
import dev.backpackarena.results.JournalOverview;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.jetbrains.annotations.NotNull;

/** Одна сводка для экрана мода и первой страницы обычной книги. */
final class SummaryPage {
    private static final Gson JSON = new Gson();
    private SummaryPage() {}

    static Component of(@NotNull CombatJournal.Fight fight) {
        CombatResult result = fight.result();
        int me = fight.side(), foe = fight.enemySide();
        FightStats mine = FightStats.of(result, me), theirs = FightStats.of(result, foe);
        String outcome = result.isDraw() ? "Ничья" : result.winner() == me ? "Победа" : "Поражение";
        JournalOverview overview = new JournalOverview(fight.round(), outcome, CombatText.fmt(result.duration()) + " с",
                result.names()[me], result.names()[foe], List.of(
                new JournalOverview.Row("Здоровье", health(result, me), health(result, foe), "Здоровье в конце раунда"),
                row("Урон", mine.dealt(), theirs.dealt(), "Удары, Ожог и Яд, шипы и отражение"),
                row("Защита", mine.defended(), theirs.defended(), "Щиты: " + pair(mine.blocked(), theirs.blocked())
                        + "\nВ броню: " + pair(mine.absorbed(), theirs.absorbed())),
                row("Лечение", mine.healed(), theirs.healed(), "Предметы, дары и вампиризм"),
                row("Ожог, яд", mine.dot(), theirs.dot(), "Урон Ожога, Яда и эффектов по таймеру"),
                row("Удары", mine.hits(), theirs.hits(), "Криты: " + pair(mine.crits(), theirs.crits())),
                row("Промахи", mine.misses(), theirs.misses(), "Без выносливости: " + pair(mine.noStamina(), theirs.noStamina()))));
        var book = Component.text()
                .append(Component.text("ЖУРНАЛ БОЯ\n", JournalInk.HEAD).decorate(TextDecoration.BOLD)
                        .insertion(JournalOverview.MARKER + JSON.toJson(overview)))
                .append(Component.text("Раунд " + fight.round() + " · ", JournalInk.DIM))
                .append(Component.text(outcome.toLowerCase(java.util.Locale.ROOT) + "\n",
                        result.isDraw() ? NamedTextColor.GOLD : JournalInk.side(result.winner() == me)))
                .append(Component.text(overview.mine() + " ❤" + health(result, me) + "\n", JournalInk.ME))
                .append(Component.text(overview.enemy() + " ❤" + health(result, foe) + "\n", JournalInk.FOE))
                .append(Component.text(overview.duration() + " · вы / соперник\n\n", JournalInk.DIM));
        for (var stat : overview.rows().subList(1, overview.rows().size())) {
            book.append(Component.text(stat.label() + ": ", JournalInk.INK)
                    .append(Component.text(stat.mine(), JournalInk.ME))
                    .append(Component.text(" / ", JournalInk.DIM))
                    .append(Component.text(stat.enemy() + "\n", JournalInk.FOE))
                    .hoverEvent(JournalInk.hint(stat.hint())));
        }
        return book.build();
    }

    private static String health(CombatResult result, int side) {
        return CombatText.fmt(result.finalHp()[side]) + "/" + CombatText.fmt(result.maxHp()[side]);
    }

    private static JournalOverview.Row row(String label, double mine, double theirs, String hint) {
        return new JournalOverview.Row(label, JournalInk.rounded(mine), JournalInk.rounded(theirs), hint);
    }

    private static String pair(double mine, double theirs) {
        return JournalInk.rounded(mine) + " / " + JournalInk.rounded(theirs);
    }
}
