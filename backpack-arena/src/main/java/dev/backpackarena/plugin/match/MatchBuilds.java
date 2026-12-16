package dev.backpackarena.plugin.match;

import dev.backpackarena.core.build.SavedBuild;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.gui.BuildsMenu;
import dev.backpackarena.plugin.gui.Msg;
import dev.backpackarena.plugin.session.PlayerSession;
import dev.backpackarena.plugin.session.SessionManager;
import java.util.Objects;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** Сборки в матче: сохранить рюкзак и разложить рюкзак по сохранённой сборке. */
public final class MatchBuilds {

    private final BackpackArenaPlugin plugin;
    private final SessionManager sessions;
    private final MatchMenus menus;

    MatchBuilds(@NotNull BackpackArenaPlugin plugin, @NotNull SessionManager sessions, @NotNull MatchMenus menus) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.menus = Objects.requireNonNull(menus, "menus");
    }

    /** Сохраняет рюкзак как сборку «Герой · раунд N» и обновляет меню сборок. */
    public void save(@NotNull Player player, @NotNull PlayerSession session) {
        RunState run = session.run();
        if (run.grid().items().isEmpty()) {
            Msg.bar(player, "Рюкзак пуст — сохранять нечего", NamedTextColor.RED);
            return;
        }

        String name = run.hero().name() + " · раунд " + run.round();
        SavedBuild build = SavedBuild.of(run, name, System.currentTimeMillis());
        int max = BuildsMenu.max(plugin);
        plugin.database().saveBuild(player.getUniqueId(), build, max, saved -> {
            if (saved == null) {
                Msg.bad(player, "Сохранено уже " + max + " сборок — удалите старую (Shift+ПКМ по ней).");
                return;
            }

            Msg.good(player, "Сборка сохранена: " + saved.name() + " (предметов " + saved.items().size() + ").");
            if (player.isOnline() && sessions.get(player) == session && !session.inBattle()) {
                BuildsMenu.open(plugin, player, session);
            }
        });
    }

    /** Ставит купленные предметы на места из сборки; остальное — куда поместится или в хранилище. */
    public void apply(@NotNull Player player, @NotNull PlayerSession session, @NotNull SavedBuild build) {
        if (session.inBattle()) return;

        session.stashHand();
        int placed = build.applyTo(session.run());
        int total = build.bags().size() + build.items().size();
        Msg.good(player, "Разложено по сборке «" + build.name() + "»: на своих местах " + placed + " из " + total
                + ". Остальное — куда поместилось или в хранилище.");
        menus.openBackpack(player);
    }
}
