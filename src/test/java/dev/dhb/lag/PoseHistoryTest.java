package dev.dhb.lag;

import dev.dhb.geometry.PartBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class PoseHistoryTest {
    private static PoseFrame frame(long tick, double x, boolean head) {
        return new PoseFrame(tick, new Vec3(x, 0, 0), List.of(new PartBox(head, new Matrix4d(), .2, .2, .2)));
    }

    @Test public void newestWindowReturnsOneNearestHitWithItsOwnPart() {
        PoseHistory history = new PoseHistory(2);
        for (int i = 0; i <= 4; i++) history.record(frame(i, i, i == 2));
        PoseFrame current = frame(4, 10, false); // Moved after END, before next tick.
        Vec3 start = new Vec3(-2, 0, 0);
        Vec3 end = new Vec3(15, 0, 0);
        var hit = history.clip(current, 2, false, start, end);
        assertTrue(hit.getHead());
        assertEquals(1.8, hit.getPoint().x, 1e-9);
        assertEquals(2.8, history.clip(current, 1, false, start, end).getPoint().x, 1e-9);
        assertEquals(9.8, history.clip(current, 0, false, start, end).getPoint().x, 1e-9);
        AABB old = new AABB(1.9, -.1, -.1, 2.1, .1, .1);
        assertTrue(history.intersects(current, 2, false, old));
        assertFalse(history.intersects(current, 1, false, old));
    }

    @Test public void predictionUsesPreviousTickEvenWithNoRewindButNeverCrossesGap() {
        PoseHistory history = new PoseHistory(0);
        history.record(frame(4, 0, false));
        PoseFrame now = frame(5, 1, false);
        AABB predicted = new AABB(1.9, -.1, -.1, 2.1, .1, .1);
        assertTrue(history.intersects(now, 0, true, predicted));
        assertFalse(history.intersects(now, 0, false, predicted));
        history.record(now);
        assertTrue(history.intersects(now, 0, true, predicted));
        assertFalse(history.intersects(frame(7, 1, false), 5, true, predicted));
        history.record(frame(7, 1, false));
        assertFalse(history.intersects(frame(7, 1, false), 5, true, predicted));
    }

    @Test public void broadphaseIncludesSegmentOnOuterFace() {
        PoseHistory history = new PoseHistory(1);
        PoseFrame now = frame(0, 0, false);
        Vec3 start = new Vec3(.2, 0, -1);
        Vec3 end = new Vec3(.2, 0, 1);
        assertNotNull(history.clip(now, 0, false, start, end));
        assertTrue(history.intersects(now, 0, false, new AABB(start, end)));
    }
}
