package net.vertexdezign.vdt.desktop

import net.vertexdezign.vdt.ChannelStat
import net.vertexdezign.vdt.ModFormat
import net.vertexdezign.vdt.WakeLockReport
import net.vertexdezign.vdt.WakeLockRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StatusTest {
  private val now = 1_000_000L

  private fun stat(lastAgoMs: Long?, meanMs: Double? = null) = ChannelStat(
    name = "vdTelemetry.json",
    writes = if (lastAgoMs == null) 0 else 5,
    lastWriteEpochMs = lastAgoMs?.let { now - it },
    meanIntervalMs = meanMs,
  )

  @Test
  fun `a channel is live within a few of its intervals, and never stricter than the floor`() {
    assertEquals(ChannelHealth.Live, stat(lastAgoMs = 250, meanMs = 100.0).health(now))
    assertEquals(ChannelHealth.Live, stat(lastAgoMs = LIVE_FLOOR_MS - 1, meanMs = 100.0).health(now))
    assertEquals(ChannelHealth.Quiet, stat(lastAgoMs = LIVE_FLOOR_MS + 1, meanMs = 100.0).health(now))
    // A slow channel: 30 s apart is alive at 80 s, quiet at 100 s.
    assertEquals(ChannelHealth.Live, stat(lastAgoMs = 80_000, meanMs = 30_000.0).health(now))
    assertEquals(ChannelHealth.Quiet, stat(lastAgoMs = 100_000, meanMs = 30_000.0).health(now))
    // One write so far has no interval yet: the floor alone decides.
    assertEquals(ChannelHealth.Quiet, stat(lastAgoMs = 60_000).health(now))
    assertEquals(ChannelHealth.NotWritten, stat(lastAgoMs = null).health(now))
  }

  @Test
  fun `the mod is writing while the telemetry file is live`() {
    assertEquals(ModStatus.Writing(100), ModStatus.of(stat(lastAgoMs = 100, meanMs = 100.0), now))
    assertEquals(ModStatus.Idle(600_000), ModStatus.of(stat(lastAgoMs = 600_000, meanMs = 100.0), now))
    assertEquals(ModStatus.NotWritten, ModStatus.of(stat(lastAgoMs = null), now))
    assertEquals(ModStatus.NotWritten, ModStatus.of(null, now))
  }

  @Test
  fun `each channel file maps to its format key`() {
    assertEquals("telemetry", formatKey("vdTelemetry.json", "vdTelemetry.json"))
    assertEquals("telemetry", formatKey("custom.json", "custom.json"))
    assertEquals("production", formatKey("production.json", "vdTelemetry.json"))
    assertEquals("mapLayers", formatKey("mapLayers/index.json", "vdTelemetry.json"))
    assertNull(formatKey("mapLayers/crops.json", "vdTelemetry.json"))
    assertNull(formatKey("notes.txt", "vdTelemetry.json"))
  }

  @Test
  fun `only mismatching formats are reported, with the side that is behind`() {
    val telemetry = ModFormat.expected.getValue("telemetry")
    val mismatches =
      formatMismatches(
        mapOf(
          "telemetry" to (telemetry - 1).toString(),
          "map" to (ModFormat.expected.getValue("map") + 1).toString(),
          "fleet" to ModFormat.expected.getValue("fleet").toString(),
        ),
      )
    assertEquals(
      mapOf("telemetry" to ModFormat.Mismatch.ModOutdated, "map" to ModFormat.Mismatch.TerminalOutdated),
      mismatches,
    )
  }

  @Test
  fun `a wake-lock report reads as one screen state`() {
    fun report(route: WakeLockRoute, wanted: Boolean, held: Boolean, muted: Boolean = false) =
      WakeLockReport(route, wanted, held, muted)
    assertEquals(ScreenOn.NotReported, ScreenOn.of(null))
    assertEquals(ScreenOn.Off, ScreenOn.of(report(WakeLockRoute.ScreenApi, wanted = false, held = false)))
    assertEquals(ScreenOn.Held, ScreenOn.of(report(WakeLockRoute.ScreenApi, wanted = true, held = true)))
    assertEquals(ScreenOn.NotHeld, ScreenOn.of(report(WakeLockRoute.ScreenApi, wanted = true, held = false)))
    assertEquals(ScreenOn.VideoPlaying, ScreenOn.of(report(WakeLockRoute.Video, wanted = true, held = true)))
    assertEquals(
      ScreenOn.VideoMuted,
      ScreenOn.of(report(WakeLockRoute.Video, wanted = true, held = true, muted = true)),
    )
  }

  @Test
  fun `loopback addresses are this PC, and nothing is looked up`() {
    assertTrue(isLoopback("127.0.0.1"))
    assertTrue(isLoopback("0:0:0:0:0:0:0:1"))
    assertFalse(isLoopback("192.168.1.20"))
    assertFalse(isLoopback("localhost")) // a name, which would mean a lookup
    assertFalse(isLoopback(""))
  }
}
