package dev.backpackarena.plugin;

import dev.backpackarena.core.content.ContentException;
import dev.backpackarena.core.content.ContentLoader;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.plugin.client.ModChannel;
import dev.backpackarena.plugin.command.ArenaCommand;
import dev.backpackarena.plugin.gui.ChatPrompt;
import dev.backpackarena.plugin.gui.ClientMod;
import dev.backpackarena.plugin.gui.LobbyChannel;
import dev.backpackarena.plugin.gui.Icons;
import dev.backpackarena.plugin.gui.ItemCards;
import dev.backpackarena.plugin.gui.LobbyItem;
import dev.backpackarena.plugin.gui.MenuListener;
import dev.backpackarena.plugin.match.MatchService;
import dev.backpackarena.plugin.pack.ResourcePackService;
import dev.backpackarena.plugin.scene.SceneService;
import dev.backpackarena.plugin.session.SessionManager;
import dev.backpackarena.plugin.storage.Database;
import dev.backpackarena.plugin.storage.PlayerProfile;
import dev.backpackarena.plugin.tutorial.TutorialService;
import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.YAMLException;

public final class BackpackArenaPlugin extends JavaPlugin {

    private GameContent content;
    private Database database;
    private SessionManager sessions;
    private MatchService matches;
    private SceneService scenes;
    private ResourcePackService resourcePack;
    private LobbyItem lobby;
    private TutorialService tutorial;
    private ModChannel modChannel;
    private LobbyChannel lobbyChannel;

    public LobbyChannel lobbyChannel() {
        return lobbyChannel;
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        syncContentFiles();
        try {
            content = loadContent();
        } catch (ContentException e) {
            getLogger().severe(e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        database = new Database(this, new File(getDataFolder(), getConfig().getString("database.file", "data.db")));
        database.open();

        resourcePack = new ResourcePackService(this);
        resourcePack.start();
        Icons.init(resourcePack);

        sessions = new SessionManager();
        scenes = new SceneService(this);
        matches = new MatchService(this, sessions);

        getServer().getPluginManager().registerEvents(resourcePack, this);
        getServer().getPluginManager().registerEvents(new MenuListener(this), this);
        // клиентский мод по желанию: с ним кнопки сверху экранов кликаются
        modChannel = new ModChannel(this, ClientMod.handler());
        modChannel.start();
        lobbyChannel = new LobbyChannel(this);
        lobbyChannel.start();
        ClientMod.init(modChannel);
        getServer().getPluginManager().registerEvents(modChannel, this);
        ChatPrompt.setInstance(new ChatPrompt(this));
        getServer().getPluginManager().registerEvents(ChatPrompt.getInstance(), this);
        getServer().getPluginManager().registerEvents(matches, this);
        getServer().getPluginManager().registerEvents(scenes, this);
        tutorial = new TutorialService(this);
        getServer().getPluginManager().registerEvents(tutorial, this);
        lobby = new LobbyItem(this);
        getServer().getPluginManager().registerEvents(lobby, this);
        getServer().getOnlinePlayers().forEach(lobby::give);

        ArenaCommand command = new ArenaCommand(this);
        PluginCommand ba = getCommand("ba");
        if (ba != null) {
            ba.setExecutor(command);
            ba.setTabCompleter(command);
        }
        getLogger().info("Загружено: героев " + content.heroes().size() + ", предметов " + content.items().size()
                + ", рецептов " + content.recipes().size() + ", реликвий " + content.relics().size());
    }

    @Override
    public void onDisable() {
        if (lobbyChannel != null) lobbyChannel.stop();
        if (matches != null) {
            matches.shutdown();
        }
        if (scenes != null) {
            scenes.shutdown();
        }
        if (modChannel != null) modChannel.stop();
        if (database != null) {
            database.close();
        }
        if (resourcePack != null) {
            resourcePack.stop();
        }
    }

    public TutorialService tutorial() {
        return tutorial;
    }

    /** Экраны боя: отдельная арена с камерой для каждого игрока в матче. */
    public SceneService scenes() {
        return scenes;
    }

    public LobbyItem lobby() {
        return lobby;
    }

    public ResourcePackService resourcePack() {
        return resourcePack;
    }

    /**
     * Обновляет YAML контента до версии из jar. В .content-hashes хранится sha1 файла, который
     * плагин положил в прошлый раз: если админ файл не трогал (sha1 совпадает или записи ещё нет),
     * он заменяется новой версией, а старая копия сохраняется рядом как file.bak; правленный
     * админом файл остаётся, а новая версия кладётся рядом как file.new.
     */
    private void syncContentFiles() {
        File dir = getDataFolder();
        dir.mkdirs();
        File stampFile = new File(dir, ".content-hashes");
        java.util.Properties stamps = new java.util.Properties();
        if (stampFile.exists()) {
            try (Reader r = Files.newBufferedReader(stampFile.toPath(), StandardCharsets.UTF_8)) {
                stamps.load(r);
            } catch (IOException e) {
                getLogger().warning("Не удалось прочитать .content-hashes: " + e.getMessage());
            }
        }
        for (String name : ContentLoader.FILES) {
            File file = new File(dir, name);
            try (java.io.InputStream in = getResource(name)) {
                if (in == null) continue;
                byte[] bundled = in.readAllBytes();
                String bundledHash = sha1(bundled);
                if (!file.exists()) {
                    Files.write(file.toPath(), bundled);
                } else {
                    String current = sha1(Files.readAllBytes(file.toPath()));
                    String installed = stamps.getProperty(name);
                    if (!current.equals(bundledHash)) {
                        if (installed == null || installed.equals(current)) {
                            Files.copy(file.toPath(), new File(dir, name + ".bak").toPath(),
                                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                            Files.write(file.toPath(), bundled);
                            getLogger().info("Контент обновлён: " + name + " (старая версия — " + name + ".bak)");
                        } else {
                            Files.write(new File(dir, name + ".new").toPath(), bundled);
                            getLogger().warning(name + " изменён вручную — оставлен как есть, новая версия: " + name + ".new");
                            continue;
                        }
                    }
                }
                stamps.setProperty(name, bundledHash);
            } catch (IOException e) {
                getLogger().log(Level.WARNING, "Не удалось обновить " + name, e);
            }
        }
        try (java.io.Writer w = Files.newBufferedWriter(stampFile.toPath(), StandardCharsets.UTF_8)) {
            stamps.store(w, "sha1 YAML-файлов, установленных плагином");
        } catch (IOException e) {
            getLogger().warning("Не удалось записать .content-hashes: " + e.getMessage());
        }
    }

    private static String sha1(byte[] data) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-1").digest(data));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Перечитывает YAML. Идущие матчи продолжают работать со старым контентом. */
    public GameContent reloadContent() {
        reloadConfig();
        content = loadContent();
        return content;
    }

    private GameContent loadContent() {
        GameContent loaded = ContentLoader.load(this::readYaml);
        ItemCards.setHeroes(loaded.heroes().values());
        PlayerProfile.setCardWeights(loaded.collection().getCardWeights());
        return loaded;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readYaml(String name) {
        File file = new File(getDataFolder(), name);
        try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            Object data = new Yaml().load(reader);
            return data instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Не удалось прочитать " + name, e);
            return Map.of();
        } catch (YAMLException e) {
            // синтаксическая ошибка: /ba reload покажет её списком, а не «An internal error occurred»
            throw new ContentException(List.of(name + ": " + e.getMessage()));
        }
    }

    public GameContent content() {
        return content;
    }

    public Database database() {
        return database;
    }

    public SessionManager sessions() {
        return sessions;
    }

    public MatchService matches() {
        return matches;
    }
}
