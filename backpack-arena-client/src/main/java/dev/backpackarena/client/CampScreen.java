package dev.backpackarena.client;

import dev.backpackarena.client.net.LobbyPackets;
import dev.backpackarena.lobby.LobbyAction;
import dev.backpackarena.lobby.LobbyState;
import java.util.Set;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Полноэкранный лагерь. Кнопки Minecraft обеспечивают мышь, фокус клавиатуры и озвучивание. */
public final class CampScreen extends Screen {
    private static final int CREAM = 0xFFE8E0D0;
    private static final int GOLD = 0xFFD5BA86;
    private static final int HERO_FRAMES = 16;
    private static final int HERO_FRAME_PX = 256;
    private static final Set<String> HEROES = Set.of("bastion", "elma", "bortnik", "silva");
    private LobbyState state;
    private boolean choosingMode;
    private boolean awaitingMode;
    private boolean closeAfterUpdate;
    private int heroFeet;
    private int heroSize;
    private int sideWidth, sideHeight;

    public CampScreen(LobbyState state) {
        super(Component.literal("Лагерь Backpack Arena"));
        this.state = state;
    }

    public void update(LobbyState next) {
        state = next;
        choosingMode = false;
        awaitingMode = false;
        if (closeAfterUpdate) {
            onClose();
            return;
        }
        rebuildWidgets();
    }

    @Override
    protected void init() {
        int margin = Math.max(5, Math.min(18, width / 48));
        int footer = height - 23;
        int mainY = footer - 26;
        int playWidth = Math.min(100, width / 3);
        int modeWidth = Math.min(94, (width - playWidth) / 2 - margin - 4);
        int playX = (width - playWidth) / 2;
        sideHeight = Math.clamp((mainY - 34) / 5 - 3, 16, 22);
        sideWidth = Math.min(104, (width - margin * 2) / 4);
        int step = sideHeight + 3;
        int start = Math.max(24, (mainY + 24 - (5 * step - 3)) / 2);
        int modeX = playX + playWidth + 3;
        side(margin, start, "Герои", "tile_profile", LobbyAction.HEROES);
        side(margin, start + step, "Сундуки", "tile_chests", LobbyAction.CHESTS);
        side(margin, start + step * 2, "Арены", "tile_arenas", LobbyAction.ARENAS);
        side(margin, start + step * 3, "Сборки", "tile_items", LobbyAction.BUILDS);
        side(margin, start + step * 4, "Артефакты", "tile_artifacts", LobbyAction.ARTIFACTS);
        int right = width - margin - sideWidth;
        // Открытый список перехватывает только действительно перекрытые кнопки.
        int menuTop = choosingMode && right < modeX + modeWidth && right + sideWidth > modeX ? mainY - 66 : height;
        if (start + sideHeight <= menuTop) side(right, start, "Улучшения", "tile_cards", LobbyAction.UPGRADES);
        if (start + step + sideHeight <= menuTop) side(right, start + step, "Задания", "tile_quests", LobbyAction.QUESTS);
        if (start + step * 2 + sideHeight <= menuTop) side(right, start + step * 2, "Сезон", "tile_season", LobbyAction.SEASON);
        if (start + step * 3 + sideHeight <= menuTop) side(right, start + step * 3, "Смотреть бои", "tile_watch", LobbyAction.WATCH);
        if (start + step * 4 + sideHeight <= menuTop) side(right, start + step * 4, "Обучение", "tile_tutorial", LobbyAction.TUTORIAL);

        heroFeet = Math.min(mainY - 12, (int) (height * 0.79));
        heroSize = Math.max(46, Math.min((int) (height * 0.49), heroFeet - 24));
        int rankWidth = Math.min(80, playX - margin - 3);
        if (InventoryPreference.enabled()) {
            int room = playX - rankWidth - margin - 6;
            int buttonY = room >= 82 ? mainY : start - sideHeight - 3;
            if (buttonY >= 20) {
                var inventory = new CampButton(margin, buttonY, Math.min(sideWidth, room >= 82 ? room : sideWidth),
                        sideHeight, "Инвентарь", "great_backpack", this::openInventory, false);
                inventory.setTooltip(Tooltip.create(Component.literal("Инвентарь · ")
                        .append(minecraft.options.keyInventory.getTranslatedKeyMessage())));
                addRenderableWidget(inventory);
            }
        }
        add(playX - rankWidth - 3, mainY, rankWidth, 21, "Рейтинг", "tile_leaders", LobbyAction.RATING);
        add(playX, mainY, playWidth, 21, state.queued() ? "Отменить поиск" : "Играть", null, LobbyAction.PLAY);
        add(modeX, mainY, modeWidth, 21, state.mode() + (choosingMode ? " ▴" : " ▾"), null, LobbyAction.MODE);

        int tabWidth = Math.min(78, (width - margin * 2 - 6) / 3);
        int tabX = (width - 3 * (tabWidth + 2) + 2) / 2;
        add(tabX, footer, tabWidth, 17, "Магазин", null, LobbyAction.SHOP);
        add(tabX + tabWidth + 2, footer, tabWidth, 17, "Коллекции", null, LobbyAction.COLLECTIONS);
        add(tabX + (tabWidth + 2) * 2, footer, tabWidth, 17, "Профиль", null, LobbyAction.PROFILE);
        if (choosingMode) {
            add(modeX, mainY - 66, modeWidth, 21, "Нерейтинговая", null, LobbyAction.UNRANKED);
            add(modeX, mainY - 44, modeWidth, 21, "Рейтинговая", null, LobbyAction.RANKED);
            add(modeX, mainY - 22, modeWidth, 21, "Тренировка", null, LobbyAction.TRAINING);
        }
    }

    private void side(int x, int y, String label, String icon, LobbyAction action) {
        add(x, y, sideWidth, sideHeight, label, icon, action);
    }

    private void add(int x, int y, int w, int h, String label, String icon, LobbyAction action) {
        var button = new CampButton(x, y, w, h, label, icon, () -> press(action), action == LobbyAction.PLAY);
        button.setTooltip(Tooltip.create(Component.literal(label)));
        addRenderableWidget(button);
    }

    private void openInventory() {
        if (!awaitingMode) InventoryAccess.fromCamp(minecraft, state.revision());
    }

    private void press(LobbyAction action) {
        if (awaitingMode) return;
        if (action == LobbyAction.MODE) {
            choosingMode = !choosingMode;
            rebuildWidgets();
            return;
        }
        LobbyPackets.send(state.revision(), action);
        if (action == LobbyAction.RANKED || action == LobbyAction.UNRANKED || action == LobbyAction.TRAINING) {
            awaitingMode = true;
            choosingMode = false;
            rebuildWidgets();
        } else {
            minecraft.setScreen(null);
        }
    }

    @Override
    public void onClose() {
        if (awaitingMode) {
            // Закрытие должно подтвердить новый снимок, иначе ответ сервера снова откроет лагерь.
            closeAfterUpdate = true;
        } else if (choosingMode) {
            choosingMode = false;
            rebuildWidgets();
        } else {
            LobbyPackets.send(state.revision(), LobbyAction.CLOSE);
            super.onClose();
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (minecraft.options.keyInventory.matches(key, scan)) {
            if (InventoryPreference.enabled() && !choosingMode) openInventory();
            else onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void render(GuiGraphics g, int mx, int my, float tick) {
        // Равномерное масштабирование сохраняет пропорции лавки и её положение за героем.
        // У ковра фиксированная точка опоры в исходной иллюстрации. При смене GUI Scale
        // масштабируем и сдвигаем сцену так, чтобы ковёр оставался под ногами героя.
        double scale = Math.max(width / 1536.0, Math.max(heroFeet / 780.0, (height - heroFeet) / 244.0));
        int w = (int) Math.ceil(1536 * scale);
        int h = (int) Math.ceil(1024 * scale);
        image(g, "lobby-camp", (width - w) / 2, heroFeet - (int) Math.round(780 * scale), w, h, 1536, 1024);
        g.fillGradient(0, 0, width, 32, 0xDE10171C, 0x0010171C);
        g.fillGradient(0, height - 67, width, height, 0x0010171C, 0xF510171C);
        String wallet = BattlePanel.fit(font, state.gems() + " ◆    " + state.coins() + " ●    " + state.trophies() + " ★", width * 3 / 5 - 12);
        String location = "Ур. " + state.playerLevel() + "   ·   " + state.arena();
        g.drawString(font, BattlePanel.fit(font, location, width - font.width(wallet) - 27), 9, 8, CREAM);
        g.drawString(font, wallet, width - 9 - font.width(wallet), 8, GOLD);
        int frame = (int) ((Util.getMillis() / 125) % HERO_FRAMES);
        String hero = HEROES.contains(state.hero()) ? state.hero() : "bastion";
        g.blit(RenderType::guiTextured, texture("hero_" + hero), (width - heroSize) / 2, heroFeet - heroSize,
                frame * HERO_FRAME_PX, 0, heroSize, heroSize, HERO_FRAME_PX, HERO_FRAME_PX,
                HERO_FRAMES * HERO_FRAME_PX, HERO_FRAME_PX);
        String name = BattlePanel.fit(font, state.heroName() + "  ·  Ур. " + state.heroLevel(), width - sideWidth * 2 - 28);
        int half = font.width(name) / 2 + 5;
        g.fill(width / 2 - half, heroFeet - 1, width / 2 + half, heroFeet + 11, 0xBC201B19);
        g.drawCenteredString(font, name, width / 2, heroFeet + 1, CREAM);
        super.render(g, mx, my, tick);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int x, int y, float tick) {
        // Screen.render вызывает этот метод после отрисовки лагеря. Фон мира закрыл бы лавку.
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath("backpackarena_client", "textures/gui/lobby/" + name + ".png");
    }

    private static void image(GuiGraphics g, String name, int x, int y, int w, int h, int tw, int th) {
        g.blit(RenderType::guiTextured, texture(name), x, y, 0, 0, w, h, tw, th, tw, th);
    }

    private final class CampButton extends Button {
        private final String icon;
        private final boolean play;

        CampButton(int x, int y, int w, int h, String label, String icon, Runnable press, boolean play) {
            super(x, y, w, h, Component.literal(label), button -> press.run(), DEFAULT_NARRATION);
            this.icon = icon;
            this.play = play;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float tick) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean focused = isHoveredOrFocused();
            g.fillGradient(x, y, x + w, y + h, play ? 0xF25F503B : 0xE536352F,
                    play ? 0xEF483C2C : 0xEA242522);
            g.renderOutline(x, y, w, h, focused ? GOLD : play ? 0xFF99815C : 0xFF615D50);
            if (icon != null) {
                boolean ready = "tile_quests".equals(icon) && state.readyQuests() > 0;
                int iconSize = Math.min(14, h - 6);
                image(g, icon, x + 3, y + (h - iconSize) / 2, iconSize, iconSize, 64, 64);
                String label = BattlePanel.fit(font, getMessage().getString(), w - iconSize - (ready ? 16 : 10));
                g.drawString(font, label, x + iconSize + 6, y + (h - 8) / 2, CREAM);
                if (ready) g.drawString(font, "!", x + w - 8, y + 3, GOLD);
            } else {
                String label = BattlePanel.fit(font, getMessage().getString(), w - 8);
                g.drawCenteredString(font, label, x + w / 2, y + (h - 8) / 2, CREAM);
            }
        }
    }
}

