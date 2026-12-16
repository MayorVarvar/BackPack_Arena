package dev.backpackarena.plugin.match.stage;

import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

/** Места героев: лицом друг к другу по обе стороны от центра, поперёк взгляда зрителя. */
final class StageLayout {

    static final int SIDES = 2;

    private static final double MIN_LENGTH_SQUARED = 1e-4;
    private static final double SHARED_SPREAD = 1.7;
    private static final double HUD_SPREAD = 2.0;
    /** На личном экране герои чуть развёрнуты к камере, чтобы были видны лица. */
    private static final float TURN_TO_CAMERA = 0.6f;
    private static final float FULL_TURN = 360;
    private static final float HALF_TURN = 180;

    private StageLayout() {
    }

    /** @return место каждой стороны, взгляд — на соперника */
    @NotNull
    static Location[] spots(
            @NotNull Location center, @NotNull Location viewpoint, @NotNull MatchStage.Options options, float yawOffset) {
        Vector forward = horizontal(center.toVector().subtract(viewpoint.toVector()));
        Vector right = new Vector(-forward.getZ(), 0, forward.getX());
        double spread = options.hud() ? HUD_SPREAD : SHARED_SPREAD;
        int left = options.viewerSide();

        Location[] spots = new Location[SIDES];
        spots[left] = center.clone().add(right.clone().multiply(-spread));
        spots[1 - left] = center.clone().add(right.clone().multiply(spread));
        for (int side = 0; side < SIDES; side++) {
            spots[side].setDirection(spots[1 - side].toVector().subtract(spots[side].toVector()));
            float yaw = spots[side].getYaw();
            if (options.hud()) yaw += wrap(yawTowards(spots[side], viewpoint) - yaw) * TURN_TO_CAMERA;

            spots[side].setYaw(yaw + yawOffset);
            spots[side].setPitch(0);
        }
        return spots;
    }

    /** Направление по горизонтали единичной длины; вертикальный взгляд — на юг. */
    @NotNull
    static Vector horizontal(@NotNull Vector direction) {
        Vector flat = direction.clone().setY(0);
        if (flat.lengthSquared() < MIN_LENGTH_SQUARED) return new Vector(0, 0, 1);

        return flat.normalize();
    }

    private static float yawTowards(Location from, Location target) {
        Location look = from.clone();
        look.setDirection(target.toVector().subtract(from.toVector()));
        return look.getYaw();
    }

    private static float wrap(float degrees) {
        float wrapped = degrees % FULL_TURN;
        if (wrapped > HALF_TURN) return wrapped - FULL_TURN;
        if (wrapped < -HALF_TURN) return wrapped + FULL_TURN;

        return wrapped;
    }
}
