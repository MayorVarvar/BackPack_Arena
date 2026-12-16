package dev.backpackarena.plugin.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.backpackarena.core.TestContent;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.model.RecipeDef;
import dev.backpackarena.core.run.RunState;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

/**
 * Рецепты во весь экран: строки влезают в свои места, готовые и начатые идут первыми, страницы не
 * выходят за край, фон — вариант «recipes:». Заголовок с примерными данными пишется в
 * build/screen-preview/ для simulate_title.py.
 */
class RecipeScreenTest {

    private static final Path PREVIEW = Path.of("build/screen-preview/recipes_title.json");
    private static final BackpackScreen.HeroLevel LEVEL = new BackpackScreen.HeroLevel(7, 0.62);
    private static final BackpackScreen.Opponent OPPONENT =
            new BackpackScreen.Opponent("Эльма", "Ур. 5", "2 победы • 3 жизни");

    private final GameContent content = TestContent.get();
    private final ScreenLayout layout = load();

    private static ScreenLayout load() {
        try (InputStream in = RecipeScreenTest.class.getResourceAsStream("/screen/backpack.json")) {
            return ScreenLayout.load(Objects.requireNonNull(in, "нет screen/backpack.json"));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String plain(Component title) {
        // символы фона, пробелов и сдвигов между буквами — из области частного использования, их не читаем
        return PlainTextComponentSerializer.plainText().serialize(title).replaceAll("[\\uE000-\\uF8FF]", "");
    }

    @Test
    void layoutKnowsTheRecipes() {
        assertTrue(RecipeScreen.fits(layout), "раскладка с фоном recipes:none и строками рецептов");
        for (int row = 0; row < RecipeScreen.ROWS; row++) {
            assertTrue(layout.hasSlot("recipes_name_" + row));
            assertTrue(layout.hasSlot("recipes_state_" + row));
        }
        for (String slot : List.of("recipes_page", "recipes_prev", "recipes_ready", "recipes_next")) {
            assertTrue(layout.hasSlot(slot), slot);
        }
    }

    /** В строке экрана место под два разных ингредиента (одинаковые — стопкой). */
    @Test
    void everyRecipeFitsTheTray() {
        for (RecipeDef recipe : content.recipes()) {
            RecipeBook.Entry entry = new RecipeBook.Entry(recipe, CraftingEngine.HintLevel.POSSIBLE,
                    recipe.ingredients().stream().map(id -> false).toList());
            assertTrue(RecipeBook.groups(entry).size() <= 2, recipe.result() + ": " + recipe.ingredients());
        }
    }

    @Test
    void sameIngredientsStack() {
        RecipeDef beehive = content.recipes().stream().filter(r -> r.result().equals("beehive")).findFirst().orElseThrow();
        RecipeBook.Entry entry = new RecipeBook.Entry(beehive, CraftingEngine.HintLevel.PARTIAL, List.of(true, false, false));
        List<RecipeBook.Group> groups = RecipeBook.groups(entry);
        assertEquals(new RecipeBook.Group("bee", 2, 1), groups.get(0));
        assertEquals(new RecipeBook.Group("honey_bottle", 1, 0), groups.get(1));
    }

    @Test
    void readyAndStartedComeFirst() {
        RunState run = readyRun();
        List<RecipeBook.Entry> entries = RecipeBook.entries(content, run, true);
        assertEquals(CraftingEngine.HintLevel.READY, entries.get(0).level(), "готовый — первым");
        for (int i = 1; i < entries.size(); i++) {
            RecipeBook.Entry a = entries.get(i - 1);
            RecipeBook.Entry b = entries.get(i);
            assertTrue(rank(a) < rank(b) || rank(a) == rank(b) && a.have() >= b.have(),
                    a.recipe().result() + " перед " + b.recipe().result());
        }
        // без сортировки — порядок книги
        List<RecipeBook.Entry> book = RecipeBook.entries(content, run, false);
        assertEquals(run.recipes(), book.stream().map(RecipeBook.Entry::recipe).toList());
    }

    private static int rank(RecipeBook.Entry entry) {
        return List.of(CraftingEngine.HintLevel.READY, CraftingEngine.HintLevel.PARTIAL,
                CraftingEngine.HintLevel.POSSIBLE).indexOf(entry.level());
    }

    @Test
    void recipeScreenShowsRunData() throws IOException {
        RunState run = readyRun();
        Component title = RecipeScreen.render(layout, run, 0, LEVEL, OPPONENT, null);
        String raw = PlainTextComponentSerializer.plainText().serialize(title);
        assertTrue(raw.startsWith(layout.background(RecipeScreen.SCREEN + "bastion")), "фон рецептов с Бастионом");

        String text = plain(title);
        int pages = RecipeScreen.pages(run.recipes().size());
        for (String expected : List.of("Бастион", "Эльма", "стр. 1/" + pages, "« Назад", "Дальше »", "готово: 1",
                "готов — после боя")) {
            assertTrue(text.contains(expected), expected + ": " + text);
        }
        assertFalse(text.contains("?"), "все символы есть в шрифтах: " + text);

        Files.createDirectories(PREVIEW.getParent());
        Files.writeString(PREVIEW, GsonComponentSerializer.gson().serialize(title), StandardCharsets.UTF_8);
        Files.writeString(PREVIEW.resolveSibling("recipes_items.json"), items(run), StandardCharsets.UTF_8);
        Component withBar = RecipeScreen.render(layout, run, 0, LEVEL, OPPONENT,
                new TopBar.State(Controls.Control.RECIPES, false));
        Files.writeString(PREVIEW.resolveSibling("recipes_title_bar.json"),
                GsonComponentSerializer.gson().serialize(withBar), StandardCharsets.UTF_8);
    }

    @Test
    void pagesStayInRange() {
        assertEquals(1, RecipeScreen.pages(0));
        assertEquals(1, RecipeScreen.pages(5));
        assertEquals(2, RecipeScreen.pages(6));
        assertEquals(3, RecipeScreen.pages(12));

        RunState run = new RunState("Тест", content.hero("bastion"), content, new Random(3));
        int pages = RecipeScreen.pages(run.recipes().size());
        String last = plain(RecipeScreen.render(layout, run, 99, LEVEL, OPPONENT, null));
        assertTrue(last.contains("стр. " + pages + "/" + pages), last);
    }

    @Test
    void heroWithoutPortraitGetsRecipeScene() {
        RunState run = new RunState("Тест", content.hero("elma"), content, new Random(3));
        String raw = PlainTextComponentSerializer.plainText().serialize(
                RecipeScreen.render(layout, run, 0, LEVEL, OPPONENT, null));
        assertTrue(raw.startsWith(layout.background(RecipeScreen.SCREEN + BackpackScreen.NO_PORTRAIT)), "фон без портрета");
    }

    @Test
    void namesAndStatesFit() {
        ScreenLayout.Sheet names = layout.slot("recipes_name_0").sheet();
        for (RecipeDef recipe : content.recipes()) {
            String name = content.item(recipe.result()).name();
            assertFalse(ScreenTitle.fit(names, name, 10_000).contains("?"), name);
        }
        int max = layout.slot("recipes_state_0").maxWidth();
        RecipeDef any = content.recipes().get(0);
        for (CraftingEngine.HintLevel level : CraftingEngine.HintLevel.values()) {
            for (List<Boolean> got : List.of(List.of(false, false), List.of(true, false), List.of(true, true))) {
                List<ScreenTitle.Piece> line = RecipeScreen.state(new RecipeBook.Entry(any, level, got));
                assertTrue(ScreenTitle.width(layout, "recipes_state_0", line) <= max, level + " " + got);
            }
        }
        List<ScreenTitle.Piece> hints = RecipeScreen.hints(layout);
        assertTrue(ScreenTitle.width(layout, BackpackScreen.HINT_SLOT, hints) <= layout.slot(BackpackScreen.HINT_SLOT).maxWidth());
        assertTrue(text(hints).startsWith("Ингредиенты"), text(hints));
    }

    /**
     * Забег Бастиона с одним готовым рецептом: два ингредиента из двух клеток рядом в его рюкзаке
     * (перебором мест) и ещё один ингредиент другого рецепта в хранилище — начатый рецепт.
     */
    private RunState readyRun() {
        for (RecipeDef recipe : new RunState("Тест", content.hero("bastion"), content, new Random(7)).recipes()) {
            if (recipe.ingredients().size() != 2) continue;
            RunState run = new RunState("Тест", content.hero("bastion"), content, new Random(7));
            if (placeTogether(run, recipe)) {
                RecipeDef other = run.recipes().stream().filter(r -> r != recipe).findFirst().orElseThrow();
                run.storage().add(run.newInstance(content.item(other.ingredients().get(0))));
                return run;
            }
        }
        throw new AssertionError("ни один рецепт Бастиона не собрать в стартовом рюкзаке");
    }

    private static boolean placeTogether(RunState run, RecipeDef recipe) {
        BackpackGrid grid = run.grid();
        ItemInstance a = run.newInstance(run.content().item(recipe.ingredients().get(0)));
        ItemInstance b = run.newInstance(run.content().item(recipe.ingredients().get(1)));
        for (int ax = 0; ax < 9; ax++) {
            for (int ay = 0; ay < 9; ay++) {
                if (grid.place(a, ax, ay) != BackpackGrid.Result.OK) continue;
                for (int bx = 0; bx < 9; bx++) {
                    for (int by = 0; by < 9; by++) {
                        if (grid.place(b, bx, by) != BackpackGrid.Result.OK) continue;
                        if (CraftingEngine.findMatches(grid, run.recipes()).stream()
                                .anyMatch(m -> m.recipe() == recipe)) {
                            return true;
                        }
                        grid.remove(grid.find(b).orElseThrow());
                    }
                }
                grid.remove(grid.find(a).orElseThrow());
            }
        }
        return false;
    }

    /** Что лежит в слотах первой страницы — симулятор рисует иконки и числа стопок. */
    private static String items(RunState run) {
        JsonArray slots = new JsonArray();
        List<RecipeBook.Entry> entries = RecipeBook.entries(run.content(), run, true);
        for (int row = 0; row < Math.min(RecipeScreen.ROWS, entries.size()); row++) {
            RecipeBook.Entry entry = entries.get(row);
            List<RecipeBook.Group> groups = RecipeBook.groups(entry);
            int offset = 2 - groups.size();
            for (int i = 0; i < groups.size(); i++) {
                slots.add(slot(row * 9 + offset + i, groups.get(i).itemId(), groups.get(i).need()));
            }
            slots.add(slot(row * 9 + 3, entry.recipe().result(), 1));
        }
        JsonObject out = new JsonObject();
        out.add("slots", slots);
        out.add("bags", new JsonArray());
        out.add("items", new JsonArray());
        JsonArray storage = new JsonArray();
        run.storage().forEach(item -> storage.add(item.def().id()));
        out.add("storage", storage);
        return out.toString();
    }

    private static JsonObject slot(int slot, String id, int count) {
        JsonObject o = new JsonObject();
        o.addProperty("slot", slot);
        o.addProperty("id", id);
        o.addProperty("count", count);
        return o;
    }

    private static String text(List<ScreenTitle.Piece> pieces) {
        StringBuilder out = new StringBuilder();
        pieces.forEach(piece -> out.append(piece.text()));
        return out.toString();
    }
}
