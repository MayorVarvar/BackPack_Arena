package dev.backpackarena.plugin.match;

import dev.backpackarena.plugin.match.stage.MatchStage;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Матч: тренировка (1 игрок против бота) или дуэль (2 игрока). Сторона игрока — его номер в матче. */
public final class Match {

    public enum Mode {
        TRAINING("Тренировка"),
        DUEL("Рейтинговая"),
        UNRANKED("Нерейтинговая");

        private final String displayName;

        Mode(String displayName) {
            this.displayName = displayName;
        }

        @NotNull
        public String displayName() {
            return displayName;
        }
    }

    private final MatchId id = MatchId.random();
    private final Mode mode;
    private final List<PlayerSession> players = new ArrayList<>();
    private MatchStage stage;
    private long seed = nextSeed();
    private boolean ended;

    public Match(@NotNull Mode mode) {
        this.mode = Objects.requireNonNull(mode, "mode");
    }

    @NotNull
    public MatchId id() {
        return id;
    }

    @NotNull
    public Mode mode() {
        return mode;
    }

    @NotNull
    public List<PlayerSession> players() {
        return Collections.unmodifiableList(players);
    }

    void addPlayer(@NotNull PlayerSession session) {
        players.add(Objects.requireNonNull(session, "session"));
    }

    public boolean allReady() {
        return players.stream().allMatch(PlayerSession::ready);
    }

    /** Соперник игрока; в тренировке его нет — там бот. */
    @NotNull
    public Optional<PlayerSession> opponentOf(@NotNull PlayerSession session) {
        Objects.requireNonNull(session, "session");
        return players.stream().filter(player -> player != session).findFirst();
    }

    /** Все сцены матча: общая в мире и личные экраны боя игроков. */
    @NotNull
    public List<MatchStage> stages() {
        List<MatchStage> stages = new ArrayList<>();
        if (stage != null) stages.add(stage);
        for (PlayerSession player : players) {
            if (player.scene() != null) stages.add(player.scene().stage());
        }
        return stages;
    }

    /** Общая сцена матча в мире; её нет, если она выключена (battle-stage: false) или у игроков экраны боя. */
    @NotNull
    public Optional<MatchStage> stage() {
        return Optional.ofNullable(stage);
    }

    void setStage(@Nullable MatchStage stage) {
        this.stage = stage;
    }

    /** Сид следующего боя (и бота тренировки). */
    public long seed() {
        return seed;
    }

    public void rollSeed() {
        seed = nextSeed();
    }

    public boolean ended() {
        return ended;
    }

    public void setEnded() {
        this.ended = true;
    }

    private static long nextSeed() {
        return ThreadLocalRandom.current().nextLong();
    }
}
