package dev.backpackarena.plugin.match.replay;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatResult;
import dev.backpackarena.plugin.match.stage.MatchStage;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.jetbrains.annotations.NotNull;

/**
 * Проигрывает заранее рассчитанный бой (экран «4 · Бой»). Клиент ничего не решает — он смотрит журнал
 * сервера: что видит каждый зритель, решает {@link ReplayViewers}, шкалу времени — {@link BattleClock},
 * героев и личный экран — сцены матча ({@link MatchStage}). В чат бой не пишется.
 * <p>
 * Порядок: отсчёт «3, 2, 1» — ещё до переноса на поле боя (игрок в будке), затем перенос
 * ({@code enterField}), «БОЙ!» и сам бой. Скорость показа меняется на лету ({@link #setMultiplier}).
 */
public final class BattleReplayer extends BukkitRunnable {

    private static final String COUNTDOWN_KEY = "battle-countdown";
    private static final int DEFAULT_COUNTDOWN = 3;
    private static final int MAX_COUNTDOWN = 10;
    private static final long TICKS_PER_SECOND = 20L;
    private static final double SECONDS_PER_TICK = 1.0 / TICKS_PER_SECOND;
    private static final double MIN_SPEED = 0.1;
    private static final long MIN_START_DELAY = 1L;
    /** Пауза после переноса на поле боя: клиент успевает показать арену до первых ударов. */
    private static final long FIELD_PAUSE_TICKS = 10L;
    private static final int END_PAUSE_TICKS = 40;
    private static final int NOT_ENDED = -1;

    /** @param hud игрок смотрит бой на личном экране: полосы здоровья и журнал — на сцене */
    public record Viewer(@NotNull UUID uuid, int side, boolean hud) {
        public Viewer {
            Objects.requireNonNull(uuid, "uuid");
        }
    }

    private final CombatResult result;
    private final List<MatchStage> stages;
    private final ReplayViewers viewers;
    private final BattleClock clock;
    private final Runnable onFinish;
    private final double baseSpeed;
    private double multiplier = 1;
    private double time;
    private int index;
    private int endTicks = NOT_ENDED;
    private boolean finished;
    /** Таймер боя запущен (до конца отсчёта его ещё нет — отменять нечего). */
    private boolean scheduled;

    public BattleReplayer(@NotNull CombatResult result, @NotNull List<Viewer> viewers, double speed,
                          double fatigueStart, @NotNull List<MatchStage> stages, @NotNull Runnable onFinish) {
        this.result = Objects.requireNonNull(result, "result");
        this.viewers = new ReplayViewers(result, Objects.requireNonNull(viewers, "viewers"));
        this.stages = List.copyOf(Objects.requireNonNull(stages, "stages"));
        this.onFinish = Objects.requireNonNull(onFinish, "onFinish");
        this.clock = new BattleClock(fatigueStart);
        this.baseSpeed = Math.max(MIN_SPEED, speed);
    }

    /** Множитель скорости показа (×1 … ×3); можно менять во время боя. */
    public void setMultiplier(double multiplier) {
        this.multiplier = Math.max(MIN_SPEED, multiplier);
        updateClock();
    }

    public double multiplier() {
        return multiplier;
    }

    /**
     * Запускает показ: сначала отсчёт (config.yml: battle-countdown, секунд; 0 — без отсчёта), пока
     * игроки ещё в будке; затем {@code enterField} переносит их на поле боя, «БОЙ!» и сам бой.
     * {@code delayTicks} — пауза перед боем, если отсчёт выключен.
     */
    public void start(@NotNull Plugin plugin, long delayTicks, @NotNull Runnable enterField) {
        Objects.requireNonNull(plugin, "plugin");
        Objects.requireNonNull(enterField, "enterField");
        stages.forEach(stage -> stage.prepareHud(result.maxHp()[0], result.maxHp()[1]));
        int countdown = Math.max(0, Math.min(MAX_COUNTDOWN,
                plugin.getConfig().getInt(COUNTDOWN_KEY, DEFAULT_COUNTDOWN)));
        if (countdown == 0) {
            begin(plugin, enterField, Math.max(MIN_START_DELAY, delayTicks));
            return;
        }

        viewers.countdown(countdown);
        for (int second = 1; second < countdown; second++) {
            int number = countdown - second;
            later(plugin, second, () -> viewers.countdown(number));
        }
        later(plugin, countdown, () -> begin(plugin, enterField, FIELD_PAUSE_TICKS));
    }

    /** Прерывает показ (выход игрока, остановка сервера). Колбэк не вызывается. */
    public void abort() {
        finish(false);
    }

    @Override
    public void run() {
        stages.forEach(MatchStage::tick);
        if (endTicks != NOT_ENDED) {
            if (++endTicks >= END_PAUSE_TICKS) finish(true);
            return;
        }

        time = Math.min(result.duration(), time + SECONDS_PER_TICK * (baseSpeed * multiplier));
        List<CombatEvent> events = result.events();
        while (index < events.size() && events.get(index).time() <= time) {
            show(events.get(index++));
        }
        updateClock();
        if (index >= events.size()) endTicks = 0;
    }

    /** Через {@code seconds} секунд — если показ ещё не прерван. */
    private void later(Plugin plugin, int seconds, Runnable task) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!finished) task.run();
        }, seconds * TICKS_PER_SECOND);
    }

    /** Перенос на поле, полосы здоровья и шкала времени, «БОЙ!» — и таймер боя. */
    private void begin(Plugin plugin, Runnable enterField, long pauseTicks) {
        enterField.run();
        viewers.showBars();
        for (MatchStage stage : stages) {
            stage.battleStart(result.maxHp()[0], result.maxHp()[1]);
        }
        updateClock();
        viewers.announceFight(multiplier);
        scheduled = true;
        runTaskTimer(plugin, pauseTicks, 1L);
    }

    private void show(CombatEvent event) {
        for (MatchStage stage : stages) {
            stage.event(event);
        }
        viewers.event(event);
    }

    private void updateClock() {
        viewers.clock(clock.read(time, multiplier));
    }

    private void finish(boolean callback) {
        if (finished) return;

        finished = true;
        if (scheduled) cancelQuietly();
        stages.forEach(MatchStage::afterBattle);
        viewers.hide();
        if (callback) onFinish.run();
    }

    private void cancelQuietly() {
        try {
            cancel();
        } catch (IllegalStateException alreadyStopped) {
            // задача уже остановлена
        }
    }
}
