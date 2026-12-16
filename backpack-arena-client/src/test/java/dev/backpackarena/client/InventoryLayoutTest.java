package dev.backpackarena.client;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class InventoryLayoutTest {
    @Test
    void allVanillaSlotsHaveDistinctClickableBounds() {
        for (int i = 0; i < 46; i++) {
            var a = InventoryLayout.slot(i);
            assertNotNull(a);
            assertTrue(a.x() >= 1 && a.x() + 17 <= InventoryLayout.WIDTH);
            assertTrue(a.y() >= 1 && a.y() + 17 <= InventoryLayout.HEIGHT);
            for (int j = 0; j < i; j++) {
                var b = InventoryLayout.slot(j);
                // Ваниль даёт мыши по одному пикселю с каждой стороны ячейки.
                assertTrue(Math.abs(a.x() - b.x()) >= 18 || Math.abs(a.y() - b.y()) >= 18,
                        "Перекрываются ячейки " + i + " и " + j);
            }
        }
        assertNull(InventoryLayout.slot(-1));
        assertNull(InventoryLayout.slot(46));
    }

    @Test
    void eachHotbarColumnIsAlignedWithStorage() {
        for (int col = 0; col < 9; col++) {
            var quick = InventoryLayout.slot(36 + col);
            for (int row = 0; row < 3; row++) {
                var cell = InventoryLayout.slot(9 + row * 9 + col);
                assertEquals(quick.x(), cell.x());
                assertTrue(quick.y() > cell.y());
            }
        }
    }

    @Test
    void gridPrecedesOutputAndOffhandIsSeparate() {
        for (int i = 1; i <= 4; i++) {
            assertTrue(InventoryLayout.slot(i).x() < InventoryLayout.slot(0).x());
            assertTrue(InventoryLayout.slot(i).y() > InventoryLayout.slot(44).y());
        }
        for (int i = 5; i <= 8; i++) assertTrue(InventoryLayout.slot(i).x() < InventoryLayout.slot(45).x());
    }

    @Test
    void artMatchesActualSlotCenters() throws Exception {
        Path gui = Path.of("src/main/resources/assets/backpackarena_client/textures/gui");
        var panel = ImageIO.read(gui.resolve("inventory/panel.png").toFile());
        assertEquals(InventoryLayout.WIDTH * 2, panel.getWidth());
        assertEquals(InventoryLayout.HEIGHT * 2, panel.getHeight());
        for (int i = 0; i < 46; i++) {
            var p = InventoryLayout.slot(i);
            int color = i == 45 || i >= 5 && i <= 8 ? 0xFF172935 : i >= 36 ? 0xFF352421 : 0xFF281C1C;
            assertEquals(color, panel.getRGB(p.x() * 2 + 16, p.y() * 2 + 16));
        }
        var normal = ImageIO.read(gui.resolve("sprites/inventory/hotbar.png").toFile());
        var selected = ImageIO.read(gui.resolve("sprites/inventory/selected.png").toFile());
        assertEquals(364, normal.getWidth());
        assertEquals(0, selected.getRGB(24,22) >>> 24);
    }
}
