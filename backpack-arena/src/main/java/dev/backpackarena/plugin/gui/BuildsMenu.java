package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.build.SavedBuild;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * Сохранённые сборки: в матче — «Сохранить текущую» и «Разложить рюкзак по сборке»,
 * вне матча — просмотр и удаление. ЛКМ по сборке — посмотреть расположение.
 *
 * <pre>
 * строка 0    назад · сохранить текущую (в матче) / счётчик
 * строки 1–3  сборки, новые первыми
 * </pre>
 */
public final class BuildsMenu extends Menu {

    private static final int[] BACK = {45, 46};
    private static final int[] SAVE = {48, 49, 50};
    private static final int FIRST = 9;
    private static final int SLOTS = 27;

    private final BackpackArenaPlugin plugin;
    private final PlayerSession session;
    private final List<SavedBuild> builds;
    private long deleteConfirm = -1;

    private BuildsMenu(BackpackArenaPlugin plugin, Player viewer, PlayerSession session, List<SavedBuild> builds) {
        super(viewer, 6, Component.text("Сборки · " + builds.size() + " из " + max(plugin), Palette.GOLD),
                session != null ? GuiTheme.BUILDS_MATCH : GuiTheme.BUILDS,
                session != null ? Layout.CUSTOM : Layout.CARDS);
        this.plugin = plugin;
        this.session = session;
        this.builds = new ArrayList<>(builds);
    }

    public static int max(BackpackArenaPlugin plugin) {
        return Math.min(SLOTS, plugin.getConfig().getInt("builds.max", 18));
    }

    /**
     * Загружает сборки из базы и открывает меню; {@code session} — null вне матча. В матче игроку с паком —
     * сборки во весь экран ({@link BuildsScreenMenu}).
     */
    public static void open(BackpackArenaPlugin plugin, Player viewer, PlayerSession session) {
        plugin.database().loadBuilds(viewer.getUniqueId(), builds -> {
            if (!viewer.isOnline()) return;
            if (session != null && BuildsScreenMenu.available(viewer)) {
                new BuildsScreenMenu(plugin, viewer, session, builds, 0).open();
            } else {
                new BuildsMenu(plugin, viewer, session, builds).open();
            }
        });
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        Palette.fill(inv, Palette.PANEL);
        for (int i = FIRST; i < FIRST + SLOTS; i++) {
            inv.setItem(i, Palette.pane(Palette.SLOT));
        }
        boolean themed = GuiTheme.themed(viewer);
        BigTiles.wide(inv, themed, session == null
                ? ItemRenderer.button(Material.ARROW, "← Профиль", Palette.TEXT,
                "Сборки сохраняются кнопкой «Сборки» в хотбаре во время матча")
                : ItemRenderer.button(Material.ARROW, "← Закрыть", Palette.TEXT, "Вернуться к игре"), BACK);
        if (session != null) {
            BigTiles.wide(inv, themed, ItemRenderer.button(Material.WRITABLE_BOOK, "СОХРАНИТЬ ТЕКУЩУЮ СБОРКУ", Palette.CYAN,
                    "Рюкзак: сумки, предметы, расположение и реликвии",
                    "Сохранено " + builds.size() + " из " + max(plugin)), SAVE);
        }
        for (int i = 0; i < builds.size() && i < SLOTS; i++) {
            inv.setItem(FIRST + i, card(builds.get(i)));
        }
    }

    private ItemStack card(SavedBuild b) {
        HeroDef hero = plugin.content().hero(b.hero());
        List<String> lore = new ArrayList<>(BuildInfo.lore(plugin.content(), b));
        lore.add("ЛКМ — посмотреть расположение");
        if (session != null && session.run().hero().id().equals(b.hero())) {
            lore.add("ПКМ — разложить рюкзак по этой сборке");
        }
        lore.add(deleteConfirm == b.id() ? "Shift+ПКМ ещё раз — удалить" : "Shift+ПКМ — удалить");
        return ItemRenderer.button(hero != null ? "hero_" + hero.id() : null,
                hero != null ? ItemRenderer.material(hero.material()) : Material.BOOK,
                b.name(), Palette.TEXT, lore.toArray(String[]::new));
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (BigTiles.in(slot, BACK)) {
            if (session == null) {
                ProfileMenu.open(plugin, viewer);
            } else {
                viewer.closeInventory();
            }
            return;
        }
        if (BigTiles.in(slot, SAVE) && session != null) {
            plugin.matches().builds().save(viewer, session);
            return;
        }
        int index = slot - FIRST;
        if (index < 0 || index >= builds.size() || index >= SLOTS) return;
        SavedBuild b = builds.get(index);
        if (event.isShiftClick() && event.isRightClick()) {
            if (deleteConfirm == b.id()) {
                plugin.database().deleteBuild(viewer.getUniqueId(), b.id());
                builds.remove(index);
                deleteConfirm = -1;
                Msg.bar(viewer, "Сборка удалена: " + b.name(), Palette.RED);
            } else {
                deleteConfirm = b.id();
            }
            render();
        } else if (event.isRightClick() && session != null) {
            if (!session.run().hero().id().equals(b.hero())) {
                Msg.bar(viewer, "Эта сборка для другого героя", Palette.RED);
                return;
            }
            plugin.matches().builds().apply(viewer, session, b);
        } else if (event.isLeftClick()) {
            viewer.playSound(viewer.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.7f, 1f);
            new BuildViewMenu(plugin, viewer, b, () -> open(plugin, viewer, session)).open();
        }
    }
}
