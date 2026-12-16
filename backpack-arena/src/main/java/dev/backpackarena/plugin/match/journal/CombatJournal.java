package dev.backpackarena.plugin.match.journal;

import dev.backpackarena.core.combat.CombatResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * Журнал боя — книга: итоги обеих сторон, урон по источникам, наложенные эффекты и ход боя.
 * Строки хода боя короткие («12,3 ⚔ Меч 12 ⛨4 +2♨»); наведите курсор — полная фраза события и
 * здоровье, броня и статусы обеих сторон сразу после него.
 */
public final class CombatJournal {

    private static final String OPEN_COMMAND = "/ba journal";
    private static final int MAX_PAGES = 100;
    private static final Component TITLE = Component.text("Журнал боя");
    private static final Component AUTHOR = Component.text("Арена");

    /** Последний бой игрока: результат, его сторона, номер раунда. */
    public record Fight(@NotNull CombatResult result, int side, int round) {
        public Fight {
            Objects.requireNonNull(result, "result");
        }

        int enemySide() {
            return 1 - side;
        }
    }

    private CombatJournal() {
    }

    public static void open(@NotNull Player player, @NotNull Fight fight) {
        Objects.requireNonNull(player, "player");
        player.openBook(book(fight));
    }

    /** Строка в чат после боя: «[Журнал боя]» открывает книгу. */
    public static void offer(@NotNull Player player) {
        Objects.requireNonNull(player, "player");
        player.sendMessage(Component.text("» ", NamedTextColor.GOLD)
                .append(Component.text("[Журнал боя]", NamedTextColor.AQUA, TextDecoration.UNDERLINED)
                        .clickEvent(ClickEvent.runCommand(OPEN_COMMAND))
                        .hoverEvent(JournalInk.hint("Все удары, блоки и эффекты по секундам,\nурон по источникам")))
                .append(Component.text(" — кто, чем и сколько", NamedTextColor.GRAY)));
    }

    @NotNull
    public static Book book(@NotNull Fight fight) {
        Objects.requireNonNull(fight, "fight");
        CombatResult result = fight.result();
        List<Component> pages = new ArrayList<>();
        pages.add(SummaryPage.of(fight));
        pages.add(DamageSourcesPage.of(result, fight.side(), "Ваш урон", JournalInk.ME));
        pages.add(DamageSourcesPage.of(result, fight.enemySide(), "Урон соперника", JournalInk.FOE));
        pages.add(EffectsPage.of(result, fight.side()));
        pages.addAll(TimelinePages.of(result, fight.side(), MAX_PAGES - pages.size()));
        return Book.book(TITLE, AUTHOR, pages);
    }
}
