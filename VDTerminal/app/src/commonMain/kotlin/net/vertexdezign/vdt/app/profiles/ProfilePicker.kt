package net.vertexdezign.vdt.app.profiles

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Icon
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
import net.vertexdezign.vdt.ProfileInfo
import net.vertexdezign.vdt.app.components.SearchField
import net.vertexdezign.vdt.app.components.ToolButton
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.theme.VdtColors

/**
 * Which saved layout this device shows: one of the server's [profiles], or its own, and a field to save
 * the layout it has as a new one. Choosing is all that happens here — renaming, deleting and sharing are
 * in the desktop app, beside the list of who uses what.
 *
 * [inUse] can name a profile that is gone (deleted on the PC); the layout is then the device's own.
 */
@Composable
internal fun ProfilePicker(
  profiles: List<ProfileInfo>,
  inUse: String?,
  onUse: (String?) -> Unit,
  onSaveAsNew: (String) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalStrings.current.profiles
  val chosen = inUse?.takeIf { id -> profiles.any { it.id == id } }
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
          strings.title,
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold,
          color = VdtColors.TextDark,
          modifier = Modifier.weight(1f),
        )
        ToolButton(Icons.Filled.Close, strings.close, onClick = onDismiss)
      }
      Text(strings.intro, fontSize = 12.sp, lineHeight = 16.sp, color = VdtColors.DarkGray)
      Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Choice(strings.thisDeviceOnly, chosen == null) { onUse(null) }
        for (profile in profiles) Choice(profile.name, profile.id == chosen) { onUse(profile.id) }
      }
      SaveAsNew(onSaveAsNew)
    }
  }
}

/** One layout to choose. The mark and the weight tell the chosen one; its fill only underlines them. */
@Composable
private fun Choice(label: String, selected: Boolean, onSelect: () -> Unit) {
  val ink = if (selected) VdtColors.OnFill else VdtColors.TextDark
  Row(
    Modifier
      .fillMaxWidth()
      .heightIn(min = 44.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(if (selected) VdtColors.Green else VdtColors.Surface)
      .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
      .padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      if (selected) Icons.Filled.RadioButtonChecked else Icons.Filled.RadioButtonUnchecked,
      null,
      tint = ink,
      modifier = Modifier.size(18.dp),
    )
    Text(
      label,
      color = ink,
      fontSize = 13.sp,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun SaveAsNew(onSave: (String) -> Unit) {
  val strings = LocalStrings.current.profiles
  val name = rememberTextFieldState()
  val entered = name.text.toString().trim()
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(strings.saveAsNew, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = VdtColors.DarkGray)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      SearchField(name, strings.namePlaceholder, Modifier.weight(1f).heightIn(min = 32.dp))
      val enabled = entered.isNotEmpty()
      Text(
        strings.save,
        color = if (enabled) VdtColors.OnFill else VdtColors.TextDisabled,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier =
        Modifier
          .clip(RoundedCornerShape(6.dp))
          .background(if (enabled) VdtColors.Green else VdtColors.TrackGray)
          .clickable(enabled = enabled, role = Role.Button) { onSave(entered) }
          .padding(horizontal = 14.dp, vertical = 10.dp),
      )
    }
  }
}
