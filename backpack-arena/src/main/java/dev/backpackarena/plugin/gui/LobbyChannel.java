package dev.backpackarena.plugin.gui;

import dev.backpackarena.lobby.LobbyAction;
import dev.backpackarena.lobby.LobbyState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.storage.PlayerProfile;
import dev.backpackarena.plugin.match.Match;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.jetbrains.annotations.NotNull;

/** Сервер принимает действия только для снимка лагеря, который всё ещё открыт у этого игрока. */
public final class LobbyChannel implements PluginMessageListener, Listener {
    private record View(int revision, PlayerProfile profile) {}

    private final BackpackArenaPlugin plugin;
    private final Map<UUID, View> views = new HashMap<>();
    private int revision;

    public LobbyChannel(BackpackArenaPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        var messenger = Bukkit.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, LobbyState.STATE_CHANNEL);
        messenger.registerIncomingPluginChannel(plugin, LobbyState.ACTION_CHANNEL, this);
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void stop() {
        views.clear();
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(plugin, LobbyState.STATE_CHANNEL);
        Bukkit.getMessenger().unregisterIncomingPluginChannel(plugin, LobbyState.ACTION_CHANNEL, this);
    }

    public boolean supported(Player player) {
        return player.getListeningPluginChannels().contains(LobbyState.STATE_CHANNEL);
    }

    public void open(Player player) {
        if (plugin.sessions().inMatch(player)) {
            plugin.matches().menus().openBackpack(player);
            return;
        }
        UUID id = player.getUniqueId();
        View previous = views.get(id);
        if (previous != null && previous.profile() == null) return;
        if (player.getOpenInventory().getTopInventory().getType() != InventoryType.CRAFTING) player.closeInventory();
        View pending = new View(++revision, null);
        views.put(id, pending);
        plugin.database().loadProfile(id, player.getName(), profile -> {
            if (views.get(id) != pending || !player.isOnline() || plugin.sessions().inMatch(player)) return;
            profile.quests().rollDay(plugin.content().quests(), QuestTexts.today(), profile.questSalt());
            show(player, profile);
        });
    }

    private void show(Player player, PlayerProfile profile) {
        var hero = LobbyChoices.hero(plugin, player, profile);
        int trophies = profile.wallet().trophies();
        var arenas = plugin.content().arenas();
        var view = new View(++revision, profile);
        views.put(player.getUniqueId(), view);
        var state = new LobbyState(view.revision(), hero.id(), hero.name(),
                plugin.content().progression().heroLevel(profile.heroXp(hero.id())),
                profile.level(plugin.getConfig().getInt("xp-per-level", 100)), profile.gems(), profile.wallet().coins(),
                trophies, LobbyChoices.mode(plugin, player).displayName(), plugin.matches().inQueue(player),
                arenas.list().get(arenas.current(trophies)).name(), profile.quests().readyCount(plugin.content().quests()));
        player.sendPluginMessage(plugin, LobbyState.STATE_CHANNEL, state.encode());
    }

    @Override
    public void onPluginMessageReceived(@NotNull String channel, @NotNull Player player, byte @NotNull [] bytes) {
        if (bytes.length < 5 || bytes.length > 24 || !supported(player)) return;
        if (!Bukkit.isPrimaryThread()) {
            Bukkit.getScheduler().runTask(plugin, () -> onPluginMessageReceived(channel, player, bytes));
            return;
        }
        if (!player.isOnline()) return;
        int token = ByteBuffer.wrap(bytes).getInt();
        LobbyAction action;
        try {
            action = LobbyAction.valueOf(new String(bytes, 4, bytes.length - 4, StandardCharsets.US_ASCII));
        } catch (IllegalArgumentException unknown) {
            return;
        }
        if (action == LobbyAction.OPEN && token == 0) {
            var type = player.getOpenInventory().getType();
            if (type == InventoryType.CRAFTING || type == InventoryType.CREATIVE) open(player);
            return;
        }
        View view = views.get(player.getUniqueId());
        if (view == null || view.revision() != token || view.profile() == null || plugin.sessions().inMatch(player)) return;
        views.remove(player.getUniqueId());
        switch (action) {
            case UNRANKED, RANKED, TRAINING -> {
                var mode = switch (action) {
                    case RANKED -> Match.Mode.DUEL;
                    case UNRANKED -> Match.Mode.UNRANKED;
                    default -> Match.Mode.TRAINING;
                };
                LobbyChoices.chooseMode(plugin, player, mode);
                show(player, view.profile());
            }
            case PLAY -> LobbyChoices.play(plugin, player, view.profile());
            case HEROES -> LobbyChoices.openHeroes(plugin, player, view.profile());
            case PROFILE -> ProfileMenu.open(plugin, player);
            case UPGRADES -> UpgradeMenu.open(plugin, player);
            case RATING -> LeadersMenu.open(plugin, player);
            case CHESTS -> ChestsMenu.open(plugin, player);
            case QUESTS -> QuestsMenu.open(plugin, player);
            case SEASON -> SeasonMenu.open(plugin, player);
            case ARENAS -> ArenasMenu.open(plugin, player);
            case BUILDS -> BuildsMenu.open(plugin, player, null);
            case SHOP -> Hud.open(plugin, player, Hud.Tab.SHOP);
            case COLLECTIONS -> Hud.open(plugin, player, Hud.Tab.COLLECTIONS);
            case ARTIFACTS -> CollectionsMenu.open(plugin, player, CollectionsMenu.View.RELICS);
            case WATCH -> new WatchMenu(plugin, player).open();
            case TUTORIAL -> plugin.tutorial().start(player);
            case CLOSE, OPEN, MODE -> { }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventory(InventoryOpenEvent event) {
        views.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        views.remove(event.getPlayer().getUniqueId());
    }
}
