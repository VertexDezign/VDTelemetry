package net.vertexdezign.vdt.desktop

import net.vertexdezign.vdt.ChannelStat
import net.vertexdezign.vdt.ModFormat
import net.vertexdezign.vdt.WakeLockReport
import net.vertexdezign.vdt.WakeLockRoute
import java.net.InetAddress
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.getLastModifiedTime

/**
 * How a channel file is doing, judged from the cadence the server measured. Only the telemetry file is
 * written on a timer; most channels are written when something changes, so a quiet one is the normal
 * course and not a fault — which is why it is not called stalled.
 */
enum class ChannelHealth {
  /** Written within a few of its own intervals. */
  Live,

  /** Written before, but not lately. */
  Quiet,

  /** Not written since the server started watching: off, not installed, or no game running. */
  NotWritten,
}

/** A write this recent counts as live whatever the channel's cadence: a slow channel is still alive. */
internal const val LIVE_FLOOR_MS = 5_000L

/** How many of its own intervals a channel may miss before it is quiet. */
internal const val LIVE_INTERVALS = 3

fun ChannelStat.health(nowMs: Long): ChannelHealth {
  val last = lastWriteEpochMs ?: return ChannelHealth.NotWritten
  val allowance = maxOf(LIVE_FLOOR_MS, ((meanIntervalMs ?: 0.0) * LIVE_INTERVALS).toLong())
  return if (nowMs - last <= allowance) ChannelHealth.Live else ChannelHealth.Quiet
}

/**
 * The [ModFormat] key of the channel file [channel] (a name as the server's cadence reports it), or null
 * for a file with no format of its own — the ground-layer planes, whose format is their catalogue's.
 */
fun formatKey(channel: String, telemetryFile: String): String? = when {
  channel == telemetryFile -> "telemetry"
  channel == "mapLayers/index.json" -> "mapLayers"
  '/' in channel || !channel.endsWith(".json") -> null
  else -> channel.removeSuffix(".json")
}

/** Whether the mod is writing the telemetry file — the one channel written on a timer. */
sealed interface ModStatus {
  /** Written lately. */
  data class Writing(val ageMs: Long) : ModStatus

  /** Written, but not lately: the game is closed, at a menu, or between maps. */
  data class Idle(val ageMs: Long) : ModStatus

  /** No telemetry file since the server started. */
  data object NotWritten : ModStatus

  companion object {
    fun of(telemetry: ChannelStat?, nowMs: Long): ModStatus {
      val last = telemetry?.lastWriteEpochMs ?: return NotWritten
      val age = (nowMs - last).coerceAtLeast(0)
      return if (telemetry.health(nowMs) == ChannelHealth.Live) Writing(age) else Idle(age)
    }
  }
}

/** Every channel whose format version does not match this build, with which side is behind. */
fun formatMismatches(versions: Map<String, String>): Map<String, ModFormat.Mismatch> =
  versions.mapNotNull { (channel, version) -> ModFormat.check(channel, version)?.let { channel to it } }.toMap()

/** How a dashboard says it keeps its screen on, reduced to what the Connect page shows. */
enum class ScreenOn {
  /** No report from that device yet. */
  NotReported,

  /** The dashboard's keep-the-screen-on switch is off. */
  Off,

  /** The Screen Wake Lock API holds the screen. */
  Held,

  /** The silent clip plays; Android ignores it, iPads keep the screen on for it. */
  VideoPlaying,

  /** The clip plays muted, which iOS lets sleep until the first touch. */
  VideoMuted,

  /** Wanted, but not held. */
  NotHeld,

  ;

  companion object {
    fun of(report: WakeLockReport?): ScreenOn = when {
      report == null -> NotReported
      !report.wanted -> Off
      !report.held -> NotHeld
      report.route == WakeLockRoute.ScreenApi -> Held
      report.muted -> VideoMuted
      else -> VideoPlaying
    }
  }
}

/** Whether [address] is this PC itself — a dashboard opened in the PC's own browser. */
fun isLoopback(address: String): Boolean = runCatching {
  // A literal only: a host name here would be resolved, and this runs on the UI thread.
  address.isNotEmpty() && (address[0].isDigit() || ':' in address) && InetAddress.getByName(address).isLoopbackAddress
}.getOrDefault(false)

/** How long ago [file] was last written, or null when there is no such file. */
fun fileAgeMs(file: Path, nowMs: Long = System.currentTimeMillis()): Long? = runCatching {
  if (file.exists()) (nowMs - file.getLastModifiedTime().toMillis()).coerceAtLeast(0) else null
}.getOrNull()
