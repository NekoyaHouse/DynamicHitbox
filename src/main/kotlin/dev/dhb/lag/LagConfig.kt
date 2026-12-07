package dev.dhb.lag

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraftforge.event.server.ServerAboutToStartEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.fml.loading.FMLPaths
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW

data class LagSettings(val mode: String = "tacz", val maxHistoryTicks: Int = 6,
                       val fullCompensationPingMs: Int = 300, val predictOneTick: Boolean = false) {
    init {
        require(mode == "tacz" || mode == "native") { "mode must be tacz or native" }
        require(maxHistoryTicks in 0..120) { "maxHistoryTicks must be between 0 and 120" }
        require(fullCompensationPingMs > 0) { "fullCompensationPingMs must be positive" }
    }

    val native get() = mode == "native"
    fun historyFor(pingMs: Int): Int =
        (pingMs.coerceIn(0, fullCompensationPingMs).toLong() * maxHistoryTicks / fullCompensationPingMs).toInt()
}

@Mod.EventBusSubscriber(modid = "dhb")
object LagConfig {
    private const val DEFAULT_JSON = """{
  "mode": "tacz",
  "maxHistoryTicks": 6,
  "fullCompensationPingMs": 300,
  "predictOneTick": false
}
"""
    val settings by lazy { read(FMLPaths.CONFIGDIR.get().resolve("dhb-lag-compensation.json")) }

    @JvmStatic @SubscribeEvent
    fun onServerStarting(event: ServerAboutToStartEvent) { settings }

    @JvmStatic fun read(path: Path): LagSettings {
        if (Files.notExists(path)) Files.writeString(path, DEFAULT_JSON, CREATE_NEW)
        try {
            val json = Files.newBufferedReader(path).use { JsonParser.parseReader(it).asJsonObject }
            val defaults = LagSettings()
            val mode = json.get("mode")?.let {
                require(it.isJsonPrimitive && it.asJsonPrimitive.isString) { "mode must be a string" }
                it.asString
            } ?: defaults.mode
            val predict = json.get("predictOneTick")?.let {
                require(it.isJsonPrimitive && it.asJsonPrimitive.isBoolean) { "predictOneTick must be a boolean" }
                it.asBoolean
            } ?: defaults.predictOneTick
            return LagSettings(mode, json.integer("maxHistoryTicks", defaults.maxHistoryTicks),
                json.integer("fullCompensationPingMs", defaults.fullCompensationPingMs), predict)
        } catch (ex: RuntimeException) {
            throw IllegalArgumentException("Invalid DHB configuration in $path: ${ex.message}", ex)
        }
    }

    private fun JsonObject.integer(key: String, fallback: Int): Int {
        val field = get(key) ?: return fallback
        require(field.isJsonPrimitive && field.asJsonPrimitive.isNumber) { "$key must be an integer" }
        return field.asString.toIntOrNull() ?: throw IllegalArgumentException("$key must be a 32-bit integer")
    }
}
