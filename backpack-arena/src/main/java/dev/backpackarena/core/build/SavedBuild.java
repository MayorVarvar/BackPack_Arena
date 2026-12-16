package dev.backpackarena.core.build;

import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.model.RelicDef;
import dev.backpackarena.core.run.RunState;
import java.util.ArrayList;
import java.util.List;

/**
 * Сохранённая сборка (ТЗ, раздел «Сборки»): название, герой, сумки и предметы с расположением
 * и поворотом, реликвии и дата изменения. Хранится в базе строками (см. {@link #encode}).
 *
 * @param id        id в базе (0 — ещё не сохранена)
 * @param updatedAt время изменения, мс
 */
public record SavedBuild(long id, String name, String hero, List<Piece> bags, List<Piece> items,
                         List<String> relics, long updatedAt) {

    /** Предмет или сумка на месте (x, y) — левый верхний угол формы — с поворотом 0..3. */
    public record Piece(String item, int x, int y, int rotation) {
    }

    public SavedBuild {
        bags = List.copyOf(bags);
        items = List.copyOf(items);
        relics = List.copyOf(relics);
    }

    /** Снимок рюкзака игрока. Хранилище в сборку не входит — только то, что стоит в рюкзаке. */
    public static SavedBuild of(RunState run, String name, long now) {
        return new SavedBuild(0, name, run.hero().id(), pieces(run.grid().bags()), pieces(run.grid().items()),
                run.relics().stream().map(RelicDef::id).toList(), now);
    }

    private static List<Piece> pieces(List<PlacedPiece> placed) {
        List<Piece> list = new ArrayList<>();
        for (PlacedPiece p : placed) {
            list.add(new Piece(p.item().def().id(), p.x(), p.y(), p.item().rotation()));
        }
        return list;
    }

    public SavedBuild withId(long newId) {
        return new SavedBuild(newId, name, hero, bags, items, relics, updatedAt);
    }

    /**
     * Раскладывает предметы игрока по сборке: сумки и предметы с теми же id встают на сохранённые
     * места с тем же поворотом, остальное — куда поместится, лишнее — в хранилище.
     * Ничего не покупает и не удаляет. Возвращает, сколько предметов встало на место сборки.
     */
    public int applyTo(RunState run) {
        BackpackGrid grid = run.grid();
        List<ItemInstance> pool = new ArrayList<>(run.storage());
        run.storage().clear();
        for (PlacedPiece p : new ArrayList<>(grid.items())) {
            grid.remove(p);
            pool.add(p.item());
        }
        for (PlacedPiece p : new ArrayList<>(grid.bags())) {
            grid.remove(p);
            pool.add(p.item());
        }
        int matched = place(grid, pool, bags) + place(grid, pool, items);
        // что не встало по сборке: сначала сумки, потом предметы — автоматически
        for (ItemInstance inst : new ArrayList<>(pool)) {
            if (inst.def().isBag() && grid.autoPlace(inst)) {
                pool.remove(inst);
            }
        }
        for (ItemInstance inst : new ArrayList<>(pool)) {
            if (!inst.def().isBag() && grid.autoPlace(inst)) {
                pool.remove(inst);
            }
        }
        run.storage().addAll(pool);
        return matched;
    }

    private static int place(BackpackGrid grid, List<ItemInstance> pool, List<Piece> pieces) {
        int matched = 0;
        for (Piece piece : pieces) {
            for (ItemInstance inst : pool) {
                if (!inst.def().id().equals(piece.item())) continue;
                int rotation = inst.rotation();
                inst.setRotation(inst.def().rotatable() ? piece.rotation() : 0);
                if (grid.place(inst, piece.x(), piece.y()) == BackpackGrid.Result.OK) {
                    pool.remove(inst);
                    matched++;
                    break;
                }
                inst.setRotation(rotation);
            }
        }
        return matched;
    }

    /** Названия предметов сборки для подсказки (неизвестные id пропускаются). */
    public List<String> itemNames(GameContent content) {
        List<String> names = new ArrayList<>();
        for (Piece p : items) {
            if (content.items().containsKey(p.item())) {
                names.add(content.item(p.item()).name());
            }
        }
        return names;
    }

    // ---------------------------------------------------------------- хранение строкой

    /** «id:x:y:r;id:x:y:r» — компактно и без JSON-библиотек. */
    public static String encode(List<Piece> pieces) {
        StringBuilder sb = new StringBuilder();
        for (Piece p : pieces) {
            if (!sb.isEmpty()) {
                sb.append(';');
            }
            sb.append(p.item()).append(':').append(p.x()).append(':').append(p.y()).append(':').append(p.rotation());
        }
        return sb.toString();
    }

    public static List<Piece> decode(String text) {
        List<Piece> list = new ArrayList<>();
        if (text == null || text.isBlank()) return list;
        for (String part : text.split(";")) {
            String[] f = part.split(":");
            if (f.length == 4) {
                list.add(new Piece(f[0], Integer.parseInt(f[1]), Integer.parseInt(f[2]), Integer.parseInt(f[3])));
            }
        }
        return list;
    }
}
