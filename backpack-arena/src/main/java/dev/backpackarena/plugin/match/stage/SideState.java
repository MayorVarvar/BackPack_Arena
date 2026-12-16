package dev.backpackarena.plugin.match.stage;

import dev.backpackarena.core.model.HeroDef;
import java.util.Objects;
import java.util.Optional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Что сцена знает о стороне боя: имя, герой, статус между боями и запас здоровья. */
final class SideState {

    private static final String BOT_PREFIX = "Бот";
    private static final double MIN_MAX_HP = 1;

    private String name = "";
    @Nullable
    private HeroDef hero;
    private String status = "";
    private double maxHp = MIN_MAX_HP;

    void setHero(@NotNull String name, @NotNull HeroDef hero, double hp) {
        this.name = Objects.requireNonNull(name, "name");
        this.hero = Objects.requireNonNull(hero, "hero");
        setMaxHp(hp);
    }

    void setMaxHp(double hp) {
        maxHp = Math.max(MIN_MAX_HP, hp);
    }

    void setStatus(@NotNull String status) {
        this.status = Objects.requireNonNull(status, "status");
    }

    @NotNull
    String name() {
        return name;
    }

    @NotNull
    Optional<HeroDef> hero() {
        return Optional.ofNullable(hero);
    }

    @NotNull
    String status() {
        return status;
    }

    double maxHp() {
        return maxHp;
    }

    boolean isBot() {
        return name.startsWith(BOT_PREFIX);
    }
}
