package dev.backpackarena.plugin.match;

import dev.backpackarena.core.combat.BattleSpeed;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.gui.Msg;
import dev.backpackarena.plugin.gui.Palette;
import dev.backpackarena.plugin.gui.ShopMenu;
import dev.backpackarena.plugin.match.replay.BattleReplayer;
import dev.backpackarena.plugin.session.PlayerSession;
import dev.backpackarena.plugin.session.SessionManager;
import dev.backpackarena.plugin.storage.PlayerProfile;
import dev.backpackarena.plugin.tutorial.TutorialService;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Скорость показа боя: выбор игрока хранится в профиле, дуэль идёт на меньшей из двух. */
public final class BattleSpeedService {

    private static final String STEPS_KEY = "battle-speeds";
    private static final String SPEED_COMMAND = "/ba speed ";
    private static final double DEFAULT_SPEED = 1.0;
    private static final double SAME_STEP = 1e-9;
    private static final float CLICK_VOLUME = 0.6f;
    private static final float CLICK_BASE_PITCH = 0.8f;
    private static final float CLICK_PITCH_PER_SPEED = 0.3f;

    private final BackpackArenaPlugin plugin;
    private final SessionManager sessions;
    private final MatchRegistry registry;

    BattleSpeedService(
            @NotNull BackpackArenaPlugin plugin, @NotNull SessionManager sessions, @NotNull MatchRegistry registry) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    /** Ступени из config.yml; без настройки — ×1 … ×3. */
    @NotNull
    public List<Double> steps() {
        return BattleSpeed.steps(plugin.getConfig().getList(STEPS_KEY));
    }

    /** Скорость, выбранная игроком (профиль онлайн-игрока уже в кэше). */
    public double chosenBy(@NotNull UUID player) {
        PlayerProfile profile = plugin.database().cached(Objects.requireNonNull(player, "player"));
        double chosen = profile == null ? DEFAULT_SPEED : profile.vault().getBattleSpeed();
        return BattleSpeed.nearest(chosen, steps());
    }

    /** Скорость общего боя матча: меньшая из выбранных. */
    public double sharedBy(@NotNull Match match) {
        List<Double> chosen = match.players().stream().map(s -> chosenBy(s.uuid())).toList();
        return BattleSpeed.shared(chosen);
    }

    /**
     * Меняет скорость игрока на {@code target} или, если он null, на следующую ступень по кругу. Идущий
     * бой ускоряется сразу.
     */
    public void change(@NotNull Player player, @Nullable Double target) {
        Objects.requireNonNull(player, "player");
        List<Double> steps = steps();
        double current = chosenBy(player.getUniqueId());
        double chosen = target == null ? BattleSpeed.next(current, steps) : BattleSpeed.nearest(target, steps);

        plugin.database().loadProfile(player.getUniqueId(), player.getName(), profile -> {
            profile.vault().setBattleSpeed(chosen);
            plugin.database().saveProfile(profile);

            PlayerSession session = sessions.get(player);
            double applied = applyToReplay(session, player, chosen).orElse(chosen);

            announce(player, chosen, applied);
            plugin.tutorial().on(player, TutorialService.Trigger.SPEED_CHANGED);
            refreshShop(player, session);
        });
    }

    /** Строка в чате с кнопками ступеней: клик — /ba speed N (работает и на камере экрана боя). */
    @NotNull
    public Component buttons(double current) {
        Component line = Component.text("⏩ Скорость боя: ", Palette.SOFT);
        for (double step : steps()) {
            line = line.append(button(step, Math.abs(step - current) < SAME_STEP)).append(Component.text(" "));
        }
        return line.append(Component.text("· Shift в бою — быстрее", Palette.MUTED));
    }

    private Optional<Double> applyToReplay(@Nullable PlayerSession session, Player player, double chosen) {
        if (session == null) return Optional.empty();

        Optional<BattleReplayer> replay = registry.replay(session.match());
        if (replay.isEmpty()) return Optional.empty();

        double applied = sharedBy(session.match());
        replay.get().setMultiplier(applied);
        if (applied < chosen) askOpponentToSpeedUp(session, player, chosen);
        return Optional.of(applied);
    }

    private void askOpponentToSpeedUp(PlayerSession session, Player player, double chosen) {
        Player other = session.match().opponentOf(session).map(PlayerSession::player).orElse(null);
        if (other == null) return;

        Msg.bar(other, player.getName() + " хочет скорость " + BattleSpeed.label(chosen)
                + " — Shift, чтобы ускорить бой", Palette.CYAN);
    }

    private static void announce(Player player, double chosen, double applied) {
        float pitch = (float) (CLICK_BASE_PITCH + chosen * CLICK_PITCH_PER_SPEED);
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, CLICK_VOLUME, pitch);

        String slower = applied < chosen
                ? " (бой идёт на " + BattleSpeed.label(applied) + ": соперник выбрал меньше)"
                : "";
        Msg.bar(player, "⏩ Скорость боя " + BattleSpeed.label(chosen) + slower, Palette.CYAN);
    }

    private static void refreshShop(Player player, @Nullable PlayerSession session) {
        if (session == null || session.inBattle()) return;

        if (player.getOpenInventory().getTopInventory().getHolder() instanceof ShopMenu menu) {
            menu.render();
        }
    }

    private static Component button(double step, boolean selected) {
        String label = BattleSpeed.label(step);
        return Component.text("[" + label + "]", selected ? Palette.GOLD : Palette.MUTED)
                .decoration(TextDecoration.BOLD, selected)
                .clickEvent(ClickEvent.runCommand(SPEED_COMMAND + step))
                .hoverEvent(HoverEvent.showText(Component.text("Бой в " + label + " быстрее", Palette.TEXT)));
    }
}
