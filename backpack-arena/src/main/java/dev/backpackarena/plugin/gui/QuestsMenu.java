package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.quest.QuestBook;
import dev.backpackarena.core.quest.QuestConfig;
import dev.backpackarena.core.quest.QuestConfig.QuestDef;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.storage.PlayerProfile;
import dev.backpackarena.plugin.tutorial.TutorialService;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * Квесты (главное меню → «Квесты», вкладка «События»):
 * <pre>
 * [задание 1] [задание 2] [задание 3]            — плитки 3×2: иконка, внизу полоса прогресса
 * [Испытания сезона ×5      ][Дары ×2][Сезон ×2]
 * 18 испытаний в два ряда                        — ЛКМ — забрать награду (в том числе жетоны даров)
 * [вкладки]
 * </pre>
 * Жетоны даров тратятся в меню «Дары» ({@link GiftsMenu}). Фон — quests_screen() в tools/gui_bg.py.
 */
public final class QuestsMenu extends Menu {

    private static final int[] HEADER = {18, 19, 20, 21, 22};
    private static final int[] GIFTS = {23, 24};
    private static final int[] SEASON = {25, 26};
    private static final int CHALLENGE_FIRST = 27;
    private static final int CHALLENGE_SLOTS = 18;

    private final BackpackArenaPlugin plugin;
    private final PlayerProfile profile;
    private final QuestConfig cfg;
    private final List<String> tileTasks = new ArrayList<>();

    private QuestsMenu(BackpackArenaPlugin plugin, Player viewer, PlayerProfile profile) {
        super(viewer, 6, Component.text("Квесты", Palette.GOLD), GuiTheme.QUESTS);
        this.plugin = plugin;
        this.profile = profile;
        this.cfg = plugin.content().quests();
    }

    public static void open(BackpackArenaPlugin plugin, Player viewer) {
        plugin.database().loadProfile(viewer.getUniqueId(), viewer.getName(), profile -> {
            if (viewer.isOnline()) {
                profile.quests().rollDay(plugin.content().quests(), QuestTexts.today(), profile.questSalt());
                new QuestsMenu(plugin, viewer, profile).open();
                plugin.tutorial().on(viewer, TutorialService.Trigger.QUESTS_OPENED);
            }
        });
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        boolean themed = GuiTheme.themed(viewer);
        QuestBook book = profile.quests();
        Palette.fill(inv, Palette.PANEL);

        tileTasks.clear();
        List<String> tasks = book.tasks();
        for (int i = 0; i < tasks.size() && i < 3; i++) {
            QuestDef d = cfg.dailyDef(tasks.get(i));
            if (d == null) continue;
            int progress = book.progress(d.id());
            boolean claimed = book.taskClaimed(d.id());
            List<String> lore = new ArrayList<>();
            lore.add("Прогресс: " + progress + " / " + d.target());
            lore.add("Награда: " + QuestTexts.describe(plugin, d.reward()));
            lore.add(claimed ? "✔ Награда получена" : progress >= d.target() ? "ЛКМ — забрать награду"
                    : "Новые задания — завтра");
            ItemStack task = ItemRenderer.button(claimed ? "tile_check" : QuestTexts.icon(d.event()), Material.PAPER, d.name(),
                    claimed ? Palette.MUTED : progress >= d.target() ? Palette.GREEN : Palette.TEXT,
                    lore.toArray(String[]::new));
            if (!claimed && progress >= d.target()) {
                QuestTexts.glint(task);
            }
            // плитка 3×2: иконка в верхнем среднем слоте, нижняя строка — полоса прогресса
            Tiles.tile(inv, themed, task, 3 * i + 1, Tiles.rect(3 * i, 0, 3 * i + 2, 0));
            Tiles.bar(inv, themed, task, claimed ? 1 : (double) progress / Math.max(1, d.target()), "lime",
                    3 * i + 1, new int[]{9 + 3 * i, 10 + 3 * i, 11 + 3 * i});
            tileTasks.add(d.id());
        }

        BigTiles.wide(inv, themed, ItemRenderer.button(Material.NETHER_STAR, "Испытания сезона", Palette.PURPLE,
                "Долгие цели на весь сезон: опыт сезона и жетоны даров",
                "Выполнено: " + book.challengesDone() + " из " + cfg.challenges().size()), HEADER);
        int tokens = book.giftTokens(cfg);
        boolean giftsOn = plugin.content().gifts().enabled();
        ItemStack gifts = giftsOn
                ? ItemRenderer.button("gift_token", Material.SUNFLOWER, "Дары · жетонов: " + tokens, Palette.GOLD,
                        "Жетоны поднимают уровни даров сезона:", "1 жетон — дар на уровень выше.",
                        "Дар выбирается в начале каждого матча.", "ЛКМ — открыть «Дары»")
                : ItemRenderer.button("gift_token", Material.SUNFLOWER, "Дары · выключены", Palette.MUTED,
                        "Дары сезона временно выключены.", "Жетоны сохраняются: " + tokens);
        gifts.setAmount(Math.max(1, Math.min(64, tokens)));
        if (tokens > 0 && giftsOn) {
            QuestTexts.glint(gifts);
        }
        BigTiles.wide(inv, themed, gifts, GIFTS);
        BigTiles.wide(inv, themed, ItemRenderer.button(Material.GOLDEN_HELMET, "Сезон →", Palette.PURPLE,
                "Уровни сезонного пропуска: " + cfg.season().level(book.seasonXp()) + " / " + cfg.season().levels().size()),
                SEASON);

        for (int i = 0; i < CHALLENGE_SLOTS; i++) {
            inv.setItem(CHALLENGE_FIRST + i, i < cfg.challenges().size()
                    ? challenge(cfg.challenges().get(i), book) : GuiTheme.blank());
        }
        Hud.nav(inv, themed, Hud.Tab.EVENTS);
    }

    private ItemStack challenge(QuestDef d, QuestBook book) {
        int progress = book.challengeProgress(d.id());
        boolean claimed = book.challengeClaimed(d.id());
        ItemStack s = ItemRenderer.button(claimed ? "tile_check" : QuestTexts.icon(d.event()), Material.PAPER, d.name(),
                claimed ? Palette.MUTED : progress >= d.target() ? Palette.GREEN : Palette.TEXT,
                QuestTexts.goal(d), "Прогресс: " + progress + " / " + d.target(), "Награда: " + QuestTexts.describe(plugin, d.reward()),
                claimed ? "✔ Выполнено" : progress >= d.target() ? "ЛКМ — забрать награду" : "Идёт весь сезон");
        if (!claimed && progress >= d.target()) {
            QuestTexts.glint(s);
        }
        return s;
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (Hud.navClick(plugin, viewer, slot, Hud.Tab.EVENTS)) return;
        if (BigTiles.in(slot, SEASON)) {
            SeasonMenu.open(plugin, viewer);
            return;
        }
        if (BigTiles.in(slot, GIFTS)) {
            GiftsMenu.open(plugin, viewer);
            return;
        }
        if (slot < 18) {
            int t = slot % 9 / 3;
            if (t < tileTasks.size()) {
                claimed(profile.quests().claimTask(cfg, tileTasks.get(t), QuestTexts.today(), profile.questSalt()));
            }
            return;
        }
        int c = slot - CHALLENGE_FIRST;
        if (c >= 0 && c < cfg.challenges().size() && c < CHALLENGE_SLOTS) {
            claimed(profile.quests().claimChallenge(cfg, cfg.challenges().get(c).id()));
        }
    }

    private void claimed(QuestBook.Claim claim) {
        switch (claim.result()) {
            case OK -> {
                profile.grant(claim.reward());
                plugin.database().saveProfile(profile);
                viewer.playSound(viewer.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.4f);
                Msg.good(viewer, "Награда: " + QuestTexts.describe(plugin, claim.reward())
                        + (claim.reward().chests().isEmpty() ? "" : " (сундуки — в меню «Сундуки»)"));
                if (claim.reward().giftTokens() > 0) {
                    Msg.good(viewer, "Жетоны даров можно потратить в «Дарах» — кнопка рядом с испытаниями.");
                }
            }
            case NOT_READY -> Msg.bar(viewer, "Ещё не выполнено", Palette.MUTED);
            case ALREADY_CLAIMED -> Msg.bar(viewer, "Награда уже получена", Palette.MUTED);
            case UNKNOWN -> {
                return;
            }
        }
        render();
    }

    // ---------------------------------------------------------------- общее с экраном «Сезон»

}
