package dev.backpackarena.plugin.storage;

import dev.backpackarena.core.meta.MetaWallet;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;

/** Таблицы базы и миграции баз из прошлых версий: новые колонки добавляются, если их ещё нет. */
final class DatabaseSchema {

    private static final String PROFILES = "profiles";
    private static final String NUMBER = "INTEGER NOT NULL DEFAULT 0";
    private static final String TEXT = "TEXT NOT NULL DEFAULT ''";

    private static final List<String> TABLES = List.of("""
            CREATE TABLE IF NOT EXISTS profiles (
              uuid TEXT PRIMARY KEY,
              name TEXT NOT NULL,
              xp INTEGER NOT NULL DEFAULT 0,
              gems INTEGER NOT NULL DEFAULT 0,
              matches INTEGER NOT NULL DEFAULT 0,
              wins INTEGER NOT NULL DEFAULT 0,
              losses INTEGER NOT NULL DEFAULT 0,
              best_wins INTEGER NOT NULL DEFAULT 0
            )""", """
            CREATE TABLE IF NOT EXISTS match_history (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              match_id TEXT NOT NULL,
              uuid TEXT NOT NULL,
              hero TEXT NOT NULL,
              mode TEXT NOT NULL,
              wins INTEGER NOT NULL,
              losses INTEGER NOT NULL,
              rounds INTEGER NOT NULL,
              xp INTEGER NOT NULL,
              gems INTEGER NOT NULL,
              finished_at INTEGER NOT NULL,
              UNIQUE (match_id, uuid)
            )""", """
            CREATE TABLE IF NOT EXISTS hero_progress (
              uuid TEXT NOT NULL,
              hero TEXT NOT NULL,
              xp INTEGER NOT NULL DEFAULT 0,
              unlocked INTEGER NOT NULL DEFAULT 0,
              PRIMARY KEY (uuid, hero)
            )""", """
            CREATE TABLE IF NOT EXISTS item_levels (
              uuid TEXT NOT NULL,
              item TEXT NOT NULL,
              level INTEGER NOT NULL,
              PRIMARY KEY (uuid, item)
            )""", """
            CREATE TABLE IF NOT EXISTS builds (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              uuid TEXT NOT NULL,
              name TEXT NOT NULL,
              hero TEXT NOT NULL,
              bags TEXT NOT NULL,
              items TEXT NOT NULL,
              relics TEXT NOT NULL,
              updated_at INTEGER NOT NULL
            )""");

    private DatabaseSchema() {
    }

    static void create(@NotNull Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            for (String table : TABLES) {
                statement.executeUpdate(table);
            }
            addColumnIfMissing(statement, "cards", NUMBER);
            addColumnIfMissing(statement, "tutorial_done", NUMBER);
            addColumnIfMissing(statement, "meta", TEXT);
            addColumnIfMissing(statement, "quests", TEXT);
            addColumnIfMissing(statement, "flawless", NUMBER);
            addColumnIfMissing(statement, "achievements", TEXT);
            addColumnIfMissing(statement, "vault", TEXT);
            // кубки дублируются из meta отдельной колонкой — для таблицы лидеров
            if (addColumnIfMissing(statement, "trophies", NUMBER)) backfillTrophies(connection);
        }
    }

    /** @return true — колонка добавлена только что */
    private static boolean addColumnIfMissing(Statement statement, String column, String type) throws SQLException {
        try (ResultSet columns = statement.executeQuery("PRAGMA table_info(" + PROFILES + ")")) {
            while (columns.next()) {
                if (column.equalsIgnoreCase(columns.getString("name"))) return false;
            }
        }
        statement.executeUpdate("ALTER TABLE " + PROFILES + " ADD COLUMN " + column + " " + type);
        return true;
    }

    /** Новая колонка trophies заполняется из meta, чтобы старые профили сразу попали в таблицу лидеров. */
    private static void backfillTrophies(Connection connection) throws SQLException {
        Map<String, Integer> trophies = new HashMap<>();
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT uuid, meta FROM profiles")) {
            while (rows.next()) {
                trophies.put(rows.getString("uuid"), MetaWallet.decode(rows.getString("meta")).trophies());
            }
        }
        try (PreparedStatement update = connection.prepareStatement(
                "UPDATE profiles SET trophies = ? WHERE uuid = ?")) {
            for (Map.Entry<String, Integer> entry : trophies.entrySet()) {
                update.setInt(1, entry.getValue());
                update.setString(2, entry.getKey());
                update.addBatch();
            }
            update.executeBatch();
        }
    }
}
