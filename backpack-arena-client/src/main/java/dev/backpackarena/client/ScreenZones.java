package dev.backpackarena.client;

import dev.backpackarena.client.mixin.ContainerScreenAccess;
import dev.backpackarena.client.net.ZonesPayload;
import java.lang.ref.WeakReference;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Зоны от сервера, привязанные к открытому окну. Сервер шлёт их сразу после открытия окна — к этому
 * моменту окно уже на экране; закрылось или сменилось окно — зоны забываются. Только поток клиента.
 */
public final class ScreenZones {

    /**
     * Зона под курсором.
     *
     * @param left левый край окна на экране, px GUI
     * @param top  верхний край окна на экране, px GUI
     */
    public record Hit(int seq, @NotNull Zone zone, int left, int top) {
    }

    private static WeakReference<Screen> bound = new WeakReference<>(null);
    @Nullable
    private static ZoneMap map;
    private static boolean swallowRelease;

    private ScreenZones() {
    }

    /** Набор от сервера — к окну на экране, если оно того размера, для которого набор. */
    static void receive(@Nullable Screen screen, @NotNull ZonesPayload payload) {
        Objects.requireNonNull(payload, "payload");
        Optional<ZoneMap> zones = payload.zones();
        if (zones.isEmpty()) return;
        ZoneMap next = zones.get();
        if (next.empty() || !(screen instanceof AbstractContainerScreen<?>)) {
            clear();
            return;
        }
        ContainerScreenAccess window = (ContainerScreenAccess) screen;
        if (!next.fits(window.backpackarena$imageWidth(), window.backpackarena$imageHeight())) return;
        bound = new WeakReference<>(screen);
        map = next;
    }

    static int sequence(Screen screen) {
        ZoneMap current = of(screen);
        return current == null ? -1 : current.seq();
    }

    static boolean hasTray(Screen screen) {
        ZoneMap current = of(screen);
        return InventoryPreference.enabled() && current != null && screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> container
                && !current.hides(container.getMenu().slots.size() - 36)
                && current.zones().stream().anyMatch(zone -> dev.backpackarena.ui.TrayItem.TAB.equals(zone.id()));
    }

    public static boolean active(@Nullable Screen screen) {
        return of(screen) != null;
    }

    public static int inventoryBackgroundHeight(Screen screen, int rows, int originalHeight) {
        ZoneMap current = of(screen);
        return current == null ? originalHeight : current.inventoryBackgroundHeight(rows, originalHeight);
    }

    /** Слот окна спрятан: не рисуется и не наводится. */
    public static boolean hidden(@NotNull Screen screen, int slotIndex) {
        ZoneMap current = of(screen);
        return current != null && (current.hides(slotIndex) || StorageTray.replacesSlot(screen, slotIndex));
    }

    /** Зона под точкой экрана (px GUI). */
    @NotNull
    static Optional<Hit> hit(@NotNull Screen screen, double mouseX, double mouseY) {
        ZoneMap current = of(screen);
        if (current == null) return Optional.empty();
        ContainerScreenAccess window = (ContainerScreenAccess) screen;
        int left = window.backpackarena$leftPos();
        int top = window.backpackarena$topPos();
        return current.at(mouseX - left, mouseY - top).map(zone -> new Hit(current.seq(), zone, left, top));
    }

    /** Нажатие ушло в зону: отпускание кнопки окну тоже не отдаём. */
    static void swallowNextRelease() {
        swallowRelease = true;
    }

    /** Забрать отпускание кнопки, если нажатие было по зоне. */
    static boolean takeRelease() {
        boolean swallow = swallowRelease;
        swallowRelease = false;
        return swallow;
    }

    static void removed(@NotNull Screen screen) {
        if (bound.get() == screen) clear();
    }

    static void clear() {
        bound = new WeakReference<>(null);
        map = null;
        swallowRelease = false;
    }

    @Nullable
    private static ZoneMap of(@Nullable Screen screen) {
        return screen != null && bound.get() == screen ? map : null;
    }
}
