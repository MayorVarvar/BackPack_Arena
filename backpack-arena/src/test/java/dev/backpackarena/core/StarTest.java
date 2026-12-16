package dev.backpackarena.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.combat.StarResolver;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.model.Cell;
import dev.backpackarena.core.model.EffectDef;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.Shape;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Звёздные клетки (★): форма, поворот, бонусы соседям, эффекты «за каждый ★». */
class StarTest {

    private final GameContent content = TestContent.get();

    private BackpackGrid bagged() {
        BackpackGrid grid = new BackpackGrid();
        int id = 100;
        // сумки 3×3 на всё поле, чтобы ставить предметы куда угодно
        for (int y = 0; y + 3 <= BackpackGrid.HEIGHT; y += 3) {
            for (int x = 0; x + 3 <= BackpackGrid.WIDTH; x += 3) {
                assertEquals(BackpackGrid.Result.OK, grid.place(new ItemInstance(id++, content.item("great_backpack")), x, y));
            }
        }
        return grid;
    }

    private ItemDef resolved(BackpackGrid grid, ItemInstance inst) {
        List<ItemDef> defs = StarResolver.resolve(grid, ItemInstance::def);
        for (int i = 0; i < grid.items().size(); i++) {
            if (grid.items().get(i).item() == inst) return defs.get(i);
        }
        throw new AssertionError("нет предмета");
    }

    @Test
    void shapeParsesAndRotatesStars() {
        Shape s = Shape.parse(List.of("*X*"));
        assertEquals(Set.of(new Cell(0, 0)), s.cells());
        assertEquals(Set.of(new Cell(-1, 0), new Cell(1, 0)), s.stars());
        assertEquals(1, s.width());
        Shape r = s.rotate();
        assertEquals(Set.of(new Cell(0, -1), new Cell(0, 1)), r.stars(), "после поворота звёзды сверху и снизу");
    }

    @Test
    void bannerGivesDamageOnlyToWeaponsOnStars() {
        BackpackGrid grid = bagged();
        ItemInstance banner = new ItemInstance(1, content.item("war_banner"));   // 1×2, звёзды слева и справа
        ItemInstance sword = new ItemInstance(2, content.item("wooden_sword"));  // 1×2
        ItemInstance far = new ItemInstance(3, content.item("wooden_sword"));
        ItemInstance apple = new ItemInstance(4, content.item("apple"));
        assertEquals(BackpackGrid.Result.OK, grid.place(banner, 1, 0));
        assertEquals(BackpackGrid.Result.OK, grid.place(sword, 0, 0));
        assertEquals(BackpackGrid.Result.OK, grid.place(apple, 2, 0));
        assertEquals(BackpackGrid.Result.OK, grid.place(far, 5, 0));
        double base = content.item("wooden_sword").weapon().minDamage();
        assertEquals(base + 2, resolved(grid, sword).weapon().minDamage(), 1e-9);
        assertEquals(base, resolved(grid, far).weapon().minDamage(), 1e-9, "вне звёзд бонуса нет");
        assertEquals(content.item("apple").effects(), resolved(grid, apple).effects(), "еда — не оружие");
    }

    @Test
    void bonusesStackAndStarPowerScales() {
        BackpackGrid grid = bagged();
        ItemInstance sword = new ItemInstance(1, content.item("wooden_sword"));
        grid.place(sword, 1, 0);
        grid.place(new ItemInstance(2, content.item("war_banner")), 0, 0);
        grid.place(new ItemInstance(3, content.item("war_banner")), 2, 0);
        double base = content.item("wooden_sword").weapon().minDamage();
        assertEquals(base + 4, resolved(grid, sword).weapon().minDamage(), 1e-9, "два знамени складываются");
        List<ItemDef> boosted = StarResolver.resolve(grid, ItemInstance::def, 0.5);
        double withChart = boosted.get(grid.items().indexOf(grid.find(sword).orElseThrow())).weapon().minDamage();
        assertEquals(base + 6, withChart, 1e-9, "«Звёздная карта» +50%");
    }

    @Test
    void perStarEffectScalesWithMatchingNeighbours() {
        BackpackGrid grid = bagged();
        ItemInstance stand = new ItemInstance(1, content.item("armor_stand")); // 1×2, ★ по бокам — 4 звезды
        grid.place(stand, 1, 0);
        ItemDef alone = resolved(grid, stand);
        assertTrue(alone.effects().stream().noneMatch(e -> e.action() == EffectDef.Action.ARMOR),
                "без брони на звёздах эффект не действует");
        grid.place(new ItemInstance(2, content.item("leather_cap")), 0, 0);
        grid.place(new ItemInstance(3, content.item("leather_cap")), 2, 1);
        double armor = resolved(grid, stand).effects().stream().filter(e -> e.action() == EffectDef.Action.ARMOR)
                .mapToDouble(EffectDef::amount).sum();
        assertEquals(24, armor, 1e-9, "12 брони × 2 шлема");
        // шлемы на звёздах стойки получают +25% к своим эффектам
        ItemDef cap = resolved(grid, grid.itemAt(new Cell(0, 0)).item());
        assertEquals(10 * 1.25, cap.effects().get(0).amount(), 1e-9);
    }

    @Test
    void newItemsUseStarsWhereDeclared() {
        for (ItemDef def : content.allItems()) {
            boolean usesStars = !def.starBonuses().isEmpty() || def.effects().stream().anyMatch(e -> e.perStar() != null);
            if (usesStars) {
                assertTrue(!def.shape().stars().isEmpty(), def.id());
            }
        }
    }
}
