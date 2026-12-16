package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.List;
import java.util.Objects;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * Сворачиваемое хранилище игроков с модом: ярлык «Хранилище» на раме нижней панели задвигает его деревянной
 * крышкой и выдвигает обратно, клик по крышке тоже открывает. Крышка едет {@link #FRAMES} кадра, по кадру за
 * тик (каждый кадр — новый заголовок окна). Пока она выдвинута хоть на кадр, предметов хранилища в
 * инвентаре нет, а мод прячет его клетки. Положение живёт в сессии ({@link PlayerSession#storageCover()}) до
 * конца матча; без мода хранилище всегда открыто.
 */
public final class StorageLid {

    /** Кадров сдвига: столько же нарезает build_screen.py (LID_FRAMES). */
    public static final int FRAMES = 3;
    /** Зона мода: ярлык «Хранилище» на раме. */
    static final String TAB = dev.backpackarena.ui.TrayItem.TAB;
    /** Зона мода: крышка свёрнутого хранилища. */
    static final String LID = "STORAGE_LID";
    /** Строка экрана на табличке крышки. */
    static final String COUNT_SLOT = "storage_count";

    private StorageLid() {
    }

    /** Хранилище спрятано: крышка выдвинута хоть на кадр, и у игрока мод. */
    public static boolean hidden(@NotNull Player viewer, @NotNull PlayerSession session) {
        return session.storageCover() > 0 && ClientMod.present(viewer);
    }

    static boolean zone(@NotNull String zoneId) {
        return TAB.equals(zoneId) || LID.equals(zoneId);
    }

    /** Крышка задвинута целиком — на ней пишется, сколько внутри. */
    static boolean closed(@NotNull ScreenLayout layout, int cover) {
        return layout.lid().map(lid -> cover >= lid.frames().size()).orElse(false);
    }

    /** «В хранилище: 3» или «Хранилище пусто». */
    @NotNull
    static String count(int items) {
        return items <= 0 ? "Хранилище пусто" : "В хранилище: " + items;
    }

    /** Подсказка ярлыка: что сделает клик. */
    @NotNull
    static List<String> tabLines(int cover, @NotNull RunState run) {
        return cover > 0 ? lidLines(run) : List.of("Свернуть хранилище");
    }

    /** Подсказка крышки. */
    @NotNull
    static List<String> lidLines(@NotNull RunState run) {
        return List.of("Открыть хранилище", count(run.storage().size()));
    }

    /** Клик по ярлыку или крышке: крышка едет вниз (свернуть) или назад (открыть), кадр за тик. */
    static void toggle(@NotNull BackpackArenaPlugin plugin, @NotNull Player viewer, @NotNull PlayerSession session) {
        Objects.requireNonNull(plugin, "plugin");
        if (session.storageMoving()) return;
        int target = session.storageCover() > 0 ? 0 : FRAMES;
        int step = target > session.storageCover() ? 1 : -1;
        session.setStorageMoving(true);
        viewer.playSound(viewer.getLocation(), target > 0 ? Sound.BLOCK_BARREL_CLOSE : Sound.BLOCK_BARREL_OPEN,
                0.6f, 1.1f);
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            boolean online = viewer.isOnline();
            session.setStorageCover(online ? session.storageCover() + step : target);
            if (!online || session.storageCover() == target) {
                session.setStorageMoving(false);
                task.cancel();
            }
            if (online) refresh(viewer, session);
        }, 1L, 1L);
    }

    /** Перерисовывает открытое меню (заголовок с кадром крышки, зоны, инвентарь) или только инвентарь. */
    private static void refresh(Player viewer, PlayerSession session) {
        if (viewer.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu menu) {
            menu.render();
        } else {
            Controls.render(viewer, session);
        }
    }
}
