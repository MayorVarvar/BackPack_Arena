package dev.backpackarena.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Зоны окна: попадание курсора, скрытые слоты, проверка размера окна. */
class ZoneMapTest {

    private final ZoneMap map = new ZoneMap(7, 176, 222, List.of(
            new Zone("SHOP", -98, -22, 52, 16, List.of("Магазин")),
            new Zone("LEAVE", 293, -22, 17, 16, List.of())), Set.of(81, 82));

    @Test
    void hidesOnlyTheInventoryBackgroundCorrespondingToHiddenSlots() {
        for (int rows = 1; rows <= 6; rows++) {
            int first = rows * 9;
            var all = IntStream.range(first, first + 36).boxed().collect(Collectors.toSet());
            var hotbar = IntStream.range(first + 27, first + 36).boxed().collect(Collectors.toSet());
            assertEquals(0, new ZoneMap(1, 176, 114 + 18 * rows, List.of(), all)
                    .inventoryBackgroundHeight(rows, 96));
            assertEquals(71, new ZoneMap(1, 176, 114 + 18 * rows, List.of(), hotbar)
                    .inventoryBackgroundHeight(rows, 96));
            assertEquals(96, map.inventoryBackgroundHeight(rows, 96));
        }
    }

    @Test
    void hitsZoneAboveTheWindow() {
        assertEquals("SHOP", map.at(-98, -22).orElseThrow().id());
        assertEquals("SHOP", map.at(-46.5, -6.5).orElseThrow().id());
        assertTrue(map.at(-46, -22).isEmpty(), "правый край не входит");
        assertTrue(map.at(-98, -6).isEmpty(), "нижний край не входит");
        assertEquals("LEAVE", map.at(300, -10).orElseThrow().id());
        assertTrue(map.at(10, 10).isEmpty(), "внутри окна зон нет");
    }

    @Test
    void hidesOnlyListedSlotsOfMatchingWindow() {
        assertTrue(map.hides(81));
        assertFalse(map.hides(80));
        assertTrue(map.fits(176, 222));
        assertFalse(map.fits(176, 168), "окно сундука в 3 ряда — не то");
        assertFalse(map.empty());
        assertTrue(new ZoneMap(8, 176, 222, List.of(), Set.of()).empty());
    }
}
