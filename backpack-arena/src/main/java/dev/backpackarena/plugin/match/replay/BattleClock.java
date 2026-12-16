package dev.backpackarena.plugin.match.replay;

import dev.backpackarena.core.combat.BattleSpeed;
import dev.backpackarena.plugin.gui.Palette;
import java.util.Locale;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;

/**
 * Шкала времени боя «рассвет → день → сумерки → ночь · усталость». Последняя фаза совпадает с началом
 * усталости (combat.yml: fatigue-start); у игроков меняется время суток.
 */
final class BattleClock {

    private static final int SECONDS_PER_MINUTE = 60;
    private static final double MIN_PHASE_SECONDS = 1;

    enum Phase {
        DAWN("РАССВЕТ", BossBar.Color.PINK, 23000),
        DAY("ДЕНЬ", BossBar.Color.YELLOW, 6000),
        DUSK("СУМЕРКИ", BossBar.Color.PURPLE, 12500),
        NIGHT("НОЧЬ · УСТАЛОСТЬ", BossBar.Color.BLUE, 18000);

        private final String label;
        private final BossBar.Color color;
        private final long worldTime;

        Phase(String label, BossBar.Color color, long worldTime) {
            this.label = label;
            this.color = color;
            this.worldTime = worldTime;
        }

        BossBar.Color color() {
            return color;
        }

        long worldTime() {
            return worldTime;
        }
    }

    /** Показание шкалы: фаза, заполнение, подпись; {@code phaseChanged} — пора сменить время суток. */
    record Reading(@NotNull Phase phase, float progress, @NotNull Component title, boolean phaseChanged) {
    }

    private final double phaseLength;
    private Phase shown;

    BattleClock(double fatigueStart) {
        this.phaseLength = Math.max(MIN_PHASE_SECONDS, fatigueStart / (Phase.values().length - 1));
    }

    @NotNull
    Reading read(double time, double multiplier) {
        Phase[] phases = Phase.values();
        Phase current = phases[Math.min(phases.length - 1, (int) (time / phaseLength))];
        float progress = (float) Math.min(1, time / (phaseLength * phases.length));
        Component title = Component.text(current.label + "  ", Palette.GOLD)
                .append(Component.text(clockText(time), Palette.TEXT))
                .append(Component.text("   ⏩ " + BattleSpeed.label(multiplier),
                        multiplier > 1 ? Palette.CYAN : Palette.MUTED));

        boolean changed = current != shown;
        shown = current;
        return new Reading(current, progress, title, changed);
    }

    /** «0:07.5». */
    private static String clockText(double time) {
        return String.format(Locale.ROOT, "%d:%04.1f", (int) time / SECONDS_PER_MINUTE, time % SECONDS_PER_MINUTE);
    }
}
