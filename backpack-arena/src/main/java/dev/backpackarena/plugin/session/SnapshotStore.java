package dev.backpackarena.plugin.session;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Копия {@link InventorySnapshot} на диске, пока игрок в матче. Если сервер упадёт посреди матча,
 * вещи вернутся при следующем входе. Запись и удаление идут в одном фоновом потоке по порядку;
 * чтение — только при входе игрока, файл маленький.
 */
public final class SnapshotStore {

    private final JavaPlugin plugin;
    private final File dir;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "BackpackArena-Snapshots");
        t.setDaemon(true);
        return t;
    });

    public SnapshotStore(JavaPlugin plugin, File dir) {
        this.plugin = plugin;
        this.dir = dir;
    }

    public void save(UUID uuid, InventorySnapshot snapshot) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("contents", Arrays.asList(snapshot.contents()));
        yaml.set("location", snapshot.location());
        yaml.set("game-mode", snapshot.gameMode().name());
        String data = yaml.saveToString(); // сериализация предметов — в главном потоке
        File file = file(uuid);
        executor.execute(() -> {
            try {
                dir.mkdirs();
                Files.writeString(file.toPath(), data, StandardCharsets.UTF_8);
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Не удалось сохранить инвентарь " + uuid, e);
            }
        });
    }

    public void delete(UUID uuid) {
        File file = file(uuid);
        executor.execute(() -> {
            if (file.exists() && !file.delete()) {
                plugin.getLogger().warning("Не удалось удалить " + file);
            }
        });
    }

    /** Снимок с диска или null, если его нет или он не читается. */
    public InventorySnapshot load(UUID uuid) {
        File file = file(uuid);
        if (!file.exists()) return null;
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(Files.readString(file.toPath(), StandardCharsets.UTF_8));
            List<?> list = yaml.getList("contents", List.of());
            ItemStack[] contents = new ItemStack[list.size()];
            for (int i = 0; i < contents.length; i++) {
                contents[i] = list.get(i) instanceof ItemStack stack ? stack : null;
            }
            Location location;
            try {
                location = yaml.getLocation("location");
            } catch (IllegalArgumentException e) {
                location = null; // мир удалён или не загружен
            }
            GameMode mode = GameMode.valueOf(yaml.getString("game-mode", GameMode.SURVIVAL.name()));
            return new InventorySnapshot(contents, location, mode);
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException e) {
            plugin.getLogger().log(Level.WARNING, "Не удалось прочитать сохранённый инвентарь " + file, e);
            return null;
        }
    }

    /** Дописывает очередь на диск (выключение сервера). */
    public void close() {
        executor.shutdown();
        try {
            executor.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private File file(UUID uuid) {
        return new File(dir, uuid + ".yml");
    }
}
