package net.vertexdezign.vdt.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.nayuki.qrcodegen.QrCode

/** The border a reader needs around the code, in modules: the standard asks for four. */
private const val QUIET_ZONE = 4

/**
 * [text] as a QR code, [size] square including its quiet zone; [description] is what a screen reader says.
 *
 * Black on white in both palettes, on purpose: a camera reads dark modules on a light ground, and an
 * inverted code is one many phone readers refuse. It is a mark for a camera rather than ink on a
 * panel — the one place this window uses literal black and white for something other than the shell.
 */
@Composable
fun QrCode(text: String, description: String, modifier: Modifier = Modifier, size: Dp = 188.dp) {
  val code = remember(text) { QrCode.encodeText(text, QrCode.Ecc.MEDIUM) }
  Canvas(modifier.size(size).semantics { contentDescription = description }) {
    val modules = code.size + 2 * QUIET_ZONE
    val cell = this.size.minDimension / modules
    drawRect(Color.White)
    // Slightly over a cell wide, so neighbouring modules overlap rather than leave hairline seams.
    val module = Size(cell + 0.5f, cell + 0.5f)
    for (y in 0 until code.size) {
      for (x in 0 until code.size) {
        if (code.getModule(x, y)) {
          drawRect(Color.Black, Offset((x + QUIET_ZONE) * cell, (y + QUIET_ZONE) * cell), module)
        }
      }
    }
  }
}
