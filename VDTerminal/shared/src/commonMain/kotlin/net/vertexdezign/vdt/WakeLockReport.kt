package net.vertexdezign.vdt

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * How a dashboard is keeping its screen on, as it tells the server — `POST /api/wake-lock`, logged
 * in the console window.
 *
 * It exists for support. The two routes behave very differently per device (the video fallback
 * holds an iPad and not an Android tablet; the screen API needs a secure context the tablet often
 * isn't in), and the dashboard's own AWAKE says only that the mechanism is running. The console is
 * the one log a player can read and paste, so that is where "which route, and did it hold" goes.
 *
 * Sent when it changes, not on a timer. Not over the WebSocket on purpose: it describes the browser,
 * not the game, so it has no business in [ClientMessage], whose every other type ends up in front of
 * the mod.
 */
@Serializable
data class WakeLockReport(
  val route: WakeLockRoute,
  /** Whether the user (or display mode) asked for the screen to be kept on. */
  val wanted: Boolean,
  /** Whether it is held: the API's sentinel is live, or the fallback's clip is playing. */
  val held: Boolean,
  /** Fallback only: still muted, which on iOS means playing without holding the screen. */
  val muted: Boolean = false,
  /** Why the last request failed, as the browser put it (`NotAllowedError: …`), if it did. */
  val error: String? = null,
)

@Serializable
enum class WakeLockRoute {
  /** The Screen Wake Lock API — only in a secure context: `localhost`, or the HTTPS address. */
  @SerialName("screenApi")
  ScreenApi,

  /** The looping silent clip, for a page on plain HTTP from another device. */
  @SerialName("video")
  Video,
}
