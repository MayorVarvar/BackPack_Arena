package dev.backpackarena.plugin.match;

import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.gui.BackpackMenu;
import dev.backpackarena.plugin.gui.Controls;
import dev.backpackarena.plugin.gui.GiftChoiceMenu;
import dev.backpackarena.plugin.gui.Menu;
import dev.backpackarena.plugin.gui.TacticsMenu;
import dev.backpackarena.plugin.gui.RelicMenu;
import dev.backpackarena.plugin.gui.RelicScreenMenu;
import dev.backpackarena.plugin.gui.ShopMenu;
import dev.backpackarena.plugin.gui.ShopScreenMenu;
import dev.backpackarena.plugin.gui.UniqueMenu;
import dev.backpackarena.plugin.session.PlayerSession;
import dev.backpackarena.plugin.session.SessionManager;
import dev.backpackarena.plugin.tutorial.TutorialService;
import java.util.Objects;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * Меню матча. Они перерисовывают инвентарь кнопками ({@link Controls#render}), поэтому открываются
 * на следующем тике и только если сессия та же, матч идёт и бой не начался.
 */
public final class MatchMenus {

    /** Экран боя: арена загружается клиентом около секунды. */
    private static final long SCENE_LOAD_TICKS = 20L;

    private final BackpackArenaPlugin plugin;
    private final SessionManager sessions;

    MatchMenus(@NotNull BackpackArenaPlugin plugin, @NotNull SessionManager sessions) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
    }

    /** Магазин или обязательный выбор (дар, реликвия, уникальный предмет), если он не сделан. */
    public void openShop(@NotNull Player player) {
        PlayerSession session = sessions.get(player);
        if (session == null || session.inBattle()) return;

        later(player, session, () -> pendingChoiceOrShop(player, session).open());
    }

    public void plan(Player player, int page) {
        PlayerSession session = sessions.get(player);
        if (session == null || session.inBattle() || session.ready()) return;
        later(player, session, () -> {
            if (choicePending(session)) {
                pendingChoiceOrShop(player, session).open();
                return;
            }
            session.stashHand();
            new TacticsMenu(plugin, player, session, page).open();
        });
    }

    public void openBackpack(@NotNull Player player) {
        PlayerSession session = sessions.get(player);
        if (session == null || session.inBattle()) return;

        if (choicePending(session)) {
            openShop(player);
            return;
        }
        later(player, session, () -> {
            new BackpackMenu(plugin, player, session).open();
            plugin.tutorial().on(player, TutorialService.Trigger.BACKPACK_OPENED);
        });
    }

    /** Первое меню матча; на экране боя — когда клиент загрузит арену. */
    void openFirst(@NotNull Player player) {
        PlayerSession session = sessions.get(player);
        long delay = session != null && session.scene() != null ? SCENE_LOAD_TICKS : 0L;
        Bukkit.getScheduler().runTaskLater(plugin, () -> openShop(player), delay);
    }

    /** Выполняет {@code action} на следующем тике, если сессия ещё та же, матч идёт и бой не начался. */
    void later(@NotNull Player player, @NotNull PlayerSession session, @NotNull Runnable action) {
        Objects.requireNonNull(action, "action");
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (stillPreparing(player, session)) action.run();
        });
    }

    /** Перерисовывает открытое меню матча или, если меню нет, кнопки в инвентаре. */
    void refresh(@NotNull Player player, @NotNull PlayerSession session) {
        if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu menu) {
            menu.render();
        } else {
            Controls.render(player, session);
        }
    }

    /** Обязательный выбор (дар, реликвия или уникальный предмет) ещё не сделан. */
    static boolean choicePending(@NotNull PlayerSession session) {
        return session.run().decisions().pending() != null || !session.run().giftChoices().isEmpty()
                || !session.relicChoices().isEmpty()
                || !session.run().uniqueChoices().isEmpty();
    }

    private Menu pendingChoiceOrShop(Player player, PlayerSession session) {
        if (session.run().decisions().pending() != null) return new TacticsMenu(plugin, player, session, 0);
        if (!session.run().giftChoices().isEmpty()) return new GiftChoiceMenu(plugin, player, session);
        if (!session.relicChoices().isEmpty()) {
            return RelicScreenMenu.available(player) ? new RelicScreenMenu(plugin, player, session)
                    : new RelicMenu(plugin, player, session);
        }
        if (!session.run().uniqueChoices().isEmpty()) return new UniqueMenu(plugin, player, session);

        return ShopScreenMenu.available(player) ? new ShopScreenMenu(plugin, player, session)
                : new ShopMenu(plugin, player, session);
    }

    private boolean stillPreparing(Player player, PlayerSession session) {
        return player.isOnline()
                && sessions.get(player) == session
                && !session.match().ended()
                && !session.inBattle();
    }
}
