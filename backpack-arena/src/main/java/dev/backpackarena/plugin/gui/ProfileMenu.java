package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.meta.Achievements;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.progression.ProgressionConfig;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.match.Match;
import dev.backpackarena.plugin.storage.Database;
import dev.backpackarena.plugin.storage.PlayerProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * Вкладка «Профиль»: шапка (голова, имя, уровень, кубки, очки достижений), рейтинг (матчи, бои,
 * доля побед, безупречные забеги), победы и поражения в боях, герои, вкладки «История матчей»,
 * «Достижения», «Сборки» и нижние вкладки. Числа — в названиях плиток. Фон — profile_screen()
 * в tools/gui_bg.py.
 *
 * <pre>
 * [голова][имя ×3][уровень ×2][кубки][достижения ×2]
 * [Рейт.][матчи ×2][бои ×2][% побед ×2][безупр. ×2]
 * [     ][победы в боях ×4][поражения ×4]
 * [Герои][открыто ×2][уровни ×2][лучший герой ×4]
 * [история ×3][достижения ×3][сборки ×3]
 * [вкладки]
 * </pre>
 */
public final class ProfileMenu extends Menu {

    private static final int HEAD = 0;
    private static final int[] NAME = {1, 2, 3};
    private static final int[] LEVEL = {4, 5};
    private static final int TROPHIES = 6;
    private static final int[] POINTS = {7, 8};
    private static final int RATING = 9;
    private static final int[] MATCHES = {10, 11};
    private static final int[] FIGHTS = {12, 13};
    private static final int[] RATE = {14, 15};
    private static final int[] FLAWLESS = {16, 17};
    private static final int[] WINS = {19, 20, 21, 22};
    private static final int[] LOSSES = {23, 24, 25, 26};
    private static final int HEROES = 27;
    private static final int[] OPENED = {28, 29};
    private static final int[] LEVELS = {30, 31};
    private static final int[] BEST = {32, 33, 34, 35};
    private static final int[] HISTORY = {36, 37, 38};
    private static final int[] ACHIEVEMENTS = {39, 40, 41};
    private static final int[] BUILDS = {42, 43, 44};

    private final BackpackArenaPlugin plugin;
    private final PlayerProfile profile;
    private final List<Database.MatchRow> history;

    private ProfileMenu(BackpackArenaPlugin plugin, Player viewer, PlayerProfile profile, List<Database.MatchRow> history) {
        super(viewer, 6, Component.text("Профиль · " + viewer.getName(), Palette.GOLD), GuiTheme.PROFILE);
        this.plugin = plugin;
        this.profile = profile;
        this.history = history;
    }

    /** Загружает профиль и историю из базы и открывает меню. */
    public static void open(BackpackArenaPlugin plugin, Player viewer) {
        plugin.database().loadProfile(viewer.getUniqueId(), viewer.getName(), profile ->
                plugin.database().loadHistory(viewer.getUniqueId(), rows -> {
                    if (viewer.isOnline()) {
                        new ProfileMenu(plugin, viewer, profile, rows).open();
                    }
                }));
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        boolean themed = GuiTheme.themed(viewer);
        Palette.fill(inv, Palette.PANEL);
        GameContent content = plugin.content();
        ProgressionConfig prog = content.progression();

        int perLevel = plugin.getConfig().getInt("xp-per-level", 100);
        int level = profile.level(perLevel);
        int into = profile.xp() % Math.max(1, perLevel);
        inv.setItem(HEAD, Hud.head(viewer.getUniqueId(), viewer.getName(), viewer.getName(), Palette.TEXT,
                "Профиль игрока"));
        Tiles.cell(inv, themed, null, Material.NAME_TAG, viewer.getName(), Palette.TEXT, NAME,
                "Монет: " + profile.wallet().coins() + " · самоцветов: " + profile.gems(),
                "Карточек улучшения: " + profile.cards());
        ItemStack lvl = ItemRenderer.button(Material.EXPERIENCE_BOTTLE, "Уровень " + level, Palette.BLUE,
                into + " / " + perLevel + " опыта до " + (level + 1) + " уровня", "Опыт — за каждый матч и за победы");
        lvl.setAmount(Math.max(1, Math.min(99, level)));
        Tiles.tile(inv, themed, lvl, LEVEL[0], LEVEL);
        inv.setItem(TROPHIES, ItemRenderer.button("tile_trophy", Material.GOLDEN_HELMET,
                profile.wallet().trophies() + " кубков", Palette.GOLD, "ЛКМ — арены"));
        Achievements ach = content.achievements();
        Map<Achievements.Stat, Integer> stats = profile.achievementStats(content.heroes().values(), content.quests());
        int ready = ach.ready(stats, profile.achievements());
        Tiles.cell(inv, themed, "tile_medal", Material.GOLD_INGOT, "Очки достижений: "
                        + Achievements.points(ach, profile.achievements()) + " / " + ach.maxPoints(), Palette.GREEN,
                POINTS, ready > 0 ? "Наград можно забрать: " + ready : "ЛКМ — достижения");

        inv.setItem(RATING, ItemRenderer.button(Material.COMPASS, "Рейтинг", Palette.TEXT, "Итоги всех матчей"));
        int fights = profile.fights();
        int rate = fights == 0 ? 0 : Math.round(100f * profile.wins() / fights);
        Tiles.cell(inv, themed, "tile_items", Material.CHEST, profile.matches() + " матчей", Palette.TEXT, MATCHES,
                "Забегов сыграно: тренировки и дуэли");
        Tiles.cell(inv, themed, "tile_play", Material.IRON_SWORD, fights + " боёв", Palette.TEXT, FIGHTS,
                "Бои внутри забегов");
        Tiles.cell(inv, themed, "quest_sword", Material.GOLDEN_SWORD, rate + "% побед", Palette.TEXT, RATE,
                "Доля выигранных боёв");
        Tiles.cell(inv, themed, "tile_check", Material.TOTEM_OF_UNDYING, profile.flawless() + " безупречных", Palette.TEXT,
                FLAWLESS, "Полный забег без поражений", "Лучший забег: " + profile.bestWins() + " побед");
        Tiles.cell(inv, themed, "quest_sword", Material.LIME_DYE, profile.wins() + " побед в боях", Palette.GREEN, WINS);
        Tiles.cell(inv, themed, null, Material.SKELETON_SKULL, profile.losses() + " поражений в боях", Palette.RED, LOSSES);

        List<HeroDef> heroes = new ArrayList<>(content.heroes().values());
        long opened = heroes.stream().filter(profile::hasHero).count();
        int levels = heroes.stream().filter(profile::hasHero).mapToInt(h -> prog.heroLevel(profile.heroXp(h.id()))).sum();
        inv.setItem(HEROES, ItemRenderer.button(Material.ARMOR_STAND, "Герои", Palette.TEXT, "ЛКМ — выбор героя"));
        Tiles.cell(inv, themed, null, Material.ARMOR_STAND, opened + " / " + heroes.size() + " открыто", Palette.TEXT,
                OPENED, "Новых героев открывают за самоцветы");
        Tiles.cell(inv, themed, null, Material.EXPERIENCE_BOTTLE, "Сумма уровней: " + levels, Palette.TEXT, LEVELS,
                "Уровни героев растут от опыта матчей");
        HeroDef best = best(heroes);
        List<String> lines = heroLines(heroes);
        Tiles.cell(inv, themed, "tile_hero_" + best.id(), Material.ARMOR_STAND, "Лучший: " + best.name() + " · ур. "
                + prog.heroLevel(profile.heroXp(best.id())), Palette.GOLD, BEST, lines.toArray(String[]::new));

        Tiles.cell(inv, themed, "tile_quests", Material.MAP, "История матчей · " + history.size(), Palette.TEXT, HISTORY,
                history.isEmpty() ? "Пока пусто — сыграйте тренировку" : "ЛКМ — последние матчи");
        Tiles.cell(inv, themed, "tile_medal", Material.GOLD_INGOT, "Достижения", ready > 0 ? Palette.GREEN : Palette.TEXT,
                ACHIEVEMENTS, ready > 0 ? "Наград можно забрать: " + ready : "ЛКМ — все достижения");
        Tiles.cell(inv, themed, "tile_items", Material.WRITABLE_BOOK, "Сборки", Palette.TEXT, BUILDS,
                "Сохранённые рюкзаки: сумки, предметы, реликвии");
        Hud.nav(inv, themed, Hud.Tab.PROFILE);
    }

    /** Герой с наибольшим опытом; без игр — первый. */
    private HeroDef best(List<HeroDef> heroes) {
        HeroDef best = heroes.get(0);
        for (HeroDef h : heroes) {
            if (profile.heroXp(h.id()) > profile.heroXp(best.id())) {
                best = h;
            }
        }
        return best;
    }

    /** Уровень и доля побед каждого героя по истории матчей. */
    private List<String> heroLines(List<HeroDef> heroes) {
        List<String> lines = new ArrayList<>();
        ProgressionConfig prog = plugin.content().progression();
        for (HeroDef hero : heroes) {
            int wins = 0;
            int losses = 0;
            for (Database.MatchRow row : history) {
                if (hero.id().equals(row.hero())) {
                    wins += row.wins();
                    losses += row.losses();
                }
            }
            int rate = wins + losses == 0 ? 0 : Math.round(100f * wins / (wins + losses));
            lines.add(hero.name() + ": " + (profile.hasHero(hero)
                    ? "ур. " + prog.heroLevel(profile.heroXp(hero.id())) + " · " + rate + "% побед"
                    : "закрыт · " + hero.unlockGems() + " самоцветов"));
        }
        lines.add("ЛКМ — выбор героя");
        return lines;
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (Hud.navClick(plugin, viewer, slot, Hud.Tab.PROFILE)) return;
        viewer.playSound(viewer.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.3f);
        if (slot == TROPHIES) {
            ArenasMenu.open(plugin, viewer);
        } else if (BigTiles.in(slot, HISTORY)) {
            new HistoryMenu(plugin, viewer, history).open();
        } else if (BigTiles.in(slot, ACHIEVEMENTS) || BigTiles.in(slot, POINTS)) {
            AchievementsMenu.open(plugin, viewer, null);
        } else if (BigTiles.in(slot, BUILDS)) {
            BuildsMenu.open(plugin, viewer, null);
        } else if (slot == HEROES || BigTiles.in(slot, OPENED) || BigTiles.in(slot, LEVELS) || BigTiles.in(slot, BEST)) {
            plugin.matches().openHeroSelect(viewer, Match.Mode.TRAINING);
        }
    }
}
