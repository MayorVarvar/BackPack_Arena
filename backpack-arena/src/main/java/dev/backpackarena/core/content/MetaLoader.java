package dev.backpackarena.core.content;

import dev.backpackarena.core.meta.MetaConfig;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** meta.yml: сундуки, дорога побед, трофеи дня, магазин за монеты и за самоцветы. */
final class MetaLoader {

    private static final String LOOTBOX = "lootbox";

    private final List<String> errors;

    MetaLoader(@NotNull List<String> errors) {
        this.errors = Objects.requireNonNull(errors, "errors");
    }

    @NotNull
    MetaConfig load(@Nullable Map<String, Object> rawFile) {
        Map<String, Object> file = ConfigValues.orEmpty(rawFile);
        Map<String, Object> match = ConfigValues.map(file.get("match"));
        Map<String, MetaConfig.ChestDef> chests = new LinkedHashMap<>();
        ConfigValues.map(file.get("chests")).forEach((id, raw) -> chests.put(id, chest(id, ConfigValues.map(raw))));

        List<MetaConfig.WinStep> road = winRoad(file, chests);
        List<MetaConfig.DailyStage> daily = dailyTrophies(file, chests);
        Map<String, MetaConfig.ShopOffer> shop = shop(file);
        MetaConfig.Market market = market(ConfigValues.map(file.get("gem-shop")), chests);
        return new MetaConfig(ConfigValues.integer(match, "coins-per-match", 20),
                ConfigValues.integer(match, "coins-per-win", 5), ConfigValues.integer(match, "trophies-per-win", 2),
                ConfigValues.integer(match, "trophies-full-run", 6), chests,
                ConfigValues.num(file, "free-chest-hours", 3), List.copyOf(road), List.copyOf(daily), shop, market);
    }

    /** Сундук: монеты и карты — «от и до», самоцветы — с шансом. */
    private static MetaConfig.ChestDef chest(String id, Map<String, Object> section) {
        List<Object> coins = ConfigValues.list(section.get("coins"));
        List<Object> cards = ConfigValues.list(section.get("cards"));
        return new MetaConfig.ChestDef(id, ConfigValues.str(section, "name", id), first(coins), last(coins),
                first(cards), last(cards), ConfigValues.num(section, "gem-chance", 0),
                ConfigValues.integer(section, "gems", 0));
    }

    private List<MetaConfig.WinStep> winRoad(Map<String, Object> file, Map<String, MetaConfig.ChestDef> chests) {
        List<MetaConfig.WinStep> road = new ArrayList<>();
        for (Object raw : ConfigValues.list(file.get("win-road"))) {
            Map<String, Object> section = ConfigValues.map(raw);
            String chest = ConfigValues.str(section, "chest", "");
            if (!chests.containsKey(chest)) errors.add("meta.yml: win-road — неизвестный сундук " + chest);
            road.add(new MetaConfig.WinStep(ConfigValues.integer(section, "wins", 0), chest));
        }
        road.sort(Comparator.comparingInt(MetaConfig.WinStep::wins));
        return road;
    }

    private List<MetaConfig.DailyStage> dailyTrophies(Map<String, Object> file,
                                                      Map<String, MetaConfig.ChestDef> chests) {
        List<MetaConfig.DailyStage> stages = new ArrayList<>();
        for (Object raw : ConfigValues.list(file.get("daily-trophies"))) {
            Map<String, Object> section = ConfigValues.map(raw);
            String chest = (String) section.get("chest");
            if (chest != null && !chests.containsKey(chest)) {
                errors.add("meta.yml: daily-trophies — неизвестный сундук " + chest);
            }
            stages.add(new MetaConfig.DailyStage(ConfigValues.integer(section, "trophies", 0),
                    ConfigValues.integer(section, "gems", 0), chest));
        }
        return stages;
    }

    private static Map<String, MetaConfig.ShopOffer> shop(Map<String, Object> file) {
        Map<String, MetaConfig.ShopOffer> offers = new LinkedHashMap<>();
        ConfigValues.map(file.get("shop")).forEach((id, raw) -> {
            Map<String, Object> section = ConfigValues.map(raw);
            boolean lootbox = LOOTBOX.equalsIgnoreCase(ConfigValues.str(section, "type", "cards"));
            offers.put(id, new MetaConfig.ShopOffer(id, ConfigValues.str(section, "name", id),
                    ConfigValues.integer(section, "price", 0),
                    lootbox ? 0 : ConfigValues.integer(section, "count", 0), lootbox ? chest(id, section) : null));
        });
        return offers;
    }

    private MetaConfig.Market market(Map<String, Object> section, Map<String, MetaConfig.ChestDef> chests) {
        Map<String, Integer> prices = new LinkedHashMap<>();
        ConfigValues.map(section.get("chests")).forEach((id, price) -> {
            if (!chests.containsKey(id)) errors.add("meta.yml: gem-shop.chests — неизвестный сундук " + id);
            prices.put(id, (int) ConfigValues.num(price));
        });
        return new MetaConfig.Market(prices, ConfigValues.integer(section, "coins-per-gem", 0),
                ConfigValues.num(section, "daily-discount", 0));
    }

    private static int first(List<Object> range) {
        return range.isEmpty() ? 0 : (int) ConfigValues.num(range.get(0));
    }

    private static int last(List<Object> range) {
        return range.isEmpty() ? 0 : (int) ConfigValues.num(range.get(range.size() - 1));
    }
}
