package dev.dhb.lag;

import dev.dhb.geometry.Hit;
import dev.dhb.geometry.PartBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class PoseFrameTest {
    private static final double EPS = 1e-10;

    private static PartBox arm(Matrix4d transform) {
        return new PartBox(false, transform, .1, .75, .2);
    }

    @Test public void advancesFeetAndRelativeCenterWithShortestLocalRotation() {
        Matrix4d base = new Matrix4d().rotateX(.6);
        PoseFrame previous = new PoseFrame(10, new Vec3(10, 0, 0), List.of(arm(
                new Matrix4d().translation(.2, 1, 0).mul(base).rotateY(Math.toRadians(170)))));
        PoseFrame current = new PoseFrame(12, new Vec3(14, 2, 0), List.of(arm(
                new Matrix4d().translation(.6, 1, .2).mul(base).rotateY(Math.toRadians(-170)))));

        PoseFrame next = current.predictNext(previous);
        assertEquals(13, next.getTick());
        assertEquals(new Vec3(16, 3, 0), next.getFeet());
        PartBox part = next.getParts().get(0);
        Matrix4d expected = new Matrix4d().translation(.8, 1, .3).mul(base).rotateY(Math.toRadians(-160));
        assertTrue(expected.equals(part.getFrame(), EPS));
        assertEquals(.1, part.getHalfX(), 0);
        assertEquals(.75, part.getHalfY(), 0);
        assertEquals(.2, part.getHalfZ(), 0);
    }

    @Test public void predictionAndMutableInputsLeaveCapturedHistoryStable() {
        Matrix4d transform = new Matrix4d().translation(0, 1, 0);
        List<PartBox> input = new ArrayList<>(List.of(arm(transform)));
        PoseFrame history = new PoseFrame(3, Vec3.ZERO, input);
        PoseFrame current = new PoseFrame(4, Vec3.ZERO, List.of(arm(new Matrix4d().translation(1, 1, 0))));
        transform.translation(99, 99, 99);
        input.clear();
        ((Matrix4d) history.getParts().get(0).getFrame()).translation(-10, -10, -10);
        for (int i = 0; i < 2; i++) {
            assertEquals(2, current.predictNext(history).getParts().get(0).getFrame().m30(), EPS);
            assertEquals(0, history.getParts().get(0).getFrame().m30(), EPS);
            assertEquals(1, current.getParts().get(0).getFrame().m30(), EPS);
        }
    }

    @Test public void worldBoundsIncludeOutstretchedArmAndExcludeEmptySpaceFromNarrowPhase() {
        PoseFrame frame = new PoseFrame(1, new Vec3(20, 4, -10), List.of(
                arm(new Matrix4d().translation(.5, 1, 0).rotateZ(Math.PI / 2)),
                new PartBox(true, new Matrix4d().translation(0, 2, 0), .25, .25, .25)));
        AABB bounds = frame.getBounds();
        assertEquals(19.75, bounds.minX, EPS);
        assertEquals(21.25, bounds.maxX, EPS);
        assertEquals(4.9, bounds.minY, EPS);
        assertEquals(6.25, bounds.maxY, EPS);
        assertEquals(-10.25, bounds.minZ, EPS);
        assertEquals(-9.75, bounds.maxZ, EPS);
        Vec3 start = new Vec3(21.2, 5, -12);
        Vec3 end = new Vec3(21.2, 5, -8);
        assertTrue(bounds.clip(start, end).isPresent());
        Hit hit = frame.clip(start, end);
        assertNotNull(hit);
        assertFalse(hit.getHead());
        assertEquals(-10.2, hit.getPoint().z, EPS);
        assertNull(frame.clip(start.add(0, .5, 0), end.add(0, .5, 0)));
    }
}
