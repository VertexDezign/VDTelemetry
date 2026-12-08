package net.vertexdezign.vdt.server

import io.nayuki.qrcodegen.QrCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConsoleQrTest {
  private val url = "https://192.168.178.123:3443/"

  /**
   * Read back off the console, the drawing is the code: every module where the encoder put it, dark
   * as the console's background and light as a block, inside a light quiet zone.
   */
  @Test
  fun theDrawingIsTheCode() {
    val qr = QrCode.encodeText(url, QrCode.Ecc.MEDIUM)
    val lines = consoleQr(url).lines()
    val side = qr.size + 4
    assertEquals((side + 1) / 2, lines.size)
    assertTrue(lines.all { it.length == side }, "every line is as wide as the code")

    fun lightAt(x: Int, y: Int): Boolean = when (lines[y / 2][x]) {
      '█' -> true
      '▀' -> y % 2 == 0
      '▄' -> y % 2 == 1
      else -> false
    }
    for (y in 0 until side) {
      for (x in 0 until side) {
        val inCode = x - 2 in 0 until qr.size && y - 2 in 0 until qr.size
        val dark = inCode && qr.getModule(x - 2, y - 2)
        assertEquals(!dark, lightAt(x, y), "module at $x,$y")
      }
    }
  }

  /** The characters every Windows console code page has; anything else would print as `?` there. */
  @Test
  fun usesOnlyHalfBlocks() {
    assertTrue(consoleQr(url).all { it in " ▀▄█\n" })
  }
}
