package dev.backpackarena.plugin.scene;

import com.destroystokyo.paper.event.player.PlayerStartSpectatingEntityEvent;
import com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.gui.Msg;
import dev.backpackarena.plugin.gui.Palette;
import dev.backpackarena.plugin.match.stage.MatchStage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/**
 * Экраны боя: на время матча у каждого игрока своя арена в пустом мире сцен ({@link SceneWorld}) с
 * декорациями его текущей арены ({@link SceneSet}) и сценой ({@link MatchStage}) в режиме личного
 * экрана. Между боями игрок в режиме приключения ходит по полу арены (по краю — невидимая стена),
 * урона и голода нет, работают меню магазина и рюкзака; на время боя он становится наблюдателем и
 * смотрит с камеры сцены, сойти с неё нельзя. Зрители («Смотреть бои») смотрят с той же камеры,
 * Shift — выйти.
 */
public final class SceneService implements Listener {

    /** Масштаб моделей героев на экране боя. */
    private static final float HERO_SCALE = 1.75f;
    /** Через сколько тиков зритель переключается на камеру: клиент сначала должен загрузить мир. */
    private static final long WATCH_DELAY = 10;

    /** Экран боя одного игрока. */
    public static final class Scene {
        private final int slot;
        private final MatchStage stage;
        /** Начало слота: от него считаются координаты {@link SceneSet}. */
        private final Location origin;
        /** Где игрок появляется между боями. */
        private final Location spawn;
        private final UUID owner;
        private final Map<UUID, Watch> watchers = new LinkedHashMap<>();
        private boolean locked;
        private boolean closed;

        private Scene(int slot, MatchStage stage, Location origin, Location spawn, UUID owner) {
            this.slot = slot;
            this.stage = stage;
            this.origin = origin;
            this.spawn = spawn;
            this.owner = owner;
        }

        public MatchStage stage() {
            return stage;
        }
    }

    /** Откуда пришёл зритель: туда он и вернётся. */
    private record Watch(Location back, GameMode mode) {
    }

    private final BackpackArenaPlugin plugin;
    private final SceneWorld world;
    private final Map<UUID, Scene> byOwner = new HashMap<>();
    private final Map<UUID, Scene> byWatcher = new HashMap<>();
    /** Игроки, чью камеру сейчас переключает сам плагин: их события наблюдения не отменяются. */
    private final Set<UUID> transition = new HashSet<>();

    public SceneService(BackpackArenaPlugin plugin) {
        this.plugin = plugin;
        SceneWorld created = null;
        if (plugin.getConfig().getBoolean("battle-scene.enabled", true)) {
            String name = plugin.getConfig().getString("battle-scene.world", "backpackarena_scenes");
            try {
                created = SceneWorld.create(plugin, name);
                if (created == null) {
                    plugin.getLogger().warning("Мир экранов боя " + name + " не создан — бой будет на общей сцене");
                }
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Мир экранов боя " + name + " не создан — бой будет на общей сцене", e);
            }
        }
        this.world = created;
    }

    /** Экраны боя включены и мир сцен загружен. */
    public boolean enabled() {
        return world != null;
    }

    // ---------------------------------------------------------------- экран игрока

    /**
     * Открывает игроку экран боя: строит арену {@code arena} (id из arenas.yml), ставит сцену, где
     * сторона {@code side} — слева, и переносит игрока на точку появления под камерой. null — экраны
     * выключены или арену построить не удалось.
     */
    public Scene open(Player player, int side, String arena, GameContent content) {
        if (world == null) return null;
        int slot = world.acquire();
        Location origin = world.origin(slot);
        try {
            build(origin, arena);
        } catch (RuntimeException e) {
            world.release(slot);
            plugin.getLogger().log(Level.WARNING, "Не удалось построить экран боя", e);
            return null;
        }
        Location spawn = facingArena(origin.clone().add(SceneSet.SPAWN_X, SceneSet.SPAWN_Y, SceneSet.SPAWN_Z));
        Location eye = facingArena(origin.clone().add(SceneSet.SPAWN_X, SceneSet.CAMERA_Y, SceneSet.SPAWN_Z));
        Location center = origin.clone().add(SceneSet.CENTER_X, 0, SceneSet.CENTER_Z);
        float yawOffset = (float) plugin.getConfig().getDouble("stage-yaw-offset", 0);
        MatchStage stage = new MatchStage(plugin, center, eye, content, yawOffset,
                new MatchStage.Options(side, HERO_SCALE, true));
        Scene scene = new Scene(slot, stage, origin, spawn, player.getUniqueId());
        stage.observeHud(player, true);
        byOwner.put(player.getUniqueId(), scene);
        player.teleport(spawn);
        return scene;
    }

    private static Location facingArena(Location at) {
        at.setYaw(SceneSet.CAMERA_YAW);
        at.setPitch(SceneSet.CAMERA_PITCH);
        return at;
    }

    /** Очищает участок и раскладывает декорации; блоки ставятся без обновлений соседей. */
    private void build(Location origin, String arena) {
        World w = origin.getWorld();
        int x0 = origin.getBlockX();
        int y0 = origin.getBlockY();
        int z0 = origin.getBlockZ();
        for (int x = SceneSet.MIN_X; x <= SceneSet.MAX_X; x++) {
            for (int z = SceneSet.MIN_Z; z <= SceneSet.MAX_Z; z++) {
                for (int y = SceneSet.MIN_Y; y <= SceneSet.MAX_Y; y++) {
                    Block b = w.getBlockAt(x0 + x, y0 + y, z0 + z);
                    if (!b.getType().isAir()) {
                        b.setType(Material.AIR, false);
                    }
                }
            }
        }
        Map<String, BlockData> cache = new HashMap<>();
        Set<String> bad = new HashSet<>();
        SceneSet.layout(arena, (x, y, z, block) -> {
            BlockData data = cache.get(block);
            if (data == null) {
                if (bad.contains(block)) return;
                try {
                    data = Bukkit.createBlockData(block.contains(":") ? block : "minecraft:" + block);
                } catch (IllegalArgumentException e) {
                    bad.add(block);
                    plugin.getLogger().warning("Экран боя: неизвестный блок " + block);
                    return;
                }
                cache.put(block, data);
            }
            w.getBlockAt(x0 + x, y0 + y, z0 + z).setBlockData(data, false);
        });
    }

    /** На бой: игрок — наблюдатель на камере сцены; Shift не отпускает. */
    public void lock(Scene scene) {
        Player p = Bukkit.getPlayer(scene.owner);
        Entity camera = scene.stage.camera().orElse(null);
        if (p == null || scene.closed || camera == null) return;
        scene.locked = true;
        p.closeInventory();
        transition.add(p.getUniqueId());
        try {
            p.setGameMode(GameMode.SPECTATOR);
            p.teleport(scene.stage.viewpoint());
            p.setSpectatorTarget(camera);
        } finally {
            transition.remove(p.getUniqueId());
        }
    }

    public void showResults(Scene scene) {
        unlock(scene);
        Player player = Bukkit.getPlayer(scene.owner);
        if (player == null || scene.closed) return;
        scene.stage.resultsPose(true);
        Location view = scene.spawn.clone().add(0, 0, 1.5);
        view.setPitch(0);
        player.teleport(view);
    }

    public void leaveResults(Scene scene) {
        if (scene.closed) return;
        scene.stage.resultsPose(false);
        Player player = Bukkit.getPlayer(scene.owner);
        if (player != null) player.teleport(scene.spawn);
    }

    /** После боя: обратно на точку появления, режим приключения — открываются меню итогов и магазина. */
    public void unlock(Scene scene) {
        if (!scene.locked) return;
        scene.locked = false;
        Player p = Bukkit.getPlayer(scene.owner);
        if (p == null) return;
        transition.add(p.getUniqueId());
        try {
            if (p.getGameMode() == GameMode.SPECTATOR) {
                p.setSpectatorTarget(null);
            }
            p.setGameMode(GameMode.ADVENTURE);
            p.teleport(scene.spawn);
        } finally {
            transition.remove(p.getUniqueId());
        }
    }

    /**
     * Закрывает экран (конец матча, выход, остановка сервера): камера отпускается, зрители
     * возвращаются, сущности сцены и участок мира освобождаются. Инвентарь и место игрока
     * возвращает снимок матча — после этого вызова.
     */
    public void close(Scene scene) {
        if (scene == null || scene.closed) return;
        scene.closed = true;
        byOwner.remove(scene.owner, scene);
        Player owner = Bukkit.getPlayer(scene.owner);
        if (scene.locked) {
            scene.locked = false;
            if (owner != null && owner.getGameMode() == GameMode.SPECTATOR) {
                camera(owner, null);
            }
        }
        for (UUID id : new ArrayList<>(scene.watchers.keySet())) {
            Player w = Bukkit.getPlayer(id);
            if (w != null) {
                unwatch(w);
            } else {
                scene.watchers.remove(id);
                byWatcher.remove(id);
            }
        }
        scene.stage.remove();
        world.release(scene.slot);
    }

    // ---------------------------------------------------------------- зрители

    /** Зритель смотрит экран боя игрока с той же камеры. false — смотреть нечего. */
    public boolean watch(Player viewer, Scene scene) {
        if (scene == null || scene.closed || viewer.getUniqueId().equals(scene.owner)) return false;
        unwatch(viewer);
        UUID id = viewer.getUniqueId();
        scene.watchers.put(id, new Watch(viewer.getLocation().clone(), viewer.getGameMode()));
        byWatcher.put(id, scene);
        scene.stage.observeHud(viewer, true);
        Player owner = Bukkit.getPlayer(scene.owner);
        if (owner != null) {
            viewer.hidePlayer(plugin, owner);
            owner.hidePlayer(plugin, viewer);
        }
        viewer.closeInventory();
        transition.add(id);
        try {
            viewer.setGameMode(GameMode.SPECTATOR);
            viewer.teleport(scene.stage.viewpoint());
        } finally {
            transition.remove(id);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (viewer.isOnline() && byWatcher.get(id) == scene && viewer.getGameMode() == GameMode.SPECTATOR) {
                scene.stage.camera().ifPresent(camera -> camera(viewer, camera));
            }
        }, WATCH_DELAY);
        return true;
    }

    /** Возвращает зрителя туда, откуда он пришёл, с прежним режимом игры. */
    public void unwatch(Player viewer) {
        Scene scene = byWatcher.remove(viewer.getUniqueId());
        if (scene == null) return;
        scene.stage.observeHud(viewer, false);
        Watch w = scene.watchers.remove(viewer.getUniqueId());
        Player owner = Bukkit.getPlayer(scene.owner);
        if (owner != null) {
            viewer.showPlayer(plugin, owner);
            owner.showPlayer(plugin, viewer);
        }
        transition.add(viewer.getUniqueId());
        try {
            if (viewer.getGameMode() == GameMode.SPECTATOR) {
                viewer.setSpectatorTarget(null);
            }
            if (w != null) {
                viewer.setGameMode(w.mode());
                viewer.teleport(w.back());
            }
        } finally {
            transition.remove(viewer.getUniqueId());
        }
    }

    /** Остановка плагина: экраны, оставшиеся без матча, закрываются, зрители возвращаются. */
    public void shutdown() {
        for (Scene scene : new ArrayList<>(byOwner.values())) {
            close(scene);
        }
        for (UUID id : new ArrayList<>(byWatcher.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                unwatch(p);
            }
        }
    }

    private void camera(Player p, Entity target) {
        transition.add(p.getUniqueId());
        try {
            p.setSpectatorTarget(target);
        } finally {
            transition.remove(p.getUniqueId());
        }
    }

    // ---------------------------------------------------------------- события

    /** Последнее переключение скорости Shift'ом: одно нажатие — одна ступень. */
    private final Map<UUID, Long> lastShift = new HashMap<>();

    /** Shift на камере: игрок в бою остаётся и переключает скорость боя; зритель выходит из просмотра. */
    @EventHandler(ignoreCancelled = true)
    public void onStopSpectating(PlayerStopSpectatingEntityEvent event) {
        Player p = event.getPlayer();
        if (transition.contains(p.getUniqueId()) || !event.getSpectatorTarget().isValid()) return;
        Scene own = byOwner.get(p.getUniqueId());
        if (own != null && own.locked) {
            event.setCancelled(true);
            long now = System.currentTimeMillis();
            Long last = lastShift.put(p.getUniqueId(), now);
            if (last == null || now - last > 250) {
                plugin.matches().speed().change(p, null);
            }
            return;
        }
        if (byWatcher.containsKey(p.getUniqueId())) {
            event.setCancelled(true);
            Bukkit.getScheduler().runTask(plugin, () -> unwatch(p));
        }
    }

    /** На экране боя нельзя переключиться на другую сущность (ЛКМ наблюдателя). */
    @EventHandler(ignoreCancelled = true)
    public void onStartSpectating(PlayerStartSpectatingEntityEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        if (transition.contains(id)) return;
        Scene own = byOwner.get(id);
        if (own != null && own.locked || byWatcher.containsKey(id)) {
            event.setCancelled(true);
        }
    }

    /** Телепорт наблюдателя к игрокам (меню на колёсике мыши) с экрана боя отключён. */
    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getCause() != PlayerTeleportEvent.TeleportCause.SPECTATE) return;
        UUID id = event.getPlayer().getUniqueId();
        if (!transition.contains(id) && (byOwner.containsKey(id) || byWatcher.containsKey(id))) {
            event.setCancelled(true);
        }
    }

    /** Между боями игрок ходит по полу арены; если всё же выбрался за невидимую стену — обратно к началу. */
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!event.hasChangedBlock()) return;
        Scene scene = byOwner.get(event.getPlayer().getUniqueId());
        if (scene == null || scene.locked || scene.closed) return;
        Location to = event.getTo();
        if (!scene.origin.getWorld().equals(to.getWorld())) return;

        if (!SceneSet.walkable(to.getX() - scene.origin.getX(), to.getY() - scene.origin.getY(),
                to.getZ() - scene.origin.getZ())) {
            event.setTo(scene.spawn.clone());
            Msg.bar(event.getPlayer(), "Край арены — обратно к началу", Palette.GOLD);
        }
    }

    /** Костры, магма и лава в котлах на арене — только декорации: владельцу экрана не больно. */
    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (byOwner.containsKey(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCombust(EntityCombustEvent event) {
        if (byOwner.containsKey(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /** Прогулки по арене не тратят голод. */
    @EventHandler(ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent event) {
        HumanEntity entity = event.getEntity();
        if (byOwner.containsKey(entity.getUniqueId()) && event.getFoodLevel() < entity.getFoodLevel()) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastShift.remove(event.getPlayer().getUniqueId());
        unwatch(event.getPlayer());
    }

    /**
     * Сервер остановился посреди просмотра или боя: игрок заходит в мире сцен. Вещи и место из
     * снимка матча возвращает MatchService; если снимка не было (зритель), — на спавн основного мира.
     */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (world == null || !p.isOnline() || !p.getWorld().equals(world.world())
                    || byOwner.containsKey(p.getUniqueId()) || byWatcher.containsKey(p.getUniqueId())
                    || plugin.sessions().inMatch(p)) {
                return;
            }
            p.setGameMode(Bukkit.getDefaultGameMode());
            p.teleport(Bukkit.getWorlds().get(0).getSpawnLocation());
        }, 2L);
    }
}
