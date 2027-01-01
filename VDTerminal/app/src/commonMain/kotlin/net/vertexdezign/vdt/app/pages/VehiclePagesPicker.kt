package net.vertexdezign.vdt.app.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.vertexdezign.vdt.app.components.ToolButton
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.theme.VdtColors

/** Which other vehicle's pages to copy to [vehicle]: one tap on a source copies all it has. */
@Composable
internal fun VehiclePagesPicker(
  vehicle: PageVehicle,
  sources: List<PageSource>,
  onCopy: (PageSource) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalStrings.current
  Box(
    modifier
      .fillMaxSize()
      .background(VdtColors.Black.copy(alpha = 0.55f))
      .clickable(interactionSource = null, indication = null, onClick = onDismiss)
      .padding(16.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      Modifier
        .widthIn(max = 420.dp)
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .background(VdtColors.Panel)
        .border(1.dp, VdtColors.PanelBorder, RoundedCornerShape(8.dp))
        // Swallow taps on the card so they don't fall through to the dismiss scrim.
        .clickable(interactionSource = null, indication = null) {}
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          strings.launcher.copyPagesTo(vehicle.name),
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold,
          color = VdtColors.TextDark,
          modifier = Modifier.weight(1f),
        )
        ToolButton(Icons.Filled.Close, strings.profiles.close, onClick = onDismiss)
      }
      Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        for (source in sources) SourceRow(source) { onCopy(source) }
      }
    }
  }
}

@Composable
private fun SourceRow(source: PageSource, onClick: () -> Unit) {
  Row(
    Modifier
      .fillMaxWidth()
      .heightIn(min = 44.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(VdtColors.Surface)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      source.vehicle.name,
      color = VdtColors.TextDark,
      fontSize = 13.sp,
      fontWeight = FontWeight.Medium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    Text(LocalStrings.current.launcher.pageCount(source.pages.size), color = VdtColors.DarkGray, fontSize = 11.sp)
  }
}
