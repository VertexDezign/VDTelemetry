package net.vertexdezign.vdt.desktop

import kotlinx.coroutines.runBlocking
import net.vertexdezign.vdt.server.ServerSettings
import java.net.ServerSocket
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ServerControllerTest {
  private fun freePort(): Int = ServerSocket(0).use { it.localPort }

  private fun settings(dir: Path, port: Int, updateCheck: Boolean = false) = ServerSettings(
    port = port,
    httpsPort = null,
    gameDir = dir,
    telemetryPath = dir.resolve("telemetry").resolve("vdTelemetry.json"),
    commandPath = dir.resolve("commands").resolve("commands.xml"),
    dataDir = dir.resolve("data"),
    debounceMs = 40,
    updateCheck = updateCheck,
  )

  /**
   * A quit right after the start — before the start's coroutine has had its turn, or while it binds —
   * leaves nothing running: not a server that bound after stop() returned, nor a state saying Running.
   */
  @Test
  fun aStopRightAfterStartLeavesNothingRunning() {
    repeat(10) {
      val dir = createTempDirectory("vdt-controller")
      val port = freePort()
      val controller = ServerController(settings(dir, port))
      controller.start()
      controller.stop()
      // Long enough for a start that slipped past the stop to have bound.
      Thread.sleep(300)
      assertEquals(ServerState.Stopped, controller.state.value)
      ServerSocket(port).close()
    }
  }

  /**
   * A restart on the same port stops the running server first: the replacement binds the port the old
   * one held. (It once lost the old server the moment it showed Starting, and the replacement failed.)
   */
  @Test
  fun aRestartOnTheSamePortReplacesTheRunningServer() = runBlocking {
    val dir = createTempDirectory("vdt-controller")
    val port = freePort()
    val controller = ServerController(settings(dir, port))
    try {
      assertIs<ServerState.Running>(controller.restartAndWait(settings(dir, port)))
      assertIs<ServerState.Running>(controller.restartAndWait(settings(dir, port, updateCheck = true)))
    } finally {
      controller.stop()
    }
    ServerSocket(port).close()
  }

  /** Moving to another port leaves the old one free: nothing of the previous server keeps listening. */
  @Test
  fun aRestartOnAnotherPortFreesTheOldOne() = runBlocking {
    val dir = createTempDirectory("vdt-controller")
    val first = freePort()
    val second = freePort()
    val controller = ServerController(settings(dir, first))
    try {
      assertIs<ServerState.Running>(controller.restartAndWait(settings(dir, first)))
      assertIs<ServerState.Running>(controller.restartAndWait(settings(dir, second)))
      ServerSocket(first).close()
    } finally {
      controller.stop()
    }
  }
}
