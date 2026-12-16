package dev.backpackarena.plugin.match.stage;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

/**
 * Сущности сцены. В мире они не сохраняются; временные (числа урона, летящее оружие) живут заданное
 * число тиков.
 */
final class StageEntities {

    private final Plugin plugin;
    private final List<Entity> all = new ArrayList<>();
    private final List<Temporary> temporary = new ArrayList<>();

    private static final class Temporary {

        private final Entity entity;
        private int ticksLeft;

        private Temporary(Entity entity, int ticksLeft) {
            this.entity = entity;
            this.ticksLeft = ticksLeft;
        }
    }

    StageEntities(@NotNull Plugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    @NotNull
    <T extends Entity> T keep(@NotNull T entity) {
        Objects.requireNonNull(entity, "entity");
        entity.setPersistent(false);
        all.add(entity);
        return entity;
    }

    @NotNull
    <T extends Entity> T keepFor(@NotNull T entity, int ticks) {
        keep(entity);
        temporary.add(new Temporary(entity, ticks));
        return entity;
    }

    /** Выполняет {@code action} через {@code ticks}, если сущность ещё в мире. */
    void later(@NotNull Entity entity, long ticks, @NotNull Runnable action) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(action, "action");
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (entity.isValid()) action.run();
        }, ticks);
    }

    /** Каждый тик: убирает временные сущности, чьё время вышло. */
    void tick() {
        Iterator<Temporary> it = temporary.iterator();
        while (it.hasNext()) {
            Temporary next = it.next();
            if (--next.ticksLeft > 0) continue;

            next.entity.remove();
            all.remove(next.entity);
            it.remove();
        }
    }

    void removeAll() {
        all.forEach(Entity::remove);
        all.clear();
        temporary.clear();
    }
}
