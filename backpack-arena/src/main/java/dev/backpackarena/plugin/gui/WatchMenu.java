package dev.backpackarena.plugin.gui;

import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.match.Match;
import dev.backpackarena.plugin.match.stage.MatchStage;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;

/**
 * «Смотреть бои»: идущие матчи. Клик — смотреть экран боя первого игрока с его камеры (Shift — выйти)
 * или, без экранов боя, встать у общей сцены матча. Участники матча сюда не попадают.
 */
public final class WatchMenu extends Menu {

    private static final int[] BACK = {45, 46};
    private static final int FIRST = 9;
    private static final int SLOTS = 27;

    private final BackpackArenaPlugin plugin;
    private final List<Match> matches;

    public WatchMenu(BackpackArenaPlugin plugin, Player viewer) {
        super(viewer, 6, Component.text("Смотреть бои · " + plugin.matches().watchable().size(), Palette.GOLD),
                GuiTheme.WATCH);
        this.plugin = plugin;
        this.matches = new ArrayList<>(plugin.matches().watchable());
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        Palette.fill(inv, Palette.PANEL);
        for (int i = FIRST; i < FIRST + SLOTS; i++) {
            inv.setItem(i, Palette.pane(Palette.SLOT));
        }
        BigTiles.wide(inv, GuiTheme.themed(viewer), ItemRenderer.button(Material.ARROW, "← Играть", Palette.TEXT,
                matches.isEmpty() ? "Сейчас боёв нет" : "Клик по матчу — смотреть бой, Shift — выйти"), BACK);
        for (int i = 0; i < matches.size() && i < SLOTS; i++) {
            Match m = matches.get(i);
            PlayerSession first = m.players().get(0);
            PlayerSession second = m.opponentOf(first).orElse(null);
            String vs = second != null ? second.name() + " (" + second.run().hero().name() + ")" : "бот";
            inv.setItem(FIRST + i, ItemRenderer.button("hero_" + first.run().hero().id(),
                    ItemRenderer.material(first.run().hero().material()),
                    first.name() + " vs " + (second != null ? second.name() : "бот"), Palette.TEXT,
                    m.mode().displayName() + " · раунд " + first.run().round(),
                    first.name() + " (" + first.run().hero().name() + ") против " + vs,
                    "Победы " + first.run().wins() + " · жизни " + first.run().lives(),
                    "ЛКМ — смотреть"));
        }
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (BigTiles.in(slot, BACK)) {
            new PlayMenu(plugin, viewer).open();
            return;
        }
        int index = slot - FIRST;
        if (index < 0 || index >= matches.size() || index >= SLOTS) return;
        Match m = matches.get(index);
        if (m.ended() || m.stages().isEmpty()) {
            Msg.bar(viewer, "Матч уже закончился", Palette.RED);
            return;
        }
        if (plugin.sessions().inMatch(viewer)) {
            Msg.bar(viewer, "Вы сами в матче", Palette.RED);
            return;
        }
        viewer.closeInventory();
        PlayerSession first = m.players().get(0);
        if (first.scene() != null) {
            plugin.scenes().watch(viewer, first.scene());
            Msg.good(viewer, "Вы смотрите бой " + first.name() + ". Shift — выйти.");
            return;
        }
        MatchStage stage = m.stage().orElse(null);
        if (stage == null) return;
        viewer.teleport(stage.viewpoint());
        viewer.playSound(viewer.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5f, 1.2f);
        Msg.good(viewer, "Вы смотрите матч " + first.name() + ".");
    }
}
