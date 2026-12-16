package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.RecipeDef;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;

/**
 * Книга рецептов: строка на рецепт — ингредиенты, индикатор, результат.
 * В матче индикатор показывает состояние рюкзака: белый — ничего нет, жёлтый — часть есть,
 * зелёный — рецепт готов; готовые и начатые идут первыми ({@link RecipeBook}). Вне матча все рецепты белые.
 *
 * <pre>
 * строки 0–4  ингредиенты (до 3) · индикатор · результат
 * строка 5    назад · страницы
 * </pre>
 */
public final class RecipeMenu extends Menu {

    private static final int PER_PAGE = 5;
    private static final int[] BACK = {45, 46};
    private static final int PREV = 47;
    private static final int NEXT = 51;

    private final BackpackArenaPlugin plugin;
    private final RunState run;
    private int page;

    /** @param run забег игрока в матче или null — просмотр вне матча */
    public RecipeMenu(BackpackArenaPlugin plugin, Player viewer, RunState run) {
        super(viewer, 6, Component.text("Рецепты · " + (run != null ? run.recipes() : plugin.content().recipes()).size(),
                Palette.GOLD), GuiTheme.RECIPES);
        this.plugin = plugin;
        this.run = run;
    }

    private GameContent content() {
        return run != null ? run.content() : plugin.content();
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        Palette.fill(inv, Palette.PANEL);
        // в матче — только рецепты героя (его предметы и общие), готовые и начатые первыми; вне матча — все
        List<RecipeBook.Entry> entries = RecipeBook.entries(content(), run, run != null);
        int pages = Math.max(1, (entries.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.min(page, pages - 1);

        for (int row = 0; row < PER_PAGE; row++) {
            int index = page * PER_PAGE + row;
            if (index >= entries.size()) break;
            RecipeBook.Entry entry = entries.get(index);
            RecipeDef r = entry.recipe();
            for (int i = 0; i < 3; i++) {
                int slot = row * 9 + i;
                if (i >= r.ingredients().size()) {
                    inv.setItem(slot, Palette.pane(Palette.SLOT));
                    continue;
                }
                boolean got = entry.got().get(i);
                List<String> hint = run == null ? List.of() : List.of(got ? "✔ Есть у вас" : "✕ Нужно купить");
                inv.setItem(slot, ItemRenderer.item(content().item(r.ingredients().get(i)), null, -1, false, hint));
            }
            CraftingEngine.HintLevel level = entry.level();
            Material pane = switch (level) {
                case READY -> Material.LIME_STAINED_GLASS_PANE;
                case PARTIAL -> Material.YELLOW_STAINED_GLASS_PANE;
                case POSSIBLE -> Material.WHITE_STAINED_GLASS_PANE;
            };
            inv.setItem(row * 9 + 3, Palette.label(pane, "● →", RecipeHints.color(level),
                    RecipeHints.formula(content(), r), RecipeBook.state(entry, run != null)));
            ItemDef result = content().item(r.result());
            inv.setItem(row * 9 + 4, ItemRenderer.item(result, null, -1, level == CraftingEngine.HintLevel.READY,
                    List.of("Результат рецепта")));
        }

        BigTiles.wide(inv, GuiTheme.themed(viewer), run == null
                ? ItemRenderer.button(Material.ARROW, "← Коллекции", Palette.TEXT)
                : ItemRenderer.button(Material.ARROW, "← Закрыть", Palette.TEXT, "Вернуться к игре"), BACK);
        if (page > 0) {
            inv.setItem(PREV, ItemRenderer.button(Material.ARROW, "← Назад", Palette.TEXT, "Страница " + page));
        }
        if (page < pages - 1) {
            inv.setItem(NEXT, ItemRenderer.button(Material.ARROW, "Дальше →", Palette.TEXT, "Страница " + (page + 2)));
        }
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (BigTiles.in(slot, BACK)) {
            if (run == null) {
                CollectionsMenu.open(plugin, viewer, CollectionsMenu.View.ITEMS);
            } else {
                viewer.closeInventory();
            }
        } else if (slot == PREV && page > 0) {
            page--;
            render();
        } else if (slot == NEXT) {
            page++;
            render();
        }
    }
}
