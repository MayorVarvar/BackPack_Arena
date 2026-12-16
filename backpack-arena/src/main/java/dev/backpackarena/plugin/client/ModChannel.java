package dev.backpackarena.plugin.client;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.Messenger;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.jetbrains.annotations.NotNull;

/**
 * Связь с клиентским модом (backpack-arena-client) через каналы плагинов. Мод при входе шлёт
 * приветствие со своей версией; игрокам с модом сервер присылает зоны открытого окна, а мод — клики
 * по ним. Без мода у игрока всё работает как раньше: этот канал просто молчит.
 */
public final class ModChannel implements PluginMessageListener, Listener {

    public static final String HELLO = "backpackarena:hello";
    public static final String ZONES = "backpackarena:zones";
    public static final String CLICK = "backpackarena:click";

    /** Что делать с сообщениями мода; вызывается в главном потоке сервера. */
    public interface Handler {

        /** У игрока появился мод (или он стал слушать зоны) — окно можно перерисовать с кнопками. */
        void hello(@NotNull Player player);

        void clicked(@NotNull Player player, @NotNull ZoneClick click);
    }

    private final Plugin plugin;
    private final Handler handler;
    /** Игроки с модом нашей версии. Только главный поток. */
    private final Map<UUID, Integer> protocols = new HashMap<>();
    private int nextSeq = 1;

    public ModChannel(@NotNull Plugin plugin, @NotNull Handler handler) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.handler = Objects.requireNonNull(handler, "handler");
    }

    public void start() {
        Messenger messenger = Bukkit.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, ZONES);
        messenger.registerOutgoingPluginChannel(plugin, dev.backpackarena.results.BattleHudState.CHANNEL);
        messenger.registerIncomingPluginChannel(plugin, HELLO, this);
        messenger.registerIncomingPluginChannel(plugin, CLICK, this);
    }

    public void stop() {
        Messenger messenger = Bukkit.getMessenger();
        messenger.unregisterOutgoingPluginChannel(plugin);
        messenger.unregisterIncomingPluginChannel(plugin);
        protocols.clear();
    }

    /** У игрока мод нашей версии, и клиент принимает зоны. */
    public boolean present(@NotNull Player player) {
        Objects.requireNonNull(player, "player");
        return Integer.valueOf(ZoneWire.PROTOCOL).equals(protocols.get(player.getUniqueId()))
                && player.getListeningPluginChannels().contains(ZONES);
    }

    /**
     * Зоны открытого окна. Слать после того, как окно открыто: мод привязывает их к окну на экране.
     *
     * @return номер набора — с ним придут клики по этим зонам
     */
    public int send(@NotNull Player player, @NotNull ZoneSet set) {
        int seq = nextSeq++;
        player.sendPluginMessage(plugin, ZONES, ZoneWire.zones(seq, set));
        return seq;
    }

    @Override
    public void onPluginMessageReceived(@NotNull String channel, @NotNull Player player, @NotNull byte[] message) {
        if (!Bukkit.isPrimaryThread()) {
            Bukkit.getScheduler().runTask(plugin, () -> onPluginMessageReceived(channel, player, message));
            return;
        }
        if (!player.isOnline()) return;
        try {
            switch (channel) {
                case HELLO -> hello(player, ZoneWire.hello(message));
                case CLICK -> {
                    if (protocols.containsKey(player.getUniqueId())) handler.clicked(player, ZoneWire.click(message));
                }
                default -> {
                }
            }
        } catch (IllegalArgumentException e) {
            plugin.getLogger().fine("Испорченное сообщение мода от " + player.getName() + ": " + e.getMessage());
        }
    }

    private void hello(Player player, int protocol) {
        Integer before = protocols.put(player.getUniqueId(), protocol);
        if (protocol != ZoneWire.PROTOCOL) {
            plugin.getLogger().info("У " + player.getName() + " мод другой версии (протокол " + protocol + ", нужен "
                    + ZoneWire.PROTOCOL + ") — кнопки сверху у него не работают");
            return;
        }
        if (before == null) plugin.getLogger().info("У " + player.getName() + " клиентский мод — кнопки сверху работают");
        handler.hello(player);
    }

    @EventHandler
    public void onRegister(PlayerRegisterChannelEvent event) {
        if (ZONES.equals(event.getChannel()) && present(event.getPlayer())) handler.hello(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        protocols.remove(event.getPlayer().getUniqueId());
    }
}
