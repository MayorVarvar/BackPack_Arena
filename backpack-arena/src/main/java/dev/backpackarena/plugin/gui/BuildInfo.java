package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.build.SavedBuild;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.RelicDef;
import dev.backpackarena.core.progression.Loadout;
import dev.backpackarena.core.run.RunState;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Сведения о сохранённой сборке для меню сборок ({@link BuildsMenu}, {@link BuildsScreenMenu}): описание,
 * сколько её предметов у игрока уже есть и забег-копия с её раскладкой — для просмотра во весь экран.
 */
final class BuildInfo {

    /**
     * Сколько сумок и предметов сборки есть у игрока (в рюкзаке, хранилище или на курсоре).
     *
     * @param sameHero сборка для героя, которым игрок сейчас играет
     */
    record Owned(int have, int total, boolean sameHero) {

        boolean all() {
            return have >= total;
        }
    }

    private BuildInfo() {
    }

    /** Подсказка карточки: герой и дата, состав, первые предметы, реликвии. */
    @NotNull
    static List<String> lore(@NotNull GameContent content, @NotNull SavedBuild build) {
        Objects.requireNonNull(build, "build");
        HeroDef hero = content.heroes().get(build.hero());
        List<String> lore = new ArrayList<>();
        lore.add("Герой: " + (hero != null ? hero.name() : build.hero()) + " · " + date(build));
        lore.add("Сумок " + build.bags().size() + " · предметов " + build.items().size());
        List<String> names = build.itemNames(content);
        for (int i = 0; i < names.size() && i < 6; i++) {
            lore.add("· " + names.get(i));
        }
        if (names.size() > 6) {
            lore.add("· и ещё " + (names.size() - 6));
        }
        for (String id : build.relics()) {
            RelicDef relic = content.relics().get(id);
            if (relic != null) {
                lore.add("Реликвия: " + relic.name());
            }
        }
        return lore;
    }

    /** «12.11 14:30». */
    @NotNull
    static String date(@NotNull SavedBuild build) {
        return new SimpleDateFormat("dd.MM HH:mm", Locale.ROOT).format(new Date(build.updatedAt()));
    }

    /** Сколько сумок и предметов сборки уже есть у игрока: столько встанет на её места. */
    @NotNull
    static Owned owned(@NotNull SavedBuild build, @NotNull RunState run, @Nullable ItemInstance hand) {
        List<String> pool = new ArrayList<>();
        run.grid().bags().forEach(p -> pool.add(p.item().def().id()));
        run.grid().items().forEach(p -> pool.add(p.item().def().id()));
        run.storage().forEach(item -> pool.add(item.def().id()));
        if (hand != null) pool.add(hand.def().id());
        int have = 0;
        int total = 0;
        for (List<SavedBuild.Piece> pieces : List.of(build.bags(), build.items())) {
            for (SavedBuild.Piece piece : pieces) {
                total++;
                if (pool.remove(piece.item())) have++;
            }
        }
        return new Owned(have, total, run.hero().id().equals(build.hero()));
    }

    /**
     * Забег-копия с раскладкой сборки, её реликвиями и героем (нет такого героя — герой {@code fallback}):
     * по нему экран просмотра считает характеристики. Улучшения предметов — по {@code loadout}.
     */
    @NotNull
    static RunState view(@NotNull GameContent content, @NotNull SavedBuild build, @NotNull HeroDef fallback,
                         @NotNull Loadout loadout) {
        HeroDef hero = content.heroes().getOrDefault(build.hero(), fallback);
        RunState run = new RunState("Сборка", hero, content, new Random(0), loadout);
        BackpackGrid grid = run.grid();
        for (PlacedPiece piece : new ArrayList<>(grid.items())) {
            grid.remove(piece);
        }
        for (PlacedPiece piece : new ArrayList<>(grid.bags())) {
            grid.remove(piece);
        }
        run.storage().clear();
        for (List<SavedBuild.Piece> pieces : List.of(build.bags(), build.items())) {
            for (SavedBuild.Piece piece : pieces) {
                ItemDef def = content.items().get(piece.item());
                if (def == null) continue;      // предмет удалён из items.yml
                ItemInstance inst = run.newInstance(def);
                inst.setRotation(piece.rotation());
                grid.place(inst, piece.x(), piece.y());
            }
        }
        for (String id : build.relics()) {
            RelicDef relic = content.relics().get(id);
            if (relic != null && run.relics().size() < content.economy().maxRelics()) {
                run.addRelic(relic);
            }
        }
        return run;
    }
}
