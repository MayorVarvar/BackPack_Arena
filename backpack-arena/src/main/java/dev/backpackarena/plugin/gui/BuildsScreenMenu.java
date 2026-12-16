package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.build.SavedBuild;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.client.ZoneSet;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Сборки во весь экран ({@link BuildsScreen}) — в матче, для игроков с паком.
 *
 * <pre>
 * [с1][с2][с3]…            ← карточки: значок героя, новые первыми; выбранная — в рамке
 * [с10]…[с18]
 * [ название · состояние / дата и состав ]
 * [п1][п2]…[п9]            ← предметы выбранной сборки
 * [Разложить][Смотреть][Удалить]
 * [      Сохранить текущую       ]
 * </pre>
 * Удаление — двумя нажатиями «Удалить». «Смотреть» — {@link BuildViewScreenMenu}.
 */
public final class BuildsScreenMenu extends Menu {

    private static final int DETAILS_ROW = 2;
    private static final int ITEMS_ROW = 3;
    private static final int[] APPLY = Tiles.rect(0, 4, 2, 4);
    private static final int[] VIEW = Tiles.rect(3, 4, 5, 4);
    private static final int[] DELETE = Tiles.rect(6, 4, 8, 4);
    private static final int[] SAVE = Tiles.rect(0, 5, 8, 5);

    private final BackpackArenaPlugin plugin;
    private final PlayerSession session;
    private final List<SavedBuild> builds;
    private int selected;
    private boolean deleteArmed;

    /** @param selected выбранная карточка (номер в {@code builds}) */
    public BuildsScreenMenu(BackpackArenaPlugin plugin, Player viewer, PlayerSession session, List<SavedBuild> builds,
                            int selected) {
        super(viewer, 6, Component.text("Сборки", Palette.GOLD), null,
                BuildsScreen.title(plugin, viewer, session, page(plugin, builds, selected, false)).orElse(null));
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.session = Objects.requireNonNull(session, "session");
        this.builds = new ArrayList<>(builds);
        this.selected = clamp(selected, builds.size());
    }

    /** У игрока пак, и раскладка знает экраны сборок; иначе — обычное окно {@link BuildsMenu}. */
    public static boolean available(@NotNull Player viewer) {
        return BuildsScreen.available(viewer);
    }

    private static int clamp(int selected, int size) {
        return Math.max(0, Math.min(selected, Math.min(size, BuildsScreen.CARDS) - 1));
    }

    private static BuildsScreen.Page page(BackpackArenaPlugin plugin, List<SavedBuild> builds, int selected,
                                          boolean deleteArmed) {
        return new BuildsScreen.Page(builds, clamp(selected, builds.size()), deleteArmed, BuildsMenu.max(plugin));
    }

    private BuildsScreen.Page page() {
        return page(plugin, builds, selected, deleteArmed);
    }

    @Override
    protected void draw() {
        RunState run = session.run();
        GameContent content = run.content();
        Inventory inv = getInventory();
        ItemStack blank = GuiTheme.blank();
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, blank);
        }

        for (int i = 0; i < builds.size() && i < BuildsScreen.CARDS; i++) {
            inv.setItem(i, card(content, builds.get(i), i == selected));
        }

        Optional<SavedBuild> current = page().current();
        current.ifPresent(build -> {
            ItemStack details = card(content, build, true);
            Tiles.tile(inv, true, details, Tiles.rect(0, DETAILS_ROW, 8, DETAILS_ROW));
            items(inv, content, build);
        });

        boolean apply = current.isPresent() && run.hero().id().equals(current.get().hero());
        Tiles.tile(inv, true, ItemRenderer.button(Material.CHEST, "Разложить", apply ? Palette.TEXT : Palette.MUTED,
                current.isEmpty() ? "Сначала сохраните сборку"
                        : apply ? "Ваши сумки и предметы встанут на места этой сборки"
                        : "Эта сборка для другого героя",
                "Ничего не покупает: чего нет — остаётся пустым,", "лишнее — куда поместится или в хранилище"), APPLY);
        Tiles.tile(inv, true, ItemRenderer.button(Material.SPYGLASS, "Смотреть",
                current.isPresent() ? Palette.TEXT : Palette.MUTED,
                "Расположение сборки во весь экран", "и её характеристики"), VIEW);
        Tiles.tile(inv, true, ItemRenderer.button(Material.BARRIER, deleteArmed ? "Точно удалить?" : "Удалить",
                deleteArmed ? Palette.RED : current.isPresent() ? Palette.TEXT : Palette.MUTED,
                deleteArmed ? "Нажмите ещё раз — сборка удалится насовсем" : "Удаление — двумя нажатиями"), DELETE);
        int max = BuildsMenu.max(plugin);
        Tiles.tile(inv, true, ItemRenderer.button(Material.WRITABLE_BOOK, "Сохранить текущую сборку", Palette.CYAN,
                "Рюкзак: сумки, предметы, расположение и реликвии",
                "Сохранено " + builds.size() + " из " + max), SAVE);

        Controls.render(viewer, session);
    }

    /** Карточка сборки: значок героя, название, состав и что есть у игрока. */
    private ItemStack card(GameContent content, SavedBuild build, boolean chosen) {
        HeroDef hero = content.hero(build.hero());
        List<String> lore = new ArrayList<>(BuildInfo.lore(content, build));
        BuildInfo.Owned owned = BuildInfo.owned(build, session.run(), session.hand());
        lore.add(!owned.sameHero() ? "Сборка другого героя"
                : owned.all() ? "Все сумки и предметы у вас есть"
                : "У вас есть " + owned.have() + " из " + owned.total());
        if (!chosen) lore.add("ЛКМ — выбрать");
        return ItemRenderer.button(hero != null ? "hero_" + hero.id() : null,
                hero != null ? ItemRenderer.material(hero.material()) : Material.BOOK,
                build.name(), chosen ? Palette.GOLD : Palette.TEXT, lore.toArray(String[]::new));
    }

    /** Предметы выбранной сборки (без сумок); не влезли — последний слот «и ещё N». */
    private static void items(Inventory inv, GameContent content, SavedBuild build) {
        List<ItemDef> defs = new ArrayList<>();
        for (SavedBuild.Piece piece : build.items()) {
            ItemDef def = content.items().get(piece.item());
            if (def != null) defs.add(def);
        }
        int first = ITEMS_ROW * 9;
        boolean more = defs.size() > 9;
        int shown = more ? 8 : defs.size();
        for (int i = 0; i < shown; i++) {
            inv.setItem(first + i, ItemRenderer.item(defs.get(i), null, -1, false, List.of("Предмет сборки")));
        }
        if (more) {
            List<String> rest = new ArrayList<>();
            defs.subList(shown, defs.size()).forEach(def -> rest.add("· " + def.name()));
            ItemStack tail = ItemRenderer.button(Material.BUNDLE, "И ещё " + (defs.size() - shown), Palette.TEXT,
                    rest.toArray(String[]::new));
            tail.setAmount(Math.min(99, defs.size() - shown));
            inv.setItem(first + 8, tail);
        }
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        Optional<SavedBuild> current = page().current();
        if (slot < BuildsScreen.CARDS) {
            if (slot >= builds.size() || slot == selected) return;
            selected = slot;
            deleteArmed = false;
            viewer.playSound(viewer.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.7f, 1f);
        } else if (BigTiles.in(slot, APPLY) && current.isPresent()) {
            if (!session.run().hero().id().equals(current.get().hero())) {
                Msg.bar(viewer, "Эта сборка для другого героя", Palette.RED);
                return;
            }
            plugin.matches().builds().apply(viewer, session, current.get());
            return;
        } else if (BigTiles.in(slot, VIEW) && current.isPresent()) {
            viewer.playSound(viewer.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.7f, 1f);
            List<SavedBuild> list = List.copyOf(builds);
            int back = selected;
            new BuildViewScreenMenu(plugin, viewer, session, current.get(),
                    () -> new BuildsScreenMenu(plugin, viewer, session, list, back).open()).open();
            return;
        } else if (BigTiles.in(slot, DELETE) && current.isPresent()) {
            delete(current.get());
        } else if (BigTiles.in(slot, SAVE)) {
            plugin.matches().builds().save(viewer, session);
            return;
        } else {
            return;
        }
        render();
    }

    private void delete(SavedBuild build) {
        if (!deleteArmed) {
            deleteArmed = true;
            Msg.bar(viewer, "Нажмите «Удалить» ещё раз — сборка «" + build.name() + "» удалится", Palette.GOLD);
            return;
        }
        plugin.database().deleteBuild(viewer.getUniqueId(), build.id());
        builds.remove(build);
        selected = clamp(selected, builds.size());
        deleteArmed = false;
        Msg.bar(viewer, "Сборка удалена: " + build.name(), Palette.RED);
    }

    /** Кнопки хотбара работают; хранилище здесь только для обзора. */
    @Override
    public void clickBottom(int slot, InventoryClickEvent event) {
        if (slot >= Controls.STORAGE_FIRST_SLOT) return;
        plugin.matches().controls().clickInventory(viewer, session, slot, event);
    }

    @Override
    protected Optional<Component> screenTitle() {
        return BuildsScreen.title(plugin, viewer, session, page());
    }

    /** Игроку с модом — кнопки полосы сверху, ряд хотбара в окне спрятан. */
    @Override
    protected Optional<ZoneSet> zones() {
        return BuildsScreen.zones(viewer, session, rows());
    }

    @Override
    protected void clickZone(String zoneId, boolean right, boolean shift) {
        TopBar.click(plugin, viewer, session, zoneId, right, Controls.Control.BUILDS);
    }
}
