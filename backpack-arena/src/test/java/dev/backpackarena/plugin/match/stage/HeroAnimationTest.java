package dev.backpackarena.plugin.match.stage;

import static dev.backpackarena.plugin.match.stage.HeroAnimation.Pose.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.plugin.match.stage.HeroAnimation.Pose;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class HeroAnimationTest {

    private static final float SCALE = 1.75f;
    private static final float EPSILON = 0.0001f;
    private final HeroAnimation animation = new HeroAnimation();

    @Test
    void strikeSurvivesCounterhitAndNewStrikeRestartsItsTimer() {
        assertTrue(animation.play(STRIKE));
        assertFalse(animation.play(HURT));
        for (int i = 1; i < STRIKE.ticks; i++) assertFalse(animation.tick());
        assertTrue(animation.play(STRIKE));
        checkReturn(STRIKE);
    }

    @Test
    void abilitySupersedesLungeAndStaysVisibleDuringSimultaneousHits() {
        animation.play(STRIKE);
        assertTrue(animation.play(CAST));
        assertFalse(animation.play(STRIKE));
        assertFalse(animation.play(HURT));
        checkReturn(CAST);
    }

    @Test
    void roundEndAndResetCancelPreviousTimers() {
        animation.play(CAST);
        assertTrue(animation.play(FALL));
        for (int i = 0; i < 40; i++) assertFalse(animation.tick());
        assertEquals(FALL, animation.pose());
        assertTrue(animation.play(STAND));
        animation.play(STRIKE);
        assertTrue(animation.play(CHEER));
        checkReturn(CHEER);
        animation.play(CAST);
        assertTrue(animation.play(STAND));
        for (int i = 0; i <= CAST.ticks; i++) assertFalse(animation.tick());
        assertEquals(STAND, animation.pose());
    }

    private void checkReturn(Pose pose) {
        for (int i = 1; i < pose.ticks; i++) {
            assertFalse(animation.tick());
            assertEquals(pose, animation.pose());
        }
        assertTrue(animation.tick());
        assertEquals(STAND, animation.pose());
        assertFalse(animation.tick());
    }

    @Test
    void heroFacesForwardAndFeetStayOnFloor() {
        for (Pose pose : List.of(STAND, STRIKE, CAST, HURT)) {
            Transformation transform = HeroModels.transform(pose, SCALE, true);
            // Клиент уже развернул модель на 180 градусов вокруг Y.
            Vector3f face = new Vector3f(0, 0, -1).rotate(transform.getRightRotation()).rotate(transform.getLeftRotation());
            assertTrue(face.z > 0.9f);
            Vector3f feet = new Vector3f(0, -1.25f, 0).mul(transform.getScale())
                    .rotate(transform.getLeftRotation()).add(transform.getTranslation());
            assertEquals(0, feet.y, EPSILON);
        }
        Transformation custom = HeroModels.transform(STAND, SCALE, false);
        assertEquals(1, custom.getRightRotation().w, EPSILON);
        Transformation fallen = HeroModels.transform(FALL, SCALE, true);
        Vector3f up = new Vector3f(0, 0, -1).rotate(fallen.getRightRotation()).rotate(fallen.getLeftRotation());
        assertEquals(1, up.y, EPSILON);
    }

    @Test
    void eitherViewerSeesBothFacesFromAnAngle() {
        Location center = new Location(null, 0.5, 0, 0.5);
        Location eye = new Location(null, 0.5, 2.62, 7.5);
        for (int viewer : List.of(0, 1)) {
            var spots = StageLayout.spots(center, eye, new MatchStage.Options(viewer, SCALE, true), 0);
            assertTrue(spots[viewer].getX() < center.getX());
            for (int side : List.of(0, 1)) {
                Vector direction = spots[side].getDirection();
                Vector toOpponent = spots[1 - side].toVector().subtract(spots[side].toVector()).normalize();
                Vector toViewer = StageLayout.horizontal(eye.toVector().subtract(spots[side].toVector()));
                assertTrue(direction.dot(toOpponent) > 0.6);
                assertTrue(direction.dot(toViewer) > 0.8);
            }
        }
    }
}
