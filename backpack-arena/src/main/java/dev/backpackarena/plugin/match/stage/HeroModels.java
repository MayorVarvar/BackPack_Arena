package dev.backpackarena.plugin.match.stage;

import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.plugin.gui.ItemRenderer;
import dev.backpackarena.plugin.match.stage.HeroAnimation.Pose;
import java.util.Objects;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** Одна сущность на бойца. На ней меняются модель снаряжения и поза тела. */
final class HeroModels {

    /** Рост без головного убора при масштабе 1, блоки. */
    private static final float HEIGHT = 2.0f;
    /** Ноги модели на y = -12 в единицах модели: при масштабе 1 — на 1,25 блока ниже центра. */
    private static final float FEET = 1.25f;
    private static final String MODEL_NAMESPACE = "backpackarena";
    private static final String MODEL_PREFIX = "model_";
    private static final int TELEPORT_TICKS = 3;
    private static final int MOVE_TICKS = 4;
    private static final float SHADOW_RADIUS = 0.6f;
    private static final float SHADOW_STRENGTH = 0.6f;
    /** В «ночь» шкалы времени герои личного экрана не тонут в темноте. */
    private static final Display.Brightness HUD_LIGHT = new Display.Brightness(12, 15);
    private static final double LUNGE_DISTANCE = 0.55;
    private static final float LUNGE_TILT = 0.16f;
    private static final float HURT_TILT = -0.15f;
    private static final float PULSE_GROWTH = 1.07f;
    private static final int FALL_TICKS = 12;
    private static final float FALLEN_LIFT = 0.35f;
    private static final float FALLEN_TILT = (float) Math.toRadians(-90);
    private static final float WINNER_JUMP = 0.6f;

    private final StageEntities entities;
    private final Location[] spots;
    private final float scale;
    private final boolean hud;
    private final ItemDisplay[] heroes = new ItemDisplay[StageLayout.SIDES];
    private final Frames[] frames = new Frames[StageLayout.SIDES];
    private final HeroAnimation[] animations = {new HeroAnimation(), new HeroAnimation()};

    HeroModels(@NotNull StageEntities entities, @NotNull Location[] spots, float scale, boolean hud) {
        this.entities = Objects.requireNonNull(entities, "entities");
        this.spots = Objects.requireNonNull(spots, "spots");
        this.scale = scale;
        this.hud = hud;
    }

    boolean has(int side) {
        return heroes[side] != null;
    }

    double height() {
        return HEIGHT * scale;
    }

    float scale() {
        return scale;
    }

    /** Замена бота между раундами сбрасывает также таймер и положение старой модели. */
    void show(int side, @NotNull HeroDef hero) {
        frames[side] = Frames.create(hero);
        if (heroes[side] != null) {
            heroes[side].setItemStack(frames[side].stand());
            stand(side);
            return;
        }
        heroes[side] = entities.keep(spots[side].getWorld().spawn(spots[side], ItemDisplay.class, display -> {
            display.setItemStack(frames[side].stand());
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            display.setBillboard(Display.Billboard.FIXED);
            display.setTransformation(transform(Pose.STAND, scale, frames[side].animated()));
            display.setTeleportDuration(TELEPORT_TICKS);
            display.setInterpolationDuration(MOVE_TICKS);
            display.setShadowRadius(SHADOW_RADIUS * scale);
            display.setShadowStrength(SHADOW_STRENGTH);
            if (hud) display.setBrightness(HUD_LIGHT);
        }));
    }

    void stand(int side) {
        play(side, Pose.STAND);
    }

    void resultsPose(int side, boolean shown) {
        if (heroes[side] == null) return;
        stand(side);
        if (shown) {
            Vector outward = spots[side].toVector().subtract(spots[1 - side].toVector()).normalize();
            heroes[side].teleport(spots[side].clone().add(outward.multiply(3.1)));
        }
    }

    void lunge(int side) {
        play(side, Pose.STRIKE);
    }

    void hurt(int side) {
        play(side, Pose.HURT);
    }

    void pulse(int side) {
        play(side, Pose.CAST);
    }

    void fall(int side) {
        play(side, Pose.FALL);
    }

    void cheer(int side) {
        play(side, Pose.CHEER);
    }

    private void play(int side, Pose pose) {
        if (heroes[side] == null) return;
        HeroAnimation animation = animations[side];
        Pose previous = animation.pose();
        if (animation.play(pose)) apply(side, previous, pose);
    }

    void tick() {
        for (int side = 0; side < StageLayout.SIDES; side++) {
            if (heroes[side] == null) continue;
            HeroAnimation animation = animations[side];
            Pose previous = animation.pose();
            if (animation.tick() && heroes[side].isValid()) apply(side, previous, Pose.STAND);
        }
    }

    private void apply(int side, Pose previous, Pose pose) {
        ItemDisplay hero = heroes[side];
        Frames set = frames[side];
        if (set.forPose(previous) != set.forPose(pose)) hero.setItemStack(set.forPose(pose));
        if (pose == Pose.STRIKE) {
            Vector toEnemy = spots[1 - side].toVector().subtract(spots[side].toVector()).normalize();
            hero.teleport(spots[side].clone().add(toEnemy.multiply(LUNGE_DISTANCE)));
        } else if (previous == Pose.STRIKE || pose == Pose.STAND) {
            hero.teleport(spots[side]);
        }
        hero.setInterpolationDuration(pose == Pose.FALL ? FALL_TICKS : MOVE_TICKS);
        hero.setInterpolationDelay(0);
        hero.setTransformation(transform(pose, scale, set.animated()));
    }

    static Transformation transform(Pose pose, float scale, boolean animated) {
        float tilt = switch (pose) {
            case STRIKE -> LUNGE_TILT;
            case HURT -> HURT_TILT;
            case FALL -> FALLEN_TILT;
            default -> 0;
        };
        float size = pose == Pose.CAST ? scale * PULSE_GROWTH : scale;
        float y = switch (pose) {
            case FALL -> FALLEN_LIFT * size;
            case CHEER -> FEET * size + WINNER_JUMP;
            default -> FEET * size * (float) Math.cos(tilt);
        };
        // Клиент 1.21.4 поворачивает ItemDisplay на 180° по Y. У наших героев лицо на +Z.
        // Компенсируем поворот справа, чтобы выпады по X наклоняли героя к сопернику, а не от него.
        AxisAngle4f facing = animated ? new AxisAngle4f((float) Math.PI, 0, 1, 0) : new AxisAngle4f();
        return new Transformation(new Vector3f(0, y, 0), new AxisAngle4f(tilt, 1, 0, 0),
                new Vector3f(size, size, size), facing);
    }

    /** Кадры подготавливаются один раз при выборе героя. У сторонних моделей сохраняется их исходная ориентация. */
    private record Frames(ItemStack stand, ItemStack strike, ItemStack cast) {
        static Frames create(HeroDef hero) {
            ItemStack base = model(hero, "");
            return switch (hero.id()) {
                case "bastion", "bortnik", "elma", "silva" ->
                        new Frames(base, model(hero, "_strike"), model(hero, "_cast"));
                default -> new Frames(base, base, base);
            };
        }

        boolean animated() {
            return stand != strike;
        }

        ItemStack forPose(Pose pose) {
            return switch (pose) {
                case STRIKE -> strike;
                case CAST -> cast;
                default -> stand;
            };
        }
    }

    private static ItemStack model(HeroDef hero, String suffix) {
        ItemStack stack = new ItemStack(ItemRenderer.material(hero.material()));
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(new NamespacedKey(MODEL_NAMESPACE, MODEL_PREFIX + hero.id() + suffix));
        stack.setItemMeta(meta);
        return stack;
    }
}
