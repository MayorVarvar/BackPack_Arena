package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.meta.MetaConfig;
import dev.backpackarena.core.quest.QuestConfig;
import dev.backpackarena.core.quest.QuestConfig.QuestDef;
import dev.backpackarena.core.quest.QuestConfig.QuestReward;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Тексты и иконки заданий и наград — общие для экранов заданий, сезона и событий. */
final class QuestTexts {

    private QuestTexts() {
    }

    static String today() {
        return LocalDate.now().toString();
    }

    static String describe(BackpackArenaPlugin plugin, QuestReward r) {
        List<String> parts = new ArrayList<>();
        if (r.coins() > 0) {
            parts.add(r.coins() + " монет");
        }
        if (r.cards() > 0) {
            parts.add(r.cards() + " карточек");
        }
        if (r.gems() > 0) {
            parts.add(r.gems() + " самоцветов");
        }
        for (String id : r.chests()) {
            MetaConfig.ChestDef def = plugin.content().meta().chest(id);
            parts.add(def != null ? def.name() : id);
        }
        if (r.giftTokens() > 0) {
            parts.add(tokens(r.giftTokens()));
        }
        if (r.seasonXp() > 0) {
            parts.add(r.seasonXp() + " опыта сезона");
        }
        return parts.isEmpty() ? "—" : String.join(", ", parts);
    }

    /** «1 жетон дара», «3 жетона дара», «5 жетонов дара». */
    static String tokens(int n) {
        int m10 = n % 10;
        int m100 = n % 100;
        String word = m10 == 1 && m100 != 11 ? "жетон"
                : m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14) ? "жетона" : "жетонов";
        return n + " " + word + " дара";
    }

    /** Иконка награды: сундук, самоцветы, карточки, жетоны даров или монеты. */
    static String rewardIcon(QuestReward r) {
        if (!r.chests().isEmpty()) return "chest_" + r.chests().get(0);
        if (r.gems() > 0) return "tile_gems";
        if (r.cards() > 0) return "tile_cards";
        if (r.giftTokens() > 0) return "gift_token";
        return "tile_shop";
    }

    static String icon(QuestConfig.Event e) {
        return switch (e) {
            case PLAY_MATCH -> "tile_play";
            case WIN_ROUND -> "quest_sword";
            case FULL_RUN -> "quest_flag";
            case EARN_TROPHIES -> "tile_trophy";
            case BUY_ITEM -> "tile_shop";
            case CRAFT_ITEM -> "tile_recipes";
            case OPEN_CHEST -> "tile_chests";
            case UPGRADE_ITEM -> "tile_cards";
            case PICK_GIFT -> "gift_token";
            case PICK_RELIC -> "tile_artifacts";
            case DIG_ARTIFACT -> "tile_artifacts";
        };
    }

    static String goal(QuestDef d) {
        String what = switch (d.event()) {
            case PLAY_MATCH -> "Сыграть матчей";
            case WIN_ROUND -> "Выиграть боёв";
            case FULL_RUN -> "Пройти забегов до конца";
            case EARN_TROPHIES -> "Получить кубков";
            case BUY_ITEM -> "Купить предметов";
            case CRAFT_ITEM -> "Создать предметов по рецептам";
            case OPEN_CHEST -> "Открыть сундуков";
            case UPGRADE_ITEM -> "Улучшить предметов";
            case PICK_GIFT -> "Выбрать дар в матчах";
            case PICK_RELIC -> "Взять реликвий";
            case DIG_ARTIFACT -> "Добыть артефактов киркой";
        };
        return what + ": " + d.target();
    }

    static void glint(ItemStack s) {
        ItemMeta meta = s.getItemMeta();
        meta.setEnchantmentGlintOverride(true);
        s.setItemMeta(meta);
    }
}
