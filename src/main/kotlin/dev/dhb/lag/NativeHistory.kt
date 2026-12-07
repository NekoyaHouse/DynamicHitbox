package dev.dhb.lag

import dev.dhb.geometry.Hit
import dev.dhb.geometry.Hitboxes
import dev.dhb.geometry.PartBox
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.minecraftforge.event.TickEvent
import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.ModList
import net.minecraftforge.fml.common.Mod
import java.util.WeakHashMap

@Mod.EventBusSubscriber(modid = "dhb")
object NativeHistory {
    private class Track(maxHistoryTicks: Int) {
        val history = PoseHistory(maxHistoryTicks)
        private var sourceParts: List<PartBox>? = null
        private var current: PoseFrame? = null

        fun current(player: Player, tick: Long): PoseFrame {
            val parts = Hitboxes.boxes(player)
            val feet = player.position()
            val cached = current
            if (cached != null && sourceParts === parts && cached.tick == tick && cached.feet == feet) return cached
            return PoseFrame(tick, feet, parts).also {
                sourceParts = parts
                current = it
            }
        }
    }

    // Only the logical server thread accesses a track. No value retains the weak player key.
    private val tracks = WeakHashMap<Player, Track>()
    private val taczLoaded by lazy { ModList.get().isLoaded("tacz") }

    @SubscribeEvent @JvmStatic
    fun onPlayerTick(event: TickEvent.PlayerTickEvent) {
        if (event.phase != TickEvent.Phase.END) return
        val player = event.player as? ServerPlayer ?: return
        val server = player.serverLevel().server
        if (!server.isSameThread || !taczLoaded) return
        val settings = LagConfig.settings
        if (!settings.native) return
        if (!player.isAlive || player.isRemoved) {
            tracks.remove(player)
            return
        }
        val track = tracks.getOrPut(player) { Track(settings.maxHistoryTicks) }
        track.history.record(track.current(player, server.tickCount.toLong()))
    }

    @JvmStatic fun invalidate(player: ServerPlayer) {
        val server = player.serverLevel().server
        if (server.isSameThread) tracks.remove(player) else server.execute { tracks.remove(player) }
    }

    @SubscribeEvent @JvmStatic
    fun onLogout(event: PlayerEvent.PlayerLoggedOutEvent) { (event.entity as? ServerPlayer)?.let(::invalidate) }

    @SubscribeEvent @JvmStatic
    fun onClone(event: PlayerEvent.Clone) { (event.original as? ServerPlayer)?.let(::invalidate) }

    @SubscribeEvent @JvmStatic
    fun onRespawn(event: PlayerEvent.PlayerRespawnEvent) { (event.entity as? ServerPlayer)?.let(::invalidate) }

    @SubscribeEvent @JvmStatic
    fun onDimension(event: PlayerEvent.PlayerChangedDimensionEvent) { (event.entity as? ServerPlayer)?.let(::invalidate) }

    private inline fun <T> query(player: Player, shooter: Entity?, fallback: T,
                                 action: (PoseHistory, PoseFrame, Int, Boolean) -> T): T {
        val server = (player.level() as? ServerLevel)?.server ?: return fallback
        if (!server.isSameThread || player.isRemoved || !player.isAlive || !taczLoaded) return fallback
        val settings = LagConfig.settings
        if (!settings.native) return fallback
        // Other server-side Player implementations have a live pose but no sampled ServerPlayer ticks.
        val track = tracks.getOrPut(player) { Track(if (player is ServerPlayer) settings.maxHistoryTicks else 0) }
        val ticks = settings.historyFor((shooter as? ServerPlayer)?.latency ?: 0)
        return action(track.history, track.current(player, server.tickCount.toLong()), ticks, settings.predictOneTick)
    }

    @JvmStatic fun clip(player: Player, shooter: Entity?, start: Vec3, end: Vec3): Hit? =
        query<Hit?>(player, shooter, null) { history, current, ticks, predict -> history.clip(current, ticks, predict, start, end) }

    @JvmStatic fun intersects(player: Player, shooter: Entity?, bounds: AABB): Boolean =
        query(player, shooter, false) { history, current, ticks, predict -> history.intersects(current, ticks, predict, bounds) }
}
