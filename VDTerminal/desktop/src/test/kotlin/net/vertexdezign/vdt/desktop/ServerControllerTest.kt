package net.vertexdezign.vdt.desktop

import net.vertexdezign.vdt.server.ServerSettings
import java.net.ServerSocket
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals

class ServerControllerTest {
  private fun freePort(): Int = ServerSocket(0).use { it.localPort }

  /**
   * A quit right after the start — before the start's coroutine has had its turn, or while it binds —
   * leaves nothing running: not a server that bound after stop() returned, nor a state saying Running.
   */
  @Test
  fun aStopRightAfterStartLeavesNothingRunning() {
    repeat(10) {
      val dir = createTempDirectory("vdt-controller")
      val port = freePort()
      val settings =
        ServerSettings(
          port = port,
          httpsPort = null,
          gameDir = dir,
          telemetryPath = dir.resolve("telemetry").resolve("vdTelemetry.json"),
          commandPath = dir.resolve("commands").resolve("commands.xml"),
          dataDir = dir.resolve("data"),
          debounceMs = 40,
          updateCheck = false,
        )
      val controller = ServerController(settings)
      controller.start()
      controller.stop()
      // Long enough for a start that slipped past the stop to have bound.
      Thread.sleep(300)
      assertEquals(ServerState.Stopped, controller.state.value)
      ServerSocket(port).close()
    }
  }
}
