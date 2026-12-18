package net.vertexdezign.vdt.server

import java.net.BindException
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * The server's lifecycle, which the desktop app's "Apply and restart server" stands on: a stopped
 * server must have let go of both ports, so the next one binds them at once.
 */
class VdtServerTest {
  private val client = HttpClient.newHttpClient()

  private fun freePort(): Int = ServerSocket(0).use { it.localPort }

  private fun settings(dir: Path, port: Int, httpsPort: Int?) = ServerSettings(
    port = port,
    httpsPort = httpsPort,
    gameDir = dir,
    telemetryPath = dir.resolve("telemetry").resolve("vdTelemetry.json"),
    commandPath = dir.resolve("commands").resolve("commands.xml"),
    dataDir = dir.resolve("data"),
    debounceMs = 40,
    updateCheck = false,
  )

  private fun get(port: Int, path: String): String = client
    .send(
      HttpRequest.newBuilder(URI("http://127.0.0.1:$port$path")).GET().build(),
      HttpResponse.BodyHandlers.ofString(),
    )
    .body()

  /** Throws if something still listens on [port]. */
  private fun assertFree(port: Int) = ServerSocket(port).close()

  @Test
  fun aStoppedServerFreesBothPortsForTheNextOne() {
    val dir = createTempDirectory("vdt-server")
    val settings = settings(dir, freePort(), freePort())
    repeat(2) {
      val server = VdtServer(settings)
      server.start()
      try {
        assertEquals("OK", get(settings.port, "/health"))
        // The HTTPS listener came up too, which is what a page is told before it moves there.
        assertEquals(settings.httpsPort.toString(), get(settings.port, "/api/https-port"))
      } finally {
        server.stop()
      }
      assertFree(settings.port)
      assertFree(settings.httpsPort!!)
    }
  }

  @Test
  fun aTakenPortFailsTheStartAndLeavesNothingBehind() {
    val dir = createTempDirectory("vdt-server")
    val settings = settings(dir, freePort(), httpsPort = null)
    ServerSocket(settings.port).use {
      assertFailsWith<BindException> { VdtServer(settings).start() }
    }
    // The failed one released what it had; a new one takes the port once it is free.
    val server = VdtServer(settings)
    server.start()
    try {
      assertEquals("OK", get(settings.port, "/health"))
    } finally {
      server.stop()
    }
  }

  @Test
  fun theAddressesAreThereOnlyWhileTheListenersAre() {
    val dir = createTempDirectory("vdt-server")
    val settings = settings(dir, freePort(), httpsPort = null)
    val server = VdtServer(settings)
    assertNull(server.addresses.value)
    server.start()
    try {
      assertEquals(settings.port, server.addresses.value?.port)
    } finally {
      server.stop()
    }
    assertNull(server.addresses.value)
  }

  @Test
  fun portZeroIsRefused() {
    val dir = createTempDirectory("vdt-server")
    assertFailsWith<IllegalArgumentException> { settings(dir, 0, httpsPort = null) }
    assertFailsWith<IllegalArgumentException> { settings(dir, freePort(), httpsPort = 0) }
  }

  @Test
  fun aServerStartsOnlyOnce() {
    val dir = createTempDirectory("vdt-server")
    val server = VdtServer(settings(dir, freePort(), httpsPort = null))
    server.start()
    try {
      assertFailsWith<IllegalStateException> { server.start() }
    } finally {
      server.stop()
    }
    // A stop is idempotent: the desktop's Quit and the JVM's shutdown may both ask.
    server.stop()
    server.awaitStop()
  }

  @Test
  fun aStoppedServerNeverStarts() {
    val dir = createTempDirectory("vdt-server")
    val settings = settings(dir, freePort(), httpsPort = null)
    val server = VdtServer(settings)
    server.stop()
    assertFailsWith<IllegalStateException> { server.start() }
    assertFree(settings.port)
  }

  /**
   * A stop racing a start: whichever wins, once the stop has returned nothing of this server listens.
   * Without start and stop serialised, a stop landing before the engine was published would return at
   * once and the start would bind afterwards, out of every later stop's reach.
   */
  @Test
  fun aStopDuringStartLeavesThePortFree() {
    val dir = createTempDirectory("vdt-server")
    repeat(5) {
      val settings = settings(dir, freePort(), httpsPort = null)
      val server = VdtServer(settings)
      val starter = Thread { runCatching { server.start() } }
      starter.start()
      server.stop()
      server.awaitStop()
      starter.join()
      assertFree(settings.port)
    }
  }
}
