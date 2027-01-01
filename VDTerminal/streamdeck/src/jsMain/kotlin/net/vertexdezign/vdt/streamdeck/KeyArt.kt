package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.control.Glyph
import net.vertexdezign.vdt.control.MachineSlot
import net.vertexdezign.vdt.control.StateWord
import net.vertexdezign.vdt.control.SwitchIcon
import net.vertexdezign.vdt.control.SwitchState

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

  /** An entry in the deck software's list: the bare glyph. */
  fun icon(glyph: Glyph): String = svg(144, 144, glyph(glyph, x = 24, y = 24, size = 96, fill = "#FFF"))

  /**
   * A switch's key. [state] is null where there is nothing to switch; [icon] then says what the key is for. [slot] is
   * named on the key unless it is the selected machine.
   */
  fun switch(icon: SwitchIcon, state: SwitchState?, slot: MachineSlot?, words: DeckWords): String {
    val ink = when {
      state == null -> FAINT
      state.on -> INK
      state.command == null -> FAINT
      else -> DIM
    }
    return switchKey(
      icon = state?.icon ?: icon,
      plate = if (state?.on == true) LIT else "#000",
      glyphInk = ink,
      wordInk = if (state != null && !state.on) DIM else ink,
      slot = slot,
      word = state?.let { words.state(it.word) } ?: "--",
      words = words,
    )
  }

  fun switchOffline(icon: SwitchIcon, slot: MachineSlot?, words: DeckWords): String =
    switchKey(icon, plate = "#000", glyphInk = FAINT, wordInk = FAINT, slot, words.offline, words)

  private fun switchKey(
    icon: SwitchIcon,
    plate: String,
    glyphInk: String,
    wordInk: String,
    slot: MachineSlot?,
    word: String,
    words: DeckWords,
  ): String {
    val named = slot?.takeIf { it != MachineSlot.SELECTED }
    val body =
      if (named == null) {
        glyph(icon.glyph, x = 33, y = 14, size = 78, fill = glyphInk)
      } else {
        glyph(icon.glyph, x = 42, y = 8, size = 60, fill = glyphInk) +
          text(words.slot(named), x = 72, y = 92, size = 20, fill = wordInk)
      }
    return key(plate, body + text(word, x = 72, y = 126, size = wordSize(word), fill = wordInk))
  }

  /** German has long ones: "Ausgeklappt" still has to fit across the key. */
  private fun wordSize(word: String): Int = when {
    word.length <= 7 -> 28
    word.length <= 9 -> 24
    else -> 20
  }

  /** The key that steps the displays. On a Neo's touch points only its average brightness shows. */
  fun nextView(words: DeckWords): String = key(
    plate = "#000",
    body =
    glyph(MaterialGlyphs.DoubleArrow, x = 33, y = 14, size = 78, fill = LIT) +
      text(words.view, x = 72, y = 126, size = 28, fill = LIT),
  )

  fun levelKey(level: LevelReading): String = key(
    plate = "#000",
    body =
    text(shortened(level.title, 13), x = 72, y = 30, size = 18, fill = DIM) +
      text(percent(level), x = 72, y = 86, size = 46, fill = LIT) +
      bar(level, x = 12, y = 104, width = 120, height = 24),
  )

  fun levelInfobar(level: LevelReading): String = infobar(
    text(shortened(level.title, 17), x = 6, y = 21, size = 17, fill = DIM, anchor = "start") +
      text(percent(level), x = 242, y = 24, size = 26, fill = LIT, anchor = "end") +
      bar(level, x = 6, y = 33, width = 236, height = 19),
  )

  private fun percent(level: LevelReading): String = level.percent?.let { "$it%" } ?: "--"

  /** Cut by count, as SVG cannot measure: the game's names for what a tank holds run to 26 characters. */
  private fun shortened(title: String, length: Int): String =
    if (title.length <= length) title else title.take(length - 1).trimEnd() + "\u2026"

  private fun bar(level: LevelReading, x: Int, y: Int, width: Int, height: Int): String {
    val filled = (width - 8) * (level.percent ?: 0).coerceIn(0, 100) / 100
    return rect(x, y, width, height, DIM) + rect(x + 2, y + 2, width - 4, height - 4, "#000") +
      if (filled > 0) rect(x + 4, y + 4, filled, height - 8, LIT) else ""
  }

  fun speedKey(speed: SpeedReading, words: DeckWords): String = key(
    plate = "#000",
    body =
    text(speed.value, x = 72, y = 76, size = 64, fill = LIT) +
      text(speed.unit, x = 72, y = 104, size = 22, fill = DIM) +
      cruise(speed, words, x = 72, y = 132, size = 22),
  )

  fun speedInfobar(speed: SpeedReading, words: DeckWords): String = infobar(
    text(speed.value, x = 84, y = 46, size = 48, fill = LIT, anchor = "end") +
      text(speed.unit, x = 92, y = 46, size = 20, fill = DIM, anchor = "start") +
      cruise(speed, words, x = 240, y = 46, size = 20, anchor = "end"),
  )

  fun offlineKey(words: DeckWords): String =
    key(plate = "#000", body = text(words.offline, x = 72, y = 82, size = 28, fill = FAINT))

  fun offlineInfobar(words: DeckWords): String =
    infobar(text(words.offline, x = INFOBAR_WIDTH / 2, y = 37, size = 24, fill = FAINT))

  /** The word carries whether cruise control is running; the brightness only repeats it. */
  private fun cruise(
    speed: SpeedReading,
    words: DeckWords,
    x: Int,
    y: Int,
    size: Int,
    anchor: String = "middle",
  ): String {
    val target = speed.cruiseTarget ?: return ""
    val word = if (speed.cruiseActive) "$target" else words.state(StateWord.OFF)
    return text("CC $word", x, y, size, fill = if (speed.cruiseActive) LIT else DIM, anchor)
  }

  private fun rect(x: Int, y: Int, width: Int, height: Int, fill: String): String =
    """<rect x="$x" y="$y" width="$width" height="$height" fill="$fill"/>"""

  private fun infobar(body: String): String =
    svg(INFOBAR_WIDTH, INFOBAR_HEIGHT, """<rect width="$INFOBAR_WIDTH" height="$INFOBAR_HEIGHT" fill="#000"/>$body""")

  private fun key(plate: String, body: String): String =
    svg(144, 144, """<rect width="144" height="144" fill="$plate"/>$body""")

  private fun glyph(glyph: Glyph, x: Int, y: Int, size: Int, fill: String): String {
    val paths =
      glyph.layers.joinToString("") { layer ->
        val rule = if (layer.evenOdd) "evenodd" else "nonzero"
        """<path d="${layer.path}" fill-rule="$rule" """ +
          """transform="translate(${layer.dx} ${layer.dy}) scale(${layer.scaleX} ${layer.scaleY})"/>"""
      }
    return """<g fill="$fill" transform="translate($x $y) scale(${size / 24.0})">$paths</g>"""
  }

  private fun text(text: String, x: Int, y: Int, size: Int, fill: String, anchor: String = "middle"): String =
    """<text x="$x" y="$y" font-family="sans-serif" font-weight="bold" font-size="$size" fill="$fill" """ +
      """text-anchor="$anchor">${escape(text)}</text>"""

  private fun svg(width: Int, height: Int, body: String): String =
    """<svg xmlns="http://www.w3.org/2000/svg" width="$width" height="$height" """ +
      """viewBox="0 0 $width $height">$body</svg>"""

  private fun escape(text: String): String = text.replace("&", "&amp;").replace("<", "&lt;")
}
