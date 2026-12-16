package dev.backpackarena.plugin.match.stage;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.FighterState;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.plugin.gui.Palette;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Общая сцена в мире: над каждым героем — имя, полоса здоровья, броня и статус. Видят все рядом. */
final class SharedLabels implements StageDisplay {

    private static final double LABEL_HEIGHT = 2.55;
    private static final Color BACKGROUND = Color.fromARGB(150, 12, 12, 13);
    private static final int LINE_WIDTH = 220;
    private static final int BAR_CELLS = 10;
    private static final String CELL = "■";

    private final StageEntities entities;
    private final Location[] spots;
    private final TextDisplay[] labels = new TextDisplay[StageLayout.SIDES];

    SharedLabels(@NotNull StageEntities entities, @NotNull Location[] spots) {
        this.entities = Objects.requireNonNull(entities, "entities");
        this.spots = Objects.requireNonNull(spots, "spots");
    }

    @Override
    public void heroChanged(int side, @NotNull SideState state) {
        if (labels[side] != null) return;

        Location at = spots[side].clone().add(0, LABEL_HEIGHT, 0);
        labels[side] = entities.keep(at.getWorld().spawn(at, TextDisplay.class, label -> {
            label.setBillboard(Display.Billboard.CENTER);
            label.setBackgroundColor(BACKGROUND);
            label.setLineWidth(LINE_WIDTH);
        }));
    }

    @Override
    public void health(int side, @NotNull SideState state, double hp, double armor) {
        TextDisplay label = labels[side];
        Optional<HeroDef> hero = state.hero();
        if (label == null || hero.isEmpty()) return;

        label.text(text(state, hero.get(), hp, armor));
    }

    @Override
    public void status(int side, @NotNull SideState state) {
        health(side, state, state.maxHp(), 0);
    }

    @Override
    public void fighter(int side, @Nullable FighterState fighter) {
    }

    @Override
    public void log(int side, @NotNull SideState state, @NotNull CombatEvent event) {
    }

    @Override
    public void battleStart(int side, @NotNull SideState state) {
        health(side, state, state.maxHp(), 0);
    }

    @Override
    public void introCamera() {
    }

    @Override
    public void resetCamera() {
    }

    @NotNull
    @Override
    public Optional<Entity> camera() {
        return Optional.empty();
    }

    private static Component text(SideState state, HeroDef hero, double hp, double armor) {
        double shownHp = Math.max(0, hp);
        int filled = (int) Math.min(BAR_CELLS, Math.round(BAR_CELLS * shownHp / state.maxHp()));
        Component text = Component.text(state.name(), Palette.TEXT)
                .append(Component.text(" · " + hero.name(), TextColor.color(hero.color())))
                .append(Component.newline())
                .append(Component.text(CELL.repeat(filled), Palette.HP))
                .append(Component.text(CELL.repeat(BAR_CELLS - filled), Palette.EMPTY_BAR))
                .append(Component.text(String.format(Locale.ROOT, " %.0f", shownHp), Palette.TEXT));
        if (armor > 0) text = text.append(Component.text(String.format(Locale.ROOT, "  ⛨ %.0f", armor), Palette.ARMOR));
        if (!state.status().isEmpty()) {
            text = text.append(Component.newline()).append(Component.text(state.status(), Palette.MUTED));
        }
        return text;
    }
}
