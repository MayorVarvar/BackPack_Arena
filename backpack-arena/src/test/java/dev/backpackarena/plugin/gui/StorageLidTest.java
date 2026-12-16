package dev.backpackarena.plugin.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.TestContent;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.client.ScreenZone;
import dev.backpackarena.plugin.client.ZoneSet;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.stream.IntStream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

/**
 * Сворачиваемое хранилище: кадры крышки и стрелка ярлыка в заголовке, надпись на закрытой крышке, зоны
 * мода (ярлык всегда, крышка — пока свёрнуто) и спрятанные клетки. Заголовки кадров пишутся в
 * build/screen-preview/ для simulate_title.py.
 */
class StorageLidTest {

    private static final Path PREVIEW = Path.of("build/screen-preview/storage_closed_title.json");

    private final GameContent content = TestContent.get();
    private final ScreenLayout layout = load();

    private static ScreenLayout load() {
        try (InputStream in = StorageLidTest.class.getResourceAsStream("/screen/backpack.json")) {
            return ScreenLayout.load(Objects.requireNonNull(in, "нет screen/backpack.json"));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Как в BackpackScreenTest: те же реликвии и кактус в хранилище — превью сравниваются один к одному. */
    private RunState run() {
        RunState run = new RunState("Тест", content.hero("bastion"), content, new Random(7));
        run.addRelic(content.relics().get("iron_idol"));
        run.addRelic(content.relics().get("lucky_coin"));
        run.storage().add(run.newInstance(content.item("cactus")));
        return run;
    }

    private Component render(RunState run, int cover) {
        return BackpackScreen.render(layout, run, null, false, new BackpackScreen.HeroLevel(7, 0.62),
                new BackpackScreen.Opponent("Эльма", "Ур. 5", "2 победы • 3 жизни"),
                new TopBar.State(Controls.Control.BACKPACK, false, cover));
    }

    @Test
    void layoutHasLidFramesAndArrows() {
        ScreenLayout.Lid lid = layout.lid().orElseThrow();
        assertEquals(StorageLid.FRAMES, lid.frames().size(), "кадров столько же, сколько шагов сдвига");
        for (ScreenLayout.Frame frame : lid.frames()) {
            assertEquals(lid.area().width(), frame.advance(), "каждый кадр во всю ширину крышки");
        }
        assertTrue(layout.hasSlot(StorageLid.COUNT_SLOT));
    }

    @Test
    void openStorageShowsOnlyArrowDown() {
        ScreenLayout.Lid lid = layout.lid().orElseThrow();
        String raw = PlainTextComponentSerializer.plainText().serialize(render(run(), 0));
        assertTrue(raw.contains(lid.down()), "▼ — свернуть");
        assertFalse(raw.contains(lid.up()));
        for (ScreenLayout.Frame frame : lid.frames()) {
            assertFalse(raw.contains(frame.glyphs()), "крышки нет");
        }
    }

    @Test
    void framesSlideAndClosedLidTellsCount() throws IOException {
        ScreenLayout.Lid lid = layout.lid().orElseThrow();
        RunState run = run();
        for (int cover = 1; cover <= StorageLid.FRAMES; cover++) {
            Component title = render(run, cover);
            String raw = PlainTextComponentSerializer.plainText().serialize(title);
            assertTrue(raw.contains(lid.frames().get(cover - 1).glyphs()), "кадр " + cover);
            assertTrue(raw.contains(lid.up()), "▲ — открыть");
            String plain = raw.replaceAll("[\\uE000-\\uF8FF]", "");
            String count = StorageLid.count(run.storage().size());
            assertEquals(cover == StorageLid.FRAMES, plain.contains(count), "надпись только на закрытой: " + plain);
            Files.createDirectories(PREVIEW.getParent());
            Files.writeString(PREVIEW.resolveSibling("storage_frame_" + cover + "_title.json"),
                    GsonComponentSerializer.gson().serialize(title), StandardCharsets.UTF_8);
        }
        Files.writeString(PREVIEW, GsonComponentSerializer.gson().serialize(render(run, StorageLid.FRAMES)),
                StandardCharsets.UTF_8);
    }

    @Test
    void zonesFollowTheLid() {
        RunState run = run();
        int rows = 6;
        ZoneSet open = TopBar.zones(layout, run, false, 0, rows);
        assertTrue(open.zone(StorageLid.TAB).isPresent(), "ярлык кликается всегда");
        assertTrue(open.zone(StorageLid.LID).isEmpty(), "крышки нет — зоны нет");
        assertEquals(IntStream.rangeClosed(81, 89).boxed().toList(), open.hiddenSlots(), "спрятан только хотбар");

        ZoneSet closed = TopBar.zones(layout, run, false, StorageLid.FRAMES, rows);
        ScreenZone lid = closed.zone(StorageLid.LID).orElseThrow();
        ScreenLayout.Window window = layout.buttonBar().orElseThrow().window();
        // крышка закрывает все три ряда хранилища: слоты окна с y 138 по 192 (px окна)
        assertTrue(lid.y() <= 138 && lid.y() + lid.height() >= 138 + 54, lid.toString());
        assertTrue(lid.x() <= 7 && lid.x() + lid.width() >= 7 + 162, lid.toString());
        assertEquals(window.width(), closed.windowWidth());
        List<Integer> hidden = closed.hiddenSlots();
        assertTrue(hidden.containsAll(IntStream.range(54, 81).boxed().toList()), "клетки хранилища спрятаны");
        assertTrue(hidden.containsAll(IntStream.rangeClosed(81, 89).boxed().toList()), "и хотбар");
        assertEquals("Открыть хранилище", closed.zone(StorageLid.TAB).orElseThrow().lines().get(0));
        assertEquals("Свернуть хранилище", open.zone(StorageLid.TAB).orElseThrow().lines().get(0));
    }

    @Test
    void countReadsWell() {
        assertEquals("Хранилище пусто", StorageLid.count(0));
        assertEquals("В хранилище: 7", StorageLid.count(7));
        assertEquals("В хранилище: 1", StorageLid.count(run().storage().size()));
        ScreenLayout.Slot slot = layout.slot(StorageLid.COUNT_SLOT);
        assertTrue(slot.sheet().width(StorageLid.count(27)) <= slot.maxWidth());
        assertTrue(slot.sheet().width(StorageLid.count(0)) <= slot.maxWidth());
    }
}
