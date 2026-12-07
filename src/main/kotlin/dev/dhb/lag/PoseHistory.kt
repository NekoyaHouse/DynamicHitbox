package dev.dhb.lag

import dev.dhb.geometry.Hit
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3

/** END-of-tick samples. A shot's live pose is never written into the ring. */
internal class PoseHistory(maxHistoryTicks: Int) {
    private val frames = arrayOfNulls<PoseFrame>(maxOf(2, maxHistoryTicks + 1))
    private var newest = Long.MIN_VALUE
    private var predictionSource: PoseFrame? = null
    private var prediction: PoseFrame? = null

    fun record(frame: PoseFrame) {
        if (newest == frame.tick) return
        if (frame.tick != newest + 1) frames.fill(null)
        frames[index(frame.tick)] = frame
        newest = frame.tick
        predictionSource = null
        prediction = null
    }

    private fun index(tick: Long) = Math.floorMod(tick, frames.size)

    private fun sample(tick: Long) = frames[index(tick)]?.takeIf { it.tick == tick }

    private fun predictedFrame(current: PoseFrame, previous: PoseFrame): PoseFrame {
        if (predictionSource !== current) {
            prediction = current.predictNext(previous)
            predictionSource = current
        }
        return checkNotNull(prediction)
    }

    private inline fun visit(current: PoseFrame, ticks: Int, predict: Boolean, accept: (PoseFrame) -> Unit) {
        accept(current)
        val previous = sample(current.tick - 1) ?: return
        if (newest != current.tick && newest != previous.tick) return
        for (age in 1..minOf(ticks, frames.lastIndex)) {
            accept(sample(current.tick - age) ?: break)
        }
        if (predict) accept(predictedFrame(current, previous))
    }

    fun clip(current: PoseFrame, ticks: Int, predict: Boolean, start: Vec3, end: Vec3): Hit? {
        var best: Hit? = null
        var distance = Double.POSITIVE_INFINITY
        visit(current, ticks, predict) { frame ->
            val hit = frame.clip(start, end) ?: return@visit
            val hitDistance = start.distanceToSqr(hit.point)
            if (hitDistance < distance) {
                best = hit
                distance = hitDistance
            }
        }
        return best
    }

    fun intersects(current: PoseFrame, ticks: Int, predict: Boolean, bounds: AABB): Boolean {
        // AABB.intersects excludes touching faces; a ray on a part face can still hit.
        visit(current, ticks, predict) { frame ->
            val box = frame.bounds
            if (box.minX <= bounds.maxX && box.maxX >= bounds.minX &&
                box.minY <= bounds.maxY && box.maxY >= bounds.minY &&
                box.minZ <= bounds.maxZ && box.maxZ >= bounds.minZ) return true
        }
        return false
    }
}
