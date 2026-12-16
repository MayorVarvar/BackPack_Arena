package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.model.RelicDef;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.client.ZoneSet;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Выбор реликвии во весь экран ({@link RelicScreen}) — для игроков с паком.
 *
 * <pre>
 * [  ][р1][  ][  ][р2][  ][  ][р3][  ]   ← три карточки по 3x2 слота: значок, под ним редкость;
 * [  ][  ][  ][  ][  ][  ][  ][  ][  ]     выбранная — в рамке
 * [ название · реликвия героя, описание ]
 * [п1][п2]…[п9]                          ← что ещё может выпасть этому герою
 * [         Взять реликвию             ]
 * </pre>
 * Закрыть без выбора нельзя — окно откроется снова, как у {@link RelicMenu}.
 */
public final class RelicScreenMenu extends Menu {

    private static final int[] DETAILS = Tiles.rect(0, 2, 8, 3);
    private static final int LATER_ROW = 4;
    private static final int[] TAKE = Tiles.rect(0, 5, 8, 5);

    private final BackpackArenaPlugin plugin;
    private final PlayerSession session;
    private int selected;

    public RelicScreenMenu(BackpackArenaPlugin plugin, Player viewer, PlayerSession session) {
        super(viewer, 6, Component.text("Выберите реликвию", Palette.CYAN), null,
                RelicScreen.title(plugin, viewer, session, 0).orElse(null));
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.session = Objects.requireNonNull(session, "session");
    }

    /** У игрока пак, и раскладка знает экран реликвий; иначе — обычное окно {@link RelicMenu}. */
    public static boolean available(@NotNull Player viewer) {
        return RelicScreen.available(viewer);
    }

    /** Слоты карточки {@code index}: три колонки на два ряда. */
    static int[] card(int index) {
        return Tiles.rect(index * 3, 0, index * 3 + 2, 1);
    }

    /** Номер карточки по слоту окна; не карточка — -1. */
    static int cardAt(int slot) {
        return slot >= 0 && slot < 18 ? slot % 9 / 3 : -1;
    }

    private Optional<RelicDef> current() {
        List<RelicDef> choices = session.relicChoices();
        return selected < Math.min(choices.size(), RelicScreen.CARDS) ? Optional.of(choices.get(selected))
                : Optional.empty();
    }

    @Override
    protected void draw() {
        RunState run = session.run();
        Inventory inv = getInventory();
        ItemStack blank = GuiTheme.blank();
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, blank);
        }

        List<RelicDef> choices = session.relicChoices();
        for (int i = 0; i < choices.size() && i < RelicScreen.CARDS; i++) {
            boolean chosen = i == selected;
            ItemStack card = ItemCards.relic(choices.get(i), chosen, chosen ? "Выбрано — нажмите «Взять»" : "ЛКМ — выбрать");
            Tiles.tile(inv, true, card, i * 3 + 1, card(i));
        }

        current().ifPresent(relic -> {
            Tiles.tile(inv, true, ItemCards.relic(relic, false, null), DETAILS);
            Tiles.tile(inv, true, ItemRenderer.button(Material.GOLD_BLOCK, "Взять реликвию", Palette.GOLD,
                    relic.name() + " — " + relic.description(),
                    "Пассивный бонус до конца матча; место в рюкзаке не занимает"), TAKE);
        });
        later(inv, RelicScreen.later(run, choices));
        Controls.render(viewer, session);
    }

    /** Ряд «могут выпасть позже»; не влезли — последний слот «и ещё N». */
    private static void later(Inventory inv, List<RelicDef> later) {
        int first = LATER_ROW * 9;
        boolean more = later.size() > RelicScreen.LATER;
        int shown = more ? RelicScreen.LATER - 1 : later.size();
        for (int i = 0; i < shown; i++) {
            inv.setItem(first + i, ItemCards.relic(later.get(i), false, "Может выпасть в следующий раз"));
        }
        if (more) {
            List<String> rest = new ArrayList<>();
            later.subList(shown, later.size()).forEach(relic -> rest.add("· " + relic.name()));
            ItemStack tail = ItemRenderer.button(Material.BUNDLE, "И ещё " + (later.size() - shown), Palette.TEXT,
                    rest.toArray(String[]::new));
            tail.setAmount(Math.min(99, later.size() - shown));
            inv.setItem(first + RelicScreen.LATER - 1, tail);
        }
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        Optional<RelicDef> current = current();
        if (BigTiles.in(slot, TAKE) && current.isPresent()) {
            plugin.matches().choices().relic(viewer, session, current.get());
            return;
        }
        int card = cardAt(slot);
        if (card < 0 || card == selected || card >= Math.min(session.relicChoices().size(), RelicScreen.CARDS)) {
            return;
        }
        selected = card;
        viewer.playSound(viewer.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.2f);
        render();
    }

    /** Кнопки хотбара работают (пока выбор не сделан, они вернут сюда же); хранилище — только для обзора. */
    @Override
    public void clickBottom(int slot, InventoryClickEvent event) {
        if (slot >= Controls.STORAGE_FIRST_SLOT) return;
        plugin.matches().controls().clickInventory(viewer, session, slot, event);
    }

    @Override
    public void onClose() {
        if (!session.relicChoices().isEmpty()) {
            plugin.matches().menus().openShop(viewer);
        }
    }

    @Override
    protected Optional<Component> screenTitle() {
        return RelicScreen.title(plugin, viewer, session, selected);
    }

    /** Игроку с модом — кнопки полосы сверху, ряд хотбара в окне спрятан. */
    @Override
    protected Optional<ZoneSet> zones() {
        return RelicScreen.zones(viewer, session, rows());
    }

    /** Выбор реликвии — часть магазина: «Магазин» сверху ничего не делает, остальные кнопки — как обычно. */
    @Override
    protected void clickZone(String zoneId, boolean right, boolean shift) {
        TopBar.click(plugin, viewer, session, zoneId, right, Controls.Control.SHOP);
    }
}
