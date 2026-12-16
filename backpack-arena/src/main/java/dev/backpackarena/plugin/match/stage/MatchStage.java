package dev.backpackarena.plugin.match.stage;

import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.plugin.match.journal.CombatLog;
import java.util.Objects;
import java.util.Optional;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

/**
 * Сцена боя: 3D-модели героев лицом друг к другу, выпады, летящее оружие, всплывающий урон, частицы
 * и звуки. Сущности не сохраняются в мире.
 *
 * <p>Два режима ({@link Options}): общая сцена в мире с подписями над героями ({@link SharedLabels}) и
 * личный экран боя на арене — своя сторона слева, камера и панели перед ней ({@link PersonalHud}).
 */
public final class MatchStage {

    /**
     * @param viewerSide сторона, которая стоит слева (на личном экране — сторона игрока)
     * @param heroScale  масштаб моделей героев
     * @param hud        личный экран: камера, полосы здоровья и журнал вместо подписей над героями
     */
    public record Options(int viewerSide, float heroScale, boolean hud) {

        public static final Options SHARED = new Options(0, 1.0f, false);
    }

    private static final double FRONT_DISTANCE = 4.5;
    private static final float FRONT_VIEW_PITCH = 10;
    private static final String PREPARING_STATUS = "готовится к раунду…";
    private static final float HORN_VOLUME = 0.8f;
    private static final float HORN_PITCH = 1.2f;
    private static final int HORN_SIDE = 0;

    private final Location viewpoint;
    private final SideState[] sides = {new SideState(), new SideState()};
    private final StageEntities entities;
    private final HeroModels models;
    private final StageEffects effects;
    private final BattleAnimator animator;
    private final StageDisplay display;

    public MatchStage(@NotNull Plugin plugin, @NotNull Location center, @NotNull Location viewpoint,
                      @NotNull GameContent content, float yawOffset) {
        this(plugin, center, viewpoint, content, yawOffset, Options.SHARED);
    }

    /**
     * @param center    середина между героями (на уровне ног)
     * @param viewpoint откуда смотреть (лицом к центру): точка обзора общей сцены или камера личного экрана
     */
    public MatchStage(@NotNull Plugin plugin, @NotNull Location center, @NotNull Location viewpoint,
                      @NotNull GameContent content, float yawOffset, @NotNull Options options) {
        Objects.requireNonNull(center, "center");
        Objects.requireNonNull(options, "options");
        this.viewpoint = Objects.requireNonNull(viewpoint, "viewpoint").clone();
        this.entities = new StageEntities(plugin);

        Location[] spots = StageLayout.spots(center, viewpoint, options, yawOffset);
        this.models = new HeroModels(entities, spots, options.heroScale(), options.hud());
        this.effects = new StageEffects(entities, spots, models, options.hud(), content);
        this.animator = new BattleAnimator(models, effects);
        this.display = options.hud()
                ? new PersonalHud(plugin, entities, this.viewpoint, options.viewerSide())
                : new SharedLabels(entities, spots);
    }

    /** Сцена перед игроком: центр в 4,5 блока по направлению взгляда, зритель — на месте игрока. */
    @NotNull
    public static MatchStage inFrontOf(@NotNull Plugin plugin, @NotNull Location eye, @NotNull GameContent content,
                                       float yawOffset) {
        Location center = eye.clone().add(StageLayout.horizontal(eye.getDirection()).multiply(FRONT_DISTANCE));
        center.setY(eye.getY());
        Location view = eye.clone();
        view.setPitch(FRONT_VIEW_PITCH);
        return new MatchStage(plugin, center, view, content, yawOffset);
    }

    @NotNull
    public Location viewpoint() {
        return viewpoint.clone();
    }

    /** Камера личного экрана — невидимая сущность, на которую переключается игрок. */
    @NotNull
    public Optional<Entity> camera() {
        return display.camera();
    }

    /** Ставит (или меняет) героя стороны: имя игрока или бота и модель героя. */
    public void setHero(int side, @NotNull String name, @NotNull HeroDef hero, double hp) {
        sides[side].setHero(name, hero, hp);
        models.show(side, hero);
        display.heroChanged(side, sides[side]);
        display.health(side, sides[side], hp, 0);
    }

    public void setStatus(int side, @NotNull String text) {
        sides[side].setStatus(text);
        display.status(side, sides[side]);
    }

    /** Начало боя: здоровье полное, журналы чистые, модели в стойке, камера наезжает. */
    public void battleStart(double hp0, double hp1) {
        double[] maxHp = {hp0, hp1};
        for (int side = 0; side < StageLayout.SIDES; side++) {
            sides[side].setMaxHp(maxHp[side]);
            sides[side].setStatus("");
            display.battleStart(side, sides[side]);
            models.stand(side);
        }
        display.introCamera();
        effects.sound(HORN_SIDE, Sound.EVENT_RAID_HORN, HORN_VOLUME, HORN_PITCH);
    }

    public void setBackpacks(dev.backpackarena.core.grid.BackpackGrid left, dev.backpackarena.core.grid.BackpackGrid right) {
        if (display instanceof PersonalHud hud) {
            hud.setBackpack(0, left);
            hud.setBackpack(1, right);
        }
    }

    public void event(@NotNull CombatEvent event) {
        if (display instanceof PersonalHud hud && event.side() >= 0) hud.itemActivity(event);
        double[] hp = {event.hp0(), event.hp1()};
        double[] armor = {event.armor0(), event.armor1()};
        for (int side = 0; side < StageLayout.SIDES; side++) {
            display.health(side, sides[side], hp[side], armor[side]);
            display.fighter(side, event.state(side));
        }

        int side = event.side();
        if (CombatLog.shown(event)) display.log(side, sides[side], event);
        if (side < 0 && event.type() != CombatEvent.Type.END) return; // снимок состояния — только панели

        int target = event.target() >= 0 ? event.target() : 1 - Math.max(0, side);
        animator.play(event, side, target, hp);
    }

    /** После боя: модели снова стоят, полосы полные, статус — «готовится к раунду»; журнал остаётся. */
    public void afterBattle() {
        effects.clearLabels();
        if (display instanceof PersonalHud hud) hud.stopOverlay();
        for (int side = 0; side < StageLayout.SIDES; side++) {
            models.stand(side);
            sides[side].setStatus(PREPARING_STATUS);
            display.health(side, sides[side], sides[side].maxHp(), 0);
            display.status(side, sides[side]);
        }
        display.resetCamera();
    }

    public void observeHud(org.bukkit.entity.Player player, boolean watching) {
        if (display instanceof PersonalHud hud) hud.observe(player, watching);
    }

    public void prepareHud(double hp0, double hp1) {
        if (!(display instanceof PersonalHud hud)) return;
        sides[0].setMaxHp(hp0);
        sides[1].setMaxHp(hp1);
        for (int side = 0; side < sides.length; side++) hud.battleStart(side, sides[side]);
        hud.startOverlay();
    }

    public void resultsPose(boolean shown) {
        if (display instanceof PersonalHud hud) hud.showBattlePanels(!shown);
        for (int side = 0; side < StageLayout.SIDES; side++) models.resultsPose(side, shown);
    }

    /** Каждый тик: модели возвращаются в стойку, временные сущности исчезают. */
    public void tick() {
        if (display instanceof PersonalHud hud) hud.tickOverlay();
        models.tick();
        effects.tick();
        entities.tick();
    }

    public void remove() {
        if (display instanceof PersonalHud hud) hud.stopOverlay();
        entities.removeAll();
    }
}
