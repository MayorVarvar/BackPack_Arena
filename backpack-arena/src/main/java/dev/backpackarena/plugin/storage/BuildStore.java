package dev.backpackarena.plugin.storage;

import dev.backpackarena.core.build.SavedBuild;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jetbrains.annotations.NotNull;

/** Сохранённые сборки игроков. */
final class BuildStore {

    private static final String RELIC_SEPARATOR = ",";

    private BuildStore() {
    }

    /** Сборки игрока, новые первыми. */
    @NotNull
    static List<SavedBuild> list(@NotNull Connection connection, @NotNull UUID player) throws SQLException {
        List<SavedBuild> builds = new ArrayList<>();
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT * FROM builds WHERE uuid = ? ORDER BY updated_at DESC")) {
            select.setString(1, player.toString());
            try (ResultSet row = select.executeQuery()) {
                while (row.next()) {
                    String relics = row.getString("relics");
                    builds.add(new SavedBuild(row.getLong("id"), row.getString("name"), row.getString("hero"),
                            SavedBuild.decode(row.getString("bags")), SavedBuild.decode(row.getString("items")),
                            relics.isBlank() ? List.of() : List.of(relics.split(RELIC_SEPARATOR)),
                            row.getLong("updated_at")));
                }
            }
        }
        return builds;
    }

    /** Сохраняет сборку и возвращает её с id; пусто — у игрока уже {@code max} сборок. */
    @NotNull
    static Optional<SavedBuild> insert(@NotNull Connection connection, @NotNull UUID player,
                                       @NotNull SavedBuild build, int max) throws SQLException {
        if (count(connection, player) >= max) return Optional.empty();

        try (PreparedStatement insert = connection.prepareStatement("""
                INSERT INTO builds (uuid, name, hero, bags, items, relics, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)""", Statement.RETURN_GENERATED_KEYS)) {
            insert.setString(1, player.toString());
            insert.setString(2, build.name());
            insert.setString(3, build.hero());
            insert.setString(4, SavedBuild.encode(build.bags()));
            insert.setString(5, SavedBuild.encode(build.items()));
            insert.setString(6, String.join(RELIC_SEPARATOR, build.relics()));
            insert.setLong(7, build.updatedAt());
            insert.executeUpdate();
            try (ResultSet keys = insert.getGeneratedKeys()) {
                return Optional.of(build.withId(keys.next() ? keys.getLong(1) : 0));
            }
        }
    }

    static void delete(@NotNull Connection connection, @NotNull UUID player, long id) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement("DELETE FROM builds WHERE uuid = ? AND id = ?")) {
            delete.setString(1, player.toString());
            delete.setLong(2, id);
            delete.executeUpdate();
        }
    }

    private static int count(Connection connection, UUID player) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement("SELECT COUNT(*) FROM builds WHERE uuid = ?")) {
            select.setString(1, player.toString());
            try (ResultSet row = select.executeQuery()) {
                return row.next() ? row.getInt(1) : 0;
            }
        }
    }
}
