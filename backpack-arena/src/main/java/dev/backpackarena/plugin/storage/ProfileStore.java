package dev.backpackarena.plugin.storage;

import dev.backpackarena.core.collection.MetaVault;
import dev.backpackarena.core.meta.MetaWallet;
import dev.backpackarena.core.quest.QuestBook;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jetbrains.annotations.NotNull;

/** Профиль в базе: таблица profiles, опыт и открытие героев, уровни предметов. */
final class ProfileStore {

    private ProfileStore() {
    }

    /** Профиль из базы; игрок, которого в ней ещё нет, получает новый. */
    @NotNull
    static PlayerProfile read(@NotNull Connection connection, @NotNull UUID uuid, @NotNull String name)
            throws SQLException {
        PlayerProfile profile = PlayerProfile.fresh(uuid, name);
        try (PreparedStatement select = connection.prepareStatement("SELECT * FROM profiles WHERE uuid = ?")) {
            select.setString(1, uuid.toString());
            try (ResultSet row = select.executeQuery()) {
                if (row.next()) profile = fromRow(uuid, name, row);
            }
        }
        readHeroes(connection, profile);
        readItemLevels(connection, profile);
        return profile;
    }

    static void upsert(@NotNull Connection connection, @NotNull PlayerProfile profile) throws SQLException {
        writeProfile(connection, profile);
        writeHeroes(connection, profile);
        writeItemLevels(connection, profile);
    }

    private static PlayerProfile fromRow(UUID uuid, String name, ResultSet row) throws SQLException {
        PlayerProfile profile = new PlayerProfile(uuid, name, row.getInt("xp"), row.getInt("gems"),
                row.getInt("cards"), row.getInt("matches"), row.getInt("wins"), row.getInt("losses"),
                row.getInt("best_wins"));
        profile.setTutorialDone(row.getInt("tutorial_done") != 0);
        profile.setWallet(MetaWallet.decode(row.getString("meta")));
        profile.setQuests(QuestBook.decode(row.getString("quests")));
        profile.setFlawless(row.getInt("flawless"));
        profile.putAchievements(row.getString("achievements"));
        profile.setVault(MetaVault.decode(row.getString("vault")));
        profile.migrateLegacyCards();
        return profile;
    }

    private static void readHeroes(Connection connection, PlayerProfile profile) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT hero, xp, unlocked FROM hero_progress WHERE uuid = ?")) {
            select.setString(1, profile.uuid().toString());
            try (ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    profile.putHero(rows.getString("hero"), rows.getInt("xp"), rows.getInt("unlocked") != 0);
                }
            }
        }
    }

    private static void readItemLevels(Connection connection, PlayerProfile profile) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT item, level FROM item_levels WHERE uuid = ?")) {
            select.setString(1, profile.uuid().toString());
            try (ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    profile.putItemLevel(rows.getString("item"), rows.getInt("level"));
                }
            }
        }
    }

    private static void writeProfile(Connection connection, PlayerProfile profile) throws SQLException {
        try (PreparedStatement insert = connection.prepareStatement("""
                INSERT INTO profiles (uuid, name, xp, gems, cards, matches, wins, losses, best_wins, tutorial_done, meta, quests,
                  flawless, achievements, trophies, vault)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(uuid) DO UPDATE SET name = excluded.name, xp = excluded.xp, gems = excluded.gems,
                  cards = excluded.cards, matches = excluded.matches, wins = excluded.wins,
                  losses = excluded.losses, best_wins = excluded.best_wins,
                  tutorial_done = excluded.tutorial_done, meta = excluded.meta,
                  quests = excluded.quests, flawless = excluded.flawless,
                  achievements = excluded.achievements, trophies = excluded.trophies,
                  vault = excluded.vault""")) {
            insert.setString(1, profile.uuid().toString());
            insert.setString(2, profile.name());
            insert.setInt(3, profile.xp());
            insert.setInt(4, profile.gems());
            insert.setInt(5, profile.legacyCards());
            insert.setInt(6, profile.matches());
            insert.setInt(7, profile.wins());
            insert.setInt(8, profile.losses());
            insert.setInt(9, profile.bestWins());
            insert.setInt(10, profile.tutorialDone() ? 1 : 0);
            insert.setString(11, profile.wallet().encode());
            insert.setString(12, profile.quests().encode());
            insert.setInt(13, profile.flawless());
            insert.setString(14, profile.encodeAchievements());
            insert.setInt(15, profile.wallet().trophies());
            insert.setString(16, profile.vault().encode());
            insert.executeUpdate();
        }
    }

    private static void writeHeroes(Connection connection, PlayerProfile profile) throws SQLException {
        Set<String> heroes = new HashSet<>(profile.heroXpMap().keySet());
        heroes.addAll(profile.unlockedHeroes());
        try (PreparedStatement insert = connection.prepareStatement("""
                INSERT INTO hero_progress (uuid, hero, xp, unlocked) VALUES (?, ?, ?, ?)
                ON CONFLICT(uuid, hero) DO UPDATE SET xp = excluded.xp, unlocked = excluded.unlocked""")) {
            for (String hero : heroes) {
                insert.setString(1, profile.uuid().toString());
                insert.setString(2, hero);
                insert.setInt(3, profile.heroXp(hero));
                insert.setInt(4, profile.unlockedHeroes().contains(hero) ? 1 : 0);
                insert.addBatch();
            }
            insert.executeBatch();
        }
    }

    private static void writeItemLevels(Connection connection, PlayerProfile profile) throws SQLException {
        try (PreparedStatement insert = connection.prepareStatement("""
                INSERT INTO item_levels (uuid, item, level) VALUES (?, ?, ?)
                ON CONFLICT(uuid, item) DO UPDATE SET level = excluded.level""")) {
            for (Map.Entry<String, Integer> level : profile.itemLevels().entrySet()) {
                insert.setString(1, profile.uuid().toString());
                insert.setString(2, level.getKey());
                insert.setInt(3, level.getValue());
                insert.addBatch();
            }
            insert.executeBatch();
        }
    }
}
