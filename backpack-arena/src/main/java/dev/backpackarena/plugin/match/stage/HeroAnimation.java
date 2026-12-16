package dev.backpackarena.plugin.match.stage;

/** Позы отсчитываются тиками показа, независимо от скорости симуляции боя. */
final class HeroAnimation {

    enum Pose {
        STAND(0), HURT(3), STRIKE(5), CAST(7), CHEER(8), FALL(0);

        final int ticks;

        Pose(int ticks) {
            this.ticks = ticks;
        }
    }

    private Pose pose = Pose.STAND;
    private int remaining;

    Pose pose() {
        return pose;
    }

    /** В одном тике могут прийти способность, атака и ответный удар. Способность должна остаться видимой. */
    boolean play(Pose next) {
        if (next != Pose.STAND) {
            if (pose == Pose.FALL || pose == Pose.CHEER) return false;
            if (pose == Pose.CAST && (next == Pose.STRIKE || next == Pose.HURT)) return false;
            if (pose == Pose.STRIKE && next == Pose.HURT) return false;
        }
        pose = next;
        remaining = next.ticks;
        return true;
    }

    /** true только в тик, когда пора вернуть модель в стойку. Падение сохраняется до сброса сцены. */
    boolean tick() {
        if (remaining == 0 || --remaining > 0) return false;
        pose = Pose.STAND;
        return true;
    }
}
