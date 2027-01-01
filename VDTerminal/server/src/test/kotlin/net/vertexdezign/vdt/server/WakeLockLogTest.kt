package net.vertexdezign.vdt.server

import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import net.vertexdezign.vdt.WakeLockReport
import net.vertexdezign.vdt.WakeLockRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WakeLockLogTest {
  private val androidChrome =
    "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36"
  private val androidFirefox = "Mozilla/5.0 (Android 16; Mobile; rv:146.0) Gecko/146.0 Firefox/146.0"
  private val iPadSafari =
    "Mozilla/5.0 (iPad; CPU OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1"
  private val iPadDesktopSafari =
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Safari/605.1.15"
  private val windowsEdge =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36 Edg/143.0.0.0"
  private val iosFirefox =
    "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) FxiOS/146.0 Mobile/15E148 Safari/605.1.15"

  @Test
  fun namesTheBrowserAndPlatform() {
    assertEquals("Chrome 143 on Android", browserSummary(androidChrome))
    assertEquals("Firefox 146 on Android", browserSummary(androidFirefox))
    assertEquals("Safari 18 on iPad", browserSummary(iPadSafari))
    assertEquals("Safari 18 on Mac or iPad", browserSummary(iPadDesktopSafari))
    assertEquals("Edge 143 on Windows", browserSummary(windowsEdge))
    assertEquals("Firefox 146 on iPhone", browserSummary(iosFirefox))
    assertEquals("OpenDeck on Linux", browserSummary("VDTerminal-StreamDeck (OpenDeck; Linux)"))
    assertEquals("Stream Deck on Windows", browserSummary("VDTerminal-StreamDeck (Stream Deck; Windows)"))
    assertNull(browserSummary(null))
    assertNull(browserSummary(""))
  }

  @Test
  fun saysWhichRouteAndWhetherItHeld() {
    val ip = "192.168.1.50"
    assertEquals(
      "Wake lock on 192.168.1.50 (Chrome 143 on Android): screen API, held",
      wakeLockLogLine(ip, androidChrome, WakeLockReport(WakeLockRoute.ScreenApi, wanted = true, held = true)),
    )
    assertEquals(
      "Wake lock on 192.168.1.50 (Chrome 143 on Android): video fallback, playing",
      wakeLockLogLine(ip, androidChrome, WakeLockReport(WakeLockRoute.Video, wanted = true, held = true)),
    )
    assertEquals(
      "Wake lock on 192.168.1.50: screen API, not held: NotAllowedError: denied",
      wakeLockLogLine(
        ip,
        null,
        WakeLockReport(WakeLockRoute.ScreenApi, wanted = true, held = false, error = "NotAllowedError: denied"),
      ),
    )
    assertEquals(
      "Wake lock on 192.168.1.50: video fallback, switched off",
      wakeLockLogLine(ip, null, WakeLockReport(WakeLockRoute.Video, wanted = false, held = false)),
    )
  }

  @Test
  fun acceptsAReportAndRefusesGarbage() = testApplication {
    val reports = mutableListOf<WakeLockReport>()
    application { routing { wakeLockLogRoute { _, _, report -> reports += report } } }
    val ok =
      client.post("/api/wake-lock") {
        contentType(ContentType.Application.Json)
        setBody("""{"route":"video","wanted":true,"held":true,"muted":true}""")
      }
    assertEquals(HttpStatusCode.NoContent, ok.status)
    val bad = client.post("/api/wake-lock") { setBody("nonsense") }
    assertEquals(HttpStatusCode.BadRequest, bad.status)
    val huge = client.post("/api/wake-lock") { setBody("x".repeat(100_000)) }
    assertEquals(HttpStatusCode.PayloadTooLarge, huge.status)
    // Only the report that was accepted is handed on, to be shown beside its dashboard.
    assertEquals(listOf(WakeLockReport(WakeLockRoute.Video, wanted = true, held = true, muted = true)), reports)
  }

  /** The error is whatever the poster sent; a newline in it must not become a line of its own. */
  @Test
  fun anErrorCannotWriteItsOwnLogLine() {
    val line =
      wakeLockLogLine(
        "192.168.1.50",
        null,
        WakeLockReport(
          WakeLockRoute.ScreenApi,
          wanted = true,
          held = false,
          error = "NotAllowedError: no\n12:00:00.000 [main] INFO  VDTerminal - forged",
        ),
      )
    assertFalse('\n' in line, line)
    val long =
      wakeLockLogLine("x", null, WakeLockReport(WakeLockRoute.ScreenApi, true, false, error = "e".repeat(5000)))
    assertTrue(long.length < 400, "a long error is cut: ${long.length}")
  }
}
