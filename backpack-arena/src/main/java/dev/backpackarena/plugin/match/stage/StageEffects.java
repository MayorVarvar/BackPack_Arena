package dev.backpackarena.plugin.match.stage;

import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.plugin.gui.Icons;
import dev.backpackarena.plugin.gui.ItemRenderer;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.jetbrains.annotations.NotNull;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** Эффекты на сцене: всплывающие числа, летящее оружие, частицы и звуки у героя стороны. */
final class StageEffects {

    private static final Color NO_BACKGROUND = Color.fromARGB(0, 0, 0, 0);
    private static final Display.Brightness FULL_BRIGHT = new Display.Brightness(15, 15);

    private static final double POPUP_ABOVE_HEAD = 0.1;
    /** Высота шляпы над головой в единицах модели (16 на блок). */
    private static final double HUD_HEADDRESS = 7.3 / 16;
    private static final double POPUP_SCATTER = 0.7;
    private static final double POPUP_RISE = 0.8;
    private static final int POPUP_RISE_TICKS = 14;
    private static final int POPUP_LIFE_TICKS = 16;
    private static final float POPUP_SIZE = 1f;
    private static final float POPUP_BIG_SIZE = 1.2f;
    private final HudPopups[] labels = {new HudPopups(), new HudPopups()};
    private final TextDisplay[] displays = new TextDisplay[StageLayout.SIDES];

    private static final String ARROW_SOURCE = "Стрела";
    /** Оружие летит на уровне груди: доля роста модели. */
    private static final double FLIGHT_HEIGHT = 0.65;
    private static final float FLIGHT_SIZE = 0.8f;
    /** Крупные модели — крупнее и оружие: доля масштаба героя, но не меньше обычного. */
    private static final float FLIGHT_GROWTH = 0.8f;
    private static final int FLIGHT_TICKS = 5;
    private static final int FLIGHT_LIFE_TICKS = 7;

    /** Частицы — у середины модели: доля роста. */
    private static final double PARTICLE_HEIGHT = 0.6;
    private static final double PARTICLE_SPREAD = 0.35;
    private static final double PARTICLE_RISE = 0.5;
    private static final double PARTICLE_SPEED = 0.02;

    private static final long START_DELAY_TICKS = 1L;

    private final StageEntities entities;
    private final Location[] spots;
    private final HeroModels models;
    private final boolean hud;
    private final Map<String, ItemDef> itemsByName = new HashMap<>();

    StageEffects(@NotNull StageEntities entities, @NotNull Location[] spots, @NotNull HeroModels models, boolean hud,
                 @NotNull GameContent content) {
        this.entities = Objects.requireNonNull(entities, "entities");
        this.spots = Objects.requireNonNull(spots, "spots");
        this.models = Objects.requireNonNull(models, "models");
        this.hud = hud;
        for (ItemDef item : Objects.requireNonNull(content, "content").allItems()) {
            itemsByName.putIfAbsent(item.name(), item);
        }
    }

    /** Число или подпись над героем: всплывает и исчезает. */
    void popup(int side, @NotNull String text, @NotNull TextColor color, boolean big) {
        if (hud) {
            labels[side].push(text, color, big, POPUP_LIFE_TICKS);
            refreshLabel(side);
            return;
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double height = models.height() + POPUP_ABOVE_HEAD;
        Location at = spots[side].clone().add((random.nextDouble() - 0.5) * POPUP_SCATTER,
                height, (random.nextDouble() - 0.5) * POPUP_SCATTER);
        float size = big ? POPUP_BIG_SIZE : POPUP_SIZE;

        TextDisplay popup = entities.keepFor(at.getWorld().spawn(at, TextDisplay.class, display -> {
            display.text(Component.text(text, color));
            display.setBillboard(Display.Billboard.CENTER);
            display.setBackgroundColor(NO_BACKGROUND);
            display.setShadowed(true);
            display.setBrightness(FULL_BRIGHT);
            display.setTransformation(sized(size));
            display.setTeleportDuration(POPUP_RISE_TICKS);
        }), POPUP_LIFE_TICKS);
        entities.later(popup, START_DELAY_TICKS, () -> popup.teleport(at.clone().add(0, POPUP_RISE, 0)));
    }

    /** Оружие удара летит от героя к цели; стрелы залпа — ванильной стрелой. */
    void fly(int from, int to, @NotNull String source) {
        Optional<ItemStack> icon = weaponIcon(source);
        if (icon.isEmpty()) return;

        double height = FLIGHT_HEIGHT * models.height();
        Location start = spots[from].clone().add(0, height, 0);
        float size = FLIGHT_SIZE * Math.max(1, models.scale() * FLIGHT_GROWTH);

        ItemDisplay weapon = entities.keepFor(start.getWorld().spawn(start, ItemDisplay.class, display -> {
            display.setItemStack(icon.get());
            display.setBillboard(Display.Billboard.CENTER);
            display.setTransformation(sized(size));
            display.setTeleportDuration(FLIGHT_TICKS);
        }), FLIGHT_LIFE_TICKS);
        entities.later(weapon, START_DELAY_TICKS, () -> weapon.teleport(spots[to].clone().add(0, height, 0)));
    }

    void particles(int side, @NotNull Particle particle, int count) {
        Location at = particlePoint(side);
        double spread = PARTICLE_SPREAD * models.scale();
        at.getWorld().spawnParticle(particle, at, count, spread, PARTICLE_RISE * models.scale(), spread, PARTICLE_SPEED);
    }

    /** Цветная пыль у героя: яд, шипы. */
    void dust(int side, int count, int rgb, float size) {
        Location at = particlePoint(side);
        double spread = PARTICLE_SPREAD * models.scale();
        at.getWorld().spawnParticle(Particle.DUST, at, count, spread, PARTICLE_RISE * models.scale(), spread,
                PARTICLE_SPEED, new Particle.DustOptions(Color.fromRGB(rgb), size));
    }

    void sound(int side, @NotNull Sound sound, float volume, float pitch) {
        spots[side].getWorld().playSound(spots[side], sound, volume, pitch);
    }

    private Location particlePoint(int side) {
        return spots[side].clone().add(0, PARTICLE_HEIGHT * models.height(), 0);
    }

    void tick() {
        if (!hud) return;
        for (int side = 0; side < labels.length; side++) {
            if (labels[side].advance()) refreshLabel(side);
        }
    }

    void clearLabels() {
        for (int side = 0; side < labels.length; side++) {
            labels[side].clear();
            if (displays[side] != null) displays[side].text(Component.empty());
        }
    }

    private void refreshLabel(int side) {
        if (displays[side] == null) {
            double height = models.height() + POPUP_ABOVE_HEAD + HUD_HEADDRESS * models.scale();
            Location at = spots[side].clone().add(0, height, 0);
            displays[side] = entities.keep(at.getWorld().spawn(at, TextDisplay.class, display -> {
                display.setBillboard(Display.Billboard.CENTER);
                display.setBackgroundColor(Color.fromARGB(112, 16, 11, 20));
                display.setShadowed(true);
                display.setBrightness(FULL_BRIGHT);
                display.setLineWidth(512);
            }));
        }
        displays[side].text(labels[side].text());
        displays[side].setTransformation(sized(labels[side].size()));
    }

    private Optional<ItemStack> weaponIcon(String source) {
        ItemDef item = itemsByName.get(source);
        if (item != null) return Optional.of(Icons.icon(new ItemStack(ItemRenderer.material(item.material())), item.id()));
        if (ARROW_SOURCE.equals(source)) return Optional.of(new ItemStack(Material.ARROW));

        return Optional.empty();
    }

    private static Transformation sized(float size) {
        return new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(size, size, size), new AxisAngle4f());
    }
}
