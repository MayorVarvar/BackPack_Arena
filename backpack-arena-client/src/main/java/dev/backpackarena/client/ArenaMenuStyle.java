package dev.backpackarena.client;

import com.mojang.blaze3d.platform.Window;
import dev.backpackarena.lobby.CampSection;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public enum ArenaMenuStyle {
    DEFAULT(0, 0), INVENTORY(400, 246),
    BATTLE(550, 310), CAMP(510, 315), CATALOGUE(550, 320),
    RESULTS(450, 285), JOURNAL(460, 285),
    CHEST_SHOP(380, 225),
    HEROES("heroes"), PROFILE("profile"), ARENAS("arenas"), BUILDS("builds"),
    COLLECTIONS("collections"), RECIPES("recipes"), UPGRADES("upgrades");

    private static final ResourceLocation SECTION_FONT = ResourceLocation.fromNamespaceAndPath("backpackarena", CampSection.FONT);

    private static final ResourceLocation MATCH_FONT = ResourceLocation.parse("backpackarena:screen_backpack");
    private static final ResourceLocation LOBBY_TABS_FONT = ResourceLocation.parse("backpackarena:lobby_tabs");
    private static final ResourceLocation MENU_FONT = ResourceLocation.parse("backpackarena:gui");
    private static final char CHEST_SHOP_GLYPH = '\uE028'; // GuiTheme.META_SHOP

    private final int viewportWidth;
    private final int viewportHeight;

    private final ResourceLocation scenery;

    ArenaMenuStyle(String scene) {
        this(380, 225, ResourceLocation.parse("backpackarena_client:textures/gui/sections/" + scene + ".png"));
    }

    ArenaMenuStyle(int viewportWidth, int viewportHeight) {
        this(viewportWidth, viewportHeight, null);
    }

    ArenaMenuStyle(int viewportWidth, int viewportHeight, ResourceLocation scenery) {
        this.scenery = scenery;
        this.viewportWidth = viewportWidth;
        this.viewportHeight = viewportHeight;
    }

    public static ArenaMenuStyle of(@Nullable Screen screen) {
        if (screen instanceof ArenaInventoryScreen) return INVENTORY;
        if (screen instanceof TacticsScreen) return BATTLE;
        if (screen instanceof MenuCatalogueScreen) return CATALOGUE;
        if (screen instanceof CampScreen) return CAMP;
        if (screen instanceof CombatJournalScreen) return JOURNAL;
        if (screen instanceof RoundResultsScreen || screen instanceof RunSummaryScreen) return RESULTS;
        if (!(screen instanceof AbstractContainerScreen<?>)) return DEFAULT;
        return screen.getTitle().<ArenaMenuStyle>visit((style, text) -> {
            if (MATCH_FONT.equals(style.getFont()) || LOBBY_TABS_FONT.equals(style.getFont())) return Optional.of(BATTLE);
            if (SECTION_FONT.equals(style.getFont())) {
                for (int i = 0; i < text.length(); i++) {
                    CampSection section = CampSection.forGlyph(text.charAt(i));
                    if (section != null) return Optional.of(switch (section) {
                        case HEROES -> HEROES;
                        case PROFILE -> PROFILE;
                        case ARENAS -> ARENAS;
                        case BUILDS -> BUILDS;
                        case MARKET -> CHEST_SHOP;
                        case COLLECTIONS -> COLLECTIONS;
                        case RECIPES -> RECIPES;
                        case UPGRADES -> UPGRADES;
                    });
                }
            }
            if (MENU_FONT.equals(style.getFont()) && text.indexOf(CHEST_SHOP_GLYPH) >= 0) {
                return Optional.of(CHEST_SHOP);
            }
            return Optional.empty();
        }, Style.EMPTY).orElse(DEFAULT);
    }

    public boolean isCampPanel() {
        return this == CHEST_SHOP || scenery != null;
    }

    public void renderScenery(Screen screen, GuiGraphics graphics) {
        if (scenery == null) {
            ArenaClient.renderSurround(screen, graphics);
            return;
        }
        // Заполняем окно, обрезая края панорамы с учётом пропорций экрана.
        double scale = Math.max(screen.width / 1280.0, screen.height / 720.0);
        int w = (int) Math.ceil(1280 * scale);
        int h = (int) Math.ceil(720 * scale);
        graphics.blit(RenderType::guiTextured, scenery, (screen.width - w) / 2, (screen.height - h) / 2,
                0, 0, w, h, 1280, 720, 1280, 720);
    }

    public double guiScale(Window window, double vanilla) {
        if (this == DEFAULT) return vanilla;
        // Внешние кнопки занимают место за границами контейнера. Масштабируем всё окно вместе со слотами и зонами клика.
        return Math.max(1, Math.min(window.getWidth() / viewportWidth, window.getHeight() / viewportHeight));
    }
}
