package dev.dhb.selection

import dev.dhb.geometry.Hitboxes
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.projectile.ProjectileUtil
import net.minecraft.world.level.Level
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.EntityHitResult
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import java.util.function.Predicate

object EntitySelection {
    // Two blocks cover a horizontal player's full body, including limbs beyond its indexed box.
    internal const val PLAYER_MARGIN = 2.0

    @JvmStatic fun candidates(level: Level, source: Entity?, bounds: AABB, start: Vec3, end: Vec3,
                           filter: Predicate<Entity>): List<Entity> {
        val playerBounds = AABB(start, end).inflate(PLAYER_MARGIN)
        return level.getEntities(source, bounds.minmax(playerBounds)) {
            val indexed = it.boundingBox
            (indexed.intersects(bounds) || (it is Player && indexed.intersects(playerBounds))) && filter.test(it)
        }
    }

    @JvmStatic fun pick(source: Entity, start: Vec3, end: Vec3, bounds: AABB, filter: Predicate<Entity>,
                        distanceSquared: Double): EntityHitResult? {
        var nearest = distanceSquared
        var selected: Entity? = null
        var location = start
        for (entity in candidates(source.level(), source, bounds, start, end, filter)) {
            val point: Vec3
            val inside: Boolean
            if (entity is Player) {
                point = Hitboxes.clip(entity, start, end)?.point ?: continue
                inside = start.distanceToSqr(point) == 0.0
            } else {
                val box = entity.boundingBox.inflate(entity.pickRadius.toDouble())
                inside = box.contains(start)
                point = box.clip(start, end).orElse(if (inside) start else null) ?: continue
            }

            if (inside) {
                if (nearest < 0.0) continue
                // A real player-part hit at the origin cannot be beaten. Keep vanilla's
                // zero-distance fallback for non-interactable entities sharing the mount.
                if (entity is Player && (entity.rootVehicle !== source.rootVehicle || entity.canRiderInteract())) {
                    return EntityHitResult(entity, start)
                }
                nearest = 0.0
            } else {
                val distance = start.distanceToSqr(point)
                if (distance >= nearest && nearest != 0.0) continue
                if (entity.rootVehicle === source.rootVehicle && !entity.canRiderInteract()) {
                    if (nearest != 0.0) continue
                } else {
                    nearest = distance
                }
            }
            selected = entity
            location = point
        }
        return selected?.let { EntityHitResult(it, location) }
    }

    @JvmStatic fun projectile(level: Level, source: Entity?, start: Vec3, end: Vec3, bounds: AABB,
                              filter: Predicate<Entity>, margin: Float): EntityHitResult? {
        var nearest = Double.MAX_VALUE
        var selected: Entity? = null
        var location = start
        for (entity in candidates(level, source, bounds, start, end, filter)) {
            val point = if (entity is Player) Hitboxes.clip(entity, start, end)?.point
                        else entity.boundingBox.inflate(margin.toDouble()).clip(start, end).orElse(null)
            if (point == null) continue
            val distance = start.distanceToSqr(point)
            if (distance < nearest) {
                nearest = distance
                selected = entity
                location = point
            }
        }
        // Vanilla's projectile overload reports the entity position, not the AABB intersection.
        return when (selected) {
            null -> null
            is Player -> EntityHitResult(selected, location)
            else -> EntityHitResult(selected)
        }
    }

    @JvmStatic fun canPickForAttack(attacker: ServerPlayer, target: Entity): Boolean {
        val reach = attacker.entityReach
        if (reach <= 0.0) return false
        val start = attacker.eyePosition
        val range = maxOf(reach, attacker.blockReach)
        val ray = attacker.getViewVector(1f).scale(range)
        val block = attacker.pick(range, 1f, false)
        val limit = if (block.type == HitResult.Type.MISS) range * range else start.distanceToSqr(block.location)
        val bounds = attacker.boundingBox.expandTowards(ray).inflate(1.0)
        val hit = ProjectileUtil.getEntityHitResult(attacker, start, start.add(ray), bounds,
            { !it.isSpectator && it.isPickable }, limit) ?: return false
        val distance = start.distanceToSqr(hit.location)
        return hit.entity === target && distance <= reach * reach && distance < limit
    }
}
