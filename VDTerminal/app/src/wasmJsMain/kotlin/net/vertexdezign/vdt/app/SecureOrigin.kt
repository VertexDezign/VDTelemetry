@file:OptIn(ExperimentalWasmJsInterop::class)

package net.vertexdezign.vdt.app

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.browser.window
import kotlin.js.ExperimentalWasmJsInterop

// Moving a tablet from the plain-HTTP address to the server's HTTPS one, for the wake lock.
//
// The Screen Wake Lock API is secure-context only, and `http://<lan-ip>` is not one; the video
// fallback in WakeLock.kt is all such a page gets, and on Android it does not hold the screen. The
// server also listens on HTTPS with a self-signed certificate (see the server's TlsCertificate.kt):
// once the user waves the browser's warning through, that page *is* a secure context and gets the
// real API. This is the app's half — noticing it is on the weak route, and taking the user across.
//
// The crossing has a cost the user would never connect to it: browser storage is per origin, and
// `http://ip:3001` and `https://ip:3443` are two. Every page, layout and device setting lives in
// storage, so the secure page would open as a fresh install. Hence the hand-over: the link carries
// this origin's storage in its fragment — never sent to the server, so nothing about it is logged —
// and the secure page reads it back before anything else touches storage.

/** Marks a hand-over in the secure page's fragment; what follows is base64 of the storage as JSON. */
private const val HANDOVER = "#vdt-handover="

/**
 * The stored pages, whose presence says the secure origin has been set up already: those are never
 * overwritten by a hand-over. The keys are PageStore's; a seed page is not stored until it is edited,
 * so an origin that has only ever been *looked at* still takes the hand-over — which is what lets a
 * user whose first crossing lost the fragment (to the certificate warning, say) simply tap again.
 */
private const val PAGES_KEY = "vdt.pages.v3"
private const val LEGACY_PAGES_KEY = "vdt.pages.v2"

/**
 * Takes a hand-over out of the fragment, if there is one, into an origin with no pages of its own.
 * Clears the fragment either way, so a reload or a bookmark doesn't import it a second time, and so
 * the address bar doesn't show a screenful of base64. True when it imported.
 */
private fun jsImportHandover(prefix: String, pagesKey: String, legacyKey: String): Boolean = js(
  """
  (function() {
    try {
      var hash = window.location.hash;
      if (!hash || hash.indexOf(prefix) !== 0) return false;
      history.replaceState(null, '', window.location.pathname + window.location.search);
      var store = window.localStorage;
      if (store.getItem(pagesKey) !== null || store.getItem(legacyKey) !== null) return false;
      var data = JSON.parse(decodeURIComponent(escape(atob(hash.substring(prefix.length)))));
      var keys = Object.keys(data);
      // What each key held before, so a write that fails half-way (storage full) can be undone: left
      // in place, an imported pages key would make this origin look set up, and every retry would be
      // refused with the user's pages only half across.
      var before = {};
      try {
        for (var i = 0; i < keys.length; i++) {
          before[keys[i]] = store.getItem(keys[i]);
          store.setItem(keys[i], String(data[keys[i]]));
        }
      } catch (e) {
        var written = Object.keys(before);
        for (var j = 0; j < written.length; j++) {
          try {
            if (before[written[j]] === null) store.removeItem(written[j]);
            else store.setItem(written[j], before[written[j]]);
          } catch (ignored) {}
        }
        return false;
      }
      return true;
    } catch (e) {
      return false;
    }
  })()
  """,
)

/**
 * The secure address of this same page — its path and its query, so a display's `?display=` comes
 * along — with this origin's storage in the fragment. Built at the moment of the tap, so it carries
 * whatever was edited last. Without the hand-over if the storage can't be read, rather than not at all.
 */
private fun jsSecureUrl(port: Int, prefix: String): String = js(
  """
  (function() {
    var url = 'https://' + window.location.hostname + ':' + port + window.location.pathname + window.location.search;
    try {
      var store = window.localStorage;
      var data = {};
      for (var i = 0; i < store.length; i++) {
        var key = store.key(i);
        data[key] = store.getItem(key);
      }
      return url + prefix + btoa(unescape(encodeURIComponent(JSON.stringify(data))));
    } catch (e) {
      return url;
    }
  })()
  """,
)

private fun jsIsSecureContext(): Boolean = js("(!!window.isSecureContext)")

private fun jsNavigate(url: String) {
  js("window.location.assign(url);")
}

object SecureOrigin {
  /**
   * Must run before the first store reads storage, or the stores load their defaults and the import
   * lands behind them. Harmless when there is nothing to import.
   */
  fun importHandover(): Boolean = jsImportHandover(HANDOVER, PAGES_KEY, LEGACY_PAGES_KEY).also {
    if (it) println("VDT: pages and settings carried over from the plain-HTTP address")
  }

  /**
   * The server's HTTPS port when moving there would buy this page its wake lock, else null.
   *
   * Only an insecure context asks at all, which leaves out `localhost` on the PC (already secure,
   * already has the real API) and a page that is already on HTTPS. Then the server is asked whether
   * it has a listener: with HTTPS switched off, or its port taken, it answers 404 and nothing is
   * offered.
   */
  suspend fun httpsPort(): Int? {
    if (jsIsSecureContext()) return null
    val client = HttpClient()
    return try {
      val response = client.get("${window.location.protocol}//${window.location.host}/api/https-port")
      if (response.status.isSuccess()) response.bodyAsText().trim().toIntOrNull() else null
    } catch (_: Exception) {
      null
    } finally {
      client.close()
    }
  }

  /** Leaves for the secure address, taking this origin's storage along (see the file comment). */
  fun open(port: Int) {
    jsNavigate(secureUrl(port))
  }

  /** Where [open] goes: this page on the HTTPS [port], with the hand-over in its fragment. */
  internal fun secureUrl(port: Int): String = jsSecureUrl(port, HANDOVER)
}
