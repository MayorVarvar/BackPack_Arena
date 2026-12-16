package dev.backpackarena.plugin.session;

import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.model.RelicDef;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.match.Match;
import dev.backpackarena.plugin.scene.SceneService;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Игрок внутри матча: его забег, предмет «в руке», флаги готовности и боя. */
public final class PlayerSession {

    private final UUID uuid;
    private final String name;
    private final RunState run;
    private final Match match;
    private final InventorySnapshot snapshot;
    private ItemInstance hand;
    private final java.util.Map<Integer, dev.backpackarena.ui.TrayItem> trayDrops = new java.util.HashMap<>();
    private boolean ready;
    private boolean inBattle;
    private int storageCover;
    private boolean storageMoving;
    private List<RelicDef> relicChoices = List.of();
    private SceneService.Scene scene;
    private long leaveConfirmUntil;

    public PlayerSession(Player player, RunState run, Match match, InventorySnapshot snapshot) {
        this.uuid = player.getUniqueId();
        this.name = player.getName();
        this.run = run;
        this.match = match;
        this.snapshot = snapshot;
    }

    public Player player() {
        return Bukkit.getPlayer(uuid);
    }

    /** Возвращает предмет из руки в хранилище (перед боем, при закрытии меню). */
    public void stashHand() {
        if (hand != null) {
            run.storage().add(hand);
            hand = null;
        }
    }

    public boolean dropIntoTray(int sourceSlot, long tick) {
        if (hand == null || !run.addToStorage(hand)) return false;
        int id = hand.id();
        trayDrops.put(id, new dev.backpackarena.ui.TrayItem(id, sourceSlot, tick));
        hand = null;
        return true;
    }

    public dev.backpackarena.ui.TrayItem trayItem(int id) {
        return trayDrops.getOrDefault(id, new dev.backpackarena.ui.TrayItem(id, -1, 0));
    }

    public UUID uuid() {
        return uuid;
    }

    public String name() {
        return name;
    }

    public RunState run() {
        return run;
    }

    public Match match() {
        return match;
    }

    public InventorySnapshot snapshot() {
        return snapshot;
    }

    public ItemInstance hand() {
        return hand;
    }

    public void setHand(ItemInstance hand) {
        if (hand != null) trayDrops.remove(hand.id());
        this.hand = hand;
    }

    public boolean ready() {
        return ready;
    }

    public void setReady(boolean ready) {
        this.ready = ready;
    }

    /** Сколько кадров выдвинута крышка хранилища: 0 — открыто, {@code StorageLid.FRAMES} — свёрнуто. */
    public int storageCover() {
        return storageCover;
    }

    public void setStorageCover(int storageCover) {
        this.storageCover = Math.max(0, storageCover);
    }

    /** Крышка сейчас едет: новые клики по ярлыку ждут конца сдвига. */
    public boolean storageMoving() {
        return storageMoving;
    }

    public void setStorageMoving(boolean storageMoving) {
        this.storageMoving = storageMoving;
    }

    public boolean inBattle() {
        return inBattle;
    }

    public void setInBattle(boolean inBattle) {
        this.inBattle = inBattle;
    }

    public List<RelicDef> relicChoices() {
        return relicChoices;
    }

    public void setRelicChoices(List<RelicDef> relicChoices) {
        this.relicChoices = relicChoices;
    }

    /** Личный экран боя игрока или null (экраны выключены — бой на общей сцене). */
    public SceneService.Scene scene() {
        return scene;
    }

    public void setScene(SceneService.Scene scene) {
        this.scene = scene;
    }

    /** Выход требует двойного нажатия в течение 5 секунд. */
    public boolean confirmLeave() {
        long now = System.currentTimeMillis();
        if (now < leaveConfirmUntil) return true;
        leaveConfirmUntil = now + 5000;
        return false;
    }
}
