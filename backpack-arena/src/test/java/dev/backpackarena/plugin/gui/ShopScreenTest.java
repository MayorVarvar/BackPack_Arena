package dev.backpackarena.plugin.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.backpackarena.core.TestContent;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.economy.Shop;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.progression.Loadout;
import dev.backpackarena.core.run.RunState;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

/**
 * Магазин во весь экран: строки шансов, плашек и подсказок влезают в свои места при любых данных, фон —
 * вариант «shop:». Заголовок с примерными данными пишется в build/screen-preview/ для simulate_title.py.
 */
class ShopScreenTest {

    private static final Path PREVIEW = Path.of("build/screen-preview/shop_title.json");
    private static final BackpackScreen.HeroLevel LEVEL = new BackpackScreen.HeroLevel(7, 0.62);
    private static final BackpackScreen.Opponent OPPONENT =
            new BackpackScreen.Opponent("Эльма", "Ур. 5", "2 победы • 3 жизни");
    private static final List<String> PLATES = List.of("shop_reroll", "shop_hammer", "shop_banish", "shop_buyback");

    private final GameContent content = TestContent.get();
    private final ScreenLayout layout = load();

    private static ScreenLayout load() {
        try (InputStream in = ShopScreenTest.class.getResourceAsStream("/screen/backpack.json")) {
            return ScreenLayout.load(Objects.requireNonNull(in, "нет screen/backpack.json"));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Аккаунт с открытым камнем изгнания. */
    private RunState run(String hero, int seed) {
        Loadout loadout = new Loadout(1, Map.of(), content.progression().banishLevel(), Set.of());
        return new RunState("Тест", content.hero(hero), content, new Random(seed), loadout);
    }

    private static String plain(Component title) {
        // символы фона, пробелов и сдвигов между буквами — из области частного использования, их не читаем
        return PlainTextComponentSerializer.plainText().serialize(title).replaceAll("[\\uE000-\\uF8FF]", "");
    }

    @Test
    void layoutKnowsTheShop() {
        assertTrue(ShopScreen.fits(layout), "раскладка с фоном shop:none и плашками");
        for (String slot : PLATES) {
            assertTrue(layout.hasSlot(slot), slot);
        }
        assertTrue(layout.hasSlot("shop_odds"));
        assertTrue(layout.hasSlot("shop_round"));
    }

    @Test
    void shopScreenShowsRunData() throws IOException {
        RunState run = run("bastion", 7);
        run.addRelic(content.relics().get("iron_idol"));
        ItemInstance sold = run.newInstance(content.item("cactus"));
        run.storage().add(sold);
        run.shop().sell(sold);

        Component title = ShopScreen.render(layout, run, null, false, LEVEL, OPPONENT, null);
        String raw = PlainTextComponentSerializer.plainText().serialize(title);
        assertTrue(raw.startsWith(layout.background(ShopScreen.SCREEN + "bastion")), "фон магазина с Бастионом");

        String text = plain(title);
        for (String expected : List.of("Бастион", "Эльма", "раунд 1", "Обновить", "Крафт", "Изгнание", "Выкуп")) {
            assertTrue(text.contains(expected), expected + ": " + text);
        }
        assertFalse(text.contains("?"), "все символы есть в шрифтах: " + text);

        Files.createDirectories(PREVIEW.getParent());
        Files.writeString(PREVIEW, GsonComponentSerializer.gson().serialize(title), StandardCharsets.UTF_8);
        Files.writeString(PREVIEW.resolveSibling("shop_items.json"), items(run), StandardCharsets.UTF_8);

        // у игрока с модом: полоса кнопок сверху, вкладка «Магазин» подсвечена
        Component withBar = ShopScreen.render(layout, run, null, false, LEVEL, OPPONENT,
                new TopBar.State(Controls.Control.SHOP, false));
        Files.writeString(PREVIEW.resolveSibling("shop_title_bar.json"),
                GsonComponentSerializer.gson().serialize(withBar), StandardCharsets.UTF_8);

        // взведённое изгнание: плашка «Отмена», подсказка про изгнание
        Component armed = ShopScreen.render(layout, run, null, true, LEVEL, OPPONENT, null);
        String armedText = plain(armed);
        assertTrue(armedText.contains("Отмена"), armedText);
        assertTrue(armedText.contains("Изгнание:"), armedText);
        Files.writeString(PREVIEW.resolveSibling("shop_title_banish.json"),
                GsonComponentSerializer.gson().serialize(armed), StandardCharsets.UTF_8);
    }

    @Test
    void heroWithoutPortraitGetsShopScene() {
        RunState run = run("elma", 3);
        String raw = PlainTextComponentSerializer.plainText().serialize(
                ShopScreen.render(layout, run, null, false, LEVEL, OPPONENT, null));
        assertTrue(raw.startsWith(layout.background(ShopScreen.SCREEN + BackpackScreen.NO_PORTRAIT)), "фон без портрета");
    }

    @Test
    void oddsFitEveryRound() {
        RunState run = run("bastion", 11);
        int max = layout.slot("shop_odds").maxWidth();
        for (int round = 1; round <= 30 && !run.isFinished(); round++) {
            List<ScreenTitle.Piece> line = ShopScreen.odds(layout, run);
            String text = text(line);
            assertTrue(ScreenTitle.width(layout, "shop_odds", line) <= max, "раунд " + run.round() + ": " + text);
            assertTrue(text.contains("%"), text);
            assertFalse(text.contains("?"), text);
            run.finishRound(RunState.Outcome.DRAW);
        }
    }

    @Test
    void platesFitWithAnyPrices() {
        RunState run = run("bastion", 5);
        run.addGold(500);
        for (int i = 0; i < 12; i++) {
            run.shop().reroll();    // цена обновления растёт
        }
        for (boolean armed : new boolean[]{false, true}) {
            Component title = ShopScreen.render(layout, run, null, armed, LEVEL, OPPONENT, null);
            String text = plain(title);
            assertTrue(text.contains("Обновить") && text.contains("Крафт") && text.contains("Выкуп"), text);
        }
        // название плашки не обрезается никогда: цена — только если влезает
        for (String slot : PLATES) {
            int width = ScreenTitle.width(layout, slot, List.of(new ScreenTitle.Piece("Изгнание 999", BackpackScreen.COUNT)));
            assertTrue(ScreenTitle.width(layout, slot, List.of(new ScreenTitle.Piece("Изгнание", BackpackScreen.COUNT)))
                    <= layout.slot(slot).maxWidth(), slot + ": " + width);
        }
    }

    @Test
    void hintsFitForEveryItem() {
        RunState run = run("bastion", 7);
        int max = layout.slot(BackpackScreen.HINT_SLOT).maxWidth();
        String idle = text(ShopScreen.hints(layout, run, null, false));
        assertTrue(idle.startsWith("ЛКМ — купить"), idle);
        String armed = text(ShopScreen.hints(layout, run, null, true));
        assertTrue(armed.startsWith("Изгнание:"), armed);
        for (ItemDef def : content.allItems()) {
            ItemInstance item = run.newInstance(def);
            List<ScreenTitle.Piece> line = ShopScreen.hints(layout, run, item, false);
            String text = text(line);
            assertTrue(ScreenTitle.width(layout, BackpackScreen.HINT_SLOT, line) <= max, def.id() + ": " + text);
            assertTrue(text.contains("на курсоре"), def.id() + ": " + text);
            assertTrue(text.contains("«Рюкзак»"), def.id() + ": " + text);
            assertFalse(text.contains("?"), def.id() + ": " + text);
        }
    }

    @Test
    void cardSlotsMapBack() {
        for (int index = 0; index < 5; index++) {
            for (int row = 0; row < 3; row++) {
                assertEquals(index, ShopScreenMenu.offerAt(ShopScreenMenu.offerSlot(index, row)));
            }
        }
        assertEquals(-1, ShopScreenMenu.offerAt(1), "промежуток между карточками");
        assertEquals(-1, ShopScreenMenu.offerAt(27), "строка шансов");
        assertEquals(-1, ShopScreenMenu.offerAt(36), "плашка «Обновить»");
    }

    @Test
    void rerollLoreTellsOddsAndIncome() {
        RunState run = run("bastion", 7);
        List<String> lore = ShopScreen.rerollLore(run);
        assertTrue(lore.stream().anyMatch(line -> line.startsWith("Шансы: ")), lore.toString());
        assertTrue(lore.stream().anyMatch(line -> line.startsWith("Золото в следующем раунде: ")), lore.toString());
    }

    /** Товары витрины — симулятор рисует их иконки в слотах карточек. */
    private static String items(RunState run) {
        JsonObject out = new JsonObject();
        JsonArray offers = new JsonArray();
        for (Shop.Offer offer : run.shop().offers()) {
            JsonObject o = new JsonObject();
            o.addProperty("id", offer == null ? "" : offer.item().id());
            o.addProperty("rarity", offer == null ? "" : offer.item().rarity().name().toLowerCase(java.util.Locale.ROOT));
            o.addProperty("price", offer == null ? 0 : run.shop().priceOf(offer));
            offers.add(o);
        }
        out.add("offers", offers);
        out.add("bags", new JsonArray());
        out.add("items", new JsonArray());
        JsonArray storage = new JsonArray();
        run.storage().forEach(item -> storage.add(item.def().id()));
        out.add("storage", storage);
        return out.toString();
    }

    private static String text(List<ScreenTitle.Piece> pieces) {
        StringBuilder out = new StringBuilder();
        pieces.forEach(piece -> out.append(piece.text()));
        return out.toString();
    }
}
