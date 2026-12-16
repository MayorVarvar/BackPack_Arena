package dev.backpackarena.plugin.gui;

import com.google.gson.Gson;
import dev.backpackarena.plugin.client.ZoneClick;
import dev.backpackarena.plugin.client.ZoneSet;
import dev.backpackarena.ui.MenuIdentity;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Базовое меню на основе сундука. Все клики отменяются в {@link MenuListener};
 * меню получает уже «чистое» событие: слот верхнего или нижнего инвентаря.
 * Если у меню есть фон ({@link GuiTheme}) и у игрока загружен пак, пустые панели
 * становятся прозрачными, и виден фон экрана.
 *
 * Экран во весь экран ({@link ScreenTitle}) рисуется заголовком окна вместе с живыми данными; когда
 * данные меняются, {@link #render} открывает окно заново с новым заголовком ({@link #screenTitle}).
 *
 * Игроку с клиентским модом ({@link ClientMod}) после открытия окна уходят его зоны ({@link #zones}):
 * места поверх окна, которые кликаются, — клики по ним приходят в {@link #clickZone}.
 */
public abstract class Menu implements InventoryHolder {

    private static final Gson JSON = new Gson();
    /** Обычные меню используют карточки; раскладку рюкзака и боевых экранов сохраняет их клиент. */
    protected enum Layout { CARDS, CUSTOM }

    protected final Player viewer;
    private Inventory inventory;
    private Component title;
    @Nullable private final String menuMarker;
    private final boolean themed;
    /** Зоны, отправленные моду для этого окна, и номер первого набора; null — не отправлялись. */
    @Nullable
    private ZoneSet sentZones;
    private int firstZoneSeq = -1;

    protected Menu(Player viewer, int rows, Component title) {
        this(viewer, rows, title, null);
    }

    /** @param background глиф фона из {@link GuiTheme} или null */
    protected Menu(Player viewer, int rows, Component title, String background) {
        this(viewer, rows, title, background, null, Layout.CARDS);
    }

    protected Menu(Player viewer, int rows, Component title, String background, Layout layout) {
        this(viewer, rows, title, background, null, layout);
    }

    /**
     * @param background глиф фона из {@link GuiTheme} или null
     * @param screen     готовый заголовок-экран ({@link ScreenTitle}: фон и данные уже в нём) или null —
     *                   тогда фон {@code background} и текст {@code title}
     */
    protected Menu(Player viewer, int rows, Component title, String background, @Nullable Component screen) {
        this(viewer, rows, title, background, screen, Layout.CUSTOM);
    }

    private Menu(Player viewer, int rows, Component title, String background, @Nullable Component screen, Layout layout) {
        this.viewer = viewer;
        this.themed = screen != null || background != null && GuiTheme.themed(viewer);
        this.menuMarker = layout == Layout.CARDS ? MenuIdentity.MARKER + JSON.toJson(new MenuIdentity(
                getClass().getSimpleName(), PlainTextComponentSerializer.plainText().serialize(title))) : null;
        this.title = menuTitle(screen != null ? screen : themed ? GuiTheme.title(viewer, background, title) : title);
        this.inventory = Bukkit.createInventory(this, rows * 9, this.title);
    }

    /** Insertion невидим на обычном клиенте и сохраняет все шрифты и составные части заголовка. */
    protected final Component menuTitle(Component title) {
        return menuMarker == null ? title : title.insertion(menuMarker);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public void open() {
        render();
        display();
    }

    private void display() {
        // рука на курсоре прошлого окна (и своего инвентаря, где события закрытия нет) не должна в нём остаться
        HandCursor.hide(viewer);
        viewer.openInventory(inventory);
        if (isOpen()) {
            opened();
            sendZones(true);
        }
    }

    /** Это меню сейчас открыто у игрока. */
    private boolean isOpen() {
        return viewer.getOpenInventory().getTopInventory().getHolder(false) == this;
    }

    /** Окно открылось у игрока (его не отменил другой плагин). */
    protected void opened() {
    }

    /** Показывать предмет «в руке» на курсоре: все слоты окна заняты ({@link HandCursor}). */
    boolean showsHand() {
        return false;
    }

    /** Перерисовывает меню; иконки пака снимаются, если у игрока его нет. */
    public final void render() {
        draw();
        if (themed) {
            GuiTheme.clearFillers(inventory);
        }
        Icons.adapt(viewer, inventory);
        screenTitle().ifPresent(this::retitle);
        if (isOpen()) {
            sendZones(false);
        }
    }

    protected abstract void draw();

    /** Заголовок-экран с живыми данными на сейчас; пусто — заголовок окна не меняется. */
    @NotNull
    protected Optional<Component> screenTitle() {
        return Optional.empty();
    }

    /**
     * Новый заголовок окна. У Bukkit смена заголовка теряет шрифты, поэтому окно пересоздаётся с тем же
     * содержимым и, если оно открыто, открывается заново: закрытие с причиной OPEN_NEW меню не закрывает
     * ({@link MenuListener#onClose}), а руку на курсор возвращает {@link #opened}.
     */
    private void retitle(Component next) {
        if (next.equals(title)) return;
        boolean open = isOpen();
        Inventory previous = inventory;
        title = next;
        inventory = Bukkit.createInventory(this, previous.getSize(), next);
        inventory.setContents(previous.getContents());
        if (open) {
            display();
        }
    }

    /** Зоны окна для игрока с клиентским модом; пусто — у окна их нет. */
    @NotNull
    protected Optional<ZoneSet> zones() {
        return Optional.of(ZoneSet.menuOnly(rows(), List.of()));
    }

    final boolean hidesSlot(int rawSlot) {
        return sentZones != null && sentZones.hiddenSlots().contains(rawSlot);
    }

    /** Клик по зоне окна из мода ({@link #zones}). */
    protected void clickZone(@NotNull String zoneId, boolean right, boolean shift) {
    }

    /** Ряды окна: по ним считаются номера слотов инвентаря игрока в окне. */
    protected final int rows() {
        return inventory.getSize() / 9;
    }

    /**
     * Зоны моду: в новое окно — всегда (старые мод забыл вместе с окном), в то же окно — если поменялись.
     * Зон больше нет, а были — уходит пустой набор, чтобы мод их убрал.
     */
    private void sendZones(boolean newWindow) {
        ZoneSet zones = zones().orElse(null);
        if (zones == null) {
            if (sentZones != null && !newWindow) {
                ClientMod.send(viewer, new ZoneSet(sentZones.windowWidth(), sentZones.windowHeight(), List.of(), List.of()));
            }
            sentZones = null;
            return;
        }
        if (!newWindow && zones.equals(sentZones)) return;
        OptionalInt seq = ClientMod.send(viewer, zones);
        if (seq.isEmpty()) return;
        if (firstZoneSeq < 0) firstZoneSeq = seq.getAsInt();
        sentZones = zones;
    }

    /** Мод у игрока появился: открытое меню перерисовывается — с кнопками и зонами ({@link #render}). */
    static void modArrived(@NotNull Player player) {
        if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu menu) {
            menu.render();
        }
    }

    /**
     * Клик из мода — в открытое меню, если он по зоне этого меню: набор не старше первого набора меню,
     * и зона с таким id в нём есть.
     */
    static void zoneClicked(@NotNull Player player, @NotNull ZoneClick click) {
        Objects.requireNonNull(click, "click");
        if (!(player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu menu)) return;
        if (menu.sentZones == null || menu.firstZoneSeq < 0 || click.seq() < menu.firstZoneSeq) return;
        if (menu instanceof BackpackMenu bag && !click.right() && !click.shift() && click.zoneId().startsWith("move/")) {
            String[] fields = click.zoneId().split("/", -1);
            if (fields.length == 4) {
                try {
                    bag.dragPiece(Integer.parseInt(fields[1]), Integer.parseInt(fields[2]), Integer.parseInt(fields[3]));
                } catch (NumberFormatException ignored) {
                    // Повреждённое сообщение не меняет рюкзак.
                }
            }
            return;
        }
        if (menu.sentZones.zone(click.zoneId()).isEmpty()) return;
        menu.clickZone(click.zoneId(), click.right(), click.shift());
    }

    /** Клик по верхнему инвентарю меню. */
    public abstract void clickTop(int slot, InventoryClickEvent event);

    /** Клик по инвентарю игрока, пока меню открыто. По умолчанию ничего не делает. */
    public void clickBottom(int slot, InventoryClickEvent event) {
    }

    /** Меню закрыто игроком (не программно при смене меню). */
    public void onClose() {
    }
}
