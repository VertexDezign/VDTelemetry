package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.control.Glyph
import net.vertexdezign.vdt.control.MachineSlot
import net.vertexdezign.vdt.control.StateText
import net.vertexdezign.vdt.control.StateWord
import net.vertexdezign.vdt.control.SwitchIcon
import net.vertexdezign.vdt.control.SwitchState
import net.vertexdezign.vdt.control.VehicleSwitch

/** The Stream Deck Neo's infobar in pixels: all of the screen under OpenDeck, what Elgato's software leaves of it there. */
enum class InfobarSize(val width: Int, val height: Int) { OPENDECK(248, 58), ELGATO(232, 50) }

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

  /** Characters times font size that fit across a key, for bold text of the usual mix of letters. */
  private const val LINE_WIDTH = 224
  private const val SMALLEST_TEXT = 14

  /** An entry in the deck software's list: the bare glyph. */
  fun icon(glyph: Glyph): String = svg(144, 144, glyph(glyph, x = 24, y = 24, size = 96, fill = "#FFF"))

  /**
   * A switch's key. [state] is null where there is nothing to switch; the switch's own icon then says what the key is
   * for. The machine is named unless it is the selected one.
   */
  fun switch(switch: VehicleSwitch, state: SwitchState?, words: DeckWords): String {
    val ink = when {
      state == null -> FAINT
      state.on -> INK
      state.command == null -> FAINT
      switch.name.isChoice -> LIT
      else -> DIM
    }
    return switchKey(
      switch,
      icon = state?.icon ?: switch.icon,
      plate = if (state?.on == true) LIT else "#000",
      glyphInk = ink,
      wordInk = if (state != null && ink == FAINT) DIM else ink,
      word = when (val label = state?.word) {
        null -> "--"
        is StateWord -> words.state(label)
        is StateText -> label.text
      },
      words = words,
    )
  }

  fun switchOffline(switch: VehicleSwitch, words: DeckWords): String =
    switchKey(switch, switch.icon, plate = "#000", glyphInk = FAINT, wordInk = FAINT, words.offline, words)

  private fun switchKey(
    switch: VehicleSwitch,
    icon: SwitchIcon,
    plate: String,
    glyphInk: String,
    wordInk: String,
    word: String,
    words: DeckWords,
  ): String {
    val function = words.function(switch.name)
    val slot = switch.slot?.takeIf { it != MachineSlot.SELECTED }?.let(words::slot)
    val captions = listOfNotNull(function, slot)
    val glyphSize = when (captions.size) {
      0 -> 78
      1 -> 60
      else -> 44
    }
    val body =
      glyph(icon.glyph, x = 72 - glyphSize / 2, y = if (captions.isEmpty()) 14 else 6, size = glyphSize, glyphInk) +
        captions.withIndex().joinToString("") { (line, caption) ->
          fitted(caption, y = 92 - 22 * (captions.lastIndex - line), largest = 20, fill = wordInk)
        }
    return key(plate, body + fitted(word, y = 126, largest = 28, fill = wordInk))
  }

  /** One line across the key, as large as its length allows; past the smallest readable size it is cut. */
  private fun fitted(line: String, y: Int, largest: Int, fill: String): String {
    val size = (LINE_WIDTH / line.length).coerceIn(SMALLEST_TEXT, largest)
    return text(shortened(line, LINE_WIDTH / SMALLEST_TEXT), x = 72, y = y, size = size, fill = fill)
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

  fun levelInfobar(level: LevelReading, size: InfobarSize): String = infobar(
    size,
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

  fun speedInfobar(speed: SpeedReading, words: DeckWords, size: InfobarSize): String = infobar(
    size,
    text(speed.value, x = 84, y = 46, size = 48, fill = LIT, anchor = "end") +
      text(speed.unit, x = 92, y = 46, size = 20, fill = DIM, anchor = "start") +
      cruise(speed, words, x = 240, y = 46, size = 20, anchor = "end"),
  )

  fun offlineKey(words: DeckWords): String =
    key(plate = "#000", body = text(words.offline, x = 72, y = 82, size = 28, fill = FAINT))

  fun offlineInfobar(words: DeckWords, size: InfobarSize): String =
    infobar(size, text(words.offline, x = InfobarSize.OPENDECK.width / 2, y = 37, size = 24, fill = FAINT))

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

  /** [body] is laid out for OpenDeck's infobar, and scaled and centred on the smaller one. */
  private fun infobar(size: InfobarSize, body: String): String {
    val scale = minOf(
      size.width / InfobarSize.OPENDECK.width.toDouble(),
      size.height / InfobarSize.OPENDECK.height.toDouble(),
    )
    val left = (size.width - InfobarSize.OPENDECK.width * scale) / 2
    val fitted = if (size ==
      InfobarSize.OPENDECK
    ) {
      body
    } else {
      """<g transform="translate($left 0) scale($scale)">$body</g>"""
    }
    return svg(size.width, size.height, """<rect width="${size.width}" height="${size.height}" fill="#000"/>$fitted""")
  }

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
