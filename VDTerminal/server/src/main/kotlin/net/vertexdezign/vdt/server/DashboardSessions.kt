package net.vertexdezign.vdt.server

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import net.vertexdezign.vdt.WakeLockReport

/** One connected dashboard, as the desktop app's Status page lists it. */
data class DashboardSession(
  val id: Long,
  /** Where it connects from, as the server sees it. */
  val address: String,
  /** "Chrome 143 on Android", from its user agent — see [browserSummary]. Null when it sent none. */
  val browser: String?,
  val connectedAtEpochMs: Long,
  /** How it last said it keeps its screen on; null until it reported. */
  val wakeLock: WakeLockReport? = null,
)

/**
 * The dashboards connected right now, and how each keeps its screen on.
 *
 * A wake-lock report arrives over plain HTTP (`/api/wake-lock`), not over the dashboard's WebSocket,
 * so the two are joined by address: a report applies to every session from that address. One device
 * with two tabs open shares its report — which is right, the screen is the device's. The latest report
 * per address is kept too, for a session that connects after its page reported.
 */
class DashboardSessions(private val now: () -> Long = System::currentTimeMillis) {
  private val state = MutableStateFlow<List<DashboardSession>>(emptyList())

  // Anything on the LAN can post a report, so the addresses remembered are capped: the oldest goes.
  private val lastReport =
    object : LinkedHashMap<String, WakeLockReport>() {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, WakeLockReport>) =
        size > MAX_REMEMBERED_REPORTS
    }

  val sessions: StateFlow<List<DashboardSession>> = state.asStateFlow()

  @Synchronized
  fun open(id: Long, address: String, userAgent: String?) {
    val session = DashboardSession(id, address, browserSummary(userAgent), now(), lastReport[address])
    state.update { it + session }
  }

  @Synchronized
  fun close(id: Long) {
    state.update { sessions -> sessions.filterNot { it.id == id } }
  }

  /**
   * Attaches [report] to every session from [address]. Its error is the browser's words, but it comes
   * from whoever posts, so it is kept to one line of bounded length like the log line made of it.
   */
  @Synchronized
  fun report(address: String, incoming: WakeLockReport) {
    val report = incoming.copy(error = incoming.error?.let(::loggable))
    lastReport.remove(address) // re-inserted last, so it is the newest
    lastReport[address] = report
    state.update { sessions -> sessions.map { if (it.address == address) it.copy(wakeLock = report) else it } }
  }
}

private const val MAX_REMEMBERED_REPORTS = 64
