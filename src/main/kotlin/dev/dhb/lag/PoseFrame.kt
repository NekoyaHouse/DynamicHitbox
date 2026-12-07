package dev.dhb.lag

import dev.dhb.geometry.Hit
import dev.dhb.geometry.Hitboxes
import dev.dhb.geometry.PartBox
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import org.joml.Matrix4d
import org.joml.Quaterniond
import kotlin.math.abs

/** A snapshot of feet-relative part transforms, in PlayerPose's stable part order. */
class PoseFrame(val tick: Long, val feet: Vec3, parts: List<PartBox>) {
    private val captured = parts.map(::copyPart)
    // PartBox.frame exposes a mutable JOML matrix through a read-only interface.
    val parts: List<PartBox> get() = captured.map(::copyPart)

    val bounds: AABB = captured.map { part ->
        val m = part.frame
        fun extent(axis: Int) = abs(m.get(0, axis)) * part.halfX +
            abs(m.get(1, axis)) * part.halfY + abs(m.get(2, axis)) * part.halfZ
        val x = feet.x + m.m30()
        val y = feet.y + m.m31()
        val z = feet.z + m.m32()
        val dx = extent(0)
        val dy = extent(1)
        val dz = extent(2)
        AABB(x - dx, y - dy, z - dz, x + dx, y + dy, z + dz)
    }.reduceOrNull(AABB::minmax) ?: AABB(feet, feet)

    fun predictNext(previous: PoseFrame): PoseFrame {
        require(previous.tick < tick) { "Previous pose must have an earlier tick" }
        require(previous.captured.size == captured.size) { "Pose part counts must match" }
        val step = 1.0 / (tick - previous.tick)
        val nextFeet = feet.add(feet.subtract(previous.feet).scale(step))
        val nextParts = captured.mapIndexed { index, part ->
            val before = previous.captured[index].frame
            val now = part.frame
            val rotation = now.getNormalizedRotation(Quaterniond()).normalize()
            val delta = before.getNormalizedRotation(Quaterniond()).normalize().invert().mul(rotation)
            // Slerp from identity chooses the shortest arc for one tick of the local delta.
            rotation.mul(Quaterniond().slerp(delta, step)).normalize()
            val transform = Matrix4d().rotation(rotation).setTranslation(
                now.m30() + (now.m30() - before.m30()) * step,
                now.m31() + (now.m31() - before.m31()) * step,
                now.m32() + (now.m32() - before.m32()) * step
            )
            PartBox(part.head, transform, part.halfX, part.halfY, part.halfZ)
        }
        return PoseFrame(tick + 1, nextFeet, nextParts)
    }

    fun clip(start: Vec3, end: Vec3): Hit? = Hitboxes.clip(captured, feet, start, end)

    private fun copyPart(part: PartBox) =
        PartBox(part.head, Matrix4d(part.frame), part.halfX, part.halfY, part.halfZ)
}
