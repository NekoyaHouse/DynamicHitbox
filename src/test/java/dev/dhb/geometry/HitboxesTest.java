package dev.dhb.geometry;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class HitboxesTest {
    private final Vec3 feet = new Vec3(29000000, 81, -29000000);
    private final Vec3 start = feet.add(0, .5, -2);
    private final Vec3 end = feet.add(0, .5, 2);

    @Test public void reportsNearestPartAndWorldContactRegardlessOfListOrder() {
        PartBox nearerArm = new PartBox(false, new Matrix4d().translation(0, .5, -.5), .1, .1, .1);
        PartBox fartherHead = new PartBox(true, new Matrix4d().translation(0, .5, .25), .2, .2, .2);
        for (var parts : List.of(List.of(nearerArm, fartherHead), List.of(fartherHead, nearerArm))) {
            Hit hit = Hitboxes.clip(parts, feet, start, end);
            assertNotNull(hit);
            assertFalse(hit.getHead());
            assertEquals(feet.z - .6, hit.getPoint().z, 1e-8);
        }
        assertTrue(Hitboxes.clip(List.of(fartherHead), feet, start, end).getHead());
    }

    @Test public void rayBetweenSeparatedLegsMisses() {
        PartBox left = new PartBox(false, new Matrix4d().translation(-.2, .5, 0), .1, .4, .1);
        PartBox right = new PartBox(false, new Matrix4d().translation(.2, .5, 0), .1, .4, .1);
        assertNull(Hitboxes.clip(List.of(left, right), feet, start, end));
    }
}
