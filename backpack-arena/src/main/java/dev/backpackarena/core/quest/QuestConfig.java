package dev.backpackarena.core.quest;

import java.util.List;
import java.util.Locale;

/** quests.yml: ежедневные задания, сезон и испытания сезона (их награда — в том числе жетоны даров). */
public record QuestConfig(int tasksPerDay, List<QuestDef> daily, Season season, List<QuestDef> challenges) {

    public QuestConfig {
        daily = List.copyOf(daily);
        challenges = List.copyOf(challenges);
    }

    public enum Event {
        PLAY_MATCH, WIN_ROUND, FULL_RUN, EARN_TROPHIES, BUY_ITEM, CRAFT_ITEM, OPEN_CHEST, UPGRADE_ITEM, PICK_GIFT,
        PICK_RELIC, DIG_ARTIFACT;

        public static Event parse(String s) {
            return valueOf(s.trim().toUpperCase(Locale.ROOT));
        }
    }

    /** Награда: монеты, карточки, самоцветы, сундуки (id из meta.yml), опыт сезона, жетоны даров. */
    public record QuestReward(int coins, int cards, int gems, List<String> chests, int seasonXp, int giftTokens) {

        public static final QuestReward NONE = new QuestReward(0, 0, 0, List.of(), 0, 0);

        public QuestReward(int coins, int cards, int gems, List<String> chests, int seasonXp) {
            this(coins, cards, gems, chests, seasonXp, 0);
        }

        public QuestReward {
            chests = List.copyOf(chests);
        }
    }

    /** Задание или испытание: накопить {@code target} событий {@code event}. */
    public record QuestDef(String id, String name, Event event, int target, QuestReward reward) {
    }

    public record Season(String id, String name, String ends, int xpPerLevel, int matchXp, int winXp,
                         List<QuestReward> levels) {

        public Season {
            levels = List.copyOf(levels);
        }

        /** Уровень сезона при {@code xp} опыта: 0..levels.size(). */
        public int level(int xp) {
            return Math.min(levels.size(), xp / Math.max(1, xpPerLevel));
        }
    }

    public QuestDef dailyDef(String id) {
        return find(daily, id);
    }

    public QuestDef challenge(String id) {
        return find(challenges, id);
    }

    private static QuestDef find(List<QuestDef> list, String id) {
        for (QuestDef d : list) {
            if (d.id().equals(id)) return d;
        }
        return null;
    }
}
