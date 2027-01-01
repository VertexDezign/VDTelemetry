package net.vertexdezign.vdt.server

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import net.vertexdezign.vdt.DeckAgent
import net.vertexdezign.vdt.WakeLockReport

/** One connected dashboard, as the desktop app's Connect page lists it. */
data class DashboardSession(
  val id: Long,
  /** Where it connects from, as the server sees it. */
  val address: String,
  /** "Chrome 143 on Android", from its user agent — see [browserSummary]. Null when it sent none. */
  val browser: String?,
  val connectedAtEpochMs: Long,
  /** The page it belongs to, which ties it to that page's wake-lock reports — see [DashboardSessions]. */
  val page: String? = null,
  /** How it last said it keeps its screen on; null until it reported. */
  val wakeLock: WakeLockReport? = null,
  /** The profile it last said it uses, by id; null for a layout of its own, or before it said. */
  val profile: String? = null,
  /** The Stream Deck plugin: keys, so neither a screen to keep on nor a layout to choose. */
  val isStreamDeck: Boolean = false,
)

/**
 * The dashboards connected right now, how each keeps its screen on, and which profile it uses.
 *
 * Both reports arrive over plain HTTP (`/api/wake-lock`, `/api/profile-in-use`), not over the
 * dashboard's WebSocket, so the two are joined by the page: a dashboard makes up an id when it loads and sends it with both
 * (`?page=`). An address would not do — two browsers on one PC, or two tablets behind one router,
 * share it, and the one that never asked for the lock would show the other's. The latest report per
 * page is kept, for the socket a page opens again after a dropped connection.
 *
 * A page without an id (one loaded from an older server before it restarted) still gets joined by
 * address, as it was before there were ids. The Stream Deck plugin has no id either, but reports nothing,
 * so what a dashboard on the same PC reports is never taken for its own.
 */
class DashboardSessions(private val now: () -> Long = System::currentTimeMillis) {
  private val state = MutableStateFlow<List<DashboardSession>>(emptyList())

  // Anything on the LAN can post a report, so the addresses remembered are capped: the oldest goes.
  private val lastReport = Remembered<WakeLockReport>()
  private val lastProfile = Remembered<String?>()

  private class Remembered<T> : LinkedHashMap<String, T>() {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, T>) = size > MAX_REMEMBERED_REPORTS

    fun remember(key: String, value: T) {
      remove(key) // re-inserted last, so it is the newest
      put(key, value)
    }
  }

  val sessions: StateFlow<List<DashboardSession>> = state.asStateFlow()

  @Synchronized
  fun open(id: Long, address: String, userAgent: String?, page: String? = null) {
    val key = key(address, page)
    val isStreamDeck = DeckAgent.parse(userAgent) != null
    val session =
      DashboardSession(
        id,
        address,
        browserSummary(userAgent),
        now(),
        page,
        lastReport[key].takeUnless { isStreamDeck },
        lastProfile[key].takeUnless { isStreamDeck },
        isStreamDeck,
      )
    state.update { it + session }
  }

  @Synchronized
  fun close(id: Long) {
    state.update { sessions -> sessions.filterNot { it.id == id } }
  }

  /**
   * Attaches [report] to the sessions of [page], or — without one — to every session from [address]
   * that has no page either. Its error is the browser's words, but it comes from whoever posts, so it
   * is kept to one line of bounded length like the log line made of it.
   */
  @Synchronized
  fun report(address: String, page: String?, incoming: WakeLockReport) {
    val report = incoming.copy(error = incoming.error?.let(::loggable))
    val key = key(address, page)
    lastReport.remember(key, report)
    updateSessions(key) { it.copy(wakeLock = report) }
  }

  /** Notes that the sessions of [page] use [profile], joined the way [report] is. */
  @Synchronized
  fun usesProfile(address: String, page: String?, profile: String?) {
    val key = key(address, page)
    lastProfile.remember(key, profile)
    updateSessions(key) { it.copy(profile = profile) }
  }

  private fun updateSessions(key: String, change: (DashboardSession) -> DashboardSession) {
    state.update { sessions ->
      sessions.map { if (!it.isStreamDeck && key(it.address, it.page) == key) change(it) else it }
    }
  }

  private fun key(address: String, page: String?) = if (page != null) "page:$page" else "address:$address"
}

/**
 * The page id a dashboard sent, if it is one: it comes from anything on the LAN, and is only ever
 * compared, so anything but a short run of letters, digits and dashes is taken for none.
 */
fun pageId(raw: String?): String? = raw?.takeIf {
  it.length in 1..MAX_PAGE_ID &&
    it.all { c -> c.isLetterOrDigit() || c == '-' }
}

private const val MAX_PAGE_ID = 64

private const val MAX_REMEMBERED_REPORTS = 64
