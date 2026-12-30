package net.vertexdezign.vdt.server

import java.net.BindException
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.WebSocket
import java.nio.file.Path
import java.util.concurrent.CompletionStage
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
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

  /** The desktop app's way to a device: only the one asked hears it, and what it answers shows in the list. */
  @Test
  fun aProfileRequestReachesTheOneDashboardItIsFor() {
    val dir = createTempDirectory("vdt-server")
    val settings = settings(dir, freePort(), httpsPort = null)
    val server = VdtServer(settings)
    server.start()
    try {
      val tablet = Dashboard(settings.port, "tablet")
      val phone = Dashboard(settings.port, "phone")
      awaitTrue { server.dashboards.value.size == 2 }
      // A session listens for requests before it sends the list.
      awaitTrue { listOf(tablet, phone).all { it.heard("\"type\":\"profiles\"") } }

      server.requestProfile(server.dashboards.value.single { it.page == "phone" }.id, "p1")
      awaitTrue { phone.heard("\"type\":\"useProfile\",\"profile\":\"p1\"") }
      // Its own request comes after the phone's, so by then it would have heard that one too.
      server.requestProfile(server.dashboards.value.single { it.page == "tablet" }.id, "p2")
      awaitTrue { tablet.heard("\"type\":\"useProfile\",\"profile\":\"p2\"") }
      assertFalse(tablet.heard("\"profile\":\"p1\""))

      post(settings.port, "/api/profile-in-use?page=phone", """{"profile":"p1"}""")
      assertEquals("p1", server.dashboards.value.single { it.page == "phone" }.profile)
      assertNull(server.dashboards.value.single { it.page == "tablet" }.profile)
    } finally {
      server.stop()
    }
  }

  /** Behind a reverse proxy the browser's origin is not the server's own, and a save has to get through. */
  @Test
  fun aProfileIsSavedFromBehindAProxy() {
    val dir = createTempDirectory("vdt-server")
    val settings = settings(dir, freePort(), httpsPort = null)
    val server = VdtServer(settings)
    server.start()
    try {
      server.profiles.import("""{"format":1,"name":"Tablet","content":{"pages":[],"favourites":[]}}""")
      val id = server.profiles.profiles.value.single().id
      val uri = URI("http://127.0.0.1:${settings.port}/api/profiles/$id?base=1")

      // What a browser asks first when it takes the server for another origin.
      val preflight = HttpRequest.newBuilder(uri)
        .header("Origin", "https://terminal.example")
        .header("Access-Control-Request-Method", "PUT")
        .header("Access-Control-Request-Headers", "content-type")
        .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
        .build()
      val allowed = client.send(preflight, HttpResponse.BodyHandlers.discarding())
      assertEquals(200, allowed.statusCode())
      assertEquals("*", allowed.header("Access-Control-Allow-Origin"))
      assertContains(allowed.header("Access-Control-Allow-Methods").orEmpty(), "PUT")
      assertContains(allowed.header("Access-Control-Allow-Headers").orEmpty(), "Content-Type", ignoreCase = true)

      val request = HttpRequest.newBuilder(uri)
        .header("Origin", "https://terminal.example")
        .header("Content-Type", "application/json")
        .PUT(HttpRequest.BodyPublishers.ofString("""{"pages":[],"favourites":[]}"""))
        .build()
      val saved = client.send(request, HttpResponse.BodyHandlers.discarding())
      assertEquals(200, saved.statusCode())
      assertEquals("*", saved.header("Access-Control-Allow-Origin"))
      assertEquals(2, server.profiles.profiles.value.single().revision)
    } finally {
      server.stop()
    }
  }

  /** A connected dashboard, as far as the server can tell. */
  private inner class Dashboard(port: Int, page: String) : WebSocket.Listener {
    private val messages = StringBuffer()

    init {
      client.newWebSocketBuilder().buildAsync(URI("ws://127.0.0.1:$port/ws?page=$page"), this).join()
    }

    fun heard(text: String) = text in messages.toString()

    override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
      messages.append(data)
      webSocket.request(1)
      return null
    }
  }

  private fun HttpResponse<*>.header(name: String): String? = headers().firstValue(name).orElse(null)

  private fun awaitTrue(condition: () -> Boolean) {
    val deadline = System.nanoTime() + 5_000_000_000
    while (!condition()) {
      check(System.nanoTime() < deadline) { "Did not happen within 5 s" }
      Thread.sleep(20)
    }
  }

  private fun post(port: Int, path: String, body: String) {
    val request = HttpRequest.newBuilder(URI("http://127.0.0.1:$port$path"))
      .POST(HttpRequest.BodyPublishers.ofString(body))
      .build()
    assertEquals(204, client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode())
  }
}
