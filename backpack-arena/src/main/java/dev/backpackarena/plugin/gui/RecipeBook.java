package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.model.RecipeDef;
import dev.backpackarena.core.run.RunState;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Рецепты героя с состоянием рюкзака — для книги рецептов в обычном окне ({@link RecipeMenu}) и во весь
 * экран ({@link RecipeScreenMenu}): какие ингредиенты уже есть (в рюкзаке или хранилище) и готов ли рецепт.
 */
final class RecipeBook {

    /**
     * Рецепт и его состояние.
     *
     * @param got есть ли у игрока каждый ингредиент рецепта, по порядку
     */
    record Entry(@NotNull RecipeDef recipe, @NotNull CraftingEngine.HintLevel level, @NotNull List<Boolean> got) {

        Entry {
            Objects.requireNonNull(recipe, "recipe");
            Objects.requireNonNull(level, "level");
            got = List.copyOf(got);
        }

        int have() {
            return (int) got.stream().filter(Boolean::booleanValue).count();
        }

        int total() {
            return got.size();
        }
    }

    /** Одинаковые ингредиенты рецепта одной стопкой: сколько нужно и сколько из них есть. */
    record Group(@NotNull String itemId, int need, int have) {

        Group {
            Objects.requireNonNull(itemId, "itemId");
        }
    }

    private RecipeBook() {
    }

    /**
     * @param run        забег в матче или null — вне матча все рецепты и ничего «не есть»
     * @param readyFirst сначала готовые, затем начатые (у кого больше есть — выше), затем остальные
     */
    @NotNull
    static List<Entry> entries(@NotNull GameContent content, @Nullable RunState run, boolean readyFirst) {
        // в матче — только рецепты героя (его предметы и общие), вне матча — все
        List<RecipeDef> recipes = run != null ? run.recipes() : content.recipes();
        List<String> owned = owned(run);
        List<RecipeDef> ready = new ArrayList<>();
        if (run != null) {
            CraftingEngine.findMatches(run.grid(), run.recipes()).forEach(m -> ready.add(m.recipe()));
        }
        List<Entry> out = new ArrayList<>();
        for (RecipeDef recipe : recipes) {
            List<String> pool = new ArrayList<>(owned);
            List<Boolean> got = new ArrayList<>();
            for (String id : recipe.ingredients()) {
                got.add(pool.remove(id));
            }
            boolean any = got.contains(true);
            CraftingEngine.HintLevel level = ready.contains(recipe) ? CraftingEngine.HintLevel.READY
                    : any ? CraftingEngine.HintLevel.PARTIAL : CraftingEngine.HintLevel.POSSIBLE;
            out.add(new Entry(recipe, level, got));
        }
        if (readyFirst) {
            out.sort(Comparator.comparingInt((Entry e) -> rank(e.level())).thenComparingInt(e -> -e.have()));
        }
        return List.copyOf(out);
    }

    private static int rank(CraftingEngine.HintLevel level) {
        return switch (level) {
            case READY -> 0;
            case PARTIAL -> 1;
            case POSSIBLE -> 2;
        };
    }

    /** Ингредиенты стопками в порядке рецепта: «пчела ×2, мёд». */
    @NotNull
    static List<Group> groups(@NotNull Entry entry) {
        Map<String, int[]> counts = new LinkedHashMap<>();
        List<String> ids = entry.recipe().ingredients();
        for (int i = 0; i < ids.size(); i++) {
            int[] c = counts.computeIfAbsent(ids.get(i), id -> new int[2]);
            c[0]++;
            if (entry.got().get(i)) c[1]++;
        }
        List<Group> out = new ArrayList<>();
        counts.forEach((id, c) -> out.add(new Group(id, c[0], c[1])));
        return out;
    }

    /** Состояние рецепта для подсказки. */
    @NotNull
    static String state(@NotNull Entry entry, boolean inMatch) {
        return switch (entry.level()) {
            case READY -> "Готов — объединится после боя";
            case PARTIAL -> entry.have() == entry.total()
                    ? "Всё есть — положите рядом, касаясь сторонами"
                    : "Есть " + entry.have() + " из " + entry.total();
            case POSSIBLE -> inMatch ? "Пока ничего нет" : "Ингредиенты касаются сторонами в рюкзаке";
        };
    }

    /** id предметов игрока в рюкзаке и хранилище. */
    private static List<String> owned(@Nullable RunState run) {
        List<String> ids = new ArrayList<>();
        if (run != null) {
            for (PlacedPiece p : run.grid().items()) {
                ids.add(p.item().def().id());
            }
            for (ItemInstance s : run.storage()) {
                ids.add(s.def().id());
            }
        }
        return ids;
    }
}
