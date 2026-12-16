package dev.backpackarena.plugin.match.replay;

import dev.backpackarena.core.combat.BattleSpeed;
import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatResult;
import dev.backpackarena.plugin.gui.Palette;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * Что видит каждый зритель боя: шкала времени, отсчёт и «БОЙ!», итог. Без личного экрана — ещё
 * босс-бары здоровья, action bar, звуки и частицы у игрока (на личном экране всё это показывает сцена).
 */
final class ReplayViewers {

    private static final Title.Times COUNT_TIMES = Title.Times.times(Duration.ZERO, Duration.ofMillis(900),
            Duration.ofMillis(100));
    private static final Title.Times FIGHT_TIMES = Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(900),
            Duration.ofMillis(300));
    private static final float COUNT_VOLUME = 0.8f;
    /** К «1» щелчок отсчёта выше тоном. */
    private static final float COUNT_TOP_PITCH = 1.6f;
    private static final float COUNT_PITCH_STEP = 0.2f;
    private static final double EFFECT_HEIGHT = 1;

    private record Bars(BattleReplayer.Viewer viewer, BossBar self, BossBar enemy, BossBar clock) {
    }

    private final CombatResult result;
    private final List<Bars> bars = new ArrayList<>();

    ReplayViewers(@NotNull CombatResult result, @NotNull List<BattleReplayer.Viewer> viewers) {
        this.result = Objects.requireNonNull(result, "result");
        for (BattleReplayer.Viewer viewer : viewers) {
            bars.add(new Bars(viewer,
                    BossBar.bossBar(Component.empty(), 1f, BossBar.Color.GREEN, BossBar.Overlay.NOTCHED_10),
                    BossBar.bossBar(Component.empty(), 1f, BossBar.Color.RED, BossBar.Overlay.NOTCHED_10),
                    BossBar.bossBar(Component.empty(), 0f, BattleClock.Phase.DAWN.color(), BossBar.Overlay.NOTCHED_20)));
        }
    }

    /** Отсчёт перед боем: крупная цифра и щелчок. */
    void countdown(int number) {
        for (Bars bar : bars) {
            Player player = Bukkit.getPlayer(bar.viewer().uuid());
            if (player == null) continue;

            Component digit = Component.text(String.valueOf(number), number == 1 ? Palette.RED : Palette.GOLD);
            Component subtitle = Component.text("Бой начнётся через " + number + " · " + versus(bar), Palette.SOFT);
            player.showTitle(Title.title(digit, subtitle, COUNT_TIMES));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, COUNT_VOLUME,
                    COUNT_TOP_PITCH - COUNT_PITCH_STEP * number);
        }
    }

    /** Полосы здоровья полные, шкала времени показана. */
    void showBars() {
        for (Bars bar : bars) {
            Player player = Bukkit.getPlayer(bar.viewer().uuid());
            if (player == null) continue;

            updateHealth(bar, result.maxHp()[0], result.maxHp()[1], 0, 0);
            player.showBossBar(bar.clock());
            if (bar.viewer().hud()) continue;

            player.showBossBar(bar.self());
            player.showBossBar(bar.enemy());
        }
    }

    /** «БОЙ!», рог и, на личном экране, подсказка про скорость. */
    void announceFight(double multiplier) {
        for (Bars bar : bars) {
            Player player = Bukkit.getPlayer(bar.viewer().uuid());
            if (player == null) continue;

            if (!bar.viewer().hud()) player.playSound(player.getLocation(), Sound.EVENT_RAID_HORN, 0.6f, 1.2f);
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 2f);
            player.showTitle(Title.title(Component.text("БОЙ!", Palette.GOLD),
                    Component.text(versus(bar), Palette.SOFT), FIGHT_TIMES));
            if (bar.viewer().hud()) {
                player.sendActionBar(Component.text("⏩ Скорость боя " + BattleSpeed.label(multiplier)
                        + " · Shift — быстрее (до ×3)", Palette.SOFT));
            }
        }
    }

    void clock(@NotNull BattleClock.Reading reading) {
        for (Bars bar : bars) {
            bar.clock().name(reading.title());
            bar.clock().progress(reading.progress());
            bar.clock().color(reading.phase().color());
            if (!reading.phaseChanged()) continue;

            Player player = Bukkit.getPlayer(bar.viewer().uuid());
            if (player != null) player.setPlayerTime(reading.phase().worldTime(), false);
        }
    }

    void event(@NotNull CombatEvent event) {
        for (Bars bar : bars) {
            updateHealth(bar, event.hp0(), event.hp1(), event.armor0(), event.armor1());
            Player player = Bukkit.getPlayer(bar.viewer().uuid());
            if (player == null) continue;

            if (event.type() == CombatEvent.Type.END) {
                showOutcome(player, bar.viewer().side());
                continue;
            }
            // экран боя показывает всё сам; тихие события уже в строке удара, снимки — только полосы
            if (bar.viewer().hud() || event.quiet() || event.side() < 0) continue;

            boolean mine = event.side() == bar.viewer().side();
            TextColor color = mine ? Palette.LIME : Palette.RED;
            player.sendActionBar(Component.text((mine ? "Вы: " : "Враг: ") + event.text(), color));
            playEffects(player, event, mine);
        }
    }

    /** Конец показа: полосы убраны, время суток — снова своё. */
    void hide() {
        for (Bars bar : bars) {
            Player player = Bukkit.getPlayer(bar.viewer().uuid());
            if (player == null) continue;

            player.hideBossBar(bar.self());
            player.hideBossBar(bar.enemy());
            player.hideBossBar(bar.clock());
            player.resetPlayerTime();
        }
    }

    private void showOutcome(Player player, int side) {
        boolean draw = result.isDraw();
        boolean won = !draw && result.winner() == side;
        Component title = draw ? Component.text("НИЧЬЯ", Palette.GOLD)
                : won ? Component.text("ПОБЕДА!", Palette.GREEN)
                : Component.text("ПОРАЖЕНИЕ", Palette.RED);
        player.showTitle(Title.title(title,
                Component.text(String.format(Locale.ROOT, "%.1f с", result.duration()), Palette.SOFT)));
        player.playSound(player.getLocation(), won ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_WITHER_HURT,
                0.7f, 1f);
    }

    private static void playEffects(Player player, CombatEvent event, boolean mine) {
        Location at = player.getLocation().add(0, EFFECT_HEIGHT, 0);
        switch (event.type()) {
            case HIT -> player.playSound(at, mine ? Sound.ENTITY_PLAYER_ATTACK_STRONG : Sound.ENTITY_PLAYER_HURT, 0.5f, 1f);
            case CRIT -> {
                player.playSound(at, Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.7f, 1f);
                player.spawnParticle(Particle.CRIT, at, 12, 0.4, 0.4, 0.4, 0.1);
            }
            case BLOCK -> player.playSound(at, Sound.ITEM_SHIELD_BLOCK, 0.6f, 1f);
            case ABILITY -> {
                player.playSound(at, Sound.BLOCK_BEACON_ACTIVATE, 0.5f, 1.6f);
                player.spawnParticle(Particle.ENCHANT, at, 30, 0.5, 0.6, 0.5, 0.5);
            }
            case DOT -> {
                if ("Ожог".equals(event.source())) player.spawnParticle(Particle.FLAME, at, 6, 0.3, 0.4, 0.3, 0.01);
            }
            case HEAL -> player.spawnParticle(Particle.HEART, at.add(0, 0.8, 0), 2, 0.3, 0.2, 0.3, 0);
            default -> {
            }
        }
    }

    private void updateHealth(Bars bar, double hp0, double hp1, double armor0, double armor1) {
        int me = bar.viewer().side();
        int enemy = 1 - me;
        double[] hp = {hp0, hp1};
        double[] armor = {armor0, armor1};
        bar.self().name(healthLabel("Вы · " + result.names()[me], hp[me], result.maxHp()[me], armor[me], Palette.LIME));
        bar.self().progress(fraction(hp[me], result.maxHp()[me]));
        bar.enemy().name(healthLabel(result.names()[enemy], hp[enemy], result.maxHp()[enemy], armor[enemy], Palette.RED));
        bar.enemy().progress(fraction(hp[enemy], result.maxHp()[enemy]));
    }

    /** «Бастион vs Эльма» — своя сторона первой. */
    private String versus(Bars bar) {
        int me = bar.viewer().side();
        return result.names()[me] + " vs " + result.names()[1 - me];
    }

    private static Component healthLabel(String name, double hp, double max, double armor, TextColor color) {
        Component label = Component.text(name + "  ", color)
                .append(Component.text(String.format(Locale.ROOT, "❤ %.0f/%.0f", Math.max(0, hp), max), Palette.HP));
        if (armor <= 0) return label;

        return label.append(Component.text(String.format(Locale.ROOT, "  ⛨ %.0f", armor), Palette.ARMOR));
    }

    private static float fraction(double hp, double max) {
        return (float) Math.max(0, Math.min(1, hp / max));
    }
}
