@file:OptIn(ExperimentalWasmJsInterop::class)

package net.vertexdezign.vdt.app

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun jsClearStorage() {
  js("window.localStorage.clear();")
}

private fun jsSetItem(key: String, value: String) {
  js("window.localStorage.setItem(key, value);")
}

private fun jsGetItem(key: String): String? = js("window.localStorage.getItem(key)")

private fun jsHash(): String = js("window.location.hash")

/** Puts [url]'s fragment on this page, as arriving at the secure address would. */
private fun jsArriveWithFragmentOf(url: String) {
  js(
    "history.replaceState(null, '', window.location.pathname + window.location.search + url.substring(url.indexOf('#')));",
  )
}

/**
 * The crossing from the plain-HTTP address to the HTTPS one, minus the navigation itself: both
 * origins are this one test page, which is enough to pin what the fragment carries and what the
 * arriving page does with it. Whether the fragment survives the browser's certificate warning is a
 * device question, and the import rule below is what makes a lost one recoverable.
 */
class SecureOriginHandoverTest {
  @AfterTest
  fun cleanUp() {
    jsClearStorage()
    jsArriveWithFragmentOf("#")
  }

  @Test
  fun thePagesAndSettingsArriveIntact() {
    jsClearStorage()
    // Non-ASCII on purpose: page titles are the user's own text, and base64 of a UTF-16 string
    // throws in btoa unless it is encoded first.
    jsSetItem("vdt.pages.v3", """[{"id":"p1","title":"Fläche – Ernte"}]""")
    jsSetItem("vdt.theme", "Dark")
    val url = SecureOrigin.secureUrl(3443)
    assertTrue(url.startsWith("https://"), url)
    assertTrue(url.contains(":3443/"), url)

    jsClearStorage()
    jsArriveWithFragmentOf(url)
    assertTrue(SecureOrigin.importHandover())
    assertEquals("""[{"id":"p1","title":"Fläche – Ernte"}]""", jsGetItem("vdt.pages.v3"))
    assertEquals("Dark", jsGetItem("vdt.theme"))
    assertEquals("", jsHash(), "the fragment is cleared, so a reload doesn't import again")
  }

  /** The secure origin's own pages win: a hand-over never overwrites what was built there. */
  @Test
  fun anOriginWithPagesOfItsOwnKeepsThem() {
    jsClearStorage()
    jsSetItem("vdt.pages.v3", "from-http")
    val url = SecureOrigin.secureUrl(3443)

    jsClearStorage()
    jsSetItem("vdt.pages.v3", "built-on-https")
    jsArriveWithFragmentOf(url)
    assertFalse(SecureOrigin.importHandover())
    assertEquals("built-on-https", jsGetItem("vdt.pages.v3"))
    assertEquals("", jsHash(), "cleared even when refused")
  }

  /**
   * Settings alone don't block it. Arriving without the fragment (lost to the certificate warning)
   * still writes a few — the game's language, say — and the user's remedy is to go back and tap
   * again, which must then work.
   */
  @Test
  fun anOriginThatHasOnlyBeenLookedAtStillTakesIt() {
    jsClearStorage()
    jsSetItem("vdt.pages.v3", "from-http")
    val url = SecureOrigin.secureUrl(3443)

    jsClearStorage()
    jsSetItem("vdt.gameLanguage", "de")
    jsArriveWithFragmentOf(url)
    assertTrue(SecureOrigin.importHandover())
    assertEquals("from-http", jsGetItem("vdt.pages.v3"))
  }

  @Test
  fun aPageWithoutAHandoverIsLeftAlone() {
    jsClearStorage()
    jsSetItem("vdt.theme", "Light")
    assertFalse(SecureOrigin.importHandover())
    assertEquals("Light", jsGetItem("vdt.theme"))
    assertNull(jsGetItem("vdt.pages.v3"))
  }
}
