package dev.backpackarena.core.content;

import dev.backpackarena.core.meta.MetaConfig;
import dev.backpackarena.core.quest.QuestConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** quests.yml: задания дня, сезон с наградами за уровни и испытания. */
final class QuestsLoader {

    private static final int MIN_TARGET = 1;

    private final List<String> errors;

    QuestsLoader(@NotNull List<String> errors) {
        this.errors = Objects.requireNonNull(errors, "errors");
    }

    @NotNull
    QuestConfig load(@Nullable Map<String, Object> rawFile, @NotNull MetaConfig meta) {
        Map<String, Object> file = ConfigValues.orEmpty(rawFile);
        Map<String, Object> daily = ConfigValues.map(file.get("daily"));
        List<QuestConfig.QuestDef> tasks = quests("daily.pool", ConfigValues.map(daily.get("pool")), meta);
        QuestConfig.Season season = season(ConfigValues.map(file.get("season")), meta);
        List<QuestConfig.QuestDef> challenges = quests("challenges", ConfigValues.map(file.get("challenges")), meta);
        return new QuestConfig(ConfigValues.integer(daily, "tasks-per-day", 3), tasks, season, challenges);
    }

    private QuestConfig.Season season(Map<String, Object> section, MetaConfig meta) {
        List<QuestConfig.QuestReward> levels = new ArrayList<>();
        List<Object> rawLevels = ConfigValues.list(section.get("levels"));
        for (int i = 0; i < rawLevels.size(); i++) {
            levels.add(reward("season.levels[" + (i + 1) + "]", ConfigValues.map(rawLevels.get(i)), meta));
        }
        return new QuestConfig.Season(ConfigValues.str(section, "id", "s1"), ConfigValues.str(section, "name", "Сезон"),
                ConfigValues.str(section, "ends", ""), ConfigValues.integer(section, "xp-per-level", 100),
                ConfigValues.integer(section, "match-xp", 10), ConfigValues.integer(section, "win-xp", 5), levels);
    }

    private List<QuestConfig.QuestDef> quests(String where, Map<String, Object> root, MetaConfig meta) {
        List<QuestConfig.QuestDef> quests = new ArrayList<>();
        root.forEach((id, raw) -> {
            Map<String, Object> section = ConfigValues.map(raw);
            try {
                quests.add(new QuestConfig.QuestDef(id, ConfigValues.str(section, "name", id),
                        QuestConfig.Event.parse(ConfigValues.str(section, "event", "")),
                        Math.max(MIN_TARGET, ConfigValues.integer(section, "target", 1)),
                        reward(where + "." + id, section, meta)));
            } catch (IllegalArgumentException e) {
                errors.add("quests.yml: " + where + "." + id + " — неизвестное событие " + section.get("event"));
            }
        });
        return quests;
    }

    private QuestConfig.QuestReward reward(String where, Map<String, Object> section, MetaConfig meta) {
        List<String> chests = ConfigValues.strings(section.get("chests"));
        for (String chest : chests) {
            if (meta.chest(chest) == null) errors.add("quests.yml: " + where + " — неизвестный сундук " + chest);
        }
        return new QuestConfig.QuestReward(ConfigValues.integer(section, "coins", 0),
                ConfigValues.integer(section, "cards", 0), ConfigValues.integer(section, "gems", 0), chests,
                ConfigValues.integer(section, "season-xp", 0), ConfigValues.integer(section, "gift-tokens", 0));
    }
}
