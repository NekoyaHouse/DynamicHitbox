package dev.dhb.pose;

import dev.dhb.geometry.PartBox;
import net.minecraft.world.entity.WalkAnimationState;
import org.joml.Matrix4d;
import org.joml.Matrix4dc;
import org.joml.Vector3d;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.junit.Assert.*;

public class PlayerPoseTest {
    private static final PlayerPose POSE = PlayerPose.INSTANCE;
    private static final double PIXEL = 0.9375 / 16;
    private static final double EPS = 1e-8;

    private static String textures(String json) {
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    @Test public void explicitSkinOverridesUuidIncludingClassicSkinWithoutModel() {
        assertTrue(POSE.resolveSlimArms(new UUID(0, 9), textures("{\"textures\":{\"SKIN\":{\"metadata\":{\"model\":\"slim\"}}}}")));
        assertFalse(POSE.resolveSlimArms(new UUID(0, 0), textures("{\"textures\":{\"SKIN\":{\"url\":\"https://example.org/skin\"}}}")));
    }

    @Test public void missingOrInvalidSkinUsesTheFullDefaultSkinTable() {
        for (int hash = -18; hash < 18; hash++) {
            UUID uuid = new UUID(0, Integer.toUnsignedLong(hash));
            boolean slim = Math.floorMod(hash, 18) < 9;
            assertEquals(slim, POSE.resolveSlimArms(uuid, null));
            assertEquals(slim, POSE.resolveSlimArms(uuid, "!"));
            assertEquals(slim, POSE.resolveSlimArms(uuid, textures("{\"textures\":{\"CAPE\":{}}}")));
        }
    }

    @Test public void neutralBoxesHaveRigidFeetRelativeFramesAndModelDimensions() {
        for (boolean slim : new boolean[]{false, true}) {
            double armHalf = slim ? 1.5 : 2;
            double armX = slim ? 5.5 : 6;
            for (int yaw : new int[]{0, 90}) {
                Matrix4d root = POSE.modelRoot(new Matrix4d().rotateY(Math.toRadians(180 - yaw)));
                List<PartBox> boxes = POSE.modelBoxes(root, slim, joint(0, 0), joint(0, 0),
                        joint(-5, 2), joint(5, 2), joint(-1.9f, 12), joint(1.9f, 12));
                assertEquals(6, boxes.size());
                double[][] expected = {{0, -4, 4, 4, 4}, {0, 6, 4, 6, 2}, {-armX, 6, armHalf, 6, 2},
                        {armX, 6, armHalf, 6, 2}, {-1.9, 18, 2, 6, 2}, {1.9, 18, 2, 6, 2}};
                for (int i = 0; i < boxes.size(); i++) {
                    PartBox box = boxes.get(i);
                    Matrix4dc frame = box.getFrame();
                    double[] part = expected[i];
                    assertEquals(i == 0, box.getHead());
                    assertEquals(yaw == 0 ? part[0] * PIXEL : 0, frame.m30(), EPS);
                    assertEquals(1.501 * 0.9375 - part[1] * PIXEL, frame.m31(), EPS);
                    assertEquals(yaw == 90 ? part[0] * PIXEL : 0, frame.m32(), EPS);
                    assertEquals(part[2] * PIXEL, box.getHalfX(), EPS);
                    assertEquals(part[3] * PIXEL, box.getHalfY(), EPS);
                    assertEquals(part[4] * PIXEL, box.getHalfZ(), EPS);
                    assertEquals(1, frame.determinant(), EPS);
                    for (int axis = 0; axis < 3; axis++) {
                        assertEquals(1, frame.getColumn(axis, new Vector3d()).length(), EPS);
                    }
                }
            }
        }
    }

    private static PlayerPose.Joint joint(float x, float y) {
        return new PlayerPose.Joint(x, y, 0);
    }

    @Test public void gaitAnchorChangesNativePhaseWithoutCorruptingSpeedInterpolation() {
        WalkAnimationState walk = new WalkAnimationState();
        walk.update(.25f, 1);
        walk.update(.75f, 1);
        GaitNetwork.INSTANCE.shiftPhase(walk, 150 - walk.position(), .5f);
        assertEquals(150, walk.position(), EPS);
        assertEquals(.25, walk.speed(0), EPS);
        assertEquals(.5, walk.speed(1), EPS);
        assertEquals(149.75, walk.position(.5f), EPS);

        for (int i = 0; i < 8; i++) {
            GaitNetwork.INSTANCE.shiftPhase(walk, -.125f, walk.speed());
            walk.update(.5f, .4f);
        }
        assertEquals(153, walk.position(), EPS);
        assertEquals(.5, walk.speed(), EPS);
    }
}
