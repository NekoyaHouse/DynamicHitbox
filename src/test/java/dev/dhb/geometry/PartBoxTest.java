package dev.dhb.geometry;

import org.joml.Matrix4d;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class PartBoxTest {
    private final PartBox box = new PartBox(false, new Matrix4d().translation(1, 2, 3)
            .rotateZ(Math.PI / 2), 1, .25, .5);

    @Test public void findsFirstContactAfterRotation() {
        assertEquals(.375, box.entry(0, 2, 3, 2, 0, 0), 1e-10);
    }

    @Test public void parallelRayOutsideRotatedFaceMisses() {
        assertEquals(Double.POSITIVE_INFINITY, box.entry(1.3, 0, 3, 0, 4, 0), 0);
    }

    @Test public void rejectsIntersectionBeyondSegment() {
        assertEquals(Double.POSITIVE_INFINITY, box.entry(0, 2, 3, .5, 0, 0), 0);
    }

    @Test public void startsInsideAtZero() {
        assertEquals(0, box.entry(1, 2, 3, 0, 0, 0), 0);
    }
}
