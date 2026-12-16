package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.meta.ArenaDef;
import dev.backpackarena.core.model.Cell;
import dev.backpackarena.core.model.EffectDef;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.RecipeDef;
import dev.backpackarena.core.model.Shape;
import dev.backpackarena.core.model.WeaponStats;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;

/**
 * Карточка предмета из коллекции: изображение, справа книга «Как объединить» (рецепты, где
 * предмет — ингредиент или результат), характеристики и форма в рюкзаке.
 * У оружия и питомцев — урон, точность, выносливость, перезарядка, шанс и сила крита;
 * у остальных — что предмет даёт себе (+) и что накладывает на соперника (−).
 *
 * <pre>
 * строка 1  предмет · книга · характеристики 1–3
 * строка 2                   характеристики 4–6
 * строки 3–4 форма предмета
 * </pre>
 */
public final class ItemCardMenu extends Menu {

    private static final int ITEM = 11;
    private static final int BOOK = 12;
    private static final int[] STATS = {14, 15, 16, 23, 24, 25};
    private static final int[] BACK = {45, 46};

    private final BackpackArenaPlugin plugin;
    private final ItemDef def;

    public ItemCardMenu(BackpackArenaPlugin plugin, Player viewer, ItemDef def) {
        super(viewer, 6, Component.text(def.name(), Palette.GOLD), GuiTheme.ITEM_CARD);
        this.plugin = plugin;
        this.def = def;
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        Palette.fill(inv, Palette.PANEL);
        List<String> about = new ArrayList<>();
        if (def.hero() != null) {
            HeroDef hero = plugin.content().hero(def.hero());
            about.add("Герой: " + (hero != null ? hero.name() : def.hero()));
        } else {
            about.add("Общий предмет — у всех героев");
        }
        ArenaDef arena = plugin.content().arenas().arenaOf(def.id());
        if (arena != null && arena.trophies() > 0) {
            about.add("Открывается на арене «" + arena.name() + "» (" + arena.trophies() + " кубков)");
        }
        about.add("Продажа: " + def.sellPrice(plugin.content().economy().sellRatio()) + " зол.");
        inv.setItem(ITEM, ItemRenderer.item(def, null, def.price(), false, about));
        inv.setItem(BOOK, book());

        List<org.bukkit.inventory.ItemStack> stats = def.weapon() != null ? weaponStats(def.weapon()) : effectStats();
        for (int i = 0; i < STATS.length; i++) {
            inv.setItem(STATS[i], i < stats.size() ? stats.get(i) : Palette.pane(Palette.SLOT));
        }

        // форма в рюкзаке со звёздными клетками (★): окно 4×3 клетки, форма по центру
        Shape shape = def.shape();
        int minX = 0, minY = 0, maxX = shape.width() - 1, maxY = shape.height() - 1;
        for (Cell s : shape.stars()) {
            minX = Math.min(minX, s.x());
            minY = Math.min(minY, s.y());
            maxX = Math.max(maxX, s.x());
            maxY = Math.max(maxY, s.y());
        }
        int offX = minX - Math.max(0, (4 - (maxX - minX + 1)) / 2);
        int offY = minY - Math.max(0, (3 - (maxY - minY + 1)) / 2);
        List<String> starLore = new ArrayList<>();
        def.starBonuses().forEach(b -> starLore.add(b.describe()));
        def.effects().stream().filter(e -> e.perStar() != null).forEach(e -> starLore.add(e.describe()));
        starLore.add("Предмет на этой клетке рюкзака получает бонус");
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 4; x++) {
                Cell c = new Cell(x + offX, y + offY);
                org.bukkit.inventory.ItemStack cell;
                if (shape.cells().contains(c)) {
                    cell = Palette.label(Palette.rarityPane(def.rarity()), "Форма " + shape.describe(), Palette.SOFT,
                            def.rotatable() ? "Можно поворачивать (ПКМ в рюкзаке)" : "Не поворачивается");
                } else if (shape.stars().contains(c)) {
                    cell = Palette.label(Material.YELLOW_STAINED_GLASS_PANE, "★ Звёздная клетка", Palette.GOLD,
                            starLore.toArray(String[]::new));
                } else {
                    cell = Palette.pane(Palette.SLOT);
                }
                inv.setItem((2 + y) * 9 + 1 + x, cell);
            }
        }
        BigTiles.wide(inv, GuiTheme.themed(viewer), ItemRenderer.button(Material.ARROW, "← Предметы", Palette.TEXT), BACK);
    }

    /** Книга рецептов справа от изображения: с чем объединить и из чего получается. */
    private org.bukkit.inventory.ItemStack book() {
        List<String> lore = new ArrayList<>();
        for (RecipeDef r : plugin.content().recipes()) {
            if (r.ingredients().contains(def.id())) {
                lore.add("Объединить: " + RecipeHints.formula(plugin.content(), r));
            }
        }
        for (RecipeDef r : plugin.content().recipes()) {
            if (r.result().equals(def.id())) {
                lore.add("Получается: " + RecipeHints.formula(plugin.content(), r));
            }
        }
        if (lore.isEmpty()) {
            lore.add("Не входит в рецепты");
        } else {
            lore.add("Ингредиенты должны касаться сторонами в рюкзаке;");
            lore.add("объединение — после боя или ускоренным крафтом");
        }
        lore.add("ЛКМ — все рецепты");
        return ItemRenderer.button("tile_recipes", Material.KNOWLEDGE_BOOK, "Как объединить", RecipeHints.YELLOW,
                lore.toArray(String[]::new));
    }

    private List<org.bukkit.inventory.ItemStack> weaponStats(WeaponStats w) {
        List<org.bukkit.inventory.ItemStack> list = new ArrayList<>();
        list.add(ItemRenderer.button(Material.IRON_SWORD, "Урон: " + fmt(w.minDamage()) + "–" + fmt(w.maxDamage()), Palette.RED,
                "В среднем " + fmt(w.averageDamage()) + String.format(Locale.ROOT, " · DPS %.1f", w.dps())));
        list.add(ItemRenderer.button(Material.TARGET, "Точность: " + Math.round(w.accuracy() * 100) + "%", Palette.TEXT,
                w.ranged() ? "Дальний бой — не вызывает шипы" : w.pet() ? "Питомец" : "Ближний бой"));
        list.add(ItemRenderer.button(Material.SUGAR, w.pet() || w.stamina() == 0 ? "Выносливость: не тратит"
                : "Выносливость: " + fmt(w.stamina()) + " за удар", Palette.STAMINA,
                "Без выносливости оружие не бьёт; восстанавливается 1/с"));
        list.add(ItemRenderer.button(Material.CLOCK, "Перезарядка: " + fmt(w.cooldown()) + " с", Palette.TEXT,
                "Ускорение и Холод меняют скорость"));
        list.add(ItemRenderer.button(Material.FLINT, "Шанс крита: " + Math.round(w.critChance() * 100) + "%", Palette.CRIT,
                "Плюс шанс крита героя"));
        list.add(ItemRenderer.button(Material.BLAZE_POWDER, "Критический удар: ×2", Palette.GOLD,
                "Множитель героя; растёт на 6 уровне героя"));
        for (EffectDef e : def.effects()) {
            if (list.size() < STATS.length) {
                list.add(effect(e));
            }
        }
        return list;
    }

    private List<org.bukkit.inventory.ItemStack> effectStats() {
        List<org.bukkit.inventory.ItemStack> list = new ArrayList<>();
        for (EffectDef e : def.effects()) {
            list.add(effect(e));
        }
        if (list.isEmpty()) {
            list.add(ItemRenderer.button(Material.PAPER, def.isBag() ? "Сумка: " + def.shape().cells().size() + " клеток"
                    : "Ингредиент", Palette.TEXT, def.isBag() ? "Даёт место в рюкзаке для предметов"
                    : "Нужен для рецептов — смотрите книгу"));
        }
        return list;
    }

    /** Эффект: «+» — себе, «−» — сопернику. Работает из любой клетки рюкзака. */
    private static org.bukkit.inventory.ItemStack effect(EffectDef e) {
        boolean self = e.action().targetsSelf();
        return ItemRenderer.button(self ? Material.LIME_DYE : Material.RED_DYE,
                (self ? "+ " : "− ") + e.action().displayName() + " " + fmt(e.amount()),
                self ? Palette.LIME : Palette.RED,
                e.describe(), self ? "Положительный — вам" : "Отрицательный — сопернику",
                "Действует из любой клетки рюкзака");
    }

    private static String fmt(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.1f", v);
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (BigTiles.in(slot, BACK)) {
            CollectionsMenu.open(plugin, viewer, CollectionsMenu.View.ITEMS);
        } else if (slot == BOOK) {
            new RecipeMenu(plugin, viewer, null).open();
        }
    }
}
