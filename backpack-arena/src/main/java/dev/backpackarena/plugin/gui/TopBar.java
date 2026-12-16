package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.client.ScreenZone;
import dev.backpackarena.plugin.client.ZoneSet;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.IntStream;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Полоса кнопок над окном: вкладки (рюкзак, магазин, рецепты, сборки) и действия (в бой, выйти);
 * повернуть и продать — ПКМ и Shift+клик. Ярлык «Хранилище» сворачивает хранилище ({@link StorageLid}). Её видят и кликают только игроки с клиентским модом ({@link ClientMod}): ванилла не
 * сообщает серверу клики мимо слотов. У них же ряд кнопок хотбара в окне закрыт картинкой без клеток,
 * а мод эти слоты не рисует — в окне остаются рюкзак и хранилище. Кнопки делают то же, что кнопки
 * хотбара ({@link Controls.Control}); без окна (ходьба по арене) хотбар работает как раньше.
 */
final class TopBar {

    /**
     * Как нарисовать полосу.
     *
     * @param active  открытая вкладка; null — ни одна не подсвечена
     * @param ready   игрок нажал «В бой» и ждёт соперника
     * @param storage сколько кадров выдвинута крышка хранилища ({@link StorageLid}); 0 — открыто
     */
    record State(@Nullable Controls.Control active, boolean ready, int storage) {

        State(@Nullable Controls.Control active, boolean ready) {
            this(active, ready, 0);
        }
    }

    static final String ACTIVE = "active";
    static final String READY = "ready";
    private static final TextColor LABEL = TextColor.color(0xE6D2B0);
    private static final TextColor LABEL_ACTIVE = NamedTextColor.WHITE;
    private static final Map<Controls.Control, String> LABELS = Map.of(
            Controls.Control.BACKPACK, "Рюкзак",
            Controls.Control.SHOP, "Магазин",
            Controls.Control.RECIPES, "Рецепты",
            Controls.Control.BUILDS, "Сборки");
    /** Хотбар идёт в окне после 27 слотов инвентаря. */
    private static final int HOTBAR_AFTER = 27;
    private static final int HOTBAR = 9;

    private TopBar() {
    }

    /** Полоса для игрока: есть мод, и раскладка экрана её знает. */
    @NotNull
    static Optional<State> of(@NotNull Player viewer, @NotNull PlayerSession session, @NotNull ScreenLayout layout,
                              @Nullable Controls.Control active) {
        if (layout.buttonBar().isEmpty() || !ClientMod.present(viewer)) return Optional.empty();
        return Optional.of(new State(active, session.ready(), session.storageCover()));
    }

    /**
     * Крышка ряда хотбара, крышка хранилища со стрелкой ярлыка и кнопки с подписями. Рисовать сразу после
     * фона: подписи кладутся поверх плашек.
     */
    static void draw(@NotNull ScreenTitle title, @NotNull ScreenLayout layout, @NotNull State state) {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(state, "state");
        layout.buttonBar().ifPresent(bar -> {
            title.cover(bar);
            layout.lid().ifPresent(lid -> title.lid(lid, state.storage()));
            for (ScreenLayout.Button button : bar.buttons()) {
                Controls.Control control = control(button);
                title.button(bar, button, look(control, state));
                if (!button.label().isEmpty()) {
                    boolean bright = control == state.active() || control == Controls.Control.FIGHT;
                    title.text(button.label(), label(control, state), bright ? LABEL_ACTIVE : LABEL);
                }
            }
        });
    }

    /** Вид плашки: «В бой» зеленеет, когда игрок готов; открытая вкладка подсвечена. */
    @NotNull
    static String look(@Nullable Controls.Control control, @NotNull State state) {
        if (control == Controls.Control.FIGHT) return state.ready() ? READY : ScreenLayout.Button.NORMAL;
        return control != null && control == state.active() ? ACTIVE : ScreenLayout.Button.NORMAL;
    }

    @NotNull
    static String label(@Nullable Controls.Control control, @NotNull State state) {
        if (control == Controls.Control.FIGHT) return state.ready() ? "Ждём…" : "В бой";
        return control == null ? "" : LABELS.getOrDefault(control, "");
    }

    /**
     * Зоны кнопок с подсказками (как у кнопок хотбара) и скрытый ряд хотбара окна в {@code rows} рядов.
     *
     * @param ready игрок ждёт соперника — подсказка «В бой» про это
     */
    @NotNull
    static ZoneSet zones(@NotNull ScreenLayout layout, @NotNull RunState run, boolean ready, int rows) {
        return zones(layout, run, ready, 0, rows);
    }

    /** Зоны игрока с модом: кнопки, ярлык хранилища, а у свёрнутого — и крышка (его клетки мод прячет). */
    @NotNull
    static ZoneSet zones(@NotNull ScreenLayout layout, @NotNull PlayerSession session, int rows) {
        return zones(layout, session.run(), session.ready(), session.storageCover(), rows);
    }

    /**
     * Кнопки полосы, ярлык «Хранилище» и, пока хранилище свёрнуто ({@code storage} &gt; 0), крышка поверх
     * него; мод не рисует ряд хотбара и клетки свёрнутого хранилища.
     */
    @NotNull
    static ZoneSet zones(@NotNull ScreenLayout layout, @NotNull RunState run, boolean ready, int storage, int rows) {
        ScreenLayout.ButtonBar bar = layout.buttonBar()
                .orElseThrow(() -> new IllegalStateException("в раскладке нет полосы кнопок"));
        ScreenLayout.Window window = bar.window();
        List<ScreenZone> zones = new ArrayList<>();
        for (ScreenLayout.Button button : bar.buttons()) {
            Controls.Control control = control(button);
            List<String> lines = control == null ? List.of() : Controls.describe(control, run, ready).lines();
            zones.add(new ScreenZone(button.id(), button.x() - window.x(), bar.y() - window.y(), button.width(),
                    bar.height(), lines));
        }
        List<Integer> hidden = new ArrayList<>();
        int hotbar = rows * 9 + HOTBAR_AFTER;
        IntStream.range(hotbar, hotbar + HOTBAR).forEach(hidden::add);
        layout.lid().ifPresent(lid -> {
            zones.add(zone(StorageLid.TAB, lid.tab(), window, StorageLid.tabLines(storage, run)));
            if (storage > 0) {
                zones.add(zone(StorageLid.LID, lid.area(), window, StorageLid.lidLines(run)));
                IntStream.range(rows * 9, rows * 9 + HOTBAR_AFTER).forEach(hidden::add);
            }
        });
        return new ZoneSet(window.width(), window.height(), zones, hidden);
    }

    private static ScreenZone zone(String id, ScreenLayout.Area area, ScreenLayout.Window window, List<String> lines) {
        return new ScreenZone(id, area.x() - window.x(), area.y() - window.y(), area.width(), area.height(), lines);
    }

    /** Кнопка хотбара, которую заменяет зона {@code zoneId}; неизвестный id — null. */
    @Nullable
    static Controls.Control clicked(@NotNull String zoneId) {
        try {
            return Controls.Control.valueOf(zoneId);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Клик по кнопке полосы в окне вкладки {@code active}: открытая вкладка — ничего, ПКМ по «В бой» —
     * скорость боя, остальное — как кнопка хотбара. Звук клика мод играет сам.
     */
    static void click(@NotNull BackpackArenaPlugin plugin, @NotNull Player viewer, @NotNull PlayerSession session,
                      @NotNull String zoneId, boolean right, @NotNull Controls.Control active) {
        if (StorageLid.zone(zoneId)) {
            StorageLid.toggle(plugin, viewer, session);
            return;
        }
        Controls.Control control = clicked(zoneId);
        if (control == null || control == active) return;
        if (control == Controls.Control.FIGHT && right) {
            plugin.matches().speed().change(viewer, null);
            return;
        }
        plugin.matches().controls().use(viewer, session, control);
    }

    @Nullable
    private static Controls.Control control(ScreenLayout.Button button) {
        return clicked(button.id());
    }
}
