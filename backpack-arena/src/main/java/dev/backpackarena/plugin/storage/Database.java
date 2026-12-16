package dev.backpackarena.plugin.storage;

import dev.backpackarena.core.build.SavedBuild;
import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * SQLite-хранилище профилей, прогресса героев, уровней предметов, сборок и истории матчей. Все запросы
 * идут в одном фоновом потоке, поэтому порядок записей сохраняется, а главный поток сервера не
 * блокируется. Для масштабирования (ТЗ, этап 6) класс заменяется реализацией на PostgreSQL.
 */
public final class Database {

    private static final String THREAD_NAME = "BackpackArena-DB";
    private static final String JDBC_PREFIX = "jdbc:sqlite:";
    private static final long CLOSE_TIMEOUT_SECONDS = 5;

    /** Строка таблицы лидеров. */
    public record LeaderRow(UUID uuid, String name, int trophies, int xp, String hero) {
    }

    /** Строка истории матчей для профиля. */
    public record MatchRow(String hero, String mode, int wins, int losses, long finishedAt) {
    }

    /** Запрос к базе в её потоке. */
    @FunctionalInterface
    private interface Query {
        void run(Connection connection) throws SQLException;
    }

    /** Запись одной транзакцией; false — транзакцию откатить. */
    @FunctionalInterface
    private interface Transaction {
        boolean run(Connection connection) throws SQLException;
    }

    private final JavaPlugin plugin;
    private final File file;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(Database::daemon);
    private final Map<UUID, PlayerProfile> cache = new ConcurrentHashMap<>();
    private Connection connection;

    public Database(@NotNull JavaPlugin plugin, @NotNull File file) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.file = Objects.requireNonNull(file, "file");
    }

    public void open() {
        executor.execute(() -> {
            try {
                file.getParentFile().mkdirs();
                connection = DriverManager.getConnection(JDBC_PREFIX + file.getAbsolutePath());
                DatabaseSchema.create(connection);
            } catch (SQLException e) {
                plugin.getLogger().log(Level.SEVERE, "Не удалось открыть базу " + file, e);
            }
        });
    }

    public void close() {
        executor.execute(() -> {
            try {
                if (connection != null) connection.close();
            } catch (SQLException closing) {
                // закрываемся
            }
        });
        executor.shutdown();
        try {
            executor.awaitTermination(CLOSE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Профиль из кеша (игрок онлайн) или null. */
    @Nullable
    public PlayerProfile cached(@NotNull UUID uuid) {
        return cache.get(uuid);
    }

    /** Выгружает профиль из кеша (выход игрока); запросы в очереди уже держат свою копию. */
    public void forget(@NotNull UUID uuid) {
        cache.remove(uuid);
    }

    /** Загружает профиль (или создаёт новый) и вызывает callback в главном потоке. */
    public void loadProfile(@NotNull UUID uuid, @NotNull String name, @NotNull Consumer<PlayerProfile> callback) {
        PlayerProfile cached = cache.get(uuid);
        if (cached != null) {
            callback.accept(cached);
            return;
        }
        executor.execute(() -> {
            PlayerProfile loaded;
            try {
                loaded = connection == null ? PlayerProfile.fresh(uuid, name) : ProfileStore.read(connection, uuid, name);
            } catch (SQLException e) {
                // пустой профиль в кеше следующим сохранением затёр бы настоящий прогресс нулями,
                // поэтому при ошибке чтения действие не выполняется вовсе
                plugin.getLogger().log(Level.SEVERE, "Ошибка чтения профиля " + uuid + " — действие отменено", e);
                return;
            }
            toMain(() -> {
                PlayerProfile existing = cache.putIfAbsent(uuid, loaded);
                callback.accept(existing != null ? existing : loaded);
            });
        });
    }

    /** Сохраняет профиль целиком (открытие героя, улучшение предмета) одной транзакцией. */
    public void saveProfile(@NotNull PlayerProfile profile) {
        PlayerProfile snapshot = profile.copy();
        transaction("Ошибка сохранения профиля " + snapshot.uuid(), db -> {
            ProfileStore.upsert(db, snapshot);
            return true;
        });
    }

    /**
     * Записывает итог матча и профиль одной транзакцией. UNIQUE(match_id, uuid) не даёт
     * выдать награду за один матч дважды даже при повторном вызове.
     */
    public void saveMatch(@NotNull PlayerProfile profile, @NotNull String matchId, @NotNull String hero,
                          @NotNull String mode, int wins, int losses, int rounds, int xp, int gems) {
        PlayerProfile snapshot = profile.copy();
        MatchHistoryStore.Entry entry = new MatchHistoryStore.Entry(matchId, snapshot.uuid(), hero, mode, wins,
                losses, rounds, xp, gems);
        transaction("Ошибка сохранения матча " + matchId, db -> {
            if (!MatchHistoryStore.insert(db, entry)) return false;

            ProfileStore.upsert(db, snapshot);
            return true;
        });
    }

    /**
     * Лучшие {@code limit} игроков по кубкам (или по опыту, {@code byXp}) и место игрока {@code me}
     * (1 = первый); callback — в главном потоке.
     */
    public void loadLeaders(@NotNull UUID me, int limit, boolean byXp,
                            @NotNull BiConsumer<List<LeaderRow>, Integer> callback) {
        executor.execute(() -> {
            List<LeaderRow> rows = List.of();
            int place = 0;
            if (connection != null) {
                try {
                    rows = MatchHistoryStore.leaders(connection, limit, byXp);
                } catch (SQLException e) {
                    plugin.getLogger().log(Level.WARNING, "Ошибка чтения таблицы лидеров", e);
                }
                try {
                    place = MatchHistoryStore.place(connection, me, byXp);
                } catch (SQLException e) {
                    plugin.getLogger().log(Level.WARNING, "Ошибка чтения места в рейтинге", e);
                }
            }
            List<LeaderRow> leaders = rows;
            int myPlace = place;
            toMain(() -> callback.accept(leaders, myPlace));
        });
    }

    /** История матчей игрока, новые первыми; callback — в главном потоке. */
    public void loadHistory(@NotNull UUID uuid, @NotNull Consumer<List<MatchRow>> callback) {
        executor.execute(() -> {
            List<MatchRow> rows = List.of();
            try {
                if (connection != null) rows = MatchHistoryStore.history(connection, uuid);
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Ошибка чтения истории " + uuid, e);
            }
            List<MatchRow> history = rows;
            toMain(() -> callback.accept(history));
        });
    }

    /** Сборки игрока, новые первыми; callback — в главном потоке. */
    public void loadBuilds(@NotNull UUID uuid, @NotNull Consumer<List<SavedBuild>> callback) {
        executor.execute(() -> {
            List<SavedBuild> rows = List.of();
            try {
                if (connection != null) rows = BuildStore.list(connection, uuid);
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Ошибка чтения сборок " + uuid, e);
            }
            List<SavedBuild> builds = rows;
            toMain(() -> callback.accept(builds));
        });
    }

    /**
     * Сохраняет сборку, если у игрока их меньше {@code max}. callback получает сборку с id
     * или null, если место кончилось.
     */
    public void saveBuild(@NotNull UUID uuid, @NotNull SavedBuild build, int max,
                          @NotNull Consumer<SavedBuild> callback) {
        executor.execute(() -> {
            SavedBuild saved = null;
            try {
                if (connection != null) saved = BuildStore.insert(connection, uuid, build, max).orElse(null);
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Ошибка сохранения сборки " + uuid, e);
            }
            SavedBuild result = saved;
            toMain(() -> callback.accept(result));
        });
    }

    public void deleteBuild(@NotNull UUID uuid, long id) {
        query("Ошибка удаления сборки " + id, db -> BuildStore.delete(db, uuid, id));
    }

    private void query(String failure, Query query) {
        executor.execute(() -> {
            if (connection == null) return;

            try {
                query.run(connection);
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, failure, e);
            }
        });
    }

    private void transaction(String failure, Transaction work) {
        executor.execute(() -> {
            if (connection == null) return;

            try {
                connection.setAutoCommit(false);
                if (work.run(connection)) {
                    connection.commit();
                } else {
                    connection.rollback();
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, failure, e);
                rollbackQuietly();
            } finally {
                restoreAutoCommit();
            }
        });
    }

    private void rollbackQuietly() {
        try {
            connection.rollback();
        } catch (SQLException broken) {
            // соединение уже в ошибке
        }
    }

    private void restoreAutoCommit() {
        try {
            connection.setAutoCommit(true);
        } catch (SQLException broken) {
            // соединение уже в ошибке
        }
    }

    /** Callback в главный поток; после выключения плагина планировщик недоступен — ответ отбрасывается. */
    private void toMain(Runnable callback) {
        if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, callback);
    }

    private static Thread daemon(Runnable task) {
        Thread thread = new Thread(task, THREAD_NAME);
        thread.setDaemon(true);
        return thread;
    }
}
