package net.vertexdezign.vdt.server

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.origin
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.utils.io.readBuffer
import kotlinx.io.readByteArray
import kotlinx.serialization.json.Json
import net.vertexdezign.vdt.DeckAgent
import net.vertexdezign.vdt.WakeLockReport
import net.vertexdezign.vdt.WakeLockRoute
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("WakeLock")
private val reportJson = Json { ignoreUnknownKeys = true }

/** A real report is under 200 bytes; this leaves room for a long browser error and nothing more. */
private const val MAX_REPORT_BYTES = 4096L

/** The longest browser error that is logged whole. */
private const val MAX_ERROR_CHARS = 200

/**
 * [text] as one harmless line: the error is the browser's words, but it reaches us from whoever
 * posts, and a newline in it would let them write a line of their own into the console.
 */
internal fun loggable(text: String): String {
  val flat = text.map { if (it.isISOControl()) ' ' else it }.joinToString("")
  return if (flat.length > MAX_ERROR_CHARS) flat.take(MAX_ERROR_CHARS) + "..." else flat
}

/**
 * Where a dashboard reports how it keeps its screen on (see [WakeLockReport]). Logged, so a player can
 * read which route a tablet took and whether it held and paste it into a bug report, and handed to
 * [onReport] with the address it came from and the page that sent it (`?page=`, see [DashboardSessions]),
 * which is how the desktop app's Connect page shows it beside that dashboard.
 */
fun Route.wakeLockLogRoute(
  onReport: (address: String, page: String?, report: WakeLockReport) -> Unit = { _, _, _ -> },
) {
  post("/api/wake-lock") {
    // Read no further than a report can be long: the dashboard has no password, so anything on the
    // LAN can post here, and an unbounded body would be read into memory whole.
    val body = call.receiveChannel().readBuffer(MAX_REPORT_BYTES + 1).readByteArray()
    if (body.size > MAX_REPORT_BYTES) {
      call.respond(HttpStatusCode.PayloadTooLarge)
      return@post
    }
    val report = runCatching {
      reportJson.decodeFromString(WakeLockReport.serializer(), body.decodeToString())
    }.getOrNull()
    if (report == null) {
      call.respond(HttpStatusCode.BadRequest)
      return@post
    }
    val remote = call.request.origin.remoteAddress
    val line = wakeLockLogLine(remote, call.request.headers[HttpHeaders.UserAgent], report)
    // A refusal is the line someone will be looking for; everything else is the normal course.
    if (report.wanted && !report.held) log.warn(line) else log.info(line)
    onReport(remote, pageId(call.request.queryParameters["page"]), report)
    call.respond(HttpStatusCode.NoContent)
  }
}

/**
 * One line: who, then what. Who is the address plus a short browser and platform, since one PC can
 * have three devices on it and "Chrome on Android" is the half of the user agent that matters here.
 */
internal fun wakeLockLogLine(remote: String, userAgent: String?, report: WakeLockReport): String {
  val who = browserSummary(userAgent)?.let { "$remote ($it)" } ?: remote
  val route =
    when (report.route) {
      WakeLockRoute.ScreenApi -> "screen API"
      WakeLockRoute.Video -> "video fallback"
    }
  val error = report.error
  val state =
    when {
      !report.wanted -> "switched off"

      report.held && report.route == WakeLockRoute.Video ->
        // The clip playing is all the fallback knows; iOS holds the screen for it only with sound, and
        // Android not at all — which is what the HTTPS address is for.
        if (report.muted) "playing muted (iOS lets the screen sleep until the first touch)" else "playing"

      report.held -> "held"

      error != null -> "not held: ${loggable(error)}"

      else -> "not held"
    }
  return "Wake lock on $who: $route, $state"
}

/**
 * "Chrome 143 on Android", from a user agent, or null when there is none to read. The Stream Deck plugin
 * is "OpenDeck on Linux", after the program it runs in.
 *
 * Coarse on purpose. The platform's version is left out because Chrome freezes Android at "10" in
 * the agent string whatever the device runs, and a wrong version in a bug report is worse than none.
 * Order matters below: almost every agent says "Safari", every Chromium says "Chrome", and Edge,
 * Samsung Internet and Opera say both.
 */
internal fun browserSummary(userAgent: String?): String? {
  val ua = userAgent?.takeIf { it.isNotBlank() } ?: return null
  DeckAgent.parse(ua)?.let { return "${it.software} on ${it.platform}" }
  fun major(token: String) = Regex("""$token/(\d+)""").find(ua)?.groupValues?.get(1)

  val browser =
    major("FxiOS")?.let { "Firefox $it" }
      ?: major("Firefox")?.let { "Firefox $it" }
      ?: major("EdgA")?.let { "Edge $it" }
      ?: major("EdgiOS")?.let { "Edge $it" }
      ?: major("Edg")?.let { "Edge $it" }
      ?: major("SamsungBrowser")?.let { "Samsung Internet $it" }
      ?: major("OPR")?.let { "Opera $it" }
      ?: major("CriOS")?.let { "Chrome $it" }
      ?: major("Chrome")?.let { "Chrome $it" }
      ?: if ("Safari/" in ua) major("Version")?.let { "Safari $it" } ?: "Safari" else null
  val platform =
    when {
      "Android" in ua -> "Android"

      "iPad" in ua -> "iPad"

      "iPhone" in ua -> "iPhone"

      "Windows" in ua -> "Windows"

      "CrOS" in ua -> "ChromeOS"

      // An iPad asks for the desktop site by default and then claims to be a Mac.
      "Macintosh" in ua -> "Mac or iPad"

      "Linux" in ua -> "Linux"

      else -> null
    }
  return listOfNotNull(browser, platform).joinToString(" on ").ifEmpty { null }
}
