package dev.backpackarena.plugin.scene;

import java.util.BitSet;
import java.util.List;
import java.util.Random;
import net.kyori.adventure.util.TriState;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.plugin.Plugin;

/**
 * Пустой мир для экранов боя ({@link SceneService}): без генерации, мобов, погоды и смены дня.
 * Каждой сцене — свой участок (слот) в {@link #SPACING} блоках от соседнего, чтобы игроки разных
 * матчей не видели друг друга. Пока слот занят, его чанки держит тикет плагина.
 */
final class SceneWorld {

    static final int SPACING = 1024;
    /** Уровень, на котором стоят герои: блоки пола — на один ниже. */
    static final int FLOOR = 64;

    private final Plugin plugin;
    private final World world;
    private final BitSet used = new BitSet();

    private SceneWorld(Plugin plugin, World world) {
        this.plugin = plugin;
        this.world = world;
    }

    /** Загружает или создаёт мир сцен; null — мир создать не удалось. */
    static SceneWorld create(Plugin plugin, String name) {
        World world = Bukkit.getWorld(name);
        if (world == null) {
            world = new WorldCreator(name)
                    .generator(new Empty())
                    .biomeProvider(new Plains())
                    .generateStructures(false)
                    .keepSpawnLoaded(TriState.FALSE)
                    .createWorld();
        }
        if (world == null) return null;
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        world.setGameRule(GameRule.DO_PATROL_SPAWNING, false);
        world.setGameRule(GameRule.DO_TRADER_SPAWNING, false);
        world.setGameRule(GameRule.DO_WARDEN_SPAWNING, false);
        world.setGameRule(GameRule.DO_INSOMNIA, false);
        world.setGameRule(GameRule.DO_FIRE_TICK, false);
        world.setGameRule(GameRule.DO_VINES_SPREAD, false);
        world.setGameRule(GameRule.RANDOM_TICK_SPEED, 0);
        world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
        world.setGameRule(GameRule.SPAWN_CHUNK_RADIUS, 0);
        world.setTime(6000);
        world.setStorm(false);
        world.setThundering(false);
        world.setDifficulty(Difficulty.PEACEFUL);
        world.setSpawnFlags(false, false);
        world.setSpawnLocation(0, FLOOR + 1, 0);
        // декорации строятся заново при каждом открытии сцены — хранить на диске нечего
        world.setAutoSave(false);
        return new SceneWorld(plugin, world);
    }

    World world() {
        return world;
    }

    /** Занимает свободный слот и держит его чанки загруженными. */
    int acquire() {
        int slot = used.nextClearBit(0);
        used.set(slot);
        tickets(slot, true);
        return slot;
    }

    void release(int slot) {
        tickets(slot, false);
        used.clear(slot);
    }

    /** Начало слота: середина арены на уровне ног героев. */
    Location origin(int slot) {
        return new Location(world, slot * SPACING, FLOOR, 0);
    }

    private void tickets(int slot, boolean add) {
        int x0 = slot * SPACING;
        for (int cx = (x0 + SceneSet.MIN_X) >> 4; cx <= (x0 + SceneSet.MAX_X) >> 4; cx++) {
            for (int cz = SceneSet.MIN_Z >> 4; cz <= SceneSet.MAX_Z >> 4; cz++) {
                if (add) {
                    world.addPluginChunkTicket(cx, cz, plugin);
                } else {
                    world.removePluginChunkTicket(cx, cz, plugin);
                }
            }
        }
    }

    /** Генератор пустоты: ни рельефа, ни пещер, ни построек. */
    private static final class Empty extends ChunkGenerator {

        @Override
        public boolean shouldGenerateNoise() {
            return false;
        }

        @Override
        public boolean shouldGenerateSurface() {
            return false;
        }

        @Override
        public boolean shouldGenerateCaves() {
            return false;
        }

        @Override
        public boolean shouldGenerateDecorations() {
            return false;
        }

        @Override
        public boolean shouldGenerateMobs() {
            return false;
        }

        @Override
        public boolean shouldGenerateStructures() {
            return false;
        }

        @Override
        public Location getFixedSpawnLocation(World world, Random random) {
            return new Location(world, 0.5, FLOOR + 1, 0.5);
        }
    }

    /** Везде равнина: голубое небо и обычный туман. */
    private static final class Plains extends BiomeProvider {

        @Override
        public Biome getBiome(WorldInfo worldInfo, int x, int y, int z) {
            return Biome.PLAINS;
        }

        @Override
        public List<Biome> getBiomes(WorldInfo worldInfo) {
            return List.of(Biome.PLAINS);
        }
    }
}
