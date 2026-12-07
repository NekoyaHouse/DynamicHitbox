package dev.dhb.geometry

import org.joml.Matrix4d
import org.joml.Matrix4dc
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class PartBox(val head: Boolean, transform: Matrix4d, val halfX: Double, val halfY: Double, val halfZ: Double) {
    val frame: Matrix4dc = transform
    private val inverse = transform.invertAffine(Matrix4d())

    /** Segment parameter in [0, 1], or infinity for a miss. Inputs are relative to the player's feet. */
    fun entry(x: Double, y: Double, z: Double, dx: Double, dy: Double, dz: Double): Double {
        var near = 0.0
        var far = 1.0
        for (axis in 0..2) {
            val u = inverse.get(0, axis)
            val v = inverse.get(1, axis)
            val w = inverse.get(2, axis)
            val origin = u * x + v * y + w * z + inverse.get(3, axis)
            val direction = u * dx + v * dy + w * dz
            val half = when (axis) { 0 -> halfX; 1 -> halfY; else -> halfZ }
            if (abs(direction) < 1e-12) {
                if (abs(origin) > half + 1e-12) return Double.POSITIVE_INFINITY
                continue
            }
            val a = (-half - origin) / direction
            val b = (half - origin) / direction
            near = max(near, min(a, b))
            far = min(far, max(a, b))
            if (near > far) return Double.POSITIVE_INFINITY
        }
        return near
    }
}
