package dev.backpackarena.core.combat;

import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.StarBonus;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.jetbrains.annotations.NotNull;

/**
 * Звёздные клетки (★) перед боем: превращает раскладку рюкзака в итоговые предметы.
 * <ol>
 *   <li>эффекты {@code per-star} умножаются на число подходящих предметов на звёздах
 *       (ноль — эффект пропадает);</li>
 *   <li>{@code star-bonus} каждого предмета добавляется подходящим предметам на его звёздах;
 *       бонусы от разных предметов складываются.</li>
 * </ol>
 * Всё считается от исходных предметов, поэтому порядок раскладки не важен и цепочек нет.
 */
public final class StarResolver {

    private static final double NO_STAR_POWER = 0;

    private StarResolver() {
    }

    @NotNull
    public static List<ItemDef> resolve(@NotNull BackpackGrid grid, @NotNull Function<ItemInstance, ItemDef> effective) {
        return resolve(grid, effective, NO_STAR_POWER);
    }

    /** @param starPower доля усиления всех star-bonus (реликвия «Звёздная карта»: star-power) */
    @NotNull
    public static List<ItemDef> resolve(@NotNull BackpackGrid grid, @NotNull Function<ItemInstance, ItemDef> effective,
                                        double starPower) {
        Objects.requireNonNull(grid, "grid");
        Objects.requireNonNull(effective, "effective");
        Map<PlacedPiece, ItemDef> base = new LinkedHashMap<>();
        for (PlacedPiece piece : grid.items()) {
            base.put(piece, effective.apply(piece.item()));
        }

        Map<PlacedPiece, StarBoost> boosts = collectBoosts(grid, base, starPower);
        List<ItemDef> resolved = new ArrayList<>();
        base.forEach((piece, def) -> resolved.add(
                boosts.get(piece).applyTo(def, filter -> starCount(grid, piece, base, filter))));
        return resolved;
    }

    /** Предметы на звёздах {@code piece}, подходящие под фильтр. */
    public static int starCount(@NotNull BackpackGrid grid, @NotNull PlacedPiece piece, String filter) {
        int count = 0;
        for (PlacedPiece other : grid.starNeighbours(piece)) {
            if (StarBonus.matches(filter, other.item().def())) count++;
        }
        return count;
    }

    /** Что каждый предмет получает от соседей, на чьих звёздах он стоит. */
    private static Map<PlacedPiece, StarBoost> collectBoosts(BackpackGrid grid, Map<PlacedPiece, ItemDef> base,
                                                             double starPower) {
        Map<PlacedPiece, StarBoost> boosts = new LinkedHashMap<>();
        for (PlacedPiece piece : base.keySet()) {
            boosts.put(piece, new StarBoost());
        }
        base.forEach((giver, def) -> {
            if (def.starBonuses().isEmpty()) return;

            for (PlacedPiece neighbour : grid.starNeighbours(giver)) {
                ItemDef target = base.get(neighbour);
                if (target == null) continue;

                for (StarBonus bonus : def.starBonuses()) {
                    if (!StarBonus.matches(bonus.filter(), target)) continue;

                    boosts.get(neighbour).add(bonus.stat(), bonus.amount() * (1 + starPower));
                }
            }
        });
        return boosts;
    }

    /** То же, что {@link #starCount(BackpackGrid, PlacedPiece, String)}, но по предметам с учётом улучшений. */
    private static int starCount(BackpackGrid grid, PlacedPiece piece, Map<PlacedPiece, ItemDef> base, String filter) {
        int count = 0;
        for (PlacedPiece other : grid.starNeighbours(piece)) {
            ItemDef def = base.get(other);
            if (def != null && StarBonus.matches(filter, def)) count++;
        }
        return count;
    }
}
