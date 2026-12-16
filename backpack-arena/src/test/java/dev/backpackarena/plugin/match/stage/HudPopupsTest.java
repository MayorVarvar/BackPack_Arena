package dev.backpackarena.plugin.match.stage;

import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HudPopupsTest {
    private final HudPopups labels = new HudPopups();

    private String text() {
        return PlainTextComponentSerializer.plainText().serialize(labels.text());
    }

    private void hit(String value) {
        labels.push(value, NamedTextColor.RED, false, 16);
    }

    @Test void simultaneousNumbersUseDifferentColumnsAndRows() {
        hit("−5");
        hit("−8,6");
        labels.push("КРИТ −12", NamedTextColor.GOLD, true, 16);
        assertEquals("−5  −8,6\nКРИТ −12", text());
        assertEquals(1.2f, labels.size());
    }

    @Test void labelsExpireIndependentlyAndResetWhenFightEnds() {
        hit("−15");
        for (int i = 0; i < 10; i++) assertFalse(labels.advance());
        hit("−7");
        for (int i = 0; i < 5; i++) assertFalse(labels.advance());
        assertTrue(labels.advance());
        assertEquals("−7", text());
        labels.clear();
        assertTrue(text().isEmpty());
    }

    @Test void newestLabelsStayVisibleAndLongTextShrinks() {
        hit("промах");
        hit("БЛОК 17");
        hit("−15");
        hit("Сверхдлинная подпись");
        assertEquals("БЛОК 17  −15\nСверхдлинная подпись", text());
        assertTrue(labels.size() < 1.2f);
    }
}
