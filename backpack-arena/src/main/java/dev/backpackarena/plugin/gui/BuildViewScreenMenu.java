package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.build.SavedBuild;
import dev.backpackarena.core.progression.Loadout;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.client.ZoneSet;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.Objects;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

/**
 * Просмотр сборки во весь экран ({@link BuildsScreen#renderView}): экран рюкзака с её раскладкой,
 * характеристиками и реликвиями — по забегу-копии ({@link BuildInfo#view}), настоящий рюкзак не трогается.
 * ЛКМ — назад к сборкам, ПКМ — разложить так (если сборка этого героя).
 */
public final class BuildViewScreenMenu extends Menu {

    private final BackpackArenaPlugin plugin;
    private final PlayerSession session;
    private final SavedBuild build;
    private final RunState view;
    private final Runnable back;

    public BuildViewScreenMenu(BackpackArenaPlugin plugin, Player viewer, PlayerSession session, SavedBuild build,
                               Runnable back) {
        this(plugin, viewer, session, build, back, copy(session, build));
    }

    private BuildViewScreenMenu(BackpackArenaPlugin plugin, Player viewer, PlayerSession session, SavedBuild build,
                                Runnable back, RunState view) {
        super(viewer, 6, Component.text("Сборка · " + build.name(), Palette.GOLD), null,
                BuildsScreen.viewTitle(plugin, viewer, session, build, view).orElse(null));
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.session = Objects.requireNonNull(session, "session");
        this.build = build;
        this.back = Objects.requireNonNull(back, "back");
        this.view = view;
    }

    /** Улучшения предметов игрока — только для его героя; у сборки другого героя — без улучшений. */
    private static RunState copy(PlayerSession session, SavedBuild build) {
        RunState run = session.run();
        Loadout loadout = run.hero().id().equals(build.hero()) ? run.loadout() : Loadout.NONE;
        return BuildInfo.view(run.content(), build, run.hero(), loadout);
    }

    private boolean sameHero() {
        return session.run().hero().id().equals(build.hero());
    }

    @Override
    protected void draw() {
        BuildViewMenu.drawGrid(getInventory(), view.grid(),
                sameHero() ? "ЛКМ — к сборкам · ПКМ — разложить так" : "ЛКМ — к сборкам");
        Controls.render(viewer, session);
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (event.isRightClick() && sameHero()) {
            plugin.matches().builds().apply(viewer, session, build);
        } else {
            back.run();
        }
    }

    /** Кнопки хотбара работают; хранилище здесь только для обзора. */
    @Override
    public void clickBottom(int slot, InventoryClickEvent event) {
        if (slot >= Controls.STORAGE_FIRST_SLOT) return;
        plugin.matches().controls().clickInventory(viewer, session, slot, event);
    }

    @Override
    protected Optional<Component> screenTitle() {
        return BuildsScreen.viewTitle(plugin, viewer, session, build, view);
    }

    @Override
    protected Optional<ZoneSet> zones() {
        return BuildsScreen.zones(viewer, session, rows());
    }

    /** «Сборки» сверху — назад к списку; остальные кнопки — как обычно. */
    @Override
    protected void clickZone(String zoneId, boolean right, boolean shift) {
        if (TopBar.clicked(zoneId) == Controls.Control.BUILDS) {
            back.run();
            return;
        }
        TopBar.click(plugin, viewer, session, zoneId, right, Controls.Control.BUILDS);
    }
}
