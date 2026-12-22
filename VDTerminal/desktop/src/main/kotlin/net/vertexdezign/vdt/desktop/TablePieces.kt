package net.vertexdezign.vdt.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import net.vertexdezign.vdt.app.theme.VdtColors

// What the Status page's channel table and the Connect page's dashboard table are made of.

/** The clock, once a second: what every "ago" and "connected for" is counted from. */
@Composable
internal fun rememberNow(): State<Long> = produceState(System.currentTimeMillis()) {
  while (true) {
    delay(1_000)
    value = System.currentTimeMillis()
  }
}

@Composable
internal fun TableRow(content: @Composable RowScope.() -> Unit) {
  Row(
    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    content = content,
  )
}

@Composable
internal fun RowScope.Heading(text: String, weight: Float) {
  Caption(text, Modifier.weight(weight))
}

@Composable
internal fun Plain(text: String, mono: Boolean = false, bold: Boolean = false) {
  Text(
    text,
    fontSize = 13.sp,
    fontFamily = if (mono) FontFamily.Monospace else null,
    fontWeight = if (bold) FontWeight.SemiBold else null,
    color = VdtColors.TextDark,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
  )
}

/** A table cell's state: an icon and a word, the colour only reinforcing them. */
@Composable
internal fun Marked(icon: ImageVector, tint: Color, text: String) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1)
  }
}

@Composable
internal fun Detail(text: String, modifier: Modifier = Modifier) {
  Text(text, modifier, fontSize = 13.sp, lineHeight = 19.sp, color = VdtColors.TextDark)
}
