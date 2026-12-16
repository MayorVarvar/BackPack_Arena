package dev.backpackarena.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.backpackarena.core.content.GameContent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** У каждого предмета, героя и реликвии из YAML есть иконка в resourcepack/ (у предметов — 3D, tools/item_icons.py). */
class ResourcePackTest {

    private static final Path PACK = Path.of("resourcepack", "assets", "backpackarena");
    /** Реликвии с ванильной иконкой (material в relics.yml). */
    private static final Set<String> VANILLA_RELICS = Set.of("ancestor_banner", "hourglass", "hawk_eye",
            "beast_heart", "ember", "star_chart",
            "fortress_seal", "oath_ring", "frost_rune", "arcane_focus", "queen_pheromone", "pack_collar", "obsidian_tip",
            "wind_cloak", "lucky_coin", "vital_flask");

    @Test
    void bitmapFontsReferenceValidResourcePaths() throws IOException {
        Path assets = PACK.getParent();
        Set<String> paths;
        try (var files = Files.walk(assets)) {
            paths = files.filter(Files::isRegularFile)
                    .map(path -> assets.relativize(path).toString().replace('\\', '/'))
                    .collect(Collectors.toSet());
        }
        for (String path : paths) {
            assertTrue(path.matches("[a-z0-9/._-]+"), path);
            if (!path.startsWith("backpackarena/font/") || !path.endsWith(".json")) {
                continue;
            }
            var font = JsonParser.parseString(Files.readString(assets.resolve(path))).getAsJsonObject();
            for (JsonElement element : font.getAsJsonArray("providers")) {
                var provider = element.getAsJsonObject();
                if ("bitmap".equals(provider.get("type").getAsString())) {
                    String file = provider.get("file").getAsString();
                    assertTrue(paths.contains(file.replace(":", "/textures/")), path + " → " + file);
                }
            }
        }
    }

    @Test
    void everyContentEntryHasIcon() {
        GameContent content = TestContent.get();
        List<String> keys = new ArrayList<>(content.items().keySet());
        content.heroes().keySet().forEach(id -> keys.add("hero_" + id));
        content.relics().keySet().stream().filter(id -> !VANILLA_RELICS.contains(id)).forEach(id -> keys.add("relic_" + id));
        List.of("gold", "heart", "trophy", "gem", "battle", "craft", "reroll", "hand", "shop", "backpack")
                .forEach(k -> keys.add("ui_" + k));
        List.of("logo", "profile", "play", "heroes", "backpack", "shop", "battle", "relics", "items", "results",
                "lives", "reroll", "gem").forEach(k -> keys.add("menu_" + k));
        keys.add("blank");
        // 3D-модели героев (tools/hero_models.py)
        content.heroes().keySet().forEach(id -> keys.add("model_" + id));

        List<String> missing = new ArrayList<>();
        for (String key : keys) {
            boolean ok = Files.isRegularFile(PACK.resolve("items/" + key + ".json"))
                    && Files.isRegularFile(PACK.resolve("models/item/" + key + ".json"))
                    && Files.isRegularFile(PACK.resolve("textures/item/" + key + ".png"));
            if (!ok) {
                missing.add(key);
            }
        }
        assertTrue(missing.isEmpty(), "нет иконок: " + missing);
        assertTrue(Files.isRegularFile(Path.of("resourcepack", "pack.mcmeta")));
    }
}
