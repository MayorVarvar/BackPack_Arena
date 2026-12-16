package dev.backpackarena.plugin.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.TestContent;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.client.ScreenZone;
import dev.backpackarena.plugin.client.ZoneSet;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.stream.IntStream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

/** Полоса кнопок сверху для игроков с модом: раскладка, подписи, зоны и скрытый ряд хотбара. */
class TopBarTest {

    private final GameContent content = TestContent.get();
    private final ScreenLayout layout = load();

    private static ScreenLayout load() {
        try (InputStream in = TopBarTest.class.getResourceAsStream("/screen/backpack.json")) {
            return ScreenLayout.load(Objects.requireNonNull(in, "нет screen/backpack.json"));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void layoutHasEveryControlAsButton() {
        ScreenLayout.ButtonBar bar = layout.buttonBar().orElseThrow();
        List<String> ids = bar.buttons().stream().map(ScreenLayout.Button::id).toList();
        // повернуть и продать — ПКМ и Shift+клик, кнопок для них сверху нет
        List<String> controls = Arrays.stream(Controls.Control.values())
                .filter(c -> c != Controls.Control.ROTATE && c != Controls.Control.SELL).map(Enum::name).toList();
        assertEquals(controls.size(), ids.size());
        assertTrue(ids.containsAll(controls), ids.toString());
        // плашки не наезжают друг на друга
        List<ScreenLayout.Button> sorted = bar.buttons().stream()
                .sorted((a, b) -> Integer.compare(a.x(), b.x())).toList();
        for (int i = 1; i < sorted.size(); i++) {
            assertTrue(sorted.get(i - 1).x() + sorted.get(i - 1).width() <= sorted.get(i).x(), sorted.get(i).id());
        }
    }

    @Test
    void zonesSitAboveTheWindowAndHideHotbar() {
        RunState run = new RunState("Тест", content.hero("bastion"), content, new Random(7));
        ZoneSet set = TopBar.zones(layout, run, false, 6);
        assertEquals(176, set.windowWidth());
        assertEquals(222, set.windowHeight());
        assertEquals(IntStream.rangeClosed(81, 89).boxed().toList(), set.hiddenSlots());

        ScreenZone shop = set.zone("SHOP").orElseThrow();
        assertEquals(145 - 232, shop.x());
        assertEquals(47 - 69, shop.y());
        assertEquals(16, shop.height());
        assertEquals("Магазин", shop.lines().get(0));
        assertTrue(shop.lines().get(1).contains(String.valueOf(run.gold())), shop.lines().toString());
        assertEquals("В бой!", set.zone("FIGHT").orElseThrow().lines().get(0));
        assertEquals("Ждём соперника…", TopBar.zones(layout, run, true, 6).zone("FIGHT").orElseThrow().lines().get(0));
    }

    @Test
    void barIsDrawnWithLabelsAndStates() {
        RunState run = new RunState("Тест", content.hero("bastion"), content, new Random(7));
        TopBar.State state = new TopBar.State(Controls.Control.BACKPACK, false);
        Component title = BackpackScreen.render(layout, run, null, false, new BackpackScreen.HeroLevel(3, 0.5),
                BackpackScreen.Opponent.NONE, state);
        String raw = PlainTextComponentSerializer.plainText().serialize(title);
        String plain = raw.replaceAll("[\\uE000-\\uF8FF]", "");
        for (String label : List.of("Рюкзак", "Магазин", "Рецепты", "Сборки", "В бой")) {
            assertTrue(plain.contains(label), label + " в " + plain);
        }
        ScreenLayout.ButtonBar bar = layout.buttonBar().orElseThrow();
        ScreenLayout.Button backpack = bar.buttons().get(0);
        assertTrue(raw.contains(backpack.glyph(TopBar.ACTIVE)), "вкладка рюкзака подсвечена");
        assertTrue(raw.contains(bar.cover()), "ряд хотбара закрыт");

        Component without = BackpackScreen.render(layout, run, null, false, new BackpackScreen.HeroLevel(3, 0.5),
                BackpackScreen.Opponent.NONE);
        String plainWithout = PlainTextComponentSerializer.plainText().serialize(without);
        assertFalse(plainWithout.contains(bar.cover()), "без мода ряд хотбара на месте");
        assertFalse(plainWithout.contains("Магазин"), "без мода полосы нет");
    }

    @Test
    void looksFollowState() {
        TopBar.State waiting = new TopBar.State(Controls.Control.SHOP, true);
        assertEquals(TopBar.READY, TopBar.look(Controls.Control.FIGHT, waiting));
        assertEquals(TopBar.ACTIVE, TopBar.look(Controls.Control.SHOP, waiting));
        assertEquals(ScreenLayout.Button.NORMAL, TopBar.look(Controls.Control.BACKPACK, waiting));
        assertEquals("Ждём…", TopBar.label(Controls.Control.FIGHT, waiting));
        assertEquals("", TopBar.label(Controls.Control.ROTATE, waiting));
        assertEquals(Controls.Control.SELL, TopBar.clicked("SELL"));
        assertNull(TopBar.clicked("NOPE"));
    }
}
