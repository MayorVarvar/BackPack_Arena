package dev.backpackarena.client;

import com.mojang.math.Axis;
import dev.backpackarena.client.mixin.ContainerScreenAccess;
import dev.backpackarena.client.net.ClickPayload;
import dev.backpackarena.ui.TrayItem;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Физика и наведение используют одни координаты. Владение предметами проверяет сервер матча. */
public final class StorageTray {
    private static final int WIDTH = 162, HEIGHT = 54;
    private static final int RADIUS = 7;

    private record Piece(int slot, TrayItem item, ItemStack stack, float x, float y, float floor, float angle) {}

    private final AbstractContainerScreen<?> screen;
    private final ContainerScreenAccess window;
    private final int first;
    private int pressedSlot = -1;
    private int pressedId;
    private ItemStack preview = ItemStack.EMPTY;

    StorageTray(AbstractContainerScreen<?> screen) {
        this.screen = screen;
        window = (ContainerScreenAccess) screen;
        first = screen.getMenu().slots.size() - 36;
    }

    public static boolean replacesSlot(Screen screen, int slot) {
        if (!(screen instanceof AbstractContainerScreen<?> container)) return false;
        int first = container.getMenu().slots.size() - 36;
        return slot >= first && slot < first + 27 && ScreenZones.hasTray(screen);
    }

    private float left() { return screen.getMenu().getSlot(first).x - 1; }
    private float top() { return screen.getMenu().getSlot(first).y - 1; }

    private boolean inside(double x, double y) {
        return x >= left() && x < left() + WIDTH && y >= top() && y < top() + HEIGHT;
    }

    private static String marker(ItemStack stack) {
        var name = stack.get(DataComponents.CUSTOM_NAME);
        return name == null ? null : name.getStyle().getInsertion();
    }

    private List<Piece> pieces() {
        var client = Minecraft.getInstance();
        List<Piece> pieces = new ArrayList<>();
        if (client.level == null) return pieces;
        for (int i = first; i < first + 27; i++) {
            ItemStack stack = screen.getMenu().getSlot(i).getItem();
            TrayItem item = TrayItem.read(marker(stack));
            if (item == null) continue;
            int spread = Math.floorMod(item.id() * 73, WIDTH - 2 * RADIUS);
            float x = left() + RADIUS + spread;
            float bottom = top() + HEIGHT - RADIUS - 2 - Math.floorMod(item.id() * 7, 5);
            // Если под предметом уже лежит другой, он опирается на него.
            for (Piece other : pieces) {
                if (Math.abs(other.x - x) < RADIUS * 1.6f) bottom = Math.min(bottom, other.floor - 9);
            }
            bottom = Math.max(top() + RADIUS, bottom);
            float y = bottom;
            float angle = Math.floorMod(item.id() * 31, 81) - 40;
            if (item.sourceSlot() >= 0 && item.sourceSlot() < first) {
                Slot origin = screen.getMenu().getSlot(item.sourceSlot());
                float age = Math.max(0, client.level.getGameTime() - item.dropTick()
                        + client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
                float t = Math.min(1, age / 10f);
                x = origin.x + 8 + (x - origin.x - 8) * t;
                y = origin.y + 8 + (bottom - origin.y - 8) * t * t;
                angle *= t;
                float bounce = (age - 10) / 4f;
                if (bounce > 0 && bounce < 1) y -= 18 * bounce * (1 - bounce);
            }
            pieces.add(new Piece(i, item, stack, x, y, bottom, angle));
        }
        return pieces;
    }

    private Piece hit(List<Piece> pieces, double x, double y) {
        Piece nearest = null;
        double distance = RADIUS * RADIUS * 1.5;
        for (Piece piece : pieces) {
            double dx = piece.x - x, dy = piece.y - y;
            double squared = dx * dx + dy * dy;
            if (squared <= distance) {
                nearest = piece;
                distance = squared;
            }
        }
        return nearest;
    }

    void render(GuiGraphics g, int mouseX, int mouseY) {
        if (!ScreenZones.hasTray(screen)) return;
        int ox = window.backpackarena$leftPos(), oy = window.backpackarena$topPos();
        int x = (int) left() + ox, y = (int) top() + oy;
        List<Piece> pieces = pieces();
        g.pose().pushPose();
        g.pose().translate(0, 0, 220);
        g.fillGradient(x, y, x + WIDTH, y + HEIGHT, 0xFF322319, 0xFF59402A);
        g.fill(x, y + HEIGHT - 4, x + WIDTH, y + HEIGHT, 0xFF785539);
        for (Piece piece : pieces) {
            g.pose().pushPose();
            g.pose().translate(ox + piece.x, oy + piece.y, 0);
            g.pose().mulPose(Axis.ZP.rotationDegrees(piece.angle));
            g.pose().scale(.75f, .75f, 1);
            g.renderItem(piece.stack, -8, -8);
            g.pose().popPose();
        }
        if (pressedSlot >= 0) g.renderItem(preview, mouseX - 7, mouseY - 7);
        g.pose().popPose();
        // Лоток рисуется поверх слотов. Возвращаем курсор поверх лотка, когда игрок несёт предмет.
        ItemStack carried = screen.getMenu().getCarried();
        if (inside(mouseX - ox, mouseY - oy) && !carried.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 450);
            g.renderItem(carried, mouseX - 8, mouseY - 8);
            g.pose().popPose();
        } else if (pressedSlot < 0 && inside(mouseX - ox, mouseY - oy)) {
            Piece hovered = hit(pieces, mouseX - ox, mouseY - oy);
            if (hovered != null) g.renderTooltip(Minecraft.getInstance().font, hovered.stack, mouseX, mouseY);
        }
    }

    private int gridSlot(double x, double y) {
        Slot corner = screen.getMenu().getSlot(0);
        x -= corner.x - 1;
        y -= corner.y - 1;
        if (x < 0 || x >= WIDTH || y < 0 || y >= first / 9 * 18) return -1;
        return (int) y / 18 * 9 + (int) x / 18;
    }

    boolean press(double mx, double my, int button) {
        if (!ScreenZones.hasTray(screen)) return false;
        double x = mx - window.backpackarena$leftPos(), y = my - window.backpackarena$topPos();
        boolean backpack = "ba.backpack".equals(screen.getTitle().getStyle().getInsertion());
        boolean take = backpack && button == 0 && !Screen.hasShiftDown() && screen.getMenu().getCarried().isEmpty();
        if (inside(x, y)) {
            Piece piece = hit(pieces(), x, y);
            if (piece != null && take) start(piece.slot, piece.item.id(), piece.stack);
            else if (piece != null) sendClick(piece.slot, button);
            else if (!screen.getMenu().getCarried().isEmpty()) {
                for (int i = first; i < first + 27; i++) {
                    if (TrayItem.read(marker(screen.getMenu().getSlot(i).getItem())) == null) {
                        sendClick(i, button);
                        break;
                    }
                }
            }
            return true;
        }
        int slot = gridSlot(x, y);
        if (!take || slot < 0) return false;
        ItemStack stack = screen.getMenu().getSlot(slot).getItem();
        String marker = marker(stack);
        if (marker == null || !marker.startsWith("ba.piece/")) return false;
        try {
            start(slot, Integer.parseInt(marker.substring("ba.piece/".length())), stack);
            return true;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private void start(int slot, int id, ItemStack stack) {
        pressedSlot = slot;
        pressedId = id;
        preview = stack.copy();
        preview.remove(DataComponents.CUSTOM_MODEL_DATA);
    }

    boolean release(double mx, double my, int button) {
        if (pressedSlot < 0 || button != 0) return false;
        int from = pressedSlot;
        pressedSlot = -1;
        preview = ItemStack.EMPTY;
        int seq = ScreenZones.sequence(screen);
        if (seq < 0) return true;
        int to = gridSlot(mx - window.backpackarena$leftPos(), my - window.backpackarena$topPos());
        if (to >= 0 && to != from) {
            ClientPlayNetworking.send(new ClickPayload(seq, "move/" + from + "/" + to + "/" + pressedId, 0, false));
        } else {
            sendClick(from, 0);
        }
        return true;
    }

    private void sendClick(int slot, int button) {
        var client = Minecraft.getInstance();
        if (client.gameMode == null || client.player == null || button > 1) return;
        client.gameMode.handleInventoryMouseClick(screen.getMenu().containerId, slot, button,
                Screen.hasShiftDown() ? ClickType.QUICK_MOVE : ClickType.PICKUP, client.player);
    }
}
