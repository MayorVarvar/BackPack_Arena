package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.model.Cell;
import dev.backpackarena.core.model.Shape;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.jetbrains.annotations.NotNull;

/**
 * Вид клетки рюкзака в ресурс-паке: кожа сумки, кант по внешним краям, заклёпки во внешних углах,
 * звезда, подсветка и картинка предмета. Всё передаётся компонентом custom_model_data, а рисуют
 * модели пака (tools/item_icons.py): {@value #BAG_SLOT} — клетка без предмета, модель предмета —
 * клетка с предметом и курсор.
 *
 * <p>strings: [0] кожа «цвет_узор» или "" — клетка вне сумок; [1] картинка предмета: «r поворот» —
 * на правой нижней клетке предмета (картинка накрывает все его клетки: клиент рисует слоты по порядку,
 * и остальные клетки к этому моменту уже нарисованы), «c поворот» — на курсоре (под мышью левый
 * верхний угол формы, туда предмет и встанет), "none" — без картинки; [2] подсветка (см. {@link Hint}).
 * flags: [0..3] внешний край сверху, справа, снизу, слева; [4] звёздная клетка.
 */
public final class CellLook {

    /** Модель клетки без предмета. */
    public static final String BAG_SLOT = "bag_slot";
    /** Клетка вне сумок: ни кожи, ни картинки. */
    public static final CellLook NONE = new CellLook("", List.of(false, false, false, false), false, "none");

    /** Узоров кожи на цвет: соседние клетки берут разные, чтобы сумка не выглядела плиткой. */
    static final int PATTERNS = 4;

    /** Подсветка клетки (след формы после неудачной попытки положить предмет). */
    public enum Hint {
        NONE(""), OK("ok"), BAD("bad"), STAR("star");

        private final String key;

        Hint(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }
    }

    private final String leather;
    private final List<Boolean> edges;
    private final boolean star;
    private final String picture;

    private CellLook(@NotNull String leather, @NotNull List<Boolean> edges, boolean star, @NotNull String picture) {
        this.leather = Objects.requireNonNull(leather, "leather");
        this.edges = List.copyOf(Objects.requireNonNull(edges, "edges"));
        this.star = star;
        this.picture = Objects.requireNonNull(picture, "picture");
    }

    /** Клетка {@code cell} сумки {@code bag}: края, где соседняя клетка не из этой сумки, — внешние. */
    public static @NotNull CellLook of(@NotNull BackpackGrid grid, @NotNull PlacedPiece bag, @NotNull Cell cell,
                                       boolean star) {
        Objects.requireNonNull(grid, "grid");
        Objects.requireNonNull(bag, "bag");
        Objects.requireNonNull(cell, "cell");
        List<Boolean> edges = new ArrayList<>(4);
        for (Cell side : List.of(cell.offset(0, -1), cell.offset(1, 0), cell.offset(0, 1), cell.offset(-1, 0))) {
            edges.add(!bag.equals(grid.bagAt(side)));
        }
        int pattern = Math.floorMod(cell.x() + 2 * cell.y(), PATTERNS);
        return new CellLook(leather(bag.item().def().material()) + "_" + pattern, edges, star, "none");
    }

    /** Предмет на курсоре: картинка во всю форму, под мышью — левая верхняя клетка. */
    public static @NotNull CellLook cursor(@NotNull ItemInstance hand) {
        return NONE.withPicture("c" + turn(Objects.requireNonNull(hand, "hand")));
    }

    /**
     * Цвет кожи по цвету мешочка сумки: WHITE_BUNDLE — white, BUNDLE — leather (натуральная кожа).
     * Такие же ключи у текстур bag/leather_* в tools/item_icons.py.
     */
    static @NotNull String leather(@NotNull String material) {
        String name = Objects.requireNonNull(material, "material").toLowerCase(Locale.ROOT);
        if (name.equals("bundle")) return "leather";
        return name.endsWith("_bundle") ? name.substring(0, name.length() - "_bundle".length()) : "leather";
    }

    /** Поворот картинки: у предмета в одну клетку картинка одна. */
    private static int turn(ItemInstance item) {
        Shape shape = item.shape();
        return shape.width() == 1 && shape.height() == 1 ? 0 : item.rotation();
    }

    /** Та же клетка с картинкой предмета {@code piece}, если {@code cell} — его правая нижняя клетка. */
    public @NotNull CellLook withPiece(@NotNull PlacedPiece piece, @NotNull Cell cell) {
        Shape shape = piece.item().shape();
        Cell corner = new Cell(piece.x() + shape.width() - 1, piece.y() + shape.height() - 1);
        return withPicture(corner.equals(cell) ? "r" + turn(piece.item()) : "none");
    }

    private CellLook withPicture(String key) {
        return new CellLook(leather, edges, star, key);
    }

    public @NotNull String leather() {
        return leather;
    }

    /** Внешние края: сверху, справа, снизу, слева. */
    public @NotNull List<Boolean> edges() {
        return edges;
    }

    public boolean star() {
        return star;
    }

    public @NotNull String picture() {
        return picture;
    }

    /** Записывает вид в предмет (модель задаёт вызывающий). */
    public @NotNull ItemStack apply(@NotNull ItemStack stack) {
        ItemMeta meta = Objects.requireNonNull(stack, "stack").getItemMeta();
        CustomModelDataComponent data = meta.getCustomModelDataComponent();
        data.setStrings(List.of(leather, picture, Hint.NONE.key()));
        List<Boolean> flags = new ArrayList<>(edges);
        flags.add(star);
        data.setFlags(flags);
        meta.setCustomModelDataComponent(data);
        stack.setItemMeta(meta);
        return stack;
    }

    /** Подсвечивает клетку, не меняя остального вида. */
    static void hint(@NotNull ItemMeta meta, @NotNull Hint hint) {
        CustomModelDataComponent data = meta.getCustomModelDataComponent();
        List<String> strings = new ArrayList<>(data.getStrings());
        while (strings.size() < 3) {
            strings.add(strings.size() == 1 ? "none" : "");
        }
        strings.set(2, hint.key());
        data.setStrings(strings);
        meta.setCustomModelDataComponent(data);
    }
}
