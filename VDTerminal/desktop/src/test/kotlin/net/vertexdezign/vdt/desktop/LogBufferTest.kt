package net.vertexdezign.vdt.desktop

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.LoggerContext
import ch.qos.logback.classic.spi.LoggingEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LogBufferTest {
  private val context = LoggerContext()
  private val logger = context.getLogger("net.vertexdezign.vdt.server.TelemetryWatcher")

  private fun LogBuffer.log(level: Level, message: String, error: Throwable? = null) {
    doAppend(LoggingEvent("test", logger, level, message, error, null))
  }

  private fun buffer(capacity: Int = 5000) = LogBuffer(capacity).apply {
    context = this@LogBufferTest.context
    start()
  }

  @Test
  fun keepsOnlyTheNewestLines() {
    val buffer = buffer(capacity = 3)
    (1..5).forEach { buffer.log(Level.INFO, "line $it") }
    assertEquals(listOf("line 3", "line 4", "line 5"), buffer.snapshot().map { it.message })
    // The version moves with every line, kept or not, so the window always redraws.
    assertEquals(5L, buffer.version.value)
  }

  @Test
  fun anErrorCarriesItsStackTraceAndTheShortLoggerName() {
    val buffer = buffer()
    buffer.log(Level.ERROR, "Failed to parse", IllegalStateException("torn read"))
    val line = buffer.snapshot().single()
    assertEquals("TelemetryWatcher", line.logger)
    assertTrue("torn read" in line.message, line.message)
  }

  @Test
  fun filtersByLevelAndByText() {
    val buffer = buffer()
    buffer.log(Level.DEBUG, "Parsed map.json")
    buffer.log(Level.INFO, "Server starting on port 3001")
    buffer.log(Level.WARN, "Watch directory does not exist")
    buffer.log(Level.ERROR, "Failed to parse map.json")
    val lines = buffer.snapshot()

    assertEquals(4, lines.filtered(LevelFilter.All, "").size)
    assertEquals(listOf(Level.WARN, Level.ERROR), lines.filtered(LevelFilter.Warnings, "").map { it.level })
    assertEquals(listOf(Level.ERROR), lines.filtered(LevelFilter.Errors, "").map { it.level })
    // Case-insensitive, over the message and the logger name.
    assertEquals(2, lines.filtered(LevelFilter.All, "MAP.JSON").size)
    assertEquals(4, lines.filtered(LevelFilter.All, "telemetrywatcher").size)
  }
}
