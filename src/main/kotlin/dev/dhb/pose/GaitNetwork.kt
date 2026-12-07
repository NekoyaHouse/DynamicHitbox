package dev.dhb.pose

import net.minecraft.network.FriendlyByteBuf
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.WalkAnimationState
import net.minecraft.world.entity.player.Player
import net.minecraftforge.common.util.LogicalSidedProvider
import net.minecraftforge.fml.LogicalSide
import net.minecraftforge.network.NetworkDirection
import net.minecraftforge.network.PacketDistributor
import net.minecraftforge.network.simple.SimpleChannel
import java.util.WeakHashMap
import kotlin.math.abs

object GaitNetwork {
    private lateinit var channel: SimpleChannel
    private class Anchor(val entityId: Int, val phase: Float, val speed: Float, val initial: Boolean)

    @JvmStatic
    fun register(network: SimpleChannel) {
        channel = network
        network.messageBuilder(Anchor::class.java, 0, NetworkDirection.PLAY_TO_CLIENT)
            .encoder { anchor, buf ->
                buf.writeVarInt(anchor.entityId)
                buf.writeFloat(anchor.phase)
                buf.writeFloat(anchor.speed)
                buf.writeBoolean(anchor.initial)
            }
            .decoder { buf: FriendlyByteBuf -> Anchor(buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readBoolean()) }
            .consumerMainThread { anchor, _ ->
                val level = LogicalSidedProvider.CLIENTWORLD.get(LogicalSide.CLIENT).orElse(null)
                val player = level?.getEntity(anchor.entityId) as? Player
                if (player != null) pending[player] = anchor
            }.add()
    }

    internal fun anchor(subject: ServerPlayer, viewer: ServerPlayer, walk: WalkAnimationState) {
        channel.send(PacketDistributor.PLAYER.with { viewer }, Anchor(subject.id, walk.position(), walk.speed(), true))
    }

    internal fun correct(player: ServerPlayer, walk: WalkAnimationState) {
        channel.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with { player }, Anchor(player.id, walk.position(), walk.speed(), false))
    }

    // Main client thread only. Keys expire with their world and tracking lifetime.
    private val pending = WeakHashMap<Player, Anchor>()
    private val corrections = WeakHashMap<Player, Correction>()

    private class Correction(val step: Float, var ticks: Int)

    internal fun tickClient(player: Player) {
        val walk = player.walkAnimation
        val anchor = pending.remove(player)
        if (anchor != null) {
            corrections.remove(player)
            val error = anchor.phase - walk.position()
            if (anchor.initial) {
                shiftPhase(walk, error, anchor.speed)
            } else if (abs(error) > 0.025f) {
                corrections[player] = Correction(error / 8, 8)
            }
        }
        val correction = corrections[player] ?: return
        shiftPhase(walk, correction.step, walk.speed())
        if (--correction.ticks == 0) corrections.remove(player)
    }

    // 1.20.1 has no phase setter. Advance the accumulator, then restore both interpolation speeds.
    @JvmName("shiftPhase")
    internal fun shiftPhase(walk: WalkAnimationState, delta: Float, speed: Float) {
        walk.setSpeed(walk.speed(0f))
        walk.update(delta, 1f)
        walk.setSpeed(speed)
    }
}
