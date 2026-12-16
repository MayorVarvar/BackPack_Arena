package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.client.ZoneSet;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Рецепты во весь экран ({@link RecipeScreen}) — для игроков с паком. Окно того же размера, что рюкзак;
 * переходы — на кнопках хотбара или, с модом, на полосе сверху.
 *
 * <pre>
 * [и1][и2] → [рез] название / состояние   ← ×5, готовые и начатые — первыми
 * [« Назад ×3][ готово ×3 ][Дальше » ×3]
 * </pre>
 * Одинаковые ингредиенты — одной стопкой (число — сколько нужно), вплотную к стрелке. Подсказки — у
 * ингредиентов (есть или купить), у стрелки (формула и состояние) и у результата с его строкой текста.
 */
public final class RecipeScreenMenu extends Menu {

    /** Колонки строки: ингредиенты 0–1, стрелка, результат, текст до конца ряда. */
    private static final int TRAY = 2;
    private static final int ARROW = 2;
    private static final int RESULT = 3;
    private static final int[] PREV = Tiles.rect(0, 5, 2, 5);
    private static final int[] READY = Tiles.rect(3, 5, 5, 5);
    private static final int[] NEXT = Tiles.rect(6, 5, 8, 5);

    private final BackpackArenaPlugin plugin;
    private final PlayerSession session;
    private int page;

    public RecipeScreenMenu(BackpackArenaPlugin plugin, Player viewer, PlayerSession session) {
        super(viewer, 6, Component.text("Рецепты", Palette.GOLD), null,
                RecipeScreen.title(plugin, viewer, session, 0).orElse(null));
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.session = Objects.requireNonNull(session, "session");
    }

    /** У игрока пак, и раскладка знает экран рецептов; иначе — обычное окно {@link RecipeMenu}. */
    public static boolean available(@NotNull Player viewer) {
        return RecipeScreen.available(viewer);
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

        List<RecipeBook.Entry> entries = RecipeBook.entries(content, run, true);
        int pages = RecipeScreen.pages(entries.size());
        page = Math.max(0, Math.min(page, pages - 1));
        for (int row = 0; row < RecipeScreen.ROWS; row++) {
            int index = page * RecipeScreen.ROWS + row;
            if (index < entries.size()) {
                row(inv, content, entries.get(index), row);
            }
        }

        Tiles.tile(inv, true, ItemRenderer.button(Material.ARROW, "« Назад", page > 0 ? Palette.TEXT : Palette.MUTED,
                page > 0 ? "Страница " + page + " из " + pages : "Это первая страница"), PREV);
        Tiles.tile(inv, true, ItemRenderer.button(Material.ARROW, "Дальше »",
                page < pages - 1 ? Palette.TEXT : Palette.MUTED,
                page < pages - 1 ? "Страница " + (page + 2) + " из " + pages : "Это последняя страница"), NEXT);
        long ready = entries.stream().filter(e -> e.level() == CraftingEngine.HintLevel.READY).count();
        Tiles.tile(inv, true, ItemRenderer.button(Material.KNOWLEDGE_BOOK, "Рецептов: " + entries.size()
                        + " · готово: " + ready, Palette.GOLD,
                "● зелёный — готов: объединится после боя",
                "● жёлтый — часть ингредиентов уже есть",
                "● белый — пока ничего нет",
                "Ингредиенты должны лежать в рюкзаке рядом, касаясь сторонами"), READY);

        Controls.render(viewer, session);
    }

    /** Строка рецепта: ингредиенты вплотную к стрелке, стрелка с формулой, результат и его текст. */
    private void row(Inventory inv, GameContent content, RecipeBook.Entry entry, int row) {
        int first = row * 9;
        List<RecipeBook.Group> groups = RecipeBook.groups(entry);
        // лишние разные ингредиенты (в рецептах их пока не больше двух) — в подсказку последнего
        List<RecipeBook.Group> shown = groups.subList(0, Math.min(TRAY, groups.size()));
        int offset = TRAY - shown.size();
        for (int i = 0; i < shown.size(); i++) {
            RecipeBook.Group group = shown.get(i);
            List<String> lore = new ArrayList<>();
            lore.add(group.have() >= group.need() ? "✔ Есть у вас"
                    : group.have() > 0 ? "Есть " + group.have() + " из " + group.need() : "✕ Нужно купить");
            if (i == shown.size() - 1 && groups.size() > shown.size()) {
                lore.add("И ещё: " + groups.subList(shown.size(), groups.size()).stream()
                        .map(g -> name(content, g.itemId()) + (g.need() > 1 ? " ×" + g.need() : ""))
                        .collect(Collectors.joining(", ")));
            }
            ItemStack item = ItemRenderer.item(content.item(group.itemId()), null, -1, false, lore);
            item.setAmount(Math.max(1, Math.min(99, group.need())));
            inv.setItem(first + offset + i, item);
        }

        boolean ready = entry.level() == CraftingEngine.HintLevel.READY;
        String state = RecipeBook.state(entry, true);
        Tiles.tile(inv, true, ItemRenderer.button(Material.PAPER, RecipeHints.formula(content, entry.recipe()),
                RecipeHints.color(entry.level()), state), first + ARROW);

        ItemDef result = content.item(entry.recipe().result());
        ItemStack item = ItemRenderer.item(result, null, -1, ready, List.of("Результат рецепта", state));
        inv.setItem(first + RESULT, item);
        int[] text = new int[9 - RESULT - 1];
        for (int i = 0; i < text.length; i++) {
            text[i] = first + RESULT + 1 + i;
        }
        Tiles.tile(inv, true, item, text);
    }

    private static String name(GameContent content, String id) {
        ItemDef def = content.items().get(id);
        return def != null ? def.name() : id;
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (BigTiles.in(slot, PREV) && page > 0) {
            page--;
        } else if (BigTiles.in(slot, NEXT)) {
            page++;
        } else {
            return;
        }
        render();
    }

    /** Кнопки хотбара работают; хранилище здесь только для обзора. */
    @Override
    public void clickBottom(int slot, InventoryClickEvent event) {
        if (slot >= Controls.STORAGE_FIRST_SLOT) return;
        plugin.matches().controls().clickInventory(viewer, session, slot, event);
    }

    @Override
    protected Optional<Component> screenTitle() {
        return RecipeScreen.title(plugin, viewer, session, page);
    }

    /** Игроку с модом — кнопки полосы сверху, ряд хотбара в окне спрятан. */
    @Override
    protected Optional<ZoneSet> zones() {
        return RecipeScreen.zones(viewer, session, rows());
    }

    @Override
    protected void clickZone(String zoneId, boolean right, boolean shift) {
        TopBar.click(plugin, viewer, session, zoneId, right, Controls.Control.RECIPES);
    }
}
