package dev.backpackarena.plugin.match;

import dev.backpackarena.core.bot.BotFactory;
import dev.backpackarena.core.run.RunState;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** Бот тренировки: тот же, что показан в магазине («Соперник»), и тот, с кем пройдёт бой. */
public final class TrainingBots {

    private static final long SEED_SALT = 0x5DEECE66DL;

    private TrainingBots() {
    }

    /** Бот на раунд игрока: закрытые для игрока предметы (по арене) он тоже не покупает. */
    @NotNull
    public static RunState forRound(@NotNull RunState run, long seed) {
        Objects.requireNonNull(run, "run");
        RunState bot = BotFactory.create(run.content(), run.round(), seed ^ SEED_SALT, run.loadout().locked());
        run.decisions().prepareOpponent(bot);
        return bot;
    }
}
