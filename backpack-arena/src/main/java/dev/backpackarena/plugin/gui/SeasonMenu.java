package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.quest.QuestBook;
import dev.backpackarena.core.quest.QuestConfig;
import dev.backpackarena.core.quest.QuestConfig.QuestReward;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.storage.PlayerProfile;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * Сезон (главное меню → «Сезон»): полоса с названием сезона, 27 уровней наград (ЛКМ — забрать
 * открытый уровень), уровень и полоса опыта сезона, нижние вкладки (вкладка «События» ведёт
 * в «Квесты»). Фон — season_screen() в tools/gui_bg.py.
 */
public final class SeasonMenu extends Menu {

    private static final int INFO = 0;
    private static final int[] HEADER = {1, 2, 3, 4, 5, 6, 7, 8};
    private static final int LEVEL_FIRST = 9;
    private static final int LEVELS_SHOWN = 27;
    private static final int LEVEL = 36;
    private static final int[] XP_BAR = {37, 38, 39, 40, 41, 42, 43, 44};

    private final BackpackArenaPlugin plugin;
    private final PlayerProfile profile;
    private final QuestConfig cfg;

    private SeasonMenu(BackpackArenaPlugin plugin, Player viewer, PlayerProfile profile) {
        super(viewer, 6, Component.text(plugin.content().quests().season().name(), Palette.GOLD), GuiTheme.SEASON);
        this.plugin = plugin;
        this.profile = profile;
        this.cfg = plugin.content().quests();
    }

    public static void open(BackpackArenaPlugin plugin, Player viewer) {
        plugin.database().loadProfile(viewer.getUniqueId(), viewer.getName(), profile -> {
            if (viewer.isOnline()) {
                profile.quests().rollDay(plugin.content().quests(), QuestTexts.today(), profile.questSalt());
                new SeasonMenu(plugin, viewer, profile).open();
            }
        });
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        boolean themed = GuiTheme.themed(viewer);
        QuestBook book = profile.quests();
        QuestConfig.Season s = cfg.season();
        Palette.fill(inv, Palette.PANEL);
        int level = s.level(book.seasonXp());
        int max = s.levels().size();

        String[] info = {
                "Уровень: " + level + " / " + max + " · опыт сезона: " + book.seasonXp(),
                s.ends().isEmpty() ? "Сезон без даты окончания" : "Сезон идёт до " + s.ends(),
                "Опыт: " + s.matchXp() + " за матч, " + s.winXp() + " за каждый выигранный бой,",
                "задания дня и испытания сезона («Квесты»)"};
        ItemStack header = ItemRenderer.button("season_star", Material.NETHER_STAR, s.name(), Palette.PURPLE, info);
        Tiles.tile(inv, themed, header, INFO, HEADER);

        for (int i = 0; i < LEVELS_SHOWN; i++) {
            int lvl = i + 1;
            if (lvl > max) {
                inv.setItem(LEVEL_FIRST + i, GuiTheme.blank());
                continue;
            }
            QuestReward r = s.levels().get(i);
            boolean claimed = book.levelClaimed(lvl);
            boolean ready = !claimed && level >= lvl;
            ItemStack item = ItemRenderer.button(claimed ? "tile_check" : QuestTexts.rewardIcon(r),
                    Material.PAPER, "Уровень " + lvl, claimed ? Palette.MUTED : ready ? Palette.GREEN : Palette.TEXT,
                    QuestTexts.describe(plugin, r),
                    claimed ? "✔ Получено" : ready ? "ЛКМ — забрать"
                            : "Нужно " + lvl * s.xpPerLevel() + " опыта сезона (ещё " + (lvl * s.xpPerLevel() - book.seasonXp()) + ")");
            if (ready) {
                QuestTexts.glint(item);
            }
            inv.setItem(LEVEL_FIRST + i, item);
        }

        int into = level >= max ? s.xpPerLevel() : book.seasonXp() - level * s.xpPerLevel();
        String toNext = level >= max ? "Пропуск пройден!" : "До уровня " + (level + 1) + ": " + into + " / " + s.xpPerLevel();
        ItemStack star = ItemRenderer.button("season_star", Material.NETHER_STAR, "Уровень сезона " + level, Palette.GOLD,
                toNext, "Наград можно забрать: " + book.levelsReady(cfg));
        star.setAmount(Math.max(1, Math.min(99, level)));
        inv.setItem(LEVEL, star);
        Tiles.bar(inv, themed, ItemRenderer.button(Material.EXPERIENCE_BOTTLE, toNext, Palette.GOLD,
                "Наград можно забрать: " + book.levelsReady(cfg)), (double) into / Math.max(1, s.xpPerLevel()), "gold",
                XP_BAR);
        Hud.nav(inv, themed, Hud.Tab.EVENTS);
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (Hud.navClick(plugin, viewer, slot, null)) {     // «События» отсюда ведут в «Квесты»
            return;
        }
        int i = slot - LEVEL_FIRST;
        if (i < 0 || i >= LEVELS_SHOWN) return;
        QuestBook.Claim claim = profile.quests().claimLevel(cfg, i + 1);
        switch (claim.result()) {
            case OK -> {
                profile.grant(claim.reward());
                plugin.database().saveProfile(profile);
                viewer.playSound(viewer.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.4f);
                Msg.good(viewer, "Уровень " + (i + 1) + ": " + QuestTexts.describe(plugin, claim.reward())
                        + (claim.reward().chests().isEmpty() ? "" : " (сундуки — в меню «Сундуки»)"));
                render();
            }
            case NOT_READY -> Msg.bar(viewer, "Уровень ещё не открыт", Palette.MUTED);
            case ALREADY_CLAIMED -> Msg.bar(viewer, "Награда уже получена", Palette.MUTED);
            case UNKNOWN -> {
            }
        }
    }
}
