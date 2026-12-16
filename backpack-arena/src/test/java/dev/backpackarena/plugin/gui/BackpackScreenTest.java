package dev.backpackarena.plugin.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.backpackarena.core.TestContent;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.model.Cell;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.run.RunState;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

/**
 * Экран рюкзака во весь экран: раскладка из ресурса совпадает со шрифтами пака, курсор встаёт ровно
 * в нужный x. Заголовок с примерными данными пишется в build/screen-preview/ — по нему
 * tools/reference_screen/simulate_title.py рисует, что покажет клиент.
 */
class BackpackScreenTest {

    private static final Path PACK_FONTS = Path.of("resourcepack/assets/backpackarena/font");
    private static final Path PREVIEW = Path.of("build/screen-preview/backpack_title.json");

    private final GameContent content = TestContent.get();
    private final ScreenLayout layout = load();

    private static ScreenLayout load() {
        try (InputStream in = BackpackScreenTest.class.getResourceAsStream("/screen/backpack.json")) {
            return ScreenLayout.load(Objects.requireNonNull(in, "нет screen/backpack.json"));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Сдвиги символов-пробелов из шрифта пака screen_space. */
    private static Map<Integer, Integer> spaceAdvances() throws IOException {
        JsonObject font = JsonParser.parseString(Files.readString(PACK_FONTS.resolve("screen_space.json"),
                StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject advances = font.getAsJsonArray("providers").get(0).getAsJsonObject().getAsJsonObject("advances");
        Map<Integer, Integer> out = new HashMap<>();
        advances.entrySet().forEach(e -> out.put(e.getKey().codePointAt(0), e.getValue().getAsInt()));
        return out;
    }

    @Test
    void spacesShiftExactly() throws IOException {
        Map<Integer, Integer> advances = spaceAdvances();
        for (int dx = -700; dx <= 700; dx++) {
            int sum = layout.spaces(dx).codePoints().map(cp -> advances.get(cp)).sum();
            assertEquals(dx, sum, "сдвиг " + dx);
        }
    }

    @Test
    void textLandsOnItsSlot() {
        ScreenLayout.Slot left = layout.slot("stat_damage");
        ScreenTitle title = new ScreenTitle(layout).text("stat_damage", "12,5", NamedTextColor.WHITE);
        assertEquals((int) left.x() + left.sheet().width("12,5"), title.cursor());

        ScreenLayout.Slot center = layout.slot("level");
        int width = center.sheet().width("7");
        title = new ScreenTitle(layout).text("level", "7", NamedTextColor.WHITE);
        assertEquals(Math.round(center.x() - width / 2.0) + width, title.cursor());

        ScreenLayout.Slot right = layout.slot("xp_percent");
        title = new ScreenTitle(layout).text("xp_percent", "40%", NamedTextColor.WHITE);
        assertEquals(Math.round(right.x()), title.cursor());
    }

    @Test
    void longTextIsCutWithEllipsis() {
        ScreenLayout.Sheet full = layout.slot("recipe_0").sheet();
        String cut = ScreenTitle.fit(full, "Очень длинное название рецепта, которое не влезет", 60);
        assertTrue(cut.endsWith("…"), cut);
        assertTrue(full.width(cut) <= 60);

        ScreenLayout.Sheet digits = layout.slot("stat_damage").sheet();
        assertEquals("12", ScreenTitle.fit(digits, "12a", 50));
        assertEquals("Ра?", ScreenTitle.fit(full, "Ра☺", 100));
    }

    @Test
    void backpackScreenShowsRunData() throws IOException {
        RunState run = new RunState("Тест", content.hero("bastion"), content, new Random(7));
        run.addRelic(content.relics().get("iron_idol"));
        run.addRelic(content.relics().get("lucky_coin"));
        run.storage().add(run.newInstance(content.item("cactus")));
        Component title = BackpackScreen.render(layout, run, null, false, new BackpackScreen.HeroLevel(7, 0.62),
                new BackpackScreen.Opponent("Эльма", "Ур. 5", "2 победы • 3 жизни"));

        // символы фона, пробелов и сдвигов между буквами — из области частного использования, их не читаем
        String plain = PlainTextComponentSerializer.plainText().serialize(title).replaceAll("[\\uE000-\\uF8FF]", "");
        assertTrue(plain.contains("Бастион"), plain);
        assertTrue(plain.contains("Танк"), plain);
        assertTrue(plain.contains("Эльма"), plain);
        assertTrue(plain.contains("2/"), "счётчик реликвий: " + plain);
        assertFalse(plain.contains("?"), "все символы есть в шрифтах: " + plain);

        Files.createDirectories(PREVIEW.getParent());
        Files.writeString(PREVIEW, GsonComponentSerializer.gson().serialize(title), StandardCharsets.UTF_8);
        Files.writeString(PREVIEW.resolveSibling("backpack_items.json"), items(run), StandardCharsets.UTF_8);

        // у игрока с модом: полоса кнопок сверху, ряд хотбара закрыт
        Component withBar = BackpackScreen.render(layout, run, null, false, new BackpackScreen.HeroLevel(7, 0.62),
                new BackpackScreen.Opponent("Эльма", "Ур. 5", "2 победы • 3 жизни"),
                new TopBar.State(Controls.Control.BACKPACK, false));
        Files.writeString(PREVIEW.resolveSibling("backpack_title_bar.json"),
                GsonComponentSerializer.gson().serialize(withBar), StandardCharsets.UTF_8);

        // подсказки внизу с предметом на курсоре и после неудачной попытки его поставить
        ItemInstance shield = run.newInstance(content.item("shield"));
        for (boolean blocked : new boolean[]{false, true}) {
            Component withHand = BackpackScreen.render(layout, run, shield, blocked, new BackpackScreen.HeroLevel(7, 0.62),
                    new BackpackScreen.Opponent("Эльма", "Ур. 5", "2 победы • 3 жизни"));
            Files.writeString(PREVIEW.resolveSibling(blocked ? "backpack_title_blocked.json" : "backpack_title_hand.json"),
                    GsonComponentSerializer.gson().serialize(withHand), StandardCharsets.UTF_8);
        }
    }

    @Test
    void heroWithoutPortraitGetsSceneBackground() throws IOException {
        RunState run = new RunState("Тест", content.hero("elma"), content, new Random(3));
        Component title = BackpackScreen.render(layout, run, null, false, new BackpackScreen.HeroLevel(2, 0.15),
                new BackpackScreen.Opponent("Бот-тренер", "", "Тренировка • раунд 1"));
        String raw = PlainTextComponentSerializer.plainText().serialize(title);
        assertTrue(raw.startsWith(layout.background("none")), "фон без портрета");
        assertFalse(raw.startsWith(layout.background("bastion")), "не портрет Бастиона");
        String json = GsonComponentSerializer.gson().serialize(title);
        Files.createDirectories(PREVIEW.getParent());
        Files.writeString(PREVIEW.resolveSibling("backpack_title_elma.json"), json, StandardCharsets.UTF_8);
        Files.writeString(PREVIEW.resolveSibling("backpack_items_elma.json"), items(run), StandardCharsets.UTF_8);
    }

    /** Что лежит в рюкзаке и хранилище — симулятор рисует это поверх фона примерно, как предметы в слотах. */
    static String items(RunState run) {
        JsonObject out = new JsonObject();
        JsonArray bags = new JsonArray();
        for (PlacedPiece bag : run.grid().bags()) {
            for (Cell cell : bag.item().shape().at(bag.x(), bag.y())) {
                JsonArray xy = new JsonArray();
                xy.add(cell.x());
                xy.add(cell.y());
                bags.add(xy);
            }
        }
        JsonArray pieces = new JsonArray();
        for (PlacedPiece piece : run.grid().items()) {
            List<Cell> cells = piece.item().shape().at(piece.x(), piece.y());
            JsonObject p = new JsonObject();
            p.addProperty("id", piece.item().def().id());
            p.addProperty("x0", cells.stream().mapToInt(Cell::x).min().orElse(0));
            p.addProperty("y0", cells.stream().mapToInt(Cell::y).min().orElse(0));
            p.addProperty("x1", cells.stream().mapToInt(Cell::x).max().orElse(0));
            p.addProperty("y1", cells.stream().mapToInt(Cell::y).max().orElse(0));
            p.addProperty("rotation", piece.item().rotation());
            pieces.add(p);
        }
        JsonArray storage = new JsonArray();
        run.storage().forEach(item -> storage.add(item.def().id()));
        out.add("bags", bags);
        out.add("items", pieces);
        out.add("storage", storage);
        return out.toString();
    }

    @Test
    void hintsFollowTheHand() {
        RunState run = new RunState("Тест", content.hero("bastion"), content, new Random(7));
        String empty = text(BackpackScreen.hints(layout, run, null, false));
        assertTrue(empty.startsWith("ЛКМ — взять"), empty);

        ItemInstance sword = run.newInstance(content.item("wooden_sword"));
        String holding = text(BackpackScreen.hints(layout, run, sword, false));
        assertTrue(holding.startsWith("«" + sword.def().name() + "» на курсоре"), holding);
        assertTrue(holding.contains("ЛКМ — поставить"), holding);
        assertTrue(holding.contains("«Продать» — +" + sword.def().sellPrice(content.economy().sellRatio()) + " зол."),
                holding);

        String blocked = text(BackpackScreen.hints(layout, run, sword, true));
        assertTrue(blocked.startsWith("«" + sword.def().name() + "» не встаёт"), blocked);
        assertTrue(blocked.contains("ЛКМ — в другое место"), blocked);
    }

    @Test
    void hintsFitTheirPlaceForEveryItem() {
        RunState run = new RunState("Тест", content.hero("bastion"), content, new Random(7));
        int max = layout.slot("hint").maxWidth();
        for (ItemDef def : content.allItems()) {
            ItemInstance item = run.newInstance(def);
            for (boolean blocked : new boolean[]{false, true}) {
                List<ScreenTitle.Piece> line = BackpackScreen.hints(layout, run, item, blocked);
                assertTrue(ScreenTitle.width(layout, "hint", line) <= max, def.id() + ": " + text(line));
                // ничего важного не отброшено: клавиша, поворот (если можно) и цена продажи
                assertTrue(text(line).contains("ЛКМ"), def.id() + ": " + text(line));
                assertEquals(def.rotatable(), text(line).contains("ПКМ — повернуть"), def.id() + ": " + text(line));
                assertEquals(!blocked, text(line).contains("«Продать»"), def.id() + ": " + text(line));
                assertFalse(text(line).contains("?"), def.id() + ": " + text(line));
            }
        }
    }

    private static String text(List<ScreenTitle.Piece> pieces) {
        StringBuilder out = new StringBuilder();
        pieces.forEach(piece -> out.append(piece.text()));
        return out.toString();
    }

    @Test
    void numbersAndPlurals() {
        assertEquals("12,5", BackpackScreen.number(12.46));
        assertEquals("45", BackpackScreen.number(45.0));
        assertEquals("1", BackpackScreen.number(0.96));
        assertEquals("150", BackpackScreen.number(149.6));
        assertEquals("62%", BackpackScreen.percent(0.62));
        assertEquals("победа", BackpackScreen.plural(21, "победа", "победы", "побед"));
        assertEquals("победы", BackpackScreen.plural(3, "победа", "победы", "побед"));
        assertEquals("побед", BackpackScreen.plural(12, "победа", "победы", "побед"));
    }
}
