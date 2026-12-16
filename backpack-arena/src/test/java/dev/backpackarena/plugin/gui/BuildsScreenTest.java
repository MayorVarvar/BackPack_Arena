package dev.backpackarena.plugin.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.backpackarena.core.TestContent;
import dev.backpackarena.core.build.SavedBuild;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.progression.Loadout;
import dev.backpackarena.core.run.RunState;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

/**
 * Сборки во весь экран: разбор выбранной (состояние, дата и состав) влезает в свои места, рамка встаёт
 * на выбранную карточку, просмотр считает раскладку сборки, а не рюкзака игрока. Заголовки с примерными
 * данными пишутся в build/screen-preview/ для simulate_title.py.
 */
class BuildsScreenTest {

    private static final Path PREVIEW = Path.of("build/screen-preview/builds_title.json");
    private static final long TIME = 1_763_650_000_000L;
    private static final BackpackScreen.HeroLevel LEVEL = new BackpackScreen.HeroLevel(7, 0.62);
    private static final BackpackScreen.Opponent OPPONENT =
            new BackpackScreen.Opponent("Эльма", "Ур. 5", "2 победы • 3 жизни");

    private final GameContent content = TestContent.get();
    private final ScreenLayout layout = load();

    private static ScreenLayout load() {
        try (InputStream in = BuildsScreenTest.class.getResourceAsStream("/screen/backpack.json")) {
            return ScreenLayout.load(Objects.requireNonNull(in, "нет screen/backpack.json"));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String plain(Component title) {
        // символы фона, пробелов и сдвигов между буквами — из области частного использования, их не читаем
        return PlainTextComponentSerializer.plainText().serialize(title).replaceAll("[\\uE000-\\uF8FF]", "");
    }

    private RunState run() {
        RunState run = new RunState("Тест", content.hero("bastion"), content, new Random(7));
        run.addRelic(content.relics().get("iron_idol"));
        return run;
    }

    /** Сборка своего рюкзака (всё есть), с лишним предметом (есть не всё) и чужого героя. */
    private List<SavedBuild> builds(RunState run) {
        List<SavedBuild> out = new ArrayList<>();
        SavedBuild own = SavedBuild.of(run, "Бастион · раунд 7", TIME).withId(1);
        out.add(own);
        List<SavedBuild.Piece> more = new ArrayList<>(own.items());
        more.add(new SavedBuild.Piece("diamond", 8, 5, 0));
        out.add(new SavedBuild(2, "Алмазный танк", "bastion", own.bags(), more, own.relics(), TIME - 86_400_000L));
        RunState elma = new RunState("Тест", content.hero("elma"), content, new Random(3));
        out.add(SavedBuild.of(elma, "Эльма · раунд 4", TIME - 2 * 86_400_000L).withId(3));
        return out;
    }

    @Test
    void layoutKnowsTheBuilds() {
        assertTrue(BuildsScreen.fits(layout), "фоны builds:none и build:none, строки и рамка выбора");
        for (String slot : List.of("builds_count", "builds_name", "builds_state", "builds_meta", "builds_apply",
                "builds_view", "builds_delete", "builds_save")) {
            assertTrue(layout.hasSlot(slot), slot);
        }
        assertEquals(2, layout.mark(BuildsScreen.SELECT).orElseThrow().rows().size(), "рамка на обе строки карточек");
    }

    @Test
    void buildsScreenShowsSelectedBuild() throws IOException {
        RunState run = run();
        List<SavedBuild> builds = builds(run);
        Component title = BuildsScreen.render(layout, run, null, new BuildsScreen.Page(builds, 0, false, 18),
                LEVEL, OPPONENT, null);
        String raw = PlainTextComponentSerializer.plainText().serialize(title);
        assertTrue(raw.startsWith(layout.background(BuildsScreen.SCREEN + "bastion")), "фон сборок с Бастионом");
        String text = plain(title);
        for (String expected : List.of("Бастион · раунд 7", "• всё есть", "3/18", "Разложить", "Смотреть", "Удалить",
                "Сохранить текущую", "реликвий 1")) {
            assertTrue(text.contains(expected), expected + ": " + text);
        }
        assertFalse(text.contains("?"), "все символы есть в шрифтах: " + text);
        String json = GsonComponentSerializer.gson().serialize(title);
        assertTrue(json.contains("sb_mark_build_select_0"), "рамка на первой строке карточек");

        Files.createDirectories(PREVIEW.getParent());
        Files.writeString(PREVIEW, json, StandardCharsets.UTF_8);
        Files.writeString(PREVIEW.resolveSibling("builds_items.json"), items(run, builds, 1), StandardCharsets.UTF_8);
        Component withBar = BuildsScreen.render(layout, run, null, new BuildsScreen.Page(builds, 1, false, 18),
                LEVEL, OPPONENT, new TopBar.State(Controls.Control.BUILDS, false));
        Files.writeString(PREVIEW.resolveSibling("builds_title_bar.json"),
                GsonComponentSerializer.gson().serialize(withBar), StandardCharsets.UTF_8);
    }

    @Test
    void stateTellsWhatIsMissing() {
        RunState run = run();
        List<SavedBuild> builds = builds(run);
        String partial = plain(BuildsScreen.render(layout, run, null, new BuildsScreen.Page(builds, 1, false, 18),
                LEVEL, OPPONENT, null));
        BuildInfo.Owned owned = BuildInfo.owned(builds.get(1), run, null);
        assertEquals(owned.total() - 1, owned.have(), "нет только алмаза");
        assertTrue(partial.contains("• есть " + owned.have() + " из " + owned.total()), partial);

        String other = plain(BuildsScreen.render(layout, run, null, new BuildsScreen.Page(builds, 2, false, 18),
                LEVEL, OPPONENT, null));
        assertTrue(other.contains("другой герой"), other);
    }

    @Test
    void frameFollowsTheSelection() {
        RunState run = run();
        List<SavedBuild> builds = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            builds.add(SavedBuild.of(run, "Сборка " + i, TIME - i).withId(i + 1));
        }
        String second = GsonComponentSerializer.gson().serialize(BuildsScreen.render(layout, run, null,
                new BuildsScreen.Page(builds, 10, false, 18), LEVEL, OPPONENT, null));
        assertTrue(second.contains("sb_mark_build_select_1"), "11-я карточка — на второй строке");
        assertFalse(second.contains("sb_mark_build_select_0"));
    }

    @Test
    void emptyFullAndArmed() {
        RunState run = run();
        String empty = plain(BuildsScreen.render(layout, run, null, new BuildsScreen.Page(List.of(), 0, false, 18),
                LEVEL, OPPONENT, null));
        assertTrue(empty.contains("Сборок пока нет"), empty);
        assertTrue(empty.contains("Сохраните рюкзак кнопкой ниже"), empty);

        List<SavedBuild> builds = builds(run);
        String full = plain(BuildsScreen.render(layout, run, null, new BuildsScreen.Page(builds, 0, false, 3),
                LEVEL, OPPONENT, null));
        assertTrue(full.contains("Мест нет — удалите старую"), full);
        String armed = plain(BuildsScreen.render(layout, run, null, new BuildsScreen.Page(builds, 0, true, 18),
                LEVEL, OPPONENT, null));
        assertTrue(armed.contains("Точно?"), armed);
    }

    @Test
    void metaFitsWithEverything() {
        SavedBuild big = new SavedBuild(9, "Очень длинное название сборки", "bastion",
                List.of(new SavedBuild.Piece("a", 0, 0, 0), new SavedBuild.Piece("b", 0, 0, 0)),
                Collections.nCopies(24, new SavedBuild.Piece("c", 0, 0, 0)),
                List.of("a", "b", "c"), TIME);
        String meta = BuildsScreen.meta(layout, big);
        assertTrue(meta.contains("предметов 24"), meta);
        assertTrue(ScreenTitle.width(layout, "builds_meta", List.of(new ScreenTitle.Piece(meta, BackpackScreen.HINT_TEXT)))
                <= layout.slot("builds_meta").maxWidth(), meta);
        for (BuildInfo.Owned owned : List.of(new BuildInfo.Owned(24, 26, true), new BuildInfo.Owned(26, 26, true),
                new BuildInfo.Owned(0, 26, false))) {
            assertTrue(ScreenTitle.width(layout, "builds_state", BuildsScreen.state(owned))
                    <= layout.slot("builds_state").maxWidth(), owned.toString());
        }
    }

    @Test
    void viewShowsTheBuildNotTheBackpack() throws IOException {
        RunState run = run();
        SavedBuild build = builds(run).get(0);
        RunState view = BuildInfo.view(content, build, run.hero(), Loadout.NONE);
        assertEquals(build.items().size(), view.grid().items().size());
        assertEquals(build.bags().size(), view.grid().bags().size());
        assertTrue(view.storage().isEmpty());
        assertEquals(1, view.relics().size());

        Component title = BuildsScreen.renderView(layout, view, build.name(), true, LEVEL, OPPONENT, null);
        String raw = PlainTextComponentSerializer.plainText().serialize(title);
        assertTrue(raw.startsWith(layout.background(BuildsScreen.VIEW + "bastion")), "фон просмотра сборки");
        String text = plain(title);
        assertTrue(text.contains("— просмотр"), text);
        assertTrue(text.contains("ПКМ — разложить так"), text);
        Files.createDirectories(PREVIEW.getParent());
        Files.writeString(PREVIEW.resolveSibling("build_view_title.json"), GsonComponentSerializer.gson().serialize(title),
                StandardCharsets.UTF_8);
        Files.writeString(PREVIEW.resolveSibling("build_view_items.json"), BackpackScreenTest.items(view),
                StandardCharsets.UTF_8);

        RunState elma = BuildInfo.view(content, builds(run).get(2), run.hero(), Loadout.NONE);
        assertEquals("elma", elma.hero().id(), "герой сборки, а не игрока");
        String other = plain(BuildsScreen.renderView(layout, elma, "Эльма", false, LEVEL, OPPONENT, null));
        assertTrue(other.contains("сборка другого героя"), other);
    }

    /** Значки карточек и предметы выбранной сборки по слотам — для simulate_title.py. */
    private static String items(RunState run, List<SavedBuild> builds, int selected) {
        JsonArray slots = new JsonArray();
        for (int i = 0; i < builds.size(); i++) {
            slots.add(slot(i, "hero_" + builds.get(i).hero()));
        }
        List<SavedBuild.Piece> pieces = builds.get(selected).items();
        for (int i = 0; i < Math.min(9, pieces.size()); i++) {
            slots.add(slot(27 + i, pieces.get(i).item()));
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
