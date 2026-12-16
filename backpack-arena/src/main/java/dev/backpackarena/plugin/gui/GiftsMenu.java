package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.model.GiftDef;
import dev.backpackarena.core.quest.QuestBook;
import dev.backpackarena.core.quest.QuestConfig;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.storage.PlayerProfile;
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
 * Дары сезона (События → Испытания → «Дары»): все дары со звёздами уровня, у выбранного — его
 * уровни и кнопка «Улучшить · 1 жетон». Жетоны — награда испытаний сезона; со сменой сезона уровни
 * и жетоны обнуляются. Фон — gifts_screen() в tools/gui_bg.py.
 * <pre>
 * [Дары сезона ×7                              ][жетоны ×2]
 * .  [дар]  .  [дар]  .  [дар]  .  [дар]  .
 * .  [дар]  .  [дар]  .  [дар]  .  [дар]  .
 * .  [дар]  .  [дар]  .  [дар]  .  [дар]  .
 * [выбранный ×3][ур. 1][ур. 2][ур. 3][ УЛУЧШИТЬ ×3 ]
 * [Назад ×2]
 * </pre>
 */
public final class GiftsMenu extends Menu {

    private static final int[] HEADER = {0, 1, 2, 3, 4, 5, 6};
    private static final int[] TOKENS = {7, 8};
    private static final int[] GIFTS = {10, 12, 14, 16, 19, 21, 23, 25, 28, 30, 32, 34};
    private static final int[] SELECTED = {36, 37, 38};
    private static final int LEVEL_FIRST = 39;
    private static final int[] UPGRADE = {42, 43, 44};
    private static final int[] BACK = {45, 46};

    private final BackpackArenaPlugin plugin;
    private final PlayerProfile profile;
    private final QuestConfig cfg;
    private final List<GiftDef> gifts;
    private int selected;

    private GiftsMenu(BackpackArenaPlugin plugin, Player viewer, PlayerProfile profile) {
        super(viewer, 6, Component.text("Дары сезона", Palette.GOLD), GuiTheme.GIFTS);
        this.plugin = plugin;
        this.profile = profile;
        this.cfg = plugin.content().quests();
        this.gifts = plugin.content().gifts().list();
    }

    public static void open(BackpackArenaPlugin plugin, Player viewer) {
        if (!plugin.content().gifts().enabled()) {
            Msg.bar(viewer, "Дары сезона временно выключены", Palette.MUTED);
            viewer.playSound(viewer.getLocation(), org.bukkit.Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
            return;
        }
        plugin.database().loadProfile(viewer.getUniqueId(), viewer.getName(), profile -> {
            if (viewer.isOnline()) {
                new GiftsMenu(plugin, viewer, profile).open();
            }
        });
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        boolean themed = GuiTheme.themed(viewer);
        QuestBook book = profile.quests();
        int tokens = book.giftTokens(cfg);
        Palette.fill(inv, Palette.PANEL);

        // надпись «Дары сезона» рисует фон
        Tiles.tile(inv, themed, ItemRenderer.button(Material.CHEST, "ДАРЫ СЕЗОНА", Palette.GOLD,
                "В начале матча вы выбираете 1 дар из " + plugin.content().gifts().choices() + " случайных.",
                "Испытания сезона дают жетоны: 1 жетон — дар на уровень выше.",
                "Со сменой сезона уровни и жетоны обнуляются."), HEADER);
        ItemStack tok = ItemRenderer.button("gift_token", Material.SUNFLOWER, "Жетоны: " + tokens, Palette.GOLD,
                tokens > 0 ? "Выберите дар и нажмите «Улучшить»" : "Выполняйте испытания сезона (События)");
        tok.setAmount(Math.max(1, Math.min(64, tokens)));
        Tiles.tile(inv, themed, tok, TOKENS);

        for (int i = 0; i < gifts.size() && i < GIFTS.length; i++) {
            GiftDef g = gifts.get(i);
            inv.setItem(GIFTS[i], ItemCards.gift(g, book.giftLevel(cfg, g.id()), i == selected,
                    i == selected ? "Выбран" : "ЛКМ — уровни и улучшение"));
        }
        if (selected < gifts.size()) {
            GiftDef g = gifts.get(selected);
            int level = Math.min(g.maxLevel(), book.giftLevel(cfg, g.id()));
            Tiles.tile(inv, themed, ItemCards.gift(g, level, true, null), SELECTED);
            for (int l = 1; l <= 3 && l <= g.maxLevel(); l++) {
                boolean have = l <= level;
                List<String> lore = new ArrayList<>(g.level(l).describe());
                lore.add(have ? "✔ Открыт" : l == level + 1 ? "Следующий: " + QuestBook.GIFT_UPGRADE_COST + " жетон"
                        : "Сначала уровень " + (l - 1));
                inv.setItem(LEVEL_FIRST + l - 1, ItemRenderer.button(have ? "tile_check" : "gift_token",
                        have ? Material.LIME_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE,
                        "Уровень " + l + "  " + ItemCards.stars(l, g.maxLevel()), have ? Palette.GREEN : Palette.MUTED,
                        lore.toArray(String[]::new)));
            }
            boolean max = level >= g.maxLevel();
            // надпись «Улучшить» рисует фон
            Tiles.tile(inv, themed, ItemRenderer.button(Material.GOLD_BLOCK,
                    max ? "МАКСИМАЛЬНЫЙ УРОВЕНЬ" : "УЛУЧШИТЬ · " + QuestBook.GIFT_UPGRADE_COST + " ЖЕТОН",
                    max || tokens < QuestBook.GIFT_UPGRADE_COST ? Palette.MUTED : Palette.GOLD,
                    max ? "Дар уже на последнем уровне"
                            : tokens >= QuestBook.GIFT_UPGRADE_COST ? g.name() + ": уровень " + level + " → " + (level + 1)
                            : "Нет жетонов — выполняйте испытания сезона"), UPGRADE);
        }
        Tiles.tile(inv, themed, ItemRenderer.back(), BACK);
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (BigTiles.in(slot, BACK)) {
            QuestsMenu.open(plugin, viewer);
            return;
        }
        for (int i = 0; i < gifts.size() && i < GIFTS.length; i++) {
            if (GIFTS[i] == slot) {
                selected = i;
                viewer.playSound(viewer.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
                render();
                return;
            }
        }
        if (BigTiles.in(slot, UPGRADE) && selected < gifts.size()) {
            GiftDef g = gifts.get(selected);
            switch (profile.quests().upgradeGift(cfg, g)) {
                case OK -> {
                    plugin.database().saveProfile(profile);
                    viewer.playSound(viewer.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.4f);
                    Msg.good(viewer, "Дар «" + g.name() + "» улучшен до уровня " + profile.quests().giftLevel(cfg, g.id())
                            + ". Новый уровень действует со следующего матча.");
                }
                case NOT_READY -> Msg.bar(viewer, "Нет жетонов — выполняйте испытания сезона", Palette.MUTED);
                case ALREADY_CLAIMED -> Msg.bar(viewer, "Дар уже на максимальном уровне", Palette.MUTED);
                case UNKNOWN -> {
                    return;
                }
            }
            render();
        }
    }
}
