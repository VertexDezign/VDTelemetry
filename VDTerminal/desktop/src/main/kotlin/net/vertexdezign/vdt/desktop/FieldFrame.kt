package net.vertexdezign.vdt.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.vertexdezign.vdt.app.theme.VdtColors

/**
 * The box around a text field's text, as tall as the buttons and switches beside it. Not Material's text
 * field: that one is made for a label floating inside it, and squeezed to a button's height it cuts its
 * own text off.
 */
@Composable
internal fun FieldFrame(
  focused: Boolean,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  error: Boolean = false,
  content: @Composable RowScope.() -> Unit,
) {
  val shape = RoundedCornerShape(6.dp)
  val line =
    when {
      error -> VdtColors.Red
      focused -> VdtColors.Green
      else -> VdtColors.PanelBorder
    }
  Row(
    modifier
      .fillMaxWidth()
      .height(36.dp)
      .clip(shape)
      .background(if (enabled) VdtColors.Surface else VdtColors.Panel)
      .border(if (focused) 2.dp else 1.dp, line, shape)
      .padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    content = content,
  )
}

/** What is typed into a [FieldFrame]. */
@Composable
internal fun fieldTextStyle(enabled: Boolean = true, mono: Boolean = false): TextStyle = LocalTextStyle.current.merge(
  TextStyle(
    fontSize = 13.sp,
    fontFamily = if (mono) FontFamily.Monospace else null,
    color = if (enabled) VdtColors.TextDark else VdtColors.TextDisabled,
  ),
)
