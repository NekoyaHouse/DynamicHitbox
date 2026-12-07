package dev.dhb.pose

import com.google.gson.JsonParseException
import com.mojang.authlib.properties.Property
import dev.dhb.geometry.PartBox
import net.minecraft.core.Direction
import net.minecraft.server.level.ServerPlayer
import net.minecraft.util.GsonHelper
import net.minecraft.util.Mth
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.HumanoidArm
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.Pose
import net.minecraft.world.entity.WalkAnimationState
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.player.PlayerModelPart
import net.minecraft.world.item.CrossbowItem
import net.minecraft.world.item.UseAnim
import net.minecraftforge.event.TickEvent
import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import org.joml.Matrix4d
import java.util.Base64
import java.util.UUID
import java.util.WeakHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sqrt

@Mod.EventBusSubscriber(modid = "dhb")
object PlayerPose {
    private const val PIXEL = 0.9375 / 16
    private const val PI_F = 3.1415927f
    private const val RAD = PI_F / 180f

    private class Gait(player: Player) {
        var x = player.x
        var y = player.y
        var z = player.z
        var dx = 0.0
        var dy = 0.0
        var dz = 0.0
        val walk = WalkAnimationState()
        var lastSentPhase = 0f
    }

    private val gaits = ThreadLocal.withInitial { WeakHashMap<Player, Gait>() }

    private class Skin(val property: Property?, val slim: Boolean)
    private val skins = ThreadLocal.withInitial { WeakHashMap<Player, Skin>() }

    private fun slimArms(player: Player): Boolean {
        val property = player.gameProfile.properties["textures"].firstOrNull()
        val cache = skins.get()
        val previous = cache[player]
        if (previous != null && previous.property === property) return previous.slim
        val slim = resolveSlimArms(player.uuid, property?.value)
        cache[player] = Skin(property, slim)
        return slim
    }

    @JvmName("resolveSlimArms")
    internal fun resolveSlimArms(uuid: UUID, encoded: String?): Boolean =
        encoded?.let(::textureModel) ?: (Math.floorMod(uuid.hashCode(), 18) < 9)

    private fun textureModel(encoded: String): Boolean? {
        if (encoded.length > 32767) return null
        return try {
            val json = GsonHelper.parse(Base64.getDecoder().decode(encoded).toString(Charsets.UTF_8))
            val textures = GsonHelper.getAsJsonObject(json, "textures")
            val skin = GsonHelper.getAsJsonObject(textures, "SKIN")
            if (!skin.has("metadata")) false else GsonHelper.getAsString(GsonHelper.getAsJsonObject(skin, "metadata"), "model", "default") == "slim"
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: JsonParseException) {
            null
        }
    }

    @SubscribeEvent
    @JvmStatic
    fun onPlayerTick(event: TickEvent.PlayerTickEvent) {
        val player = event.player
        if (event.phase != TickEvent.Phase.START) return
        if (player.level().isClientSide) {
            GaitNetwork.tickClient(player)
            return
        }
        val gait = gaits.get().getOrPut(player) { Gait(player) }
        gait.dx = player.x - gait.x
        gait.dy = player.y - gait.y
        gait.dz = player.z - gait.z
        gait.x = player.x
        gait.y = player.y
        gait.z = player.z
        val distance = sqrt(gait.dx * gait.dx + gait.dz * gait.dz)
        gait.walk.update(if (player.isPassenger) 0f else (distance * 4).toFloat().coerceAtMost(1f), 0.4f)
        if (player is ServerPlayer && (player.tickCount + player.id) % 80 == 0 &&
            gait.walk.position() - gait.lastSentPhase > 0.01f) {
            GaitNetwork.correct(player, gait.walk)
            gait.lastSentPhase = gait.walk.position()
        }
    }

    private fun anchor(subject: ServerPlayer, viewer: ServerPlayer) {
        val gait = gaits.get().getOrPut(subject) { Gait(subject) }
        GaitNetwork.anchor(subject, viewer, gait.walk)
    }

    @SubscribeEvent @JvmStatic
    fun onTracking(event: PlayerEvent.StartTracking) {
        val player = event.target as? ServerPlayer ?: return
        anchor(player, event.entity as? ServerPlayer ?: return)
    }

    @SubscribeEvent @JvmStatic
    fun onLogin(event: PlayerEvent.PlayerLoggedInEvent) {
        val player = event.entity as? ServerPlayer ?: return
        anchor(player, player)
    }

    @SubscribeEvent @JvmStatic
    fun onRespawn(event: PlayerEvent.PlayerRespawnEvent) {
        val player = event.entity as? ServerPlayer ?: return
        anchor(player, player)
    }

    @SubscribeEvent @JvmStatic
    fun onDimensionChanged(event: PlayerEvent.PlayerChangedDimensionEvent) {
        val player = event.entity as? ServerPlayer ?: return
        val gait = gaits.get().getOrPut(player) { Gait(player) }
        gait.x = player.x
        gait.y = player.y
        gait.z = player.z
        anchor(player, player)
    }

    internal class Joint(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
        var pitch = 0f
        var yaw = 0f
        var roll = 0f

        fun box(root: Matrix4d, cx: Double, cy: Int, hx: Double, hy: Int, hz: Int, head: Boolean = false): PartBox {
            val center = Matrix4d(root).translate(x * PIXEL, y * PIXEL, z * PIXEL)
                .rotateZYX(roll.toDouble(), yaw.toDouble(), pitch.toDouble())
                .translate(cx * PIXEL, cy * PIXEL, 0.0)
            return PartBox(head, center, hx * PIXEL, hy * PIXEL, hz * PIXEL)
        }
    }

    private enum class Grip(val twoHanded: Boolean = false) {
        EMPTY, ITEM, BLOCK, SPEAR, BRUSH, SPYGLASS, HORN, BOW(true), HOLD(true), CHARGE(true)
    }

    private fun grip(player: Player, hand: InteractionHand): Grip {
        val stack = player.getItemInHand(hand)
        if (stack.isEmpty) return Grip.EMPTY
        if (player.usedItemHand == hand && player.useItemRemainingTicks > 0) {
            return when (stack.useAnimation) {
                UseAnim.BLOCK -> Grip.BLOCK
                UseAnim.BOW -> Grip.BOW
                UseAnim.SPEAR -> Grip.SPEAR
                UseAnim.CROSSBOW -> Grip.CHARGE
                UseAnim.SPYGLASS -> Grip.SPYGLASS
                UseAnim.TOOT_HORN -> Grip.HORN
                UseAnim.BRUSH -> Grip.BRUSH
                else -> Grip.ITEM
            }
        }
        return if (!player.swinging && stack.item is CrossbowItem && CrossbowItem.isCharged(stack)) Grip.HOLD else Grip.ITEM
    }

    private fun armPose(player: Player, head: Joint, arm: Joint, other: Joint, sign: Float, grip: Grip) {
        when (grip) {
            Grip.EMPTY -> Unit
            Grip.ITEM -> arm.pitch = arm.pitch * 0.5f - PI_F / 10
            Grip.BRUSH -> arm.pitch = arm.pitch * 0.5f - PI_F / 5
            Grip.SPEAR -> arm.pitch = arm.pitch * 0.5f - PI_F
            Grip.BLOCK -> {
                arm.pitch = arm.pitch * 0.5f - PI_F * 0.3f
                arm.yaw = -sign * PI_F / 6
            }
            Grip.SPYGLASS -> {
                val offset = if (player.isCrouching) PI_F / 12 else 0f
                arm.pitch = (head.pitch - 1.9198622f - offset).coerceIn(-2.4f, 3.3f)
                arm.yaw = head.yaw - sign * PI_F / 12
            }
            Grip.HORN -> {
                arm.pitch = head.pitch.coerceIn(-1.2f, 1.2f) - 1.4835298f
                arm.yaw = head.yaw - sign * PI_F / 6
            }
            Grip.BOW -> {
                arm.yaw = head.yaw - sign * 0.1f
                other.yaw = head.yaw + sign * 0.5f
                arm.pitch = head.pitch - PI_F / 2
                other.pitch = arm.pitch
            }
            Grip.HOLD -> {
                arm.yaw = head.yaw - sign * 0.3f
                other.yaw = head.yaw + sign * 0.6f
                arm.pitch = head.pitch - PI_F / 2 + 0.1f
                other.pitch = head.pitch - 1.5f
            }
            Grip.CHARGE -> {
                val duration = CrossbowItem.getChargeDuration(player.useItem).coerceAtLeast(1)
                val charge = (player.ticksUsingItem.toFloat() / duration).coerceIn(0f, 1f)
                arm.yaw = -sign * 0.8f
                arm.pitch = -0.97079635f
                other.yaw = sign * Mth.lerp(charge, 0.4f, 0.85f)
                other.pitch = Mth.lerp(charge, arm.pitch, -PI_F / 2)
            }
        }
    }

    private fun attack(progress: Float, head: Joint, body: Joint, right: Joint, left: Joint, rightSwing: Boolean) {
        if (progress <= 0f) return
        val arm = if (rightSwing) right else left
        body.yaw = Mth.sin(sqrt(progress) * 2 * PI_F) * (if (rightSwing) 0.2f else -0.2f)
        right.x = -5 * Mth.cos(body.yaw)
        left.x = -right.x
        right.z = 5 * Mth.sin(body.yaw)
        left.z = -right.z
        right.yaw += body.yaw
        left.yaw += body.yaw
        left.pitch += body.yaw
        val remaining = 1f - progress
        val eased = 1f - remaining * remaining * remaining * remaining
        val swing = Mth.sin(progress * PI_F)
        arm.pitch -= Mth.sin(eased * PI_F) * 1.2f + swing * (0.7f - head.pitch) * 0.75f
        arm.yaw += body.yaw * 2
        arm.roll -= swing * 0.4f
    }

    private fun bob(arm: Joint, age: Float, sign: Float) {
        arm.roll += sign * (Mth.cos(age * 0.09f) + 1f) * 0.05f
        arm.pitch += sign * Mth.sin(age * 0.067f) * 0.05f
    }

    private fun blendAngle(amount: Float, start: Float, end: Float): Float {
        var delta = (end - start) % (2 * PI_F)
        if (delta < -PI_F) delta += 2 * PI_F
        if (delta >= PI_F) delta -= 2 * PI_F
        return start + amount * delta
    }

    private fun stroke(arm: Joint, phase: Float, amount: Float, right: Boolean) {
        val pitch: Float
        val roll: Float
        when {
            phase < 14 -> {
                pitch = 0f
                val arc = 1.8707964f * phase * (phase - 65) / (14 * (14 - 65))
                roll = if (right) PI_F - arc else PI_F + arc
            }
            phase < 22 -> {
                val t = (phase - 14) / 8
                pitch = PI_F / 2 * t
                roll = if (right) 1.2707963f + 1.8707964f * t else 5.012389f - 1.8707964f * t
            }
            else -> {
                pitch = PI_F / 2 * (26 - phase) / 4
                roll = PI_F
            }
        }
        if (right) {
            arm.pitch = Mth.lerp(amount, arm.pitch, pitch)
            arm.yaw = Mth.lerp(amount, arm.yaw, PI_F)
            arm.roll = Mth.lerp(amount, arm.roll, roll)
        } else {
            arm.pitch = blendAngle(amount, arm.pitch, pitch)
            arm.yaw = blendAngle(amount, arm.yaw, PI_F)
            arm.roll = blendAngle(amount, arm.roll, roll)
        }
    }

    private fun root(player: Player, bodyYaw: Float, swim: Float, inverted: Boolean, gait: Gait?): Matrix4d {
        val result = Matrix4d()
        if (player.isCrouching) result.translation(0.0, -0.125, 0.0)
        val sleeping = player.pose == Pose.SLEEPING
        val bed = if (sleeping) player.bedOrientation else null
        if (bed != null) {
            val offset = 0.1 - player.getEyeHeight(Pose.STANDING)
            result.translate(bed.stepX * offset, 0.0, bed.stepZ * offset)
        }
        val yaw = bodyYaw + if (player.isFullyFrozen) cos(player.tickCount * 3.25) * PI * 0.4 else 0.0
        if (!sleeping) result.rotateY(Math.toRadians(180 - yaw))
        when {
            player.deathTime > 0 -> result.rotateZ(sqrt(player.deathTime * 0.08).coerceAtMost(1.0) * PI / 2)
            player.isAutoSpinAttack -> result.rotateX(Math.toRadians(-90.0 - player.xRot))
                .rotateY(Math.toRadians((player.tickCount + 1.0) * -75))
            sleeping -> {
                val angle = when (bed) {
                    Direction.SOUTH -> 90.0
                    Direction.WEST -> 0.0
                    Direction.NORTH -> 270.0
                    Direction.EAST -> 180.0
                    else -> yaw
                }
                result.rotateY(Math.toRadians(angle)).rotateZ(PI / 2).rotateY(3 * PI / 2)
            }
            inverted -> result.translate(0.0, player.bbHeight + 0.1, 0.0).rotateZ(PI)
        }
        if (player.isFallFlying) {
            val ticks = player.fallFlyingTicks + 1.0
            if (!player.isAutoSpinAttack) {
                result.rotateX(Math.toRadians(-90.0 - player.xRot) * (ticks * ticks / 100).coerceAtMost(1.0))
            }
            val view = player.getViewVector(1f)
            val dx = gait?.dx ?: player.deltaMovement.x
            val dz = gait?.dz ?: player.deltaMovement.z
            val cross = dx * view.z - dz * view.x
            if (cross != 0.0) result.rotateY(atan2(cross, dx * view.x + dz * view.z))
        } else if (swim > 0f) {
            val tilt = if (player.isInWater) -90.0 - player.xRot else -90.0
            result.rotateX(Math.toRadians(tilt) * swim)
            if (player.isVisuallySwimming) result.translate(0.0, -1.0, 0.3)
        }
        return modelRoot(result)
    }

    @JvmName("modelRoot")
    internal fun modelRoot(entityFrame: Matrix4d): Matrix4d = entityFrame.rotateZ(PI).translate(0.0, -1.501 * 0.9375, 0.0)

    @JvmStatic
    fun boxes(player: Player): List<PartBox> {
        val vehicle = player.vehicle
        val sitting = vehicle?.shouldRiderSit() == true
        val client = player.level().isClientSide
        // Movement packets change yRot before the next Player.serverAiStep copies it to yHeadRot.
        val headYaw = if (!client && player.isAlive && !player.isSleeping) player.yRot else player.yHeadRot
        var bodyYaw = player.yBodyRot
        if (sitting && vehicle is LivingEntity) {
            val diff = Mth.wrapDegrees(headYaw - vehicle.yBodyRot).coerceIn(-85f, 85f)
            bodyYaw = headYaw - diff + if (abs(diff) > 50) diff * 0.2f else 0f
        }
        val name = player.gameProfile.name
        val inverted = (name == "Dinnerbone" || name == "Grumm") && player.isModelPartShown(PlayerModelPart.CAPE)
        val gait = if (client) null else gaits.get()[player]
        val walk = gait?.walk ?: player.walkAnimation
        val moving = !sitting && player.isAlive
        val stride = if (moving) walk.position() else 0f
        val speed = if (moving) walk.speed().coerceAtMost(1f) else 0f
        val swim = player.getSwimAmount(1f)
        val flying = player.fallFlyingTicks > 4
        val crouch = player.isCrouching
        val head = Joint(y = if (crouch) 4.2f else 0f)
        val angles = if (inverted) -RAD else RAD
        head.yaw = Mth.wrapDegrees(headYaw - bodyYaw) * angles
        head.pitch = when {
            flying -> -PI_F / 4
            swim > 0f && player.isVisuallySwimming -> blendAngle(swim, player.xRot * angles, -PI_F / 4)
            else -> player.xRot * angles
        }
        val body = Joint(y = if (crouch) 3.2f else 0f)
        val shoulder = if (crouch) 5.2f else 2f
        val right = Joint(-5f, shoulder)
        val left = Joint(5f, shoulder)
        val hip = if (crouch) 12.2f else 12f
        val back = if (crouch) 4f else 0f
        val rightLeg = Joint(-1.9f, hip, back)
        val leftLeg = Joint(1.9f, hip, back)
        val damping = if (flying) {
            val squared = if (gait == null) player.deltaMovement.lengthSqr() else gait.dx * gait.dx + gait.dy * gait.dy + gait.dz * gait.dz
            val factor = squared.toFloat() / 0.2f
            (factor * factor * factor).coerceAtLeast(1f)
        } else 1f
        right.pitch = Mth.cos(stride * 0.6662f + PI_F) * speed / damping
        left.pitch = Mth.cos(stride * 0.6662f) * speed / damping
        rightLeg.pitch = if (sitting) -1.4137167f else left.pitch * 1.4f
        leftLeg.pitch = if (sitting) -1.4137167f else right.pitch * 1.4f
        rightLeg.yaw = if (sitting) PI_F / 10 else 0.005f
        rightLeg.roll = if (sitting) PI_F / 40 else 0.005f
        leftLeg.yaw = -rightLeg.yaw
        leftLeg.roll = -rightLeg.roll
        if (sitting) {
            right.pitch -= PI_F / 5
            left.pitch -= PI_F / 5
        }

        val main = grip(player, InteractionHand.MAIN_HAND)
        val off = if (!main.twoHanded) grip(player, InteractionHand.OFF_HAND) else if (player.offhandItem.isEmpty) Grip.EMPTY else Grip.ITEM
        val rightMain = player.mainArm == HumanoidArm.RIGHT
        val rightGrip = if (rightMain) main else off
        val leftGrip = if (rightMain) off else main
        if (player.isUsingItem) {
            if ((player.usedItemHand == InteractionHand.MAIN_HAND) == rightMain) armPose(player, head, right, left, 1f, rightGrip)
            else armPose(player, head, left, right, -1f, leftGrip)
        } else if (rightMain != off.twoHanded) {
            armPose(player, head, left, right, -1f, leftGrip)
            armPose(player, head, right, left, 1f, rightGrip)
        } else {
            armPose(player, head, right, left, 1f, rightGrip)
            armPose(player, head, left, right, -1f, leftGrip)
        }
        val progress = player.attackAnim
        val rightSwing = (player.swingingArm == InteractionHand.MAIN_HAND) == rightMain
        attack(progress, head, body, right, left, rightSwing)
        if (crouch) {
            body.pitch = 0.5f
            right.pitch += 0.4f
            left.pitch += 0.4f
        }
        val age = player.tickCount + 1f
        if (rightGrip != Grip.SPYGLASS) bob(right, age, 1f)
        if (leftGrip != Grip.SPYGLASS) bob(left, age, -1f)
        if (swim > 0f) {
            if (!player.isUsingItem) {
                if (!rightSwing || progress <= 0f) stroke(right, stride % 26, swim, true)
                if (rightSwing || progress <= 0f) stroke(left, stride % 26, swim, false)
            }
            rightLeg.pitch = Mth.lerp(swim, rightLeg.pitch, 0.3f * Mth.cos(stride / 3))
            leftLeg.pitch = Mth.lerp(swim, leftLeg.pitch, 0.3f * Mth.cos(stride / 3 + PI_F))
        }

        val root = root(player, bodyYaw, swim, inverted, gait)
        return modelBoxes(root, slimArms(player), head, body, right, left, rightLeg, leftLeg)
    }

    @JvmName("modelBoxes")
    internal fun modelBoxes(root: Matrix4d, slim: Boolean, head: Joint, body: Joint, right: Joint,
                            left: Joint, rightLeg: Joint, leftLeg: Joint): List<PartBox> {
        val armHalf = if (slim) 1.5 else 2.0
        val armCenter = armHalf - 1.0
        return listOf(
            head.box(root, 0.0, -4, 4.0, 4, 4, true), body.box(root, 0.0, 6, 4.0, 6, 2),
            right.box(root, -armCenter, 4, armHalf, 6, 2), left.box(root, armCenter, 4, armHalf, 6, 2),
            rightLeg.box(root, 0.0, 6, 2.0, 6, 2), leftLeg.box(root, 0.0, 6, 2.0, 6, 2)
        )
    }
}
