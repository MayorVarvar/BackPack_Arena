package dev.backpackarena.core.content;

import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.ItemCategory;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.RecipeDef;
import dev.backpackarena.core.model.RelicDef;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** Связи между файлами: герои предметов и реликвий, стартовые наборы, ингредиенты рецептов. */
final class ContentValidator {

    private static final int MIN_INGREDIENTS = 2;

    private final List<String> errors;
    private final Map<String, ItemDef> items;
    private final Map<String, HeroDef> heroes;

    ContentValidator(@NotNull List<String> errors, @NotNull Map<String, ItemDef> items,
                     @NotNull Map<String, HeroDef> heroes) {
        this.errors = Objects.requireNonNull(errors, "errors");
        this.items = Objects.requireNonNull(items, "items");
        this.heroes = Objects.requireNonNull(heroes, "heroes");
    }

    void validate(@NotNull List<RecipeDef> recipes, @NotNull Map<String, RelicDef> relics) {
        if (heroes.isEmpty()) errors.add("heroes.yml: нет ни одного героя");
        items.values().forEach(this::checkItem);
        heroes.values().forEach(this::checkStarters);
        recipes.forEach(this::checkRecipe);
        for (RelicDef relic : relics.values()) {
            if (relic.hero() != null && !heroes.containsKey(relic.hero())) {
                errors.add("relics." + relic.id() + ": неизвестный герой " + relic.hero());
            }
        }
    }

    private void checkItem(ItemDef item) {
        if (item.hero() != null && !heroes.containsKey(item.hero())) {
            errors.add("items." + item.id() + ": неизвестный герой " + item.hero());
        }
        if (item.category() == ItemCategory.WEAPON && item.weapon() == null) {
            errors.add("items." + item.id() + ": оружие без блока weapon");
        }
    }

    /**
     * Уникальных предметов меньше, чем unique-choices, — не ошибка: старые items.yml после обновления
     * плагина продолжают работать, выбор просто будет из того, что есть.
     */
    private void checkStarters(HeroDef hero) {
        for (String id : hero.startingBags()) {
            ItemDef def = items.get(id);
            if (def == null || !def.isBag()) {
                errors.add("heroes." + hero.id() + ": starting-bags содержит не сумку " + id);
            }
        }
        for (String id : hero.startingItems()) {
            ItemDef def = items.get(id);
            if (def == null) {
                errors.add("heroes." + hero.id() + ": неизвестный стартовый предмет " + id);
            } else if (!def.availableFor(hero.id())) {
                errors.add("heroes." + hero.id() + ": стартовый предмет " + id + " — предмет другого героя");
            }
        }
    }

    private void checkRecipe(RecipeDef recipe) {
        if (recipe.ingredients().size() < MIN_INGREDIENTS) {
            errors.add("recipes." + recipe.id() + ": нужно минимум 2 ингредиента");
        }
        ItemDef result = items.get(recipe.result());
        if (result == null) errors.add("recipes." + recipe.id() + ": неизвестный результат " + recipe.result());

        for (String ingredient : recipe.ingredients()) {
            ItemDef def = items.get(ingredient);
            if (def == null) {
                errors.add("recipes." + recipe.id() + ": неизвестный ингредиент " + ingredient);
                continue;
            }
            // иначе герою пришлось бы собирать рецепт из предметов, которых нет в его магазине
            if (result != null && def.hero() != null && !def.hero().equals(result.hero())) {
                errors.add("recipes." + recipe.id() + ": ингредиент " + ingredient + " — предмет героя " + def.hero()
                        + (result.hero() == null ? ", а результат общий" : ", а результат — героя " + result.hero()));
            }
        }
    }
}
