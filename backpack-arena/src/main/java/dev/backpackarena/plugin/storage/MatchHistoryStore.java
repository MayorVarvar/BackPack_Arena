package dev.backpackarena.plugin.storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jetbrains.annotations.NotNull;

/** История матчей и таблица лидеров. */
final class MatchHistoryStore {

    private static final String BY_XP = "xp";
    private static final String BY_TROPHIES = "trophies";
    private static final int NO_PLACE = 0;

    /** Итог матча игрока — одна строка истории. */
    record Entry(@NotNull String matchId, @NotNull UUID player, @NotNull String hero, @NotNull String mode, int wins,
                 int losses, int rounds, int xp, int gems) {
    }

    private MatchHistoryStore() {
    }

    /**
     * Записывает итог матча. UNIQUE(match_id, uuid) не даёт записать один матч дважды.
     *
     * @return false — этот матч игрока уже записан
     */
    static boolean insert(@NotNull Connection connection, @NotNull Entry entry) throws SQLException {
        try (PreparedStatement insert = connection.prepareStatement("""
                INSERT OR IGNORE INTO match_history
                (match_id, uuid, hero, mode, wins, losses, rounds, xp, gems, finished_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")) {
            insert.setString(1, entry.matchId());
            insert.setString(2, entry.player().toString());
            insert.setString(3, entry.hero());
            insert.setString(4, entry.mode());
            insert.setInt(5, entry.wins());
            insert.setInt(6, entry.losses());
            insert.setInt(7, entry.rounds());
            insert.setInt(8, entry.xp());
            insert.setInt(9, entry.gems());
            insert.setLong(10, System.currentTimeMillis());
            return insert.executeUpdate() > 0;
        }
    }

    /** Матчи игрока, новые первыми. */
    @NotNull
    static List<Database.MatchRow> history(@NotNull Connection connection, @NotNull UUID player) throws SQLException {
        List<Database.MatchRow> rows = new ArrayList<>();
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT hero, mode, wins, losses, finished_at FROM match_history WHERE uuid = ? "
                        + "ORDER BY finished_at DESC")) {
            select.setString(1, player.toString());
            try (ResultSet row = select.executeQuery()) {
                while (row.next()) {
                    rows.add(new Database.MatchRow(row.getString("hero"), row.getString("mode"), row.getInt("wins"),
                            row.getInt("losses"), row.getLong("finished_at")));
                }
            }
        }
        return rows;
    }

    /** Лучшие игроки по кубкам или по опыту; при равенстве решает второй показатель. */
    @NotNull
    static List<Database.LeaderRow> leaders(@NotNull Connection connection, int limit, boolean byXp)
            throws SQLException {
        List<Database.LeaderRow> rows = new ArrayList<>();
        try (PreparedStatement select = connection.prepareStatement("""
                SELECT p.uuid, p.name, p.trophies, p.xp,
                  (SELECT h.hero FROM hero_progress h WHERE h.uuid = p.uuid ORDER BY h.xp DESC LIMIT 1) AS hero
                FROM profiles p ORDER BY p.%s DESC, p.%s DESC LIMIT ?""".formatted(first(byXp), second(byXp)))) {
            select.setInt(1, limit);
            try (ResultSet row = select.executeQuery()) {
                while (row.next()) {
                    rows.add(new Database.LeaderRow(UUID.fromString(row.getString("uuid")), row.getString("name"),
                            row.getInt("trophies"), row.getInt("xp"), row.getString("hero")));
                }
            }
        }
        return rows;
    }

    /** Место игрока в рейтинге (1 — первый); 0 — игрока в базе нет. */
    static int place(@NotNull Connection connection, @NotNull UUID player, boolean byXp) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement("""
                SELECT 1 + COUNT(*) FROM profiles o, profiles m WHERE m.uuid = ?
                  AND (o.%1$s > m.%1$s OR (o.%1$s = m.%1$s AND o.%2$s > m.%2$s))""".formatted(first(byXp), second(byXp)))) {
            select.setString(1, player.toString());
            try (ResultSet row = select.executeQuery()) {
                return row.next() ? row.getInt(1) : NO_PLACE;
            }
        }
    }

    private static String first(boolean byXp) {
        return byXp ? BY_XP : BY_TROPHIES;
    }

    private static String second(boolean byXp) {
        return byXp ? BY_TROPHIES : BY_XP;
    }
}
