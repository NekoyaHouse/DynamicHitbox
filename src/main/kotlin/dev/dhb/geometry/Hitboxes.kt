package dev.dhb.geometry

import dev.dhb.pose.PlayerPose
import net.minecraft.world.entity.Pose
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.CrossbowItem
import net.minecraft.world.item.ItemStack
import net.minecraft.world.phys.Vec3
import java.util.WeakHashMap

data class Hit(val point: Vec3, val head: Boolean)

object Hitboxes {
    private class Snapshot(player: Player, val boxes: List<PartBox>) {
        val tick = player.tickCount
        val pose: Pose = player.pose
        val pitch = player.xRot
        val yaw = player.yRot
        val headYaw = player.yHeadRot
        val bodyYaw = player.yBodyRot
        val hand: InteractionHand = player.usedItemHand
        val useTicks = player.useItemRemainingTicks
        val swing = player.swinging
        val main = player.mainHandItem
        val off = player.offhandItem
        val mainCharged = charged(main)
        val offCharged = charged(off)

        fun matches(p: Player) = tick == p.tickCount && pose == p.pose && pitch == p.xRot && yaw == p.yRot &&
            headYaw == p.yHeadRot && bodyYaw == p.yBodyRot && hand == p.usedItemHand && useTicks == p.useItemRemainingTicks &&
            swing == p.swinging && main === p.mainHandItem && off === p.offhandItem &&
            mainCharged == charged(main) && offCharged == charged(off)

        private fun charged(stack: ItemStack) = stack.item is CrossbowItem && CrossbowItem.isCharged(stack)
    }
    private val snapshots = ThreadLocal.withInitial { WeakHashMap<Player, Snapshot>() }

    @JvmStatic fun boxes(player: Player): List<PartBox> {
        val cache = snapshots.get()
        val previous = cache[player]
        if (previous != null && previous.matches(player)) return previous.boxes
        val parts = PlayerPose.boxes(player)
        cache[player] = Snapshot(player, parts)
        return parts
    }

    @JvmStatic fun clip(player: Player, start: Vec3, end: Vec3): Hit? =
        clip(boxes(player), player.position(), start, end)

    @JvmStatic fun clip(parts: List<PartBox>, feet: Vec3, start: Vec3, end: Vec3): Hit? {
        val x = start.x - feet.x
        val y = start.y - feet.y
        val z = start.z - feet.z
        val dx = end.x - start.x
        val dy = end.y - start.y
        val dz = end.z - start.z
        var nearest = Double.POSITIVE_INFINITY
        var head = false
        for (box in parts) {
            val t = box.entry(x, y, z, dx, dy, dz)
            if (t < nearest) {
                nearest = t
                head = box.head
            }
        }
        return if (nearest.isFinite()) Hit(start.add(nearest * dx, nearest * dy, nearest * dz), head) else null
    }
}
