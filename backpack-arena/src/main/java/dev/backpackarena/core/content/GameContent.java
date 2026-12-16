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
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Весь загруженный контент режима. Неизменяем; при /ba reload создаётся заново. */
public record GameContent(Map<String, HeroDef> heroes, Map<String, ItemDef> items,
                          Map<String, RelicDef> relics, List<RecipeDef> recipes,
                          EconomyConfig economy, CombatConfig combat, ProgressionConfig progression,
                          MetaConfig meta, Arenas arenas, QuestConfig quests,
                          Achievements achievements, Gifts gifts, CollectionConfig collection) {

    public HeroDef hero(String id) {
        return heroes.get(id);
    }

    public ItemDef item(String id) {
        ItemDef def = items.get(id);
        if (def == null) {
            throw new IllegalArgumentException("Неизвестный предмет: " + id);
        }
        return def;
    }

    public Collection<ItemDef> allItems() {
        return items.values();
    }
}
