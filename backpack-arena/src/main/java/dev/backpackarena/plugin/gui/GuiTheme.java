package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.run.RunState;
import dev.backpackarena.lobby.CampSection;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Фоны экранов в стиле макета поверх окна сундука. Картинка — глиф шрифта backpackarena:gui
 * (tools/gui_bg.py), который выводится в заголовке окна: сдвиг влево на 8 px к краю окна,
 * фон 176x222 (у экранов матча — четыре глифа-четвертинки, {@link #tiled}), сдвиг обратно к месту
 * заголовка. Пустые панели меню заменяются прозрачными
 * предметами, сквозь них виден фон. Игрокам без пака — обычный заголовок и стеклянные панели.
 */
public final class GuiTheme {

    /** −1: глиф-четвертинка шириной 88 px шагает на 89 — назад к стыку со следующей. */
    private static final String JOINT = "\uF801";
    /** −177: от правого края верхней половины фона к левому краю нижней. */
    private static final String NEXT_ROW = "\uF880\uF820\uF810\uF801";

    // глифы фонов: порядок совпадает с SCREENS в tools/gui_bg.py
    public static final String MAIN_MENU = tiled('\uE000', 7);
    public static final String SHOP = tiled('\uE001', 0);
    public static final String HERO = "\uE002";
    public static final String RELIC = tiled('\uE003', 1);
    public static final String UNIQUE = tiled('\uE004', 2);
    public static final String RESULTS = tiled('\uE005', 3);
    public static final String PROFILE = "\uE006";
    public static final String CATALOG = "\uE007";
    public static final String UPGRADE = "\uE008";
    public static final String BACKPACK = tiled('\uE009', 4);
    public static final String RECIPES = "\uE00A";
    public static final String BUILDS = tiled('\uE00B', 10);
    public static final String PLAY = tiled('\uE00C', 8);
    public static final String COLLECTIONS = "\uE00D";
    public static final String ARTIFACTS = "\uE00E";
    public static final String ITEM_CARD = "\uE00F";
    public static final String BUILDS_MATCH = "\uE018";
    public static final String WATCH = "\uE019";
    public static final String HISTORY = "\uE01A";
    // Отдельный глиф компактной лавки: клиент не увеличит старую панель E01B с длинным низом.
    public static final String META_SHOP = "\uE028";
    public static final String CHESTS = "\uE01C";
    public static final String ARENAS = tiled('\uE01D', 9);
    public static final String QUESTS = "\uE01E";
    public static final String SEASON = "\uE01F";
    public static final String COLLECTIONS_HEROES = "\uE020";
    public static final String COLLECTIONS_RELICS = "\uE021";
    public static final String LEADERS = "\uE022";
    public static final String ACHIEVEMENTS = "\uE023";
    public static final String RESULTS_LOSS = tiled('\uE024', 5);
    public static final String RESULTS_DRAW = tiled('\uE025', 6);
    public static final String GIFTS = "\uE026";
    public static final String GIFT_CHOICE = "\uE027";

    public static final String DAILY_OFFERS = "\uE029";
    public static final String RARITY_CARDS = "\uE02A";
    public static final String BUILD_DETAIL = "\uE02B";
    public static final String ARENA_ITEMS = "\uE02C";
    public static final String CHEST_REWARD = "\uE02D";
    public static final String UPGRADE_COLLECTION = "\uE02E";

    /** Фон итогов раунда: полоса вердикта зелёная, красная или жёлтая (results_* в tools/gui_bg.py). */
    public static String results(RunState.Outcome outcome) {
        return switch (outcome) {
            case WIN -> RESULTS;
            case LOSS -> RESULTS_LOSS;
            case DRAW -> RESULTS_DRAW;
        };
    }

    /** Фон выбора героя: глиф 0xE010 + 2 * индекс + (закрыт ? 1 : 0) — hero_N_open/locked в tools/gui_bg.py. */
    public static String hero(int index, boolean locked) {
        int k = 2 * index + (locked ? 1 : 0);
        return tiled((char) (0xE010 + k), 11 + k);
    }

    private static final Key FONT = Key.key("backpackarena", "gui");
    /** −8: от места заголовка (x = 8) к левому краю окна. */
    private static final String TO_EDGE = "\uF808";
    /** −169: после фона (advance 177) обратно к x = 8. */
    private static final String BACK_TO_TITLE = "\uF880\uF820\uF808\uF801";

    private GuiTheme() {
    }

    /**
     * Фон экрана матча в стиле «Дерево и кожа» (tools/gui_wood.py): картинка вдвое чётче, поэтому
     * она из четырёх глифов 88x111 — атлас шрифта 256x256 не вмещает 352x444 целиком. Левый верхний —
     * символ экрана, остальные — 0xE100 + 3 * {@code n} + 0..2 (n — номер в WOOD из tools/gui_bg.py).
     * Как и обычный фон, в итоге сдвигает на 177 от начала.
     */
    private static String tiled(char topLeft, int n) {
        char next = (char) (0xE100 + 3 * n);
        return "" + topLeft + JOINT + next + NEXT_ROW + (char) (next + 1) + JOINT + (char) (next + 2);
    }

    public static boolean themed(Player viewer) {
        return Icons.packLoaded(viewer);
    }

    /** Заголовок с фоном и текстом {@code title} на обычном месте. */
    public static Component title(Player viewer, String background, Component title) {
        if (!themed(viewer)) return title;
        char glyph = background.charAt(0);
        boolean camp = CampSection.forGlyph(glyph) != null;
        String panel = camp ? String.valueOf(glyph) : background;
        Key font = camp ? Key.key("backpackarena", CampSection.FONT) : FONT;
        return Component.text()
                // белый цвет — иначе заголовок окна тонирует картинку в серый
                .append(Component.text(TO_EDGE + panel + BACK_TO_TITLE, NamedTextColor.WHITE).font(font))
                .append(title)
                .build();
    }

    /** Прозрачный слот без подсказки; без пака — тёмная стеклянная панель. */
    public static ItemStack blank() {
        ItemStack stack = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta meta = stack.getItemMeta();
        meta.setHideTooltip(true);
        meta.setItemModel(new NamespacedKey("backpackarena", "blank"));
        stack.setItemMeta(meta);
        return stack;
    }

    /** Заменяет пустые панели ({@link Palette#pane}) прозрачными: их место рисует фон. */
    public static void clearFillers(Inventory inv) {
        ItemStack blank = blank();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack != null && (stack.getType() == Palette.PANEL || stack.getType() == Palette.SLOT)
                    && stack.hasItemMeta() && stack.getItemMeta().isHideTooltip() && !stack.getItemMeta().hasLore()) {
                inv.setItem(i, blank);
            }
        }
    }
}
