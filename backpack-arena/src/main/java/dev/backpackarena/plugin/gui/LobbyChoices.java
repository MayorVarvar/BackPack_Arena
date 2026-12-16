package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.match.Match;
import dev.backpackarena.plugin.storage.PlayerProfile;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

/** Выбор игрока в лагере хранится с данными игрока и переживает перезапуск сервера. */
public final class LobbyChoices {

    private LobbyChoices() {
    }

    public static HeroDef hero(BackpackArenaPlugin plugin, Player player, PlayerProfile profile) {
        String saved = player.getPersistentDataContainer().get(new NamespacedKey(plugin, "lobby_hero"),
                PersistentDataType.STRING);
        HeroDef hero = saved == null ? null : plugin.content().hero(saved);
        if (hero != null && profile.hasHero(hero)) return hero;
        return plugin.content().heroes().values().stream().filter(profile::hasHero).findFirst().orElseThrow();
    }

    public static void rememberHero(BackpackArenaPlugin plugin, Player player, HeroDef hero) {
        player.getPersistentDataContainer().set(new NamespacedKey(plugin, "lobby_hero"),
                PersistentDataType.STRING, hero.id());
    }

    public static Match.Mode mode(BackpackArenaPlugin plugin, Player player) {
        String saved = player.getPersistentDataContainer().get(new NamespacedKey(plugin, "lobby_mode"),
                PersistentDataType.STRING);
        for (Match.Mode mode : Match.Mode.values()) {
            if (mode.name().equals(saved)) return mode;
        }
        return Match.Mode.UNRANKED;
    }

    public static void chooseMode(BackpackArenaPlugin plugin, Player player, Match.Mode next) {
        if (mode(plugin, player) == next) return;
        if (plugin.matches().inQueue(player)) plugin.matches().leave(player);
        player.getPersistentDataContainer().set(new NamespacedKey(plugin, "lobby_mode"), PersistentDataType.STRING,
                next.name());
    }

    public static void openHeroes(BackpackArenaPlugin plugin, Player player, PlayerProfile profile) {
        HeroMenu.openInLobby(plugin, player, mode(plugin, player), profile);
    }

    static void selectHero(BackpackArenaPlugin plugin, Player player, PlayerProfile profile, HeroDef hero) {
        if (!profile.hasHero(hero)) return;
        if (plugin.matches().inQueue(player)) plugin.matches().leave(player);
        rememberHero(plugin, player, hero);
        MainMenu.open(plugin, player);
    }

    public static void play(BackpackArenaPlugin plugin, Player player, PlayerProfile profile) {
        if (plugin.matches().inQueue(player)) {
            plugin.matches().leave(player);
            MainMenu.open(plugin, player);
            return;
        }
        plugin.matches().pickHero(player, mode(plugin, player), hero(plugin, player, profile));
        // Для ожидающего соперника матч ещё не открыл окно: покажем обновлённую кнопку отмены.
        if (plugin.matches().inQueue(player)) MainMenu.open(plugin, player);
    }
}
