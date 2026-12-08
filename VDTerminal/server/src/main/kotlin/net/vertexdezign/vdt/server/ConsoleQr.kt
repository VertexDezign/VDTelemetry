package net.vertexdezign.vdt.server

import io.nayuki.qrcodegen.QrCode

/** Light modules around the code. The spec asks for 4; phone cameras read 2 without trouble. */
private const val QUIET_ZONE = 2

/**
 * [text] as a QR code drawn in the console, for the tablet to scan instead of typing an address.
 *
 * Two module rows per line, in half blocks (`▀ ▄ █`): a console cell is about twice as tall as it is
 * wide, so that keeps the modules square and the code a third of a screen tall rather than two-thirds.
 * The three characters are in every Windows console code page as well as in UTF-8, which is why
 * these and not anything finer.
 *
 * Drawn for a dark console, which is what the release opens: a *light* module is a block, a dark one
 * is the console's own background, and the quiet zone is drawn light so the code has its margin
 * whatever surrounds it. In a light-themed terminal it comes out inverted, which some readers refuse
 * — the address printed above it is the fallback either way.
 */
internal fun consoleQr(text: String): String {
  val qr = QrCode.encodeText(text, QrCode.Ecc.MEDIUM)
  val side = qr.size + 2 * QUIET_ZONE

  fun light(x: Int, y: Int): Boolean {
    if (y >= side) return false // past the bottom edge: console background
    val cx = x - QUIET_ZONE
    val cy = y - QUIET_ZONE
    val inCode = cx in 0 until qr.size && cy in 0 until qr.size
    return !(inCode && qr.getModule(cx, cy))
  }

  return (0 until side step 2).joinToString("\n") { y ->
    buildString {
      for (x in 0 until side) {
        append(
          when {
            light(x, y) && light(x, y + 1) -> '█'
            light(x, y) -> '▀'
            light(x, y + 1) -> '▄'
            else -> ' '
          },
        )
      }
    }
  }
}
