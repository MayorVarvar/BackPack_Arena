package dev.backpackarena.plugin.match.stage;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.FighterState;
import dev.backpackarena.core.model.HeroDef;
import com.google.gson.Gson;
import dev.backpackarena.core.combat.CombatText;
import dev.backpackarena.plugin.match.journal.CombatLog;
import dev.backpackarena.results.BattleHudState;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Личный экран боя: камера, на которую переключается игрок, и панели перед ней, как интерфейс. У
 * каждой стороны — имя, полоса здоровья со следом урона, состояние бойца и журнал её действий.
 *
 * <p>Панели стоят на расстоянии {@link #DEPTH} от камеры; координаты — доли половины экрана при FOV
 * 70 и 16:9 (x вправо, y вверх, у текста точка привязки — низ строки). При другом FOV панели чуть
 * ближе к центру или к краю.
 */
final class PersonalHud implements StageDisplay {

    private static final double DEPTH = 2.5;
    private static final double TAN_V = Math.tan(Math.toRadians(35));
    private static final double TAN_H = TAN_V * 16 / 9;
    private static final double PLATE_X = 0.63;
    private static final double NAME_Y = 0.835;
    private static final double BAR_Y = 0.765;
    /** Верх панели состояния: три строки под полосой здоровья. */
    private static final double STATE_TOP = 0.735;
    private static final int STATE_LINES = 3;
    private static final double LOG_GAP = 0.03;
    private static final float NAME_SCALE = 0.5f;
    private static final float LOG_SCALE = 0.4f;
    /** Высота строки шрифта (10 px) в блоках при масштабе 1. */
    private static final double LINE_HEIGHT = 10 * 0.025;
    private static final int LINE_WIDTH = 400;

    /** Полоса — строка из 25 пробелов (100 px) с цветным фоном; длину задаёт масштаб по x. */
    private static final String BAR_TEXT = " ".repeat(25);
    private static final float BAR_SX = 0.6f;
    private static final float BAR_SY = 0.42f;
    private static final double BAR_WIDTH = 101 * 0.025 * BAR_SX;
    private static final float MIN_BAR = 0.001f;
    private static final int FILL_TICKS = 2;
    /** След урона догоняет полосу медленно — видно, сколько сняли последние удары. */
    private static final int TRAIL_TICKS = 14;
    private static final float Z_TRAIL = 0.003f;
    private static final float Z_FILL = 0.006f;
    private static final float Z_TEXT = 0.01f;

    private static final Color HP_MINE = Color.fromARGB(255, 0x4C, 0xC9, 0x4A);
    private static final Color HP_ENEMY = Color.fromARGB(255, 0xE0, 0x38, 0x4F);
    private static final Color HP_TRAIL = Color.fromARGB(255, 0xFF, 0xE3, 0xA1);
    private static final Color BAR_BACK = Color.fromARGB(230, 18, 18, 22);
    private static final Color PANEL_BACK = Color.fromARGB(120, 10, 10, 14);
    private static final Color NO_BACK = Color.fromARGB(0, 0, 0, 0);
    private static final Display.Brightness FULL_BRIGHT = new Display.Brightness(15, 15);

    /** Наезд камеры перед боем: из-за спины зрителя к обычной точке. */
    private static final double INTRO_PULLBACK = 2.2;
    private static final double INTRO_RISE = 0.6;
    private static final int INTRO_GLIDE_TICKS = 28;
    /** Длительность перемещения доходит до клиента раньше самого перемещения. */
    private static final long INTRO_GLIDE_DELAY = 1L;
    private static final long INTRO_MOVE_DELAY = 3L;
    private static final long INTRO_END_DELAY = 40L;

    private record Plate(TextDisplay name, TextDisplay track, TextDisplay trail, TextDisplay fill, TextDisplay value, TextDisplay state,
                         TextDisplay log) {
        List<TextDisplay> labels() { return List.of(name, track, trail, fill, value, state, log); }
    }

    private static final Gson JSON = new Gson();
    private final Plugin plugin;
    private final Set<UUID> viewers = new HashSet<>();
    private final SideState[] sides = new SideState[2];
    private final double[] health = new double[2], armor = new double[2];
    private final FighterState[] fighters = new FighterState[2];
    private final BackpackActivity[] backpacks = {new BackpackActivity(), new BackpackActivity()};
    private BattleHudState previous;

    void setBackpack(int side, dev.backpackarena.core.grid.BackpackGrid grid) {
        backpacks[side].setGrid(grid);
    }

    void itemActivity(CombatEvent event) {
        backpacks[event.side()].record(event, ticks);
    }
    private boolean active;
    private int ticks;
    private final StageEntities entities;
    private final Location viewpoint;
    private final int viewerSide;
    private final ItemDisplay camera;
    private final Plate[] plates = new Plate[StageLayout.SIDES];
    private final List<ArrayDeque<CombatEvent>> logs = List.of(new ArrayDeque<>(), new ArrayDeque<>());

    PersonalHud(@NotNull Plugin plugin, @NotNull StageEntities entities, @NotNull Location viewpoint, int viewerSide) {
        this.plugin = plugin;
        this.entities = Objects.requireNonNull(entities, "entities");
        this.viewpoint = Objects.requireNonNull(viewpoint, "viewpoint").clone();
        this.viewerSide = viewerSide;
        this.camera = entities.keep(viewpoint.getWorld().spawn(viewpoint, ItemDisplay.class, display -> {
            display.setRotation(viewpoint.getYaw(), viewpoint.getPitch());
            display.setTeleportDuration(0);
        }));
        for (int side = 0; side < StageLayout.SIDES; side++) {
            plates[side] = spawnPlate(side);
            fighter(side, null);
            plates[side].log().text(HudText.log("", logs.get(side)));
        }
    }

    @Override
    public void heroChanged(int side, @NotNull SideState state) {
    }

    @Override
    public void health(int side, @NotNull SideState state, double hp, double armor) {
        sides[side] = state;
        health[side] = hp;
        this.armor[side] = armor;
        Optional<HeroDef> hero = state.hero();
        if (hero.isEmpty()) return;

        Plate plate = plates[side];
        plate.name().text(HudText.name(state, hero.get(), side == viewerSide));
        double fraction = Math.max(0, hp) / state.maxHp();
        setBar(plate.fill(), fraction, Z_FILL, FILL_TICKS);
        setBar(plate.trail(), fraction, Z_TRAIL, TRAIL_TICKS);
        plate.value().text(HudText.health(hp, state.maxHp(), armor));
    }

    @Override
    public void status(int side, @NotNull SideState state) {
        plates[side].log().text(HudText.log(state.status(), logs.get(side)));
    }

    @Override
    public void fighter(int side, @Nullable FighterState fighter) {
        fighters[side] = fighter;
        Component text = fighter == null ? HudText.idleState() : HudText.state(fighter);
        plates[side].state().text(text);
    }

    @Override
    public void log(int side, @NotNull SideState state, @NotNull CombatEvent event) {
        ArrayDeque<CombatEvent> lines = logs.get(side);
        lines.addFirst(event);
        while (lines.size() > HudText.LOG_LINES) {
            lines.removeLast();
        }
        status(side, state);
    }

    @Override
    public void battleStart(int side, @NotNull SideState state) {
        logs.get(side).clear();
        status(side, state);
        fighter(side, null);
        health(side, state, state.maxHp(), 0);
    }

    void observe(Player player, boolean watching) {
        if (!player.getListeningPluginChannels().contains(BattleHudState.CHANNEL)) return;
        if (watching) {
            viewers.add(player.getUniqueId());
            // Таблички остаются для зрителей без мода на той же камере.
            for (Plate plate : plates) {
                for (TextDisplay label : plate.labels()) player.hideEntity(plugin, label);
            }
            if (active) send(player, snapshot());
        } else if (viewers.remove(player.getUniqueId())) {
            send(player, null);
            for (Plate plate : plates) {
                for (TextDisplay label : plate.labels()) player.showEntity(plugin, label);
            }
        }
    }

    void startOverlay() {
        active = true;
        previous = null;
        ticks = 0;
        tickOverlay();
    }

    void stopOverlay() {
        if (!active) return;
        active = false;
        for (UUID id : viewers) send(Bukkit.getPlayer(id), null);
    }

    void tickOverlay() {
        if (!active || viewers.isEmpty() || ticks++ % 4 != 0) return;
        BattleHudState current = snapshot();
        if (current.equals(previous)) return;
        previous = current;
        for (UUID id : viewers) send(Bukkit.getPlayer(id), current);
    }

    private void send(@Nullable Player player, @Nullable BattleHudState state) {
        if (player == null || !player.isOnline() || !Bukkit.getMessenger().isOutgoingChannelRegistered(plugin, BattleHudState.CHANNEL)) return;
        byte[] bytes = state == null ? new byte[0] : JSON.toJson(state).getBytes(StandardCharsets.UTF_8);
        player.sendPluginMessage(plugin, BattleHudState.CHANNEL, bytes);
    }

    private BattleHudState snapshot() {
        return new BattleHudState(snapshotSide(viewerSide), snapshotSide(1 - viewerSide));
    }

    private BattleHudState.Side snapshotSide(int side) {
        SideState state = sides[side];
        HeroDef hero = state.hero().orElseThrow();
        FighterState fighter = fighters[side];
        List<String> events = logs.get(side).stream().limit(BattleHudState.EVENT_COUNT)
                .flatMap(e -> CombatLog.line(e, 0).stream())
                .map(PlainTextComponentSerializer.plainText()::serialize).toList();
        String buffs = "", debuffs = "";
        if (fighter != null) {
            buffs = effect(CombatText.THORNS, fighter.thorns()) + effect(CombatText.HASTE, fighter.haste())
                    + effect(CombatText.EMPOWER, fighter.empower()) + effect(CombatText.LIFESTEAL, fighter.lifesteal());
            debuffs = effect(CombatText.BURN, fighter.burn()) + effect(CombatText.POISON, fighter.poison())
                    + effect(CombatText.CHILL, fighter.chill()) + effect(CombatText.STUN, fighter.stun());
        }
        return new BattleHudState.Side(hero.name(), hero.id(), side == viewerSide ? "Вы" : state.isBot() ? "Бот" : state.name(),
                health[side], state.maxHp(), armor[side],
                fighter == null ? hero.maxStamina() : fighter.stamina(), fighter == null ? hero.maxStamina() : fighter.maxStamina(),
                fighter == null ? hero.maxMana() : fighter.mana(), fighter == null ? hero.maxMana() : fighter.maxMana(),
                buffs.strip(), debuffs.strip(), events, backpacks[side].snapshot(ticks));
    }

    private static String effect(String icon, double count) {
        return count <= 0.05 ? "" : icon + CombatText.fmt(count) + " ";
    }

    void showBattlePanels(boolean visible) {
        for (Plate p : plates) {
            for (TextDisplay label : p.labels()) {
                label.setViewRange(visible ? 1f : 0f);
            }
        }
    }

    @Override
    public void introCamera() {
        Location start = viewpoint.clone().add(viewpoint.getDirection().multiply(-INTRO_PULLBACK)).add(0, INTRO_RISE, 0);
        camera.setTeleportDuration(0);
        camera.teleport(start);
        entities.later(camera, INTRO_GLIDE_DELAY, () -> camera.setTeleportDuration(INTRO_GLIDE_TICKS));
        entities.later(camera, INTRO_MOVE_DELAY, () -> camera.teleport(viewpoint));
        entities.later(camera, INTRO_END_DELAY, () -> camera.setTeleportDuration(0));
    }

    @Override
    public void resetCamera() {
        if (!camera.isValid()) return;

        camera.setTeleportDuration(0);
        camera.teleport(viewpoint);
    }

    @NotNull
    @Override
    public Optional<Entity> camera() {
        return camera.isValid() ? Optional.of(camera) : Optional.empty();
    }

    private Plate spawnPlate(int side) {
        double x = side == viewerSide ? -PLATE_X : PLATE_X;
        Color fillColor = side == viewerSide ? HP_MINE : HP_ENEMY;
        double line = LINE_HEIGHT * LOG_SCALE / (DEPTH * TAN_V);
        double stateHeight = STATE_LINES * line;
        double logTop = STATE_TOP - stateHeight - LOG_GAP;
        double logHeight = (HudText.LOG_LINES + 1) * line;

        TextDisplay name = text(point(x, NAME_Y), NAME_SCALE, 0);
        name.setBackgroundColor(PANEL_BACK);
        TextDisplay track = bar(point(x, BAR_Y), BAR_BACK, 0);
        TextDisplay trail = bar(point(x, BAR_Y), HP_TRAIL, Z_TRAIL);
        TextDisplay fill = bar(point(x, BAR_Y), fillColor, Z_FILL);
        TextDisplay value = text(point(x, BAR_Y), BAR_SY, Z_TEXT);
        TextDisplay state = panel(point(x, STATE_TOP - stateHeight));
        TextDisplay log = panel(point(x, logTop - logHeight));
        return new Plate(name, track, trail, fill, value, state, log);
    }

    /** Точка перед камерой: {@code x}, {@code y} — доли половины ширины и высоты экрана. */
    private Location point(double x, double y) {
        Vector forward = viewpoint.getDirection();
        Vector right = new Vector(-forward.getZ(), 0, forward.getX()).normalize();
        Vector up = right.clone().crossProduct(forward);
        return viewpoint.clone().add(forward.clone().multiply(DEPTH))
                .add(right.multiply(x * DEPTH * TAN_H))
                .add(up.multiply(y * DEPTH * TAN_V));
    }

    private TextDisplay panel(Location at) {
        TextDisplay panel = text(at, LOG_SCALE, 0);
        panel.setBackgroundColor(PANEL_BACK);
        panel.setAlignment(TextDisplay.TextAlignment.LEFT);
        return panel;
    }

    private TextDisplay text(Location at, float scale, float z) {
        return entities.keep(at.getWorld().spawn(at, TextDisplay.class, display -> {
            display.setBillboard(Display.Billboard.CENTER);
            display.setBrightness(FULL_BRIGHT);
            display.setBackgroundColor(NO_BACK);
            display.setShadowed(true);
            display.setLineWidth(LINE_WIDTH);
            display.setTransformation(new Transformation(new Vector3f(0, 0, z), new AxisAngle4f(),
                    new Vector3f(scale, scale, scale), new AxisAngle4f()));
        }));
    }

    private TextDisplay bar(Location at, Color color, float z) {
        return entities.keep(at.getWorld().spawn(at, TextDisplay.class, display -> {
            display.setBillboard(Display.Billboard.CENTER);
            display.setBrightness(FULL_BRIGHT);
            display.text(Component.text(BAR_TEXT));
            display.setBackgroundColor(color);
            display.setLineWidth(LINE_WIDTH);
            display.setTransformation(barShape(1, z));
        }));
    }

    private static void setBar(TextDisplay bar, double fraction, float z, int ticks) {
        bar.setInterpolationDelay(0);
        bar.setInterpolationDuration(ticks);
        bar.setTransformation(barShape(fraction, z));
    }

    /** Полоса, заполненная на {@code fraction}: левый край на месте, правый уходит влево. */
    private static Transformation barShape(double fraction, float z) {
        float filled = (float) Math.max(MIN_BAR, Math.min(1, fraction));
        return new Transformation(new Vector3f((float) (-(1 - filled) * BAR_WIDTH / 2), 0, z), new AxisAngle4f(),
                new Vector3f(BAR_SX * filled, BAR_SY, 1), new AxisAngle4f());
    }
}
