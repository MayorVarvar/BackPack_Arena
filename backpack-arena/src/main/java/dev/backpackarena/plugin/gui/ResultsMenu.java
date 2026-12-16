package dev.backpackarena.plugin.gui;

import com.google.gson.Gson;
import dev.backpackarena.results.RoundSummary;
import dev.backpackarena.plugin.match.Match;
import dev.backpackarena.plugin.match.journal.RoundDamage;
import dev.backpackarena.core.economy.EconomyConfig;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.match.RoundReport;
import dev.backpackarena.plugin.match.journal.CombatJournal;
import dev.backpackarena.plugin.match.journal.FightStats;
import dev.backpackarena.plugin.session.PlayerSession;
import dev.backpackarena.plugin.tutorial.TutorialService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * Итоги раунда (макет «5. Игровой процесс»). Фон — results_screen() в tools/gui_bg.py, полоса
 * вердикта своего цвета для победы, поражения и ничьей ({@link GuiTheme#results}).
 *
 * <pre>
 * [            ПОБЕДА / ПОРАЖЕНИЕ / НИЧЬЯ            ]
 * [Вы ×4                ]   [Соперник ×4             ]
 * [урон: полоса ←       ][⚔][урон: полоса →          ]
 * [блок: полоса ←       ][🛡][блок: полоса →          ]
 * [лечение: полоса ←    ][❤][лечение: полоса →       ]
 * [золото ×2][крафт][  ДАЛЬШЕ ×3  ][жизни][победы ×2]
 * </pre>
 * Полосы идут от середины навстречу друг другу: длина — доля от большего из двух значений.
 */
public final class ResultsMenu extends Menu {

    private static final int[] VERDICT = {0, 1, 2, 3, 4, 5, 6, 7, 8};
    private static final int[] ME = {9, 10, 11, 12};
    private static final int JOURNAL = 13;
    private static final int[] ENEMY = {14, 15, 16, 17};
    private static final int[][] ME_BARS = {{18, 19, 20, 21}, {27, 28, 29, 30}, {36, 37, 38, 39}};
    private static final int[] STAT = {22, 31, 40};
    private static final int[][] ENEMY_BARS = {{23, 24, 25, 26}, {32, 33, 34, 35}, {41, 42, 43, 44}};
    private static final int[] GOLD = {45, 46};
    private static final int CRAFT = 47;
    private static final int[] NEXT = {48, 49, 50};
    private static final int LIVES = 51;
    private static final int[] WINS = {52, 53};

    private static final Gson JSON = new Gson();
    private boolean leaving;
    private final BackpackArenaPlugin plugin;
    private final PlayerSession session;
    private final RoundReport report;

    public ResultsMenu(BackpackArenaPlugin plugin, Player viewer, PlayerSession session, RoundReport report) {
        super(viewer, 6, summaryTitle(plugin, viewer, session, report), GuiTheme.results(report.outcome()), Layout.CUSTOM);
        this.plugin = plugin;
        this.session = session;
        this.report = report;
    }

    private static Component summaryTitle(BackpackArenaPlugin plugin, Player player, PlayerSession session, RoundReport r) {
        var title = Component.text("Итоги раунда " + r.round(), Palette.GOLD);
        var fight = plugin.matches().lastFight(player.getUniqueId()).orElse(null);
        if (fight == null || !ClientMod.present(player)) return title;
        var run = session.run();
        var foe = run.content().heroes().values().stream().filter(h -> h.name().equals(r.opponentHero())).findFirst().orElseThrow();
        var mine = side(run.hero(), "Вы", r.me(), fight, fight.side());
        var enemy = side(foe, session.match().mode() == Match.Mode.TRAINING ? "Тренировочный бот" : r.opponent(),
                r.enemy(), fight, 1 - fight.side());
        Integer trophies = null;
        if (session.match().mode() == Match.Mode.DUEL) {
            var meta = run.content().meta();
            trophies = r.outcome() == RunState.Outcome.WIN ? meta.trophiesPerWin() : 0;
            if (run.wins() >= run.content().economy().winsToFinish()) trophies += meta.trophiesFullRun();
        }
        var fishing = r.fishing();
        var catchInfo = fishing == null ? null : new RoundSummary.Fishing(
                fishing.catchItem() == null ? "river_rod" : fishing.catchItem().id(),
                RoundReport.fishingLabel(fishing), fishing.chance());
        var summary = new RoundSummary(r.round(), r.outcome().name(), mine, enemy, r.goldTotal(), run.lives(),
                trophies, destination(session), r.crafted(), catchInfo);
        return title.insertion(RoundSummary.MARKER + JSON.toJson(summary));
    }

    private static RoundSummary.Side side(HeroDef hero, String player, FightStats stats, CombatJournal.Fight fight, int index) {
        return new RoundSummary.Side(hero.id(), hero.name(), player, Math.round(stats.dealt()), Math.round(stats.defended()),
                Math.round(stats.healed()), RoundDamage.lines(fight.result(), index, hero));
    }

    private static String destination(PlayerSession session) {
        if (session.match().ended()) return "К итогам забега";
        var pending = session.run().decisions().pending();
        if (pending != null) return switch (pending) {
            case SHIELD -> "Выбрать щит";
            case ROUTE -> "Выбрать маршрут";
            case ELEMENT -> "Выбрать стихию";
        };
        if (!session.run().giftChoices().isEmpty()) return "К выбору дара";
        if (!session.relicChoices().isEmpty()) return "К выбору реликвии";
        if (!session.run().uniqueChoices().isEmpty()) return "К выбору предмета";
        return "В магазин · раунд " + session.run().round();
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        boolean themed = GuiTheme.themed(viewer);
        RunState run = session.run();
        EconomyConfig eco = run.content().economy();
        Palette.fill(inv, Palette.PANEL);

        // вердикт: надпись рисует фон, во всех слотах полосы одна подсказка
        String time = String.format(Locale.ROOT, "%.1f", report.duration()).replace('.', ',');
        String vs = report.opponent() + " (" + report.opponentHero() + ")";
        ItemStack verdict = switch (report.outcome()) {
            case WIN -> ItemRenderer.button(Material.EMERALD_BLOCK, "ПОБЕДА!", Palette.GREEN,
                    "Раунд " + report.round() + " · вы победили " + vs + " за " + time + " с.",
                    report.streak() > 1 ? report.streak() + " победы подряд." : "Первая победа в серии.");
            case LOSS -> ItemRenderer.button(Material.REDSTONE_BLOCK, "ПОРАЖЕНИЕ", Palette.RED,
                    "Раунд " + report.round() + " · " + vs + " победил за " + time + " с.", "Минус одна жизнь.");
            case DRAW -> ItemRenderer.button(Material.GOLD_BLOCK, "НИЧЬЯ", Palette.GOLD,
                    "Раунд " + report.round() + " · против " + vs + ".", "Ничья не меняет ни жизни, ни победы.");
        };
        Tiles.tile(inv, themed, verdict, VERDICT);

        ItemStack me = Hud.head(viewer.getUniqueId(), viewer.getName(), "Вы · " + run.hero().name(), Palette.GREEN,
                report.me().lines());
        Tiles.tile(inv, themed, me, ME[0], ME);
        ItemStack enemy = ItemRenderer.button(Material.ZOMBIE_HEAD, "Соперник · " + vs, Palette.RED,
                report.enemy().lines());
        HeroDef enemyHero = hero(report.opponentHero());
        if (enemyHero != null) {
            enemy = Icons.icon(Icons.icon(enemy, "hero_" + enemyHero.id()), "tile_hero_" + enemyHero.id());
        }
        Tiles.tile(inv, themed, enemy, ENEMY[ENEMY.length - 1], ENEMY);

        FightStats a = report.me();
        FightStats b = report.enemy();
        compare(inv, themed, 0, "quest_sword", Material.IRON_SWORD, "Урон", a.dealt(), b.dealt(),
                "Самый сильный удар: " + fmt(a.maxHit()) + " против " + fmt(b.maxHit()));
        compare(inv, themed, 1, "tile_shield", Material.SHIELD, "Защита", a.defended(), b.defended(),
                "Щиты: " + fmt(a.blocked()) + " · в броню: " + fmt(a.absorbed()) + " (у соперника "
                        + fmt(b.blocked()) + " и " + fmt(b.absorbed()) + ")");
        inv.setItem(JOURNAL, ItemRenderer.button(Material.WRITABLE_BOOK, "Журнал боя", Palette.CYAN,
                "Все удары, блоки и эффекты по секундам,", "урон по источникам и итоги сторон.",
                "Также: /ba journal", "ЛКМ — открыть"));
        compare(inv, themed, 2, "tile_heart", Material.GLISTERING_MELON_SLICE, "Лечение", a.healed(), b.healed(),
                "У вас осталось " + fmt(report.hpLeft()) + " из " + fmt(report.maxHp()) + " здоровья");

        List<String> income = new ArrayList<>();
        income.add("Доход раунда " + run.round() + ": +" + report.goldBase());
        if (report.goldWin() > 0) {
            income.add("Бонус за победу: +" + report.goldWin());
        }
        if (report.goldStreak() > 0) {
            income.add("Серия: " + report.streak() + " победы подряд: +" + report.goldStreak());
        }
        income.add("Остаток золота переходит в следующий раунд.");
        if (report.fishing() != null) income.add("Рыбалка · " + RoundReport.fishingLabel(report.fishing()));
        ItemStack gold = ItemRenderer.button("tile_shop", Material.GOLD_INGOT,
                "Золото на раунд " + run.round() + ": +" + report.goldTotal(), Palette.GOLD, income.toArray(String[]::new));
        gold.setAmount(Math.max(1, Math.min(99, report.goldTotal())));
        Tiles.tile(inv, themed, gold, GOLD[0], GOLD);

        inv.setItem(CRAFT, report.crafted().isEmpty()
                ? ItemRenderer.button("tile_check", Material.LIGHT_GRAY_STAINED_GLASS_PANE, "Крафта не было",
                Palette.MUTED, "Положите ингредиенты рядом в рюкзаке")
                : ItemRenderer.button("tile_recipes", Material.ANVIL, "Крафт после боя", Palette.PURPLE,
                report.crafted().toArray(String[]::new)));

        // надпись «Дальше» рисует фон
        Tiles.tile(inv, themed, ItemRenderer.button(Material.GOLD_BLOCK,
                "Дальше · " + destination(session), Palette.GOLD), NEXT);

        int maxLives = Math.max(eco.lives(), run.lives());
        ItemStack lives = ItemRenderer.button("tile_heart", Material.RED_DYE, "Жизни · " + run.lives() + " из " + maxLives,
                Palette.HP, "Матч кончается при потере всех жизней");
        lives.setAmount(Math.max(1, run.lives()));
        inv.setItem(LIVES, lives);
        int toFinish = eco.winsToFinish();
        ItemStack wins = ItemRenderer.button("tile_trophy", Material.NETHER_STAR, "Победы · " + run.wins() + " из " + toFinish,
                Palette.GREEN, "Матч кончается на " + toFinish + " победах");
        wins.setAmount(Math.max(1, Math.min(99, run.wins())));
        Tiles.tile(inv, themed, wins, WINS[0], WINS);

        Controls.render(viewer, session);
    }

    /** Строка сравнения: полоса «вы» растёт от середины влево, полоса соперника — вправо. */
    private void compare(Inventory inv, boolean themed, int row, String icon, Material fallback, String name,
                         double mine, double theirs, String note) {
        double max = Math.max(1, Math.max(mine, theirs));
        String line = name + ": " + fmt(mine) + " против " + fmt(theirs);
        inv.setItem(STAT[row], ItemRenderer.button(icon, fallback, line, Palette.TEXT, note));
        Tiles.barReversed(inv, themed, ItemRenderer.button(Material.LIME_DYE, "Вы · " + name.toLowerCase(Locale.ROOT)
                + ": " + fmt(mine), Palette.GREEN, note), mine / max, "lime", ME_BARS[row]);
        Tiles.bar(inv, themed, ItemRenderer.button(Material.RED_DYE, "Соперник · " + name.toLowerCase(Locale.ROOT)
                + ": " + fmt(theirs), Palette.RED), theirs / max, "red", ENEMY_BARS[row]);
    }

    @Override
    public void onClose() {
        leaveResults(false);
    }

    private void leaveResults(boolean next) {
        if (leaving) return;
        leaving = true;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (plugin.sessions().get(viewer) != session) return;
            if (session.match().ended()) {
                plugin.matches().dismissFinalResults(session, next);
                return;
            }
            plugin.matches().leaveRoundView(session);
            if (next) plugin.matches().menus().openShop(viewer);
        });
    }

    private HeroDef hero(String name) {
        for (HeroDef h : session.run().content().heroes().values()) {
            if (h.name().equals(name)) return h;
        }
        return null;
    }

    private static String fmt(double v) {
        return String.valueOf(Math.round(v));
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (slot == JOURNAL) {
            plugin.matches().lastFight(viewer.getUniqueId())
                    .ifPresent(fight -> CombatJournal.open(viewer, fight));
            return;
        }
        if (BigTiles.in(slot, NEXT)) {
            plugin.tutorial().on(viewer, TutorialService.Trigger.RESULTS_NEXT);
            leaveResults(true);
        }
    }
}
