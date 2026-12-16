package dev.backpackarena.plugin.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.backpackarena.core.TestContent;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.model.Rarity;
import dev.backpackarena.core.model.RelicDef;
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
 * Выбор реликвии во весь экран: названия карточек и описания всех реликвий влезают в свои места,
 * рамка встаёт на выбранную карточку, ряд «могут выпасть» без своих и предложенных. Заголовки с
 * примерными данными пишутся в build/screen-preview/ для simulate_title.py.
 */
class RelicScreenTest {

    private static final Path PREVIEW = Path.of("build/screen-preview/relic_title.json");
    private static final BackpackScreen.HeroLevel LEVEL = new BackpackScreen.HeroLevel(7, 0.62);
    private static final BackpackScreen.Opponent OPPONENT =
            new BackpackScreen.Opponent("Эльма", "Ур. 5", "2 победы • 3 жизни");

    private final GameContent content = TestContent.get();
    private final ScreenLayout layout = load();

    private static ScreenLayout load() {
        try (InputStream in = RelicScreenTest.class.getResourceAsStream("/screen/backpack.json")) {
            return ScreenLayout.load(Objects.requireNonNull(in, "нет screen/backpack.json"));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String plain(Component title) {
        // символы фона, пробелов и сдвигов между буквами — из области частного использования, их не читаем
        return PlainTextComponentSerializer.plainText().serialize(title).replaceAll("[\\uE000-\\uF8FF]", "");
    }

    /** Бастион с одной реликвией; «Камень сердца» прокачан до 2-го уровня. */
    private RunState run() {
        Loadout loadout = new Loadout(7, Map.of(), 1, Set.of(), Map.of(), Map.of("heart_stone", 2));
        RunState run = new RunState("Тест", content.hero("bastion"), content, new Random(7), loadout);
        run.addRelic(content.relics().get("blood_amulet"));
        return run;
    }

    private List<RelicDef> choices() {
        return List.of(content.relics().get("iron_idol"), content.relics().get("second_wind"),
                content.relics().get("heart_stone"));
    }

    @Test
    void layoutKnowsTheRelicScreen() {
        assertTrue(RelicScreen.fits(layout), "фоны relic:none, строки и рамка выбора");
        for (String slot : List.of("relic_round", "relic_card_0_m", "relic_card_2_1", "relic_name", "relic_tag",
                "relic_desc_0", "relic_desc_1", "relic_take")) {
            assertTrue(layout.hasSlot(slot), slot);
        }
        assertEquals(1, layout.mark(RelicScreen.SELECT).orElseThrow().rows().size(), "рамка на всю карточку");
    }

    @Test
    void relicScreenShowsSelectedRelic() throws IOException {
        RunState run = run();
        Component title = RelicScreen.render(layout, run, choices(), 1, LEVEL, OPPONENT, null);
        String raw = PlainTextComponentSerializer.plainText().serialize(title);
        assertTrue(raw.startsWith(layout.background(RelicScreen.SCREEN + "bastion")), "фон реликвии с Бастионом");
        String text = plain(title);
        for (String expected : List.of("Железный", "идол", "Второе", "дыхание", "Камень", "сердца",
                "эпическая", "Взять «Второе дыхание»", "раунд " + run.round(), "Нижний ряд")) {
            assertTrue(text.contains(expected), expected + ": " + text);
        }
        assertFalse(text.contains("?"), "все символы есть в шрифтах: " + text);
        String json = GsonComponentSerializer.gson().serialize(title);
        assertTrue(json.contains("sb_mark_relic_select_0"), "рамка выбранной карточки");

        Files.createDirectories(PREVIEW.getParent());
        Files.writeString(PREVIEW, json, StandardCharsets.UTF_8);
        Files.writeString(PREVIEW.resolveSibling("relic_items.json"), items(run, choices()), StandardCharsets.UTF_8);
        Component withBar = RelicScreen.render(layout, run, choices(), 2, LEVEL, OPPONENT,
                new TopBar.State(null, false));
        Files.writeString(PREVIEW.resolveSibling("relic_title_bar.json"),
                GsonComponentSerializer.gson().serialize(withBar), StandardCharsets.UTF_8);
    }

    @Test
    void tagShowsRarityAndLevelWhenItFits() {
        RunState run = run();
        String seal = plain(RelicScreen.render(layout, run, choices(), 2, LEVEL, OPPONENT, null));
        assertTrue(seal.contains("эпическая · ур. 2"), seal);

        RelicDef longest = content.relics().values().stream()
                .max((a, b) -> Integer.compare(a.name().length(), b.name().length())).orElseThrow();
        List<ScreenTitle.Piece> tag = RelicScreen.tag(layout, longest, 3);
        ScreenLayout.Slot name = layout.slot("relic_name");
        assertTrue(name.sheet().width(longest.name()) <= name.maxWidth(), "название целиком: " + longest.name());
        assertTrue(ScreenTitle.width(layout, "relic_tag", tag) + name.sheet().width(longest.name()) <= name.maxWidth(),
                "метка не наезжает на название: " + tag);
    }

    @Test
    void everyDescriptionFitsTwoLines() {
        ScreenLayout.Slot slot = layout.slot("relic_desc_0");
        for (RelicDef relic : content.relics().values()) {
            String text = RelicScreen.printable(slot.sheet(), relic.description());
            List<String> lines = RelicScreen.wrap(slot.sheet(), text, slot.maxWidth(), 2);
            assertTrue(lines.size() <= 2, relic.id() + ": " + lines);
            for (String line : lines) {
                assertTrue(slot.sheet().width(line) <= slot.maxWidth(), relic.id() + ": " + line);
            }
            assertEquals(text, String.join(" ", lines), "ничего не потеряно: " + relic.id());
        }
        assertEquals("Бонусы звёздных клеток сильнее на 50%.",
                RelicScreen.printable(slot.sheet(), "Бонусы звёздных клеток (★) сильнее на 50%."));
    }

    @Test
    void cardNamesAndRaritiesFit() {
        ScreenLayout.Slot card = layout.slot("relic_card_1_m");
        int cut = 0;
        for (RelicDef relic : content.relics().values()) {
            List<String> lines = RelicScreen.wrap(card.sheet(), relic.name(), card.maxWidth(), 2);
            assertTrue(lines.size() <= 2, relic.id() + ": " + lines);
            if (lines.stream().anyMatch(line -> card.sheet().width(line) > card.maxWidth())) cut++;
        }
        assertTrue(cut <= 1, "многоточие — не больше чем у одной реликвии (Обсидиановый наконечник): " + cut);
        ScreenLayout.Slot tag = layout.slot("relic_tag");
        for (Rarity rarity : Rarity.values()) {
            assertTrue(tag.sheet().width(RelicScreen.rarity(rarity).toLowerCase()) <= tag.maxWidth(), rarity.name());
        }
        for (RelicDef relic : content.relics().values()) {
            ScreenLayout.Slot take = layout.slot("relic_take");
            assertTrue(take.sheet().width(RelicScreen.take(layout, relic)) <= take.maxWidth(), relic.id());
        }
    }

    @Test
    void laterSkipsOwnedOfferedAndOtherHeroes() {
        RunState run = run();
        List<RelicDef> later = RelicScreen.later(run, choices());
        assertTrue(later.size() <= RelicScreen.LATER, "влезает в ряд: " + later.size());
        for (RelicDef relic : later) {
            assertTrue(relic.availableFor("bastion"), relic.id());
            assertFalse(relic.id().equals("blood_amulet"), "своя реликвия");
            assertFalse(choices().stream().anyMatch(c -> c.id().equals(relic.id())), "на выбор: " + relic.id());
        }
        assertTrue(later.get(0).hero() != null, "сначала реликвии героя");
        long available = content.relics().values().stream().filter(r -> r.availableFor("bastion")).count();
        assertEquals(available - 1 - choices().size(), later.size());
    }

    @Test
    void noSelectionAsksToChoose() {
        String text = plain(RelicScreen.render(layout, run(), choices(), -1, LEVEL, OPPONENT, null));
        assertTrue(text.contains("Выберите реликвию"), text);
        assertTrue(text.contains("Сначала выберите карточку"), text);
    }

    @Test
    void cardSlotsMapBack() {
        for (int card = 0; card < RelicScreen.CARDS; card++) {
            for (int slot : RelicScreenMenu.card(card)) {
                assertEquals(card, RelicScreenMenu.cardAt(slot), "слот " + slot);
            }
        }
        assertEquals(-1, RelicScreenMenu.cardAt(18), "разбор — не карточка");
    }

    /** Значки карточек и ряда «могут выпасть» по слотам — для simulate_title.py. */
    private static String items(RunState run, List<RelicDef> choices) {
        JsonArray slots = new JsonArray();
        for (int i = 0; i < choices.size(); i++) {
            slots.add(slot(i * 3 + 1, "relic_" + choices.get(i).id()));
        }
        List<RelicDef> later = RelicScreen.later(run, choices);
        for (int i = 0; i < later.size(); i++) {
            slots.add(slot(36 + i, "relic_" + later.get(i).id()));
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

    private static JsonObject slot(int slot, String id) {
        JsonObject o = new JsonObject();
        o.addProperty("slot", slot);
        o.addProperty("id", id);
        o.addProperty("count", 1);
        return o;
    }
}
