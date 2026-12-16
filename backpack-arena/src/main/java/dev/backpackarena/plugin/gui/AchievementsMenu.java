package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.meta.Achievements;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.storage.PlayerProfile;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Достижения (Профиль → «Достижения», achievements.yml): категории с процентом, ступени
 * выбранной категории (или все сразу), «Забрать всё». Награда — очки достижений и монеты.
 * Фон — achievements_screen() в tools/gui_bg.py.
 *
 * <pre>
 * [кат][кат][кат][кат][кат][кат][   очки ×3   ]
 * [         ступени 9×3         ]
 * [назад ×2][ ][забрать ×3][ ][все ×2]
 * [вкладки]
 * </pre>
 */
public final class AchievementsMenu extends Menu {

    private static final int CATEGORIES = 6;
    private static final int[] POINTS = {6, 7, 8};
    private static final int FIRST = 9;
    private static final int PER_PAGE = 27;
    private static final int[] BACK = {36, 37};
    private static final int[] CLAIM = {39, 40, 41};
    private static final int[] ALL = {43, 44};

    private final BackpackArenaPlugin plugin;
    private final PlayerProfile profile;
    private final Achievements.Category category;
    private List<Achievements.Def> shown = List.of();

    private AchievementsMenu(BackpackArenaPlugin plugin, Player viewer, PlayerProfile profile,
                             Achievements.Category category) {
        super(viewer, 6, Component.text("Достижения" + (category != null ? " · " + category.name() : ""), Palette.GOLD),
                GuiTheme.ACHIEVEMENTS);
        this.plugin = plugin;
        this.profile = profile;
        this.category = category;
    }

    /** {@code category} null — все достижения. */
    public static void open(BackpackArenaPlugin plugin, Player viewer, Achievements.Category category) {
        plugin.database().loadProfile(viewer.getUniqueId(), viewer.getName(), profile -> {
            if (viewer.isOnline()) {
                new AchievementsMenu(plugin, viewer, profile, category).open();
            }
        });
    }

    private Map<Achievements.Stat, Integer> stats() {
        return profile.achievementStats(plugin.content().heroes().values(), plugin.content().quests());
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        boolean themed = GuiTheme.themed(viewer);
        Palette.fill(inv, Palette.PANEL);
        Achievements ach = plugin.content().achievements();
        Set<String> claimed = profile.achievements();
        Map<Achievements.Stat, Integer> stats = stats();

        List<Achievements.Category> cats = ach.categories();
        for (int i = 0; i < CATEGORIES; i++) {
            if (i >= cats.size()) {
                inv.setItem(i, Palette.pane(Palette.SLOT));
                continue;
            }
            Achievements.Category c = cats.get(i);
            long ready = c.list().stream()
                    .filter(d -> !claimed.contains(d.id()) && stats.getOrDefault(d.stat(), 0) >= d.target()).count();
            ItemStack tab = ItemRenderer.button(c.icon(), Material.BOOK, c.name() + " · "
                            + Achievements.percent(c, claimed) + "%", c == category ? Palette.GOLD : Palette.TEXT,
                    ready > 0 ? "Наград можно забрать: " + ready : "", c == category ? "Открыто" : "ЛКМ — показать");
            glint(tab, c == category);
            inv.setItem(i, tab);
        }
        int ready = ach.ready(stats, claimed);
        Tiles.tile(inv, themed, ItemRenderer.button("tile_medal", Material.GOLD_INGOT, "Очки достижений: "
                + Achievements.points(ach, claimed) + " / " + ach.maxPoints(), Palette.GREEN,
                "Получено " + claimed.size() + " из " + ach.all().size()), POINTS[1], POINTS);

        shown = category != null ? category.list() : ach.all();
        for (int i = 0; i < PER_PAGE; i++) {
            inv.setItem(FIRST + i, i < shown.size() ? render(shown.get(i), claimed, stats) : Palette.pane(Palette.SLOT));
        }

        Tiles.tile(inv, themed, ItemRenderer.button(Material.ARROW, "← Профиль", Palette.TEXT), BACK);
        Tiles.tile(inv, themed, ItemRenderer.button("tile_check", Material.LIME_DYE,
                ready > 0 ? "Забрать всё · " + ready : "Нечего забирать", ready > 0 ? Palette.GREEN : Palette.MUTED,
                ready > 0 ? "ЛКМ — забрать все готовые награды" : "Выполняйте ступени — награды появятся здесь"),
                CLAIM[1], CLAIM);
        ItemStack all = ItemRenderer.button("tile_collections_w2", Material.BOOKSHELF, "Все достижения",
                category == null ? Palette.GOLD : Palette.TEXT, category == null ? "Открыто" : "ЛКМ — показать все");
        glint(all, category == null);
        Tiles.tile(inv, themed, all, ALL[0], ALL);
        Hud.nav(inv, themed, Hud.Tab.PROFILE);
    }

    private ItemStack render(Achievements.Def d, Set<String> claimed, Map<Achievements.Stat, Integer> stats) {
        int have = Math.min(stats.getOrDefault(d.stat(), 0), d.target());
        String reward = "Награда: " + d.points() + " очков · " + d.coins() + " монет";
        String progress = d.stat().label() + ": " + have + " / " + d.target();
        if (claimed.contains(d.id())) {
            return ItemRenderer.button("tile_check", Material.LIME_DYE, d.name(), Palette.LIME, progress, "✔ Получено");
        }
        Achievements.Category c = categoryOf(d);
        String icon = c != null ? c.icon() : "tile_medal";
        if (have >= d.target()) {
            ItemStack stack = ItemRenderer.button(icon, Material.GOLD_INGOT, d.name(), Palette.GOLD, progress, reward,
                    "ЛКМ — забрать");
            glint(stack, true);
            return stack;
        }
        ItemStack stack = ItemRenderer.button(icon, Material.GRAY_DYE, d.name(), Palette.MUTED, progress, reward);
        stack.setAmount(Math.max(1, Math.min(99, (int) (100L * have / Math.max(1, d.target())))));
        return stack;
    }

    private Achievements.Category categoryOf(Achievements.Def d) {
        for (Achievements.Category c : plugin.content().achievements().categories()) {
            if (c.list().contains(d)) return c;
        }
        return null;
    }

    private static void glint(ItemStack stack, boolean on) {
        if (on) {
            ItemMeta meta = stack.getItemMeta();
            meta.setEnchantmentGlintOverride(true);
            stack.setItemMeta(meta);
        }
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (Hud.navClick(plugin, viewer, slot, null)) return;
        List<Achievements.Category> cats = plugin.content().achievements().categories();
        if (slot < CATEGORIES && slot < cats.size()) {
            if (cats.get(slot) != category) {
                viewer.playSound(viewer.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.3f);
                new AchievementsMenu(plugin, viewer, profile, cats.get(slot)).open();
            }
            return;
        }
        if (BigTiles.in(slot, ALL)) {
            if (category != null) {
                new AchievementsMenu(plugin, viewer, profile, null).open();
            }
            return;
        }
        if (BigTiles.in(slot, BACK)) {
            ProfileMenu.open(plugin, viewer);
            return;
        }
        if (BigTiles.in(slot, CLAIM)) {
            claim(plugin.content().achievements().all());
            return;
        }
        int i = slot - FIRST;
        if (i >= 0 && i < shown.size()) {
            claim(List.of(shown.get(i)));
        }
    }

    private void claim(List<Achievements.Def> defs) {
        Map<Achievements.Stat, Integer> stats = stats();
        int coins = 0;
        int points = 0;
        for (Achievements.Def d : defs) {
            if (profile.claimAchievement(d, stats)) {
                coins += d.coins();
                points += d.points();
            }
        }
        if (points == 0) return;
        plugin.database().saveProfile(profile);
        viewer.playSound(viewer.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.2f);
        Msg.bar(viewer, "+" + points + " очков достижений, +" + coins + " монет", Palette.LIME);
        render();
    }
}
