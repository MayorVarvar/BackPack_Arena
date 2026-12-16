package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Нижний инвентарь игрока во время матча: хотбар — кнопки управления,
 * основные 27 ячеек — временное хранилище предметов.
 */
public final class Controls {

    /** Слот 0 пустой: предмет «в руке» теперь на курсоре ({@link HandCursor}). */
    public enum Control {
        ROTATE(1), SELL(2), SHOP(3), BACKPACK(4), RECIPES(5), BUILDS(6), FIGHT(7), LEAVE(8);

        private final int slot;

        Control(int slot) {
            this.slot = slot;
        }

        public int slot() {
            return slot;
        }

        public static Control bySlot(int slot) {
            for (Control c : values()) {
                if (c.slot == slot) return c;
            }
            return null;
        }
    }

    public static final int STORAGE_FIRST_SLOT = 9;
    public static final int STORAGE_SLOTS = 27;

    private static NamespacedKey key;

    private Controls() {
    }

    public static void init(Plugin plugin) {
        key = new NamespacedKey(plugin, "control");
    }

    public static Control controlOf(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return null;
        String v = stack.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (v == null) return null;
        try {
            return Control.valueOf(v);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Кнопка управления: иконка пака (null — без иконки), предмет без пака, название и строки описания.
     * Одно описание и у кнопки в хотбаре, и у кнопки сверху экрана с модом ({@link TopBar}).
     */
    record Description(@Nullable String icon, @NotNull Material material, @NotNull String name,
                       @NotNull NamedTextColor color, @NotNull List<String> lore) {

        Description {
            Objects.requireNonNull(material, "material");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(color, "color");
            lore = List.copyOf(Objects.requireNonNull(lore, "lore"));
        }

        /** Подсказка при наведении: название и описание. */
        @NotNull
        List<String> lines() {
            List<String> lines = new ArrayList<>();
            lines.add(name);
            lines.addAll(lore);
            return lines;
        }
    }

    /** @param ready игрок нажал «В бой» и ждёт соперника */
    @NotNull
    static Description describe(@NotNull Control control, @NotNull RunState run, boolean ready) {
        Objects.requireNonNull(run, "run");
        return switch (control) {
            case ROTATE -> new Description("ui_reroll", Material.COMPASS, "Повернуть", NamedTextColor.AQUA, List.of(
                    "Повернуть предмет на курсоре на 90° (четыре положения)",
                    "В рюкзаке — ПКМ по любой клетке"));
            case SELL -> new Description("ui_gold", Material.GOLD_NUGGET, "Продать", NamedTextColor.GOLD, List.of(
                    "Возьмите предмет на курсор и нажмите сюда",
                    "Shift+клик по предмету в хранилище — продать сразу"));
            case SHOP -> new Description("ui_shop", Material.EMERALD, "Магазин", NamedTextColor.GREEN,
                    List.of("Золото: " + run.gold()));
            case BACKPACK -> new Description("ui_backpack", Material.CHEST, "Рюкзак", NamedTextColor.YELLOW, List.of(
                    "Сетка 6×9 · занято " + usedCells(run.grid()) + " из " + bagCells(run.grid()) + " клеток сумок"));
            case RECIPES -> new Description(null, Material.KNOWLEDGE_BOOK, "Рецепты", NamedTextColor.WHITE, List.of(
                    "Все рецепты и что для них уже есть",
                    "● белый — возможно · ● жёлтый — часть есть · ● зелёный — готов"));
            case BUILDS -> new Description(null, Material.WRITABLE_BOOK, "Сборки", NamedTextColor.AQUA, List.of(
                    "Сохранить рюкзак: сумки, предметы, расположение, реликвии",
                    "или разложить рюкзак по сохранённой сборке"));
            case FIGHT -> new Description("ui_battle", Material.IRON_SWORD,
                    ready ? "Ждём соперника…" : "В бой!", NamedTextColor.RED, fightLore(run));
            case LEAVE -> new Description("ui_heart", Material.BARRIER, "Выйти из матча", NamedTextColor.DARK_RED,
                    List.of("Нажмите дважды для подтверждения"));
        };
    }

    private static List<String> fightLore(RunState run) {
        List<String> lore = new ArrayList<>();
        lore.add("ЛКМ — настроить тайминги и начать бой");
        lore.add("Раунд " + run.round() + " · жизни " + run.lives() + " · победы " + run.wins()
                + "/" + run.content().economy().winsToFinish());
        List<CraftingEngine.Match> ready = CraftingEngine.findMatches(run.grid(), run.recipes());
        lore.add(ready.isEmpty() ? "Готовых рецептов нет" : "Крафт после боя · готово: " + ready.size());
        for (CraftingEngine.Match m : ready) {
            lore.add(" " + RecipeHints.formula(run.content(), m.recipe()));
        }
        return lore;
    }

    /** Перерисовывает хотбар, хранилище и предмет на курсоре. */
    public static void render(Player player, PlayerSession session) {
        PlayerInventory inv = player.getInventory();
        RunState run = session.run();
        inv.clear();

        for (Control control : Control.values()) {
            Description d = describe(control, run, session.ready());
            inv.setItem(control.slot(), tag(ItemRenderer.button(d.icon(), d.material(), d.name(), d.color(),
                    d.lore().toArray(String[]::new)), control));
        }

        List<ItemInstance> storage = StorageLid.hidden(player, session) ? List.of() : run.storage();
        for (int i = 0; i < Math.min(storage.size(), STORAGE_SLOTS); i++) {
            ItemInstance inst = storage.get(i);
            ItemStack shown = RecipeHints.apply(ItemRenderer.item(run.effective(inst), inst, -1, false,
                    List.of("Хранилище. ЛКМ — взять на курсор", "Shift+клик — продать за "
                            + inst.def().sellPrice(run.content().economy().sellRatio()) + " зол.")),
                    run.content(), CraftingEngine.hint(run, inst.def(), null));
            ItemMeta meta = shown.getItemMeta();
            meta.displayName(meta.displayName().insertion(session.trayItem(inst.id()).marker()));
            shown.setItemMeta(meta);
            inv.setItem(STORAGE_FIRST_SLOT + i, shown);
        }
        fillEmpty(inv);
        Icons.adapt(player, inv);
        HandCursor.show(player, session);
        player.updateInventory();
    }

    /**
     * Пустые слоты хотбара и хранилища — прозрачные заглушки: перетаскивание предмета с курсора
     * на пустой слот положило бы его туда без событий ({@link HandCursor}).
     */
    private static void fillEmpty(PlayerInventory inv) {
        ItemStack blank = GuiTheme.blank();
        for (int slot = 0; slot < STORAGE_FIRST_SLOT + STORAGE_SLOTS; slot++) {
            ItemStack stack = inv.getItem(slot);
            if (stack == null || stack.getType().isAir()) {
                inv.setItem(slot, blank);
            }
        }
    }

    /** Клетки сумок, занятые предметами. */
    public static int usedCells(BackpackGrid grid) {
        int sum = 0;
        for (PlacedPiece p : grid.items()) {
            sum += p.item().shape().size();
        }
        return sum;
    }

    /** Все клетки, которые дают сумки. */
    public static int bagCells(BackpackGrid grid) {
        int sum = 0;
        for (PlacedPiece p : grid.bags()) {
            sum += p.item().shape().size();
        }
        return sum;
    }

    private static ItemStack tag(ItemStack stack, Control control) {
        ItemMeta meta = stack.getItemMeta();
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, control.name());
        stack.setItemMeta(meta);
        return stack;
    }
}
