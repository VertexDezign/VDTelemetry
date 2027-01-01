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
  fun `the Stream Deck plugin is told from a dashboard`() {
    val sessions = DashboardSessions()
    sessions.open(1, "127.0.0.1", chrome, page = "a")
    sessions.open(2, "127.0.0.1", "VDTerminal-StreamDeck (OpenDeck; Linux)")

    assertEquals(listOf(false, true), sessions.sessions.value.map { it.isStreamDeck })
    assertEquals("OpenDeck on Linux", sessions.sessions.value[1].browser)
  }

  @Test
  fun `a dashboard without a page does not report for the Stream Deck plugin on the same PC`() {
    val deck = "VDTerminal-StreamDeck (OpenDeck; Linux)"
    val sessions = DashboardSessions()
    sessions.open(1, "127.0.0.1", chrome)
    sessions.open(2, "127.0.0.1", deck)

    sessions.report("127.0.0.1", null, held)
    sessions.usesProfile("127.0.0.1", null, "p1")
    // One that connects after the reports does not inherit them either.
    sessions.open(3, "127.0.0.1", deck)

    assertEquals(listOf(held, null, null), sessions.sessions.value.map { it.wakeLock })
    assertEquals(listOf("p1", null, null), sessions.sessions.value.map { it.profile })
  }

  @Test
  fun `a report goes to its own page, not to another one from the same address`() {
    val sessions = DashboardSessions()
    sessions.open(1, "192.168.1.20", chrome, page = "a")
    sessions.open(2, "192.168.1.20", chrome, page = "b")
    sessions.open(3, "192.168.1.21", chrome, page = "a2")

    sessions.report("192.168.1.20", "a", held)

    assertEquals(listOf(held, null, null), sessions.sessions.value.map { it.wakeLock })
  }

  @Test
  fun `a page without an id is joined by address, to the others without one`() {
    val sessions = DashboardSessions()
    sessions.open(1, "192.168.1.20", chrome)
    sessions.open(2, "192.168.1.20", chrome)
    sessions.open(3, "192.168.1.20", chrome, page = "a")
    sessions.open(4, "192.168.1.21", chrome)

    sessions.report("192.168.1.20", null, held)

    assertEquals(listOf(held, held, null, null), sessions.sessions.value.map { it.wakeLock })
  }

  @Test
  fun `a page that connects again after it reported starts with the report`() {
    val sessions = DashboardSessions()
    sessions.open(1, "192.168.1.20", chrome, page = "a")
    sessions.report("192.168.1.20", "a", held)
    sessions.close(1)
    sessions.open(2, "192.168.1.20", chrome, page = "a")
    sessions.open(3, "192.168.1.20", chrome, page = "b")

    assertEquals(listOf(held, null), sessions.sessions.value.map { it.wakeLock })
  }

  @Test
  fun `only a short plain page id is taken`() {
    assertEquals("k3x-9", pageId("k3x-9"))
    assertNull(pageId(""))
    assertNull(pageId("a b"))
    assertNull(pageId("x".repeat(65)))
    assertNull(pageId(null))
  }

  @Test
  fun `the browser's error is kept to one bounded line`() {
    val sessions = DashboardSessions()
    sessions.open(1, "192.168.1.20", chrome)
    sessions.report(
      "192.168.1.20",
      null,
      held.copy(
        held = false,
        error =
        "NotAllowedError\nforged line" + "x".repeat(500),
      ),
    )

    val error = sessions.sessions.value.single().wakeLock?.error.orEmpty()
    assertTrue('\n' !in error)
    assertTrue(error.length < 300, "kept to ${error.length} chars")
  }

  @Test
  fun `the profile a page uses goes to its session, and stays for the socket it opens again`() {
    val sessions = DashboardSessions()
    sessions.open(1, "192.168.1.20", chrome, page = "a")
    sessions.open(2, "192.168.1.20", chrome, page = "b")
    sessions.usesProfile("192.168.1.20", "a", "tablet")
    assertEquals(listOf("tablet", null), sessions.sessions.value.map { it.profile })

    sessions.close(1)
    sessions.open(3, "192.168.1.20", chrome, page = "a")
    assertEquals("tablet", sessions.sessions.value.last().profile)

    sessions.usesProfile("192.168.1.20", "a", null)
    assertNull(sessions.sessions.value.last().profile)
  }
}
