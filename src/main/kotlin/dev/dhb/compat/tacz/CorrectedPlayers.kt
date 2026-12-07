package dev.dhb.compat.tacz

import com.tacz.guns.util.HitboxHelper
import dev.dhb.geometry.Hit
import dev.dhb.geometry.Hitboxes
import dev.dhb.lag.LagConfig
import dev.dhb.lag.NativeHistory
import dev.dhb.selection.EntitySelection
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.projectile.Projectile
import net.minecraft.world.level.Level
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import java.util.WeakHashMap
import java.util.function.Predicate

object CorrectedPlayers {
    private class Correction(val offset: Vec3, val bounds: AABB)

    // No value retains its player or level. Cap latency buckets so many shooters cannot grow a target's cache.
    private class Positions {
        var time = Long.MIN_VALUE
        var tick = 0
        var bounds: AABB? = null
        var crouching = false
        var vehicleId = -1
        val buckets = IntArray(4)
        val corrections = arrayOfNulls<Correction>(buckets.size)
        var next = 0
    }

    private val positions = ThreadLocal.withInitial { WeakHashMap<Player, Positions>() }

    private fun nativeMode(level: Level) = !level.isClientSide && LagConfig.settings.native

    @JvmStatic fun clip(player: Player, owner: Entity?, start: Vec3, end: Vec3): Hit? {
        if (nativeMode(player.level())) return NativeHistory.clip(player, owner, start, end)
        val offset = correction(player, owner).offset
        val hit = Hitboxes.clip(player, start.subtract(offset), end.subtract(offset)) ?: return null
        return Hit(hit.point.add(offset), hit.head)
    }

    private fun correction(player: Player, owner: Entity?): Correction {
        // HitboxHelper rounds shooter ping to 50 ms ticks only for server-player pairs.
        val bucket = if (player is ServerPlayer && owner is ServerPlayer) ((owner.latency.toLong() + 25) / 50).toInt() else -1
        val entry = positions.get().getOrPut(player) { Positions() }
        val time = player.level().gameTime
        val bounds = player.boundingBox
        val vehicleId = player.vehicle?.id ?: -1
        if (entry.time != time || entry.tick != player.tickCount || entry.bounds !== bounds ||
            entry.crouching != player.isCrouching || entry.vehicleId != vehicleId) {
            entry.time = time
            entry.tick = player.tickCount
            entry.bounds = bounds
            entry.crouching = player.isCrouching
            entry.vehicleId = vehicleId
            entry.corrections.fill(null)
        } else {
            for (i in entry.buckets.indices) {
                if (entry.buckets[i] == bucket) entry.corrections[i]?.let { return it }
            }
        }
        val fixed = HitboxHelper.getFixedBoundingBox(player, owner)
        val shift = fixed.center.subtract(bounds.center)
        // TaCZ's upward 1/16 standing padding shifts the center, not the pose.
        val offset = if (entry.crouching) shift else shift.subtract(0.0, 1.0 / 32, 0.0)
        val correction = Correction(offset, bounds.move(offset))
        entry.buckets[entry.next] = bucket
        entry.corrections[entry.next] = correction
        entry.next = (entry.next + 1) % entry.buckets.size
        return correction
    }

    @JvmStatic fun candidates(level: Level, source: Entity?, bounds: AABB, filter: Predicate<Entity>,
                              bullet: Projectile, start: Vec3, end: Vec3): List<Entity> {
        val indexed = EntitySelection.candidates(level, source, bounds, start, end, filter)
        val owner = bullet.owner
        // A rewound rider can be several chunks from the current entity index.
        val rayBounds = AABB(start, end).inflate(EntitySelection.PLAYER_MARGIN)
        val native = nativeMode(level)
        var result: ArrayList<Entity>? = null
        for (player in level.players()) {
            val current = player.boundingBox
            if (player === source || player === owner || current.intersects(bounds) || current.intersects(rayBounds)) continue
            if (!filter.test(player)) continue
            val intersects = if (native) NativeHistory.intersects(player, owner, rayBounds)
                             else correction(player, owner).bounds.intersects(rayBounds)
            if (!intersects) continue
            if (result == null) result = ArrayList(indexed)
            result.add(player)
        }
        return result ?: indexed
    }
}
