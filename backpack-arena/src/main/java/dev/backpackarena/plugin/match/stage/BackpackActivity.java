package dev.backpackarena.plugin.match.stage;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.results.BattleHudState;
import java.util.ArrayList;
import java.util.List;

/** Порядок предметов фиксируется одновременно со снимком FighterSpec перед симуляцией боя. */
final class BackpackActivity {
    private List<Integer> bagCells = List.of();
    private List<BattleHudState.Item> items = List.of();
    private int[] until = new int[0];
    private String[] signals = new String[0];
    private String caption = "";
    private int captionUntil;

    void setGrid(BackpackGrid grid) {
        bagCells = grid.bags().stream().flatMap(bag -> slots(bag).stream()).toList();
        items = grid.items().stream().map(piece -> new BattleHudState.Item(piece.item().def().id(),
                piece.item().def().material(), slots(piece), "")).toList();
        until = new int[items.size()];
        signals = new String[items.size()];
        captionUntil = 0;
    }

    private static List<Integer> slots(PlacedPiece piece) {
        return piece.cells().stream().map(cell -> cell.y() * BackpackGrid.WIDTH + cell.x()).toList();
    }

    void record(CombatEvent event, int tick) {
        int i = event.itemIndex();
        if (i < 0 || i >= items.size()) return;
        String signal = switch (event.type()) {
            case NO_STAMINA, NO_MANA, MISS -> "failed";
            case HEAL, BUFF, BLOCK -> "support";
            case CRIT -> "crit";
            default -> "active";
        };
        signals[i] = signal;
        until[i] = tick + 12;
        String action = switch (event.type()) {
            case NO_STAMINA -> "нет сил";
            case NO_MANA -> "нет маны";
            case MISS -> "промах";
            case CRIT -> "крит";
            case HIT, DOT -> "урон";
            case BLOCK -> "блок";
            case HEAL -> "лечение";
            default -> event.note().isBlank() ? "активация" : event.note();
        };
        caption = event.source() + " · " + action;
        captionUntil = tick + 24;
    }

    BattleHudState.Backpack snapshot(int tick) {
        List<BattleHudState.Item> shown = new ArrayList<>(items);
        for (int i = 0; i < items.size(); i++) {
            if (tick >= until[i]) continue;
            var item = items.get(i);
            shown.set(i, new BattleHudState.Item(item.icon(), item.material(), item.cells(), signals[i]));
        }
        return new BattleHudState.Backpack(bagCells, shown, tick < captionUntil ? caption : "");
    }
}
