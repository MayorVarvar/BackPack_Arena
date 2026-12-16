package dev.backpackarena.core.content;

import dev.backpackarena.core.collection.CollectionConfig;
import dev.backpackarena.core.combat.CombatConfig;
import dev.backpackarena.core.economy.EconomyConfig;
import dev.backpackarena.core.meta.Achievements;
import dev.backpackarena.core.meta.Arenas;
import dev.backpackarena.core.meta.MetaConfig;
import dev.backpackarena.core.model.Gifts;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.RecipeDef;
import dev.backpackarena.core.model.RelicDef;
import dev.backpackarena.core.progression.ProgressionConfig;
import dev.backpackarena.core.quest.QuestConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.jetbrains.annotations.NotNull;

/**
 * Собирает {@link GameContent} из разобранных YAML-файлов (Map), не завися от Bukkit.
 * Ошибки накапливаются и выбрасываются одним {@link ContentException}, чтобы админ
 * видел все проблемы конфига сразу.
 */
public final class ContentLoader {

    public static final List<String> FILES = List.of("heroes.yml", "items.yml", "recipes.yml",
            "relics.yml", "economy.yml", "combat.yml", "progression.yml", "meta.yml", "arenas.yml", "quests.yml",
            "achievements.yml", "gifts.yml", "collection.yml");

    private ContentLoader() {
    }

    /** @param files разобранный файл по имени; null — файла нет */
    @NotNull
    public static GameContent load(@NotNull Function<String, Map<String, Object>> files) {
        Objects.requireNonNull(files, "files");
        List<String> errors = new ArrayList<>();
        EffectsLoader effects = new EffectsLoader(errors);
        EconomyLoader numbers = new EconomyLoader(errors);

        Map<String, ItemDef> items = new ItemsLoader(errors, effects)
                .load(ConfigValues.section(files.apply("items.yml"), "items"));
        Map<String, HeroDef> heroes = new HeroesLoader(errors, effects)
                .load(ConfigValues.section(files.apply("heroes.yml"), "heroes"));
        Map<String, RelicDef> relics = new RelicsLoader(errors, effects)
                .load(ConfigValues.section(files.apply("relics.yml"), "relics"));
        List<RecipeDef> recipes = numbers.recipes(ConfigValues.section(files.apply("recipes.yml"), "recipes"));
        EconomyConfig economy = numbers.economy(files.apply("economy.yml"));
        CombatConfig combat = numbers.combat(files.apply("combat.yml"));
        ProgressionConfig progression = new ProgressionLoader(errors).load(files.apply("progression.yml"));
        MetaConfig meta = new MetaLoader(errors).load(files.apply("meta.yml"));
        Arenas arenas = new ArenasLoader(errors).load(files.apply("arenas.yml"), items, heroes, meta);
        QuestConfig quests = new QuestsLoader(errors).load(files.apply("quests.yml"), meta);
        Achievements achievements = Achievements.parse(files.apply("achievements.yml"), errors);
        Gifts gifts = new GiftsLoader(errors, effects).load(files.apply("gifts.yml"));
        CollectionConfig collection = collection(files.apply("collection.yml"), errors);

        new ContentValidator(errors, items, heroes).validate(recipes, relics);
        if (!errors.isEmpty()) throw new ContentException(errors);

        return new GameContent(heroes, items, relics, recipes, economy, combat, progression, meta, arenas, quests,
                achievements, gifts, collection);
    }

    private static CollectionConfig collection(Map<String, Object> file, List<String> errors) {
        if (file == null || file.isEmpty()) return CollectionConfig.DEFAULT;

        return CollectionConfig.parse(file, errors);
    }
}
