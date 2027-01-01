package net.vertexdezign.vdt.streamdeck

/**
 * What the keys and the infobar look like, as SVG. The deck software rasterizes it.
 *
 * Same rules as the dashboard: a state differs in brightness and in a word, never in hue alone, and marks are drawn
 * rather than typed. On is a light plate with dark ink, off a black plate with dim ink.
 */
object KeyArt {
  private const val LIT = "#F4F4F4"
  private const val INK = "#101010"
  private const val DIM = "#8C8C8C"
  private const val FAINT = "#4A4A4A"

  /** The Stream Deck Neo's infobar, in pixels. */
  private const val INFOBAR_WIDTH = 248
  private const val INFOBAR_HEIGHT = 58

  fun beacon(state: BeaconState): String {
    val on = state == BeaconState.ON
    val ink = when (state) {
      BeaconState.ON -> INK
      BeaconState.OFF -> DIM
      BeaconState.NONE, BeaconState.OFFLINE -> FAINT
    }
    val word = when (state) {
      BeaconState.ON -> "ON"
      BeaconState.OFF -> "OFF"
      BeaconState.NONE -> "NONE"
      BeaconState.OFFLINE -> "OFFLINE"
    }
    val rays = """<path d="M72 24V12M38 36l-9-9M106 36l9-9" stroke="$ink" stroke-width="7" stroke-linecap="round"/>"""
    return key(
      plate = if (on) LIT else "#000",
      body =
      """<path d="M48 80V60a24 24 0 0 1 48 0v20z" fill="$ink"/>""" +
        """<path d="M38 92h68" stroke="$ink" stroke-width="10" stroke-linecap="round"/>""" +
        (if (on) rays else "") +
        text(word, x = 72, y = 131, size = 28, fill = ink),
    )
  }

  fun speedKey(speed: SpeedReading?): String = key(
    plate = "#000",
    body =
    if (speed == null) {
      text("OFFLINE", x = 72, y = 82, size = 28, fill = FAINT)
    } else {
      text(speed.value, x = 72, y = 76, size = 64, fill = LIT) +
        text(speed.unit, x = 72, y = 104, size = 22, fill = DIM) +
        text(cruise(speed), x = 72, y = 132, size = 22, fill = if (speed.cruiseActive) LIT else DIM)
    },
  )

  fun speedInfobar(speed: SpeedReading?): String = svg(
    INFOBAR_WIDTH,
    INFOBAR_HEIGHT,
    """<rect width="$INFOBAR_WIDTH" height="$INFOBAR_HEIGHT" fill="#000"/>""" +
      if (speed == null) {
        text("OFFLINE", x = INFOBAR_WIDTH / 2, y = 37, size = 24, fill = FAINT)
      } else {
        text(speed.value, x = 84, y = 46, size = 48, fill = LIT, anchor = "end") +
          text(speed.unit, x = 92, y = 46, size = 20, fill = DIM, anchor = "start") +
          text(cruise(speed), x = 240, y = 46, size = 20, fill = if (speed.cruiseActive) LIT else DIM, anchor = "end")
      },
  )

  /** The word carries whether cruise control is running; the brightness only repeats it. */
  private fun cruise(speed: SpeedReading): String =
    speed.cruiseTarget?.let { if (speed.cruiseActive) "CC $it" else "CC OFF" }.orEmpty()

  private fun key(plate: String, body: String): String =
    svg(144, 144, """<rect width="144" height="144" fill="$plate"/>$body""")

  private fun text(text: String, x: Int, y: Int, size: Int, fill: String, anchor: String = "middle"): String =
    """<text x="$x" y="$y" font-family="sans-serif" font-weight="bold" font-size="$size" fill="$fill" """ +
      """text-anchor="$anchor">${escape(text)}</text>"""

  private fun svg(width: Int, height: Int, body: String): String =
    """<svg xmlns="http://www.w3.org/2000/svg" width="$width" height="$height" """ +
      """viewBox="0 0 $width $height">$body</svg>"""

  private fun escape(text: String): String = text.replace("&", "&amp;").replace("<", "&lt;")
}
