package dev.backpackarena.plugin.match;

import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.match.stage.MatchStage;
import dev.backpackarena.plugin.scene.SceneService;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

/**
 * Сцены матча. Экраны боя: у каждого игрока своя арена, его герой слева. Без них — общая сцена в
 * мире между точками арены (или перед первым игроком), её видят все рядом.
 */
final class MatchStages {

    private static final String STAGE_ENABLED_KEY = "battle-stage";
    private static final String YAW_OFFSET_KEY = "stage-yaw-offset";
    private static final String SPAWN_KEY_PREFIX = "arena.spawn-";
    private static final String FIRST_SIDE = "a";
    private static final String SECOND_SIDE = "b";
    private static final String MAX_HP_BONUS = "max-hp";
    private static final String PREPARING_STATUS = "готовится к раунду…";
    private static final double MIN_SPAWN_DISTANCE_SQUARED = 4;
    private static final double VIEW_DISTANCE = 6;
    private static final int HERO_SLOTS = 2;
    private static final int BOT_SLOT = 1;

    private final BackpackArenaPlugin plugin;

    MatchStages(@NotNull BackpackArenaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    /** Точка арены для стороны матча; на экранах боя игроки и так переносятся на свою арену. */
    @NotNull
    Optional<Location> spawn(boolean firstSide) {
        if (plugin.scenes().enabled()) return Optional.empty();

        return arenaSpawn(firstSide ? FIRST_SIDE : SECOND_SIDE);
    }

    /** @param arenas стиль арены каждого игрока по порядку */
    void create(@NotNull Match match, @NotNull List<String> arenas) {
        Objects.requireNonNull(match, "match");
        Objects.requireNonNull(arenas, "arenas");

        if (plugin.scenes().enabled()) {
            openScenes(match, arenas);
        } else if (plugin.getConfig().getBoolean(STAGE_ENABLED_KEY, true)) {
            sharedStage(match).ifPresent(match::setStage);
        }
        if (!match.stages().isEmpty()) showHeroes(match);
    }

    /** Бот следующего боя тренировки — на всех сценах справа. */
    void showBot(@NotNull Match match) {
        List<MatchStage> stages = match.stages();
        if (stages.isEmpty()) return;

        RunState bot = TrainingBots.forRound(match.players().get(0).run(), match.seed());
        double maxHp = bot.hero().maxHp() + bot.heroBonus(MAX_HP_BONUS);
        for (MatchStage stage : stages) {
            stage.setHero(BOT_SLOT, bot.ownerName(), bot.hero(), maxHp);
        }
    }

    private void openScenes(Match match, List<String> arenas) {
        SceneService scenes = plugin.scenes();
        for (int i = 0; i < match.players().size(); i++) {
            PlayerSession session = match.players().get(i);
            Player player = session.player();
            if (player == null) continue;

            String arena = arenas.get(Math.min(i, arenas.size() - 1));
            session.setScene(scenes.open(player, i, arena, plugin.content()));
        }
    }

    private Optional<MatchStage> sharedStage(Match match) {
        float yaw = (float) plugin.getConfig().getDouble(YAW_OFFSET_KEY, 0);
        Optional<Location> a = arenaSpawn(FIRST_SIDE);
        Optional<Location> b = arenaSpawn(SECOND_SIDE);
        if (a.isPresent() && b.isPresent() && farApart(a.get(), b.get())) {
            return Optional.of(betweenSpawns(a.get(), b.get(), yaw));
        }

        Player first = match.players().get(0).player();
        if (first == null) return Optional.empty();

        return Optional.of(MatchStage.inFrontOf(plugin, first.getLocation(), plugin.content(), yaw));
    }

    private MatchStage betweenSpawns(Location a, Location b, float yaw) {
        Location center = a.clone().add(b).multiply(0.5);
        Vector ab = b.toVector().subtract(a.toVector()).setY(0);
        Vector side = new Vector(-ab.getZ(), 0, ab.getX()).normalize().multiply(VIEW_DISTANCE);

        Location view = center.clone().add(side);
        view.setDirection(center.toVector().subtract(view.toVector()));
        return new MatchStage(plugin, center, view, plugin.content(), yaw);
    }

    private void showHeroes(Match match) {
        for (int i = 0; i < match.players().size() && i < HERO_SLOTS; i++) {
            RunState run = match.players().get(i).run();
            double maxHp = run.hero().maxHp() + run.heroBonus(MAX_HP_BONUS);
            for (MatchStage stage : match.stages()) {
                stage.setHero(i, match.players().get(i).name(), run.hero(), maxHp);
                stage.setStatus(i, PREPARING_STATUS);
            }
        }
        if (match.mode() == Match.Mode.TRAINING) showBot(match);
    }

    private Optional<Location> arenaSpawn(String side) {
        return Optional.ofNullable(plugin.getConfig().getLocation(SPAWN_KEY_PREFIX + side));
    }

    private static boolean farApart(Location a, Location b) {
        return a.getWorld() == b.getWorld() && a.distanceSquared(b) > MIN_SPAWN_DISTANCE_SQUARED;
    }
}
