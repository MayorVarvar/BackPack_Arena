package dev.backpackarena.plugin.pack;

import com.sun.net.httpserver.HttpServer;
import dev.backpackarena.plugin.gui.Menu;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.zip.ZipFile;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Ресурс-пак с иконками из макета: достаёт zip из jar, считает SHA-1, раздаёт его
 * встроенным HTTP-сервером (или отдаёт внешнюю ссылку) и запоминает, у кого пак загружен.
 * Иконки ставятся только этим игрокам — у остальных ванильные предметы (см. {@code Icons}).
 */
public final class ResourcePackService implements Listener {

    public static final String NAMESPACE = "backpackarena";
    private static final String FILE = "BackpackArena-pack.zip";
    /** Постоянный id пака: клиент заменяет старую версию, а не копит копии. */
    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("backpackarena:icons".getBytes(StandardCharsets.UTF_8));

    private final JavaPlugin plugin;
    private final Set<UUID> loaded = ConcurrentHashMap.newKeySet();
    /** Последний ответ клиента на пак — для /ba pack и лога. */
    private final Map<UUID, PlayerResourcePackStatusEvent.Status> lastStatus = new ConcurrentHashMap<>();
    private Set<String> icons = Set.of();
    private boolean enabled;
    private String url;
    private String sha1;
    private boolean required;
    private boolean sendOnJoin;
    private String prompt;
    private HttpServer http;

    public ResourcePackService(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        ConfigurationSection cfg = plugin.getConfig().getConfigurationSection("resource-pack");
        File zip = new File(plugin.getDataFolder(), FILE);
        try (InputStream in = plugin.getResource("pack/" + FILE)) {
            if (in == null) {
                plugin.getLogger().warning("В jar нет pack/" + FILE + " — иконки отключены");
                return;
            }
            Files.copy(in, zip.toPath(), StandardCopyOption.REPLACE_EXISTING);
            icons = readIconKeys(zip);
            sha1 = sha1(zip);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Не удалось подготовить ресурс-пак", e);
            return;
        }
        if (cfg == null || !cfg.getBoolean("enabled", true)) {
            plugin.getLogger().info("Ресурс-пак выключен в config.yml; файл лежит в " + zip);
            return;
        }
        required = cfg.getBoolean("required", false);
        sendOnJoin = cfg.getBoolean("send-on-join", true);
        prompt = cfg.getString("prompt", "");
        url = cfg.getString("url", "");
        if (url == null || url.isBlank()) {
            int port = cfg.getInt("port", 8173);
            try {
                http = HttpServer.create(new InetSocketAddress(port), 0);
                byte[] bytes = Files.readAllBytes(zip.toPath());
                http.createContext("/" + FILE, exchange -> {
                    exchange.getResponseHeaders().set("Content-Type", "application/zip");
                    exchange.sendResponseHeaders(200, bytes.length);
                    try (OutputStream out = exchange.getResponseBody()) {
                        out.write(bytes);
                    }
                });
                http.start();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Порт " + port + " занят — ресурс-пак не раздаётся", e);
                return;
            }
            url = "http://" + cfg.getString("host", "localhost") + ":" + port + "/" + FILE;
        }
        enabled = true;
        plugin.getLogger().info("Ресурс-пак: " + icons.size() + " иконок, " + url + " (sha1 " + sha1 + ")");
    }

    public void stop() {
        if (http != null) {
            http.stop(0);
            http = null;
        }
        loaded.clear();
    }

    /** Отправляет пак игроку, если он ещё не загружен. */
    public void send(Player player) {
        if (!enabled || loaded.contains(player.getUniqueId())) return;
        resend(player);
    }

    /** Отправляет пак заново, даже если он уже загружен (/ba pack). false — пак выключен. */
    public boolean resend(Player player) {
        if (!enabled) return false;
        loaded.remove(player.getUniqueId());
        ResourcePackInfo info = ResourcePackInfo.resourcePackInfo(PACK_ID, URI.create(url), sha1);
        player.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                .packs(info)
                .required(required)
                .replace(false)
                .prompt(prompt == null || prompt.isBlank() ? null : Component.text(prompt))
                .build());
        return true;
    }

    public boolean enabled() {
        return enabled;
    }

    /** Последний статус пака у игрока или null, если клиент ещё не отвечал. */
    public PlayerResourcePackStatusEvent.Status status(Player player) {
        return lastStatus.get(player.getUniqueId());
    }

    public boolean hasIcon(String key) {
        return enabled && icons.contains(key);
    }

    public boolean isLoaded(Player player) {
        return enabled && loaded.contains(player.getUniqueId());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (sendOnJoin) {
            send(event.getPlayer());
        }
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent event) {
        if (!PACK_ID.equals(event.getID())) return;
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        lastStatus.put(id, event.getStatus());
        plugin.getLogger().info("Ресурс-пак у " + player.getName() + ": " + event.getStatus());
        switch (event.getStatus()) {
            case SUCCESSFULLY_LOADED -> {
                loaded.add(id);
                // меню, открытое до загрузки, было без иконок — перерисовываем
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline() && player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu menu) {
                        menu.render();
                    }
                });
            }
            case DECLINED, FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD, DISCARDED -> loaded.remove(id);
            default -> {
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        loaded.remove(event.getPlayer().getUniqueId());
        lastStatus.remove(event.getPlayer().getUniqueId());
    }

    private static Set<String> readIconKeys(File zip) throws IOException {
        Set<String> keys = new HashSet<>();
        String prefix = "assets/" + NAMESPACE + "/items/";
        try (ZipFile zf = new ZipFile(zip)) {
            zf.stream().map(e -> e.getName())
                    .filter(n -> n.startsWith(prefix) && n.endsWith(".json"))
                    .forEach(n -> keys.add(n.substring(prefix.length(), n.length() - 5)));
        }
        return Collections.unmodifiableSet(keys);
    }

    private static String sha1(File file) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            return HexFormat.of().formatHex(md.digest(Files.readAllBytes(file.toPath())));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
