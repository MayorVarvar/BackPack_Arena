package dev.backpackarena.client;

import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MenuCatalogueTest {
    @Test void heroActionsStayVisibleWhenSwitchingSections() {
        for (int slot = 45; slot < 54; slot++) assertEquals("Навигация", MenuCatalogue.section("HeroMenu", slot));
    }

    @Test void catalogueControlsDoNotHideTheEmptyState() {
        assertTrue(MenuCatalogue.showEmpty("CollectionsMenu", Set.of(0, 9, 17, 36, 45)));
        assertNotEquals(MenuCatalogue.preferredSection("CollectionsMenu"), MenuCatalogue.section("CollectionsMenu", 17));
        assertFalse(MenuCatalogue.showEmpty("CollectionsMenu", Set.of(17, 18, 45)));
        assertTrue(MenuCatalogue.showEmpty("BuildsMenu", Set.of(45)));
    }

    @Test void heroCollectionCountsTheLastRowAsContent() {
        assertFalse(MenuCatalogue.showEmpty("CollectionsHeroesMenu", Set.of(44)));
        assertEquals(MenuCatalogue.preferredSection("CollectionsHeroesMenu"), MenuCatalogue.section("CollectionsHeroesMenu", 44));
    }
}
