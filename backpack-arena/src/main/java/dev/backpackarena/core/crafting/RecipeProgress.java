package dev.backpackarena.core.crafting;

import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.model.RecipeDef;
import dev.backpackarena.core.run.RunState;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/**
 * Насколько игрок близок к рецепту: сколько его ингредиентов уже есть в рюкзаке, хранилище и на
 * курсоре. Повторы считаются по числу: для «пчела, пчела, мёд» одна пчела — это 1 из 3.
 *
 * @param recipe рецепт героя ({@link RunState#recipes()})
 * @param owned  сколько ингредиентов уже есть
 * @param total  сколько ингредиентов в рецепте
 */
public record RecipeProgress(@NotNull RecipeDef recipe, int owned, int total) {

    private static final Comparator<RecipeProgress> CLOSEST_FIRST =
            Comparator.comparingDouble(RecipeProgress::fraction).reversed()
                    .thenComparingInt(RecipeProgress::missing)
                    .thenComparing(progress -> progress.recipe().id());

    public RecipeProgress {
        Objects.requireNonNull(recipe, "recipe");
    }

    /** Доля собранного, 0..1. */
    public double fraction() {
        return total == 0 ? 0 : (double) owned / total;
    }

    public int missing() {
        return total - owned;
    }

    /**
     * До {@code limit} рецептов, для которых есть хотя бы один ингредиент: сначала самые близкие к
     * готовности, при равенстве — где меньше не хватает.
     *
     * @param extra предметы вне рюкзака и хранилища, которые тоже у игрока (предмет на курсоре)
     */
    @NotNull
    public static List<RecipeProgress> closest(@NotNull RunState run, @NotNull Collection<ItemInstance> extra,
                                               int limit) {
        Objects.requireNonNull(run, "run");
        Objects.requireNonNull(extra, "extra");
        Map<String, Integer> pool = new HashMap<>();
        for (PlacedPiece piece : run.grid().items()) {
            pool.merge(piece.item().def().id(), 1, Integer::sum);
        }
        for (ItemInstance stored : run.storage()) {
            pool.merge(stored.def().id(), 1, Integer::sum);
        }
        for (ItemInstance held : extra) {
            pool.merge(held.def().id(), 1, Integer::sum);
        }
        List<RecipeProgress> started = new ArrayList<>();
        for (RecipeDef recipe : run.recipes()) {
            int owned = owned(recipe, pool);
            if (owned > 0) started.add(new RecipeProgress(recipe, owned, recipe.ingredients().size()));
        }
        started.sort(CLOSEST_FIRST);
        return List.copyOf(started.subList(0, Math.min(Math.max(limit, 0), started.size())));
    }

    private static int owned(RecipeDef recipe, Map<String, Integer> pool) {
        Map<String, Integer> left = new HashMap<>(pool);
        int owned = 0;
        for (String ingredient : recipe.ingredients()) {
            int count = left.getOrDefault(ingredient, 0);
            if (count > 0) {
                owned++;
                left.put(ingredient, count - 1);
            }
        }
        return owned;
    }
}
