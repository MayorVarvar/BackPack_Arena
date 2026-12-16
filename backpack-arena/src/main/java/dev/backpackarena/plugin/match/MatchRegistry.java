package dev.backpackarena.plugin.match;

import dev.backpackarena.plugin.match.journal.CombatJournal;
import dev.backpackarena.plugin.match.replay.BattleReplayer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jetbrains.annotations.NotNull;

/** Состояние матчей сервера: идущие матчи, показы боёв и последний бой каждого игрока. */
public final class MatchRegistry {

    private final List<Match> active = new ArrayList<>();
    private final Map<Match, BattleReplayer> replays = new HashMap<>();
    private final Map<UUID, CombatJournal.Fight> lastFights = new HashMap<>();

    public void add(@NotNull Match match) {
        active.add(Objects.requireNonNull(match, "match"));
    }

    public void remove(@NotNull Match match) {
        active.remove(Objects.requireNonNull(match, "match"));
    }

    /** Снимок списка: его можно обходить, завершая матчи. */
    @NotNull
    public List<Match> active() {
        return List.copyOf(active);
    }

    /** Идущие матчи со сценой — для «Смотреть бои». */
    @NotNull
    public List<Match> watchable() {
        return active.stream().filter(m -> !m.ended() && !m.stages().isEmpty()).toList();
    }

    public void startReplay(@NotNull Match match, @NotNull BattleReplayer replayer) {
        replays.put(Objects.requireNonNull(match, "match"), Objects.requireNonNull(replayer, "replayer"));
    }

    @NotNull
    public Optional<BattleReplayer> replay(@NotNull Match match) {
        return Optional.ofNullable(replays.get(Objects.requireNonNull(match, "match")));
    }

    @NotNull
    public Optional<BattleReplayer> finishReplay(@NotNull Match match) {
        return Optional.ofNullable(replays.remove(Objects.requireNonNull(match, "match")));
    }

    public void recordFight(@NotNull UUID player, @NotNull CombatJournal.Fight fight) {
        lastFights.put(Objects.requireNonNull(player, "player"), Objects.requireNonNull(fight, "fight"));
    }

    @NotNull
    public Optional<CombatJournal.Fight> lastFight(@NotNull UUID player) {
        return Optional.ofNullable(lastFights.get(Objects.requireNonNull(player, "player")));
    }

    public void forget(@NotNull UUID player) {
        lastFights.remove(Objects.requireNonNull(player, "player"));
    }

    /** Остановка сервера: все показы прерываются, матчи забываются. */
    public void abortAll() {
        replays.values().forEach(BattleReplayer::abort);
        replays.clear();
        active.clear();
    }
}
