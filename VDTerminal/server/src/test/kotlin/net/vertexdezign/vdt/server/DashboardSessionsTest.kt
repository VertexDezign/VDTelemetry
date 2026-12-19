package net.vertexdezign.vdt.server

import net.vertexdezign.vdt.WakeLockReport
import net.vertexdezign.vdt.WakeLockRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DashboardSessionsTest {
  private val chrome =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0 Safari/537.36"
  private val held = WakeLockReport(route = WakeLockRoute.ScreenApi, wanted = true, held = true)

  @Test
  fun `a session lives from open to close`() {
    val sessions = DashboardSessions(now = { 1_000 })
    sessions.open(1, "192.168.1.20", chrome)
    sessions.open(2, "192.168.1.21", null)

    val open = sessions.sessions.value
    assertEquals(listOf(1L, 2L), open.map { it.id })
    assertEquals("Chrome 143 on Android", open[0].browser)
    assertNull(open[1].browser)
    assertEquals(1_000, open[0].connectedAtEpochMs)

    sessions.close(1)
    assertEquals(listOf(2L), sessions.sessions.value.map { it.id })
  }

  @Test
  fun `a report goes to every session from its address`() {
    val sessions = DashboardSessions()
    sessions.open(1, "192.168.1.20", chrome)
    sessions.open(2, "192.168.1.20", chrome)
    sessions.open(3, "192.168.1.21", chrome)

    sessions.report("192.168.1.20", held)

    assertEquals(listOf(held, held, null), sessions.sessions.value.map { it.wakeLock })
  }

  @Test
  fun `a session that connects after its page reported starts with the report`() {
    val sessions = DashboardSessions()
    sessions.report("192.168.1.20", held)
    sessions.open(1, "192.168.1.20", chrome)

    assertEquals(held, sessions.sessions.value.single().wakeLock)
  }

  @Test
  fun `the browser's error is kept to one bounded line`() {
    val sessions = DashboardSessions()
    sessions.open(1, "192.168.1.20", chrome)
    sessions.report("192.168.1.20", held.copy(held = false, error = "NotAllowedError\nforged line" + "x".repeat(500)))

    val error = sessions.sessions.value.single().wakeLock?.error.orEmpty()
    assertTrue('\n' !in error)
    assertTrue(error.length < 300, "kept to ${error.length} chars")
  }
}
