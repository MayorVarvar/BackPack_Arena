package dev.backpackarena.client;

import dev.backpackarena.client.net.Channels;
import dev.backpackarena.client.net.ClickPayload;
import dev.backpackarena.client.net.HelloPayload;
import dev.backpackarena.client.net.LobbyPackets;
import dev.backpackarena.client.net.ZonesPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * Точка входа мода. Сервер Backpack Arena рисует кнопки над окном заголовком окна, а ванилла не
 * сообщает ему клики мимо слотов. Мод получает от сервера места этих кнопок (зоны), подсвечивает
 * кнопку под курсором с подсказкой и отправляет клик серверу; слоты, которые сервер просит спрятать
 * (ряд кнопок хотбара), не рисует. На других серверах мод ничего не делает: зон ему никто не шлёт.
 */
public final class ArenaClient implements ClientModInitializer {

    private static final ResourceLocation SURROUND = ResourceLocation.parse("backpackarena_client:textures/gui/arena_surround.png");

    private static final int HOVER = 0x38FFFFFF;
    private static final int TITLE = 0xF2CF7A;
    private static final int TEXT = 0xA9C3D3;
    private static final int LEFT = 0;
    private static final int RIGHT = 1;

    @Override
    public void onInitializeClient() {
        InventoryPreference.register();
        PayloadTypeRegistry.playS2C().register(dev.backpackarena.client.net.BattleHudPacket.TYPE, dev.backpackarena.client.net.BattleHudPacket.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(dev.backpackarena.client.net.BattleHudPacket.TYPE,
                (packet, context) -> CombatOverlay.update(packet.state()));
        PayloadTypeRegistry.playS2C().register(LobbyPackets.State.TYPE, LobbyPackets.State.CODEC);
        PayloadTypeRegistry.playC2S().register(LobbyPackets.Action.TYPE, LobbyPackets.Action.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(LobbyPackets.State.TYPE, (packet, context) -> {
            if (context.client().screen instanceof CampScreen camp) camp.update(packet.value());
            else context.client().setScreen(new CampScreen(packet.value()));
        });
        PayloadTypeRegistry.playS2C().register(ZonesPayload.TYPE, ZonesPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(HelloPayload.TYPE, HelloPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ClickPayload.TYPE, ClickPayload.CODEC);

        // обработчик идёт в потоке клиента по порядку с пакетами игры: окно уже открыто
        ClientPlayNetworking.registerGlobalReceiver(ZonesPayload.TYPE,
                (payload, context) -> ScreenZones.receive(context.client().screen, payload));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                sender.sendPacket(new HelloPayload(Channels.PROTOCOL)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ScreenZones.clear();
            CombatOverlay.update(null);
        });

        // события окна пересоздаются при каждой инициализации — подписываемся каждый раз
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof AbstractContainerScreen<?> && !(screen instanceof MenuCatalogueScreen)) hook(screen);
        });
    }

    private static void hook(Screen screen) {
        if (ArenaMenuStyle.of(screen) == ArenaMenuStyle.BATTLE) {
            ScreenEvents.beforeRender(screen).register((s, graphics, mx, my, tick) -> {
                renderSurround(s, graphics);
            });
        }
        StorageTray tray = new StorageTray((AbstractContainerScreen<?>) screen);
        ScreenMouseEvents.allowMouseClick(screen).register((s, x, y, button) -> !click(s, x, y, button) && !tray.press(x, y, button));
        ScreenMouseEvents.allowMouseRelease(screen).register((s, mouseX, mouseY, button) -> !ScreenZones.takeRelease() && !tray.release(mouseX, mouseY, button));
        ScreenEvents.afterRender(screen).register((s, g, x, y, tick) -> tray.render(g, x, y));
        ScreenEvents.afterRender(screen).register(ArenaClient::render);
        ScreenEvents.remove(screen).register(ScreenZones::removed);
    }

    public static void renderSurround(Screen screen, GuiGraphics graphics) {
        double scale = Math.max(screen.width / 960.0, screen.height / 540.0);
        int w = (int)Math.ceil(960 * scale), h = (int)Math.ceil(540 * scale);
        graphics.blit(RenderType::guiTextured, SURROUND, (screen.width - w) / 2, (screen.height - h) / 2,
                0, 0, w, h, 960, 540, 960, 540);
    }

    /** Нажатие по зоне — серверу; окну его не отдаём (иначе клик мимо слотов выронил бы предмет с курсора). */
    private static boolean click(Screen screen, double mouseX, double mouseY, int button) {
        return ScreenZones.hit(screen, mouseX, mouseY).map(hit -> {
            if (button == LEFT || button == RIGHT) {
                ClientPlayNetworking.send(new ClickPayload(hit.seq(), hit.zone().id(), button, Screen.hasShiftDown()));
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            }
            ScreenZones.swallowNextRelease();
            return true;
        }).orElse(false);
    }

    /** Кнопка под курсором светлее, рядом — подсказка. */
    private static void render(Screen screen, GuiGraphics graphics, int mouseX, int mouseY, float tickDelta) {
        ScreenZones.hit(screen, mouseX, mouseY).ifPresent(hit -> {
            Zone zone = hit.zone();
            int x = hit.left() + zone.x();
            int y = hit.top() + zone.y();
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 1);
            graphics.fill(x + 1, y + 1, x + zone.width() - 1, y + zone.height() - 1, HOVER);
            graphics.pose().popPose();
            if (zone.lines().isEmpty()) return;
            List<Component> lines = new ArrayList<>();
            for (int i = 0; i < zone.lines().size(); i++) {
                lines.add(Component.literal(zone.lines().get(i)).withColor(i == 0 ? TITLE : TEXT));
            }
            graphics.renderComponentTooltip(Minecraft.getInstance().font, lines, mouseX, mouseY);
        });
    }
}
