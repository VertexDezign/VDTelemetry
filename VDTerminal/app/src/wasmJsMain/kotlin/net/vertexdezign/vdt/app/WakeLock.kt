@file:OptIn(ExperimentalWasmJsInterop::class)

package net.vertexdezign.vdt.app

import net.vertexdezign.vdt.WakeLockReport
import net.vertexdezign.vdt.WakeLockRoute
import kotlin.js.ExperimentalWasmJsInterop

// Keeping the screen on, by whichever of two routes the page is allowed to take.
//
// The Screen Wake Lock API is secure-context only, and the device that needs it most cannot have
// one: the gaming PC reaches the dashboard at http://localhost:3001, which counts as trustworthy,
// but the tablet in the cab reaches it at http://<lan-ip>:3001, where `navigator.wakeLock` is not
// merely refused — it is undefined. A LAN address cannot be given a certificate anyone trusts
// without installing a CA on every device, so the tablet gets the older trick instead: a muted
// one-frame video, looping out of sight. Browsers keep the screen lit for playing video, and that
// rule has no secure-context clause. iOS honours it; Android does not, which is why the server also
// offers an HTTPS address with a self-signed certificate — once accepted, that page is a secure
// context and takes the first branch here (see SecureOrigin.kt).
//
// One switch over both: `request`/`release` are installed as `window.__vdtWake*` by whichever branch
// applies, so the toggle, the visibility re-acquire and the gesture retry below don't know which is
// running. `window.__vdtWakeActive` tracks whether the screen is actually being held awake — the
// real lock resolves asynchronously and the video's `play()` can be refused — so the UI reflects
// state rather than intent.
//
// Everything is wrapped in try/catch. An early build had Firefox on iOS raise an uncaught error on
// every touch, which left the dashboard unusable: the first-gesture retry calls the request, and a
// throw from it — not a rejected promise, which `.catch` would have taken — went straight through.
// What exactly threw was never pinned down; with the wrapping in place the current Firefox on iOS
// runs cleanly over both the plain and the HTTPS address.

/**
 * Defines the one request routine every path shares (toggle, visibility re-acquire, gesture retry)
 * and installs the visibility handler. Idempotent, guarded on `window`.
 *
 * [webm] and [mp4] are the two encodings of the same silent clip; a browser picks whichever it can
 * play. They are only touched on the fallback branch, so a secure context never fetches them.
 */
private fun jsInstall(webm: String, mp4: String) {
  js(
    """
        try {
            if (!window.__vdtWakeInstalled) {
                window.__vdtWakeInstalled = true;

                // What went wrong last, as the browser said it, for the report the server logs.
                window.__vdtWakeFail = function(e) {
                    window.__vdtWakeActive = false;
                    window.__vdtWakeError = e ? ((e.name || 'Error') + ': ' + (e.message || '')) : 'refused';
                };

                var installVideo = function() {
                    window.__vdtWakeRoute = 'video';
                    var v = document.createElement('video');
                    // playsinline or iOS takes the video fullscreen over the dashboard. Muted only
                    // to start with: the autoplay policy refuses a play() nobody asked for unless it
                    // is silent, and a display arms itself with nobody having asked. The first
                    // gesture trades that away — see below for why it has to.
                    v.setAttribute('playsinline', '');
                    v.setAttribute('muted', '');
                    v.muted = true;
                    window.__vdtWakeMuted = true;
                    v.setAttribute('title', 'VDTerminal keep-awake');
                    v.style.cssText =
                        'position:fixed;right:0;bottom:0;width:1px;height:1px;opacity:0;pointer-events:none;';
                    var add = function(type, src) {
                        var s = document.createElement('source');
                        s.src = src;
                        s.type = 'video/' + type;
                        v.appendChild(s);
                    };
                    add('webm', webm);
                    add('mp4', mp4);
                    // The webm is under a second long and loops on its own; the mp4 is longer, and
                    // seeking it back before the end keeps playback continuous rather than looping
                    // through a pause. (Both from NoSleep.js, whose fallback this is.)
                    v.addEventListener('loadedmetadata', function() {
                        if (v.duration <= 1) {
                            v.loop = true;
                        } else {
                            v.addEventListener('timeupdate', function(){
                                if (v.currentTime > 0.5) { v.currentTime = Math.random(); }
                            });
                        }
                    });
                    v.addEventListener('pause', function(){ window.__vdtWakeActive = false; });
                    if (document.body) { document.body.appendChild(v); }
                    window.__vdtWakeVideo = v;

                    // `withSound` says a user gesture has licensed audio, and unmuting is the whole
                    // point of it: iOS yields the idle timer to media playback holding an audio
                    // session, and a muted clip is not that — it plays perfectly and the screen dims
                    // anyway. The clips are silent, so nothing is heard either way; what is spent is
                    // the audio session, which is why this waits for the user to ask.
                    window.__vdtWakeRequest = function(withSound) {
                        try {
                            if (withSound && v.muted) {
                                try { v.pause(); } catch (e) {}
                                v.muted = false;
                                v.removeAttribute('muted');
                                window.__vdtWakeMuted = false;
                            }
                            var p = v.play();
                            if (p && p.then) {
                                p.then(function(){ window.__vdtWakeActive = true; window.__vdtWakeError = null; })
                                 .catch(window.__vdtWakeFail);
                            } else {
                                window.__vdtWakeActive = true;
                            }
                        } catch (e) {
                            window.__vdtWakeFail(e);
                        }
                    };
                    window.__vdtWakeRelease = function() {
                        try { v.pause(); } catch (e) {}
                        window.__vdtWakeActive = false;
                    };
                };

                if (navigator.wakeLock && navigator.wakeLock.request) {
                    window.__vdtWakeRoute = 'screenApi';
                    window.__vdtWakeRequest = function(withSound) {
                        try {
                            navigator.wakeLock.request('screen').then(function(s){
                                window.__vdtWakeLock = s;
                                window.__vdtWakeActive = true;
                                window.__vdtWakeError = null;
                                s.addEventListener('release', function(){ window.__vdtWakeActive = false; });
                            }).catch(window.__vdtWakeFail);
                        } catch (e) {
                            // An API that is there and throws rather than answering is never going to
                            // answer, and without this the page would keep nothing awake at all. No
                            // current browser is known to do it (see the top of the file for the one
                            // that once seemed to); it is cheap insurance on the HTTPS address, which
                            // is where a browser gets the API without having been tried with it.
                            // So switch to the clip for good — installVideo replaces this function, so
                            // it happens once — and ask again with the same gesture, if there was one.
                            window.__vdtWakeFail(e);
                            installVideo();
                            window.__vdtWakeRequest(withSound);
                        }
                    };
                    window.__vdtWakeRelease = function() {
                        try {
                            if (window.__vdtWakeLock) { window.__vdtWakeLock.release(); window.__vdtWakeLock = null; }
                        } catch (e) {}
                        window.__vdtWakeActive = false;
                    };
                } else {
                    installVideo();
                }

                // Not `withSound`: coming back to a visible tab is not a gesture. A clip already
                // unmuted stays unmuted, so this only ever resumes what was running.
                document.addEventListener('visibilitychange', function(){
                    if (document.visibilityState === 'visible' && window.__vdtWantWake) {
                        window.__vdtWakeRequest(false);
                    }
                });
            }
        } catch (e) {}
        """,
  )
}

/**
 * [withSound] passes on whether a user gesture is behind this request, which the fallback needs and
 * the real API doesn't care about.
 */
private fun jsRequest(withSound: Boolean) {
  js("try { if (window.__vdtWakeRequest) window.__vdtWakeRequest(withSound); } catch (e) {}")
}

private fun jsRelease() {
  js(
    """
        try { if (window.__vdtWakeRelease) window.__vdtWakeRelease(); } catch (e) {}
        window.__vdtWakeActive = false;
        """,
  )
}

private fun jsSetWant(want: Boolean) {
  js("window.__vdtWantWake = want;")
}

/**
 * Re-requests the lock on the first user gesture, if it is wanted and either not held or held in a
 * form that doesn't count. Covers browsers that refuse the request on a page nobody has touched yet —
 * a display asks at startup, so without this the refusal would stand for the whole session — and it
 * is the only route by which the fallback's clip can be unmuted, which on iOS is the difference
 * between a video that plays and a screen that stays lit.
 *
 * Hence `|| __vdtWakeMuted`: a muted clip playing away happily reports itself as active, and on iOS
 * that is exactly the state in which the screen still goes out. Undefined on the real API's path, so
 * it costs that path nothing.
 */
private fun jsRetryOnGesture() {
  js(
    """
        try {
            if (!window.__vdtWakeRetry) {
                window.__vdtWakeRetry = true;
                var retry = function() {
                    var wanted = window.__vdtWantWake && window.__vdtWakeRequest;
                    if (wanted && (!window.__vdtWakeActive || window.__vdtWakeMuted)) {
                        window.__vdtWakeRequest(true);
                    }
                };
                var gestures = ['pointerdown', 'touchend', 'click', 'keydown'];
                for (var gi = 0; gi < gestures.length; gi++) {
                    window.addEventListener(gestures[gi], retry, { passive: true });
                }
            }
        } catch (e) {}
        """,
  )
}

private fun jsSupported(): Boolean =
  js("(typeof document !== 'undefined' && typeof document.createElement === 'function')")

private fun jsActive(): Boolean = js("(!!window.__vdtWakeActive)")

/** `screenApi` or `video` once [jsInstall] has picked, else null. */
private fun jsRoute(): String? = js("(window.__vdtWakeRoute || null)")

private fun jsWanted(): Boolean = js("(!!window.__vdtWantWake)")

private fun jsMuted(): Boolean = js("(!!window.__vdtWakeMuted)")

private fun jsError(): String? = js("(window.__vdtWakeError || null)")

/** Toggles the screen wake lock on/off. */
object WakeLock {
  /**
   * The silent clip the fallback loops, served from the app's own resources rather than inlined as a
   * data URI: 9 KB of base64 in a source file would be 9 KB the secure-context path also pays for.
   */
  private const val WEBM = "media/keep-awake.webm"
  private const val MP4 = "media/keep-awake.mp4"

  private var enabled = false
  private var installed = false

  /**
   * Whether *either* route is available, which in a browser means yes. It stays a question because
   * the answer gates the UI: a page with no document at all would show NO WAKE LOCK rather than a
   * button that quietly does nothing.
   */
  val supported: Boolean get() = jsSupported()

  /** Whether the screen is actually being held awake (reflects async success, not just intent). */
  val active: Boolean get() = jsActive()

  /**
   * What the server is told (see [WakeLockReport]): null until something asked for the lock, since
   * which route a page *would* take says nothing anyone needs to read.
   */
  fun report(): WakeLockReport? {
    val route =
      when (jsRoute()) {
        "screenApi" -> WakeLockRoute.ScreenApi
        "video" -> WakeLockRoute.Video
        else -> return null
      }
    return WakeLockReport(
      route = route,
      wanted = jsWanted(),
      held = jsActive(),
      muted = route == WakeLockRoute.Video && jsMuted(),
      error = jsError(),
    )
  }

  private fun install() {
    if (!installed) {
      installed = true
      jsInstall(WEBM, MP4)
    }
  }

  /**
   * Flips the wake lock and returns the new desired state (true = keep screen awake).
   *
   * The press *is* the gesture, so this is the one path that can hand the fallback its audio session
   * outright: on a tablet, one tap of the header's coffee cup and the screen stays lit, with no
   * second tap needed to make it stick.
   */
  fun toggle(): Boolean {
    enabled = !enabled
    install()
    jsSetWant(enabled)
    if (enabled) jsRequest(withSound = true) else jsRelease()
    return enabled
  }

  /**
   * Turns the lock on without a user having asked — display mode wants the screen kept awake from
   * startup and has no header button to press. Idempotent, and arms the gesture retry in case the
   * browser declines the unprompted request (see [jsRetryOnGesture]); a later [toggle] still turns it
   * back off.
   *
   * Silent by necessity: with nobody having touched the page there is no gesture to spend, so the
   * fallback starts muted and the first touch upgrades it. On iOS that first touch is not optional —
   * a display left strictly untouched keeps the muted clip, and iOS keeps dimming.
   */
  fun enable() {
    if (!enabled) {
      enabled = true
      install()
      jsSetWant(true)
      jsRequest(withSound = false)
    }
    jsRetryOnGesture()
  }
}
