package net.vertexdezign.vdt.app.profiles

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.vertexdezign.vdt.app.components.ToolButton
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.state.LocalVdtStore
import net.vertexdezign.vdt.app.theme.VdtColors

/**
 * What there is to say about the profile in use (see [ProfileNotice]), with the buttons that answer it.
 * Draws nothing while there is nothing.
 *
 * A conflict and an outdated page have no dismiss: until they are answered nothing changed here is saved,
 * and a notice waved away would leave the user believing it is.
 */
@Composable
internal fun ProfileNoticeBar(modifier: Modifier = Modifier) {
  val store = LocalVdtStore.current
  val sync = store.profiles
  val notice by sync.notice.collectAsState()
  // The store's lifetime would do as well, but every one of these ends with the notice gone.
  val scope = rememberCoroutineScope()
  val strings = LocalStrings.current.profiles
  when (val current = notice) {
    null -> Unit

    is ProfileNotice.Changed ->
      Notice(strings.changed(current.name), strings.changedHint, modifier, onDismiss = sync::dismiss) {
        NoticeButton(strings.load) { scope.launch { sync.takeTheirs() } }
      }

    is ProfileNotice.Conflict ->
      Notice(strings.conflict(current.name), strings.conflictHint, modifier) {
        NoticeButton(strings.keepMine) { scope.launch { sync.keepMine() } }
        NoticeButton(strings.takeTheirs) { scope.launch { sync.takeTheirs() } }
      }

    is ProfileNotice.NotSaved ->
      Notice(strings.notSaved, strings.notSavedHint.because(current.reason), modifier, onDismiss = sync::dismiss) {
        NoticeButton(strings.retry) { scope.launch { sync.retry() } }
      }

    is ProfileNotice.NotLoaded ->
      Notice(strings.notLoaded, strings.notLoadedHint.because(current.reason), modifier, onDismiss = sync::dismiss)

    ProfileNotice.Outdated ->
      Notice(strings.outdated, strings.outdatedHint, modifier) { NoticeButton(strings.reload, store.onReload) }
  }
}

private fun String.because(reason: String?) = if (reason == null) this else "$this ($reason)"

/** The bar itself. Wraps: a phone held upright has no room for a sentence and two buttons on one line. */
@Composable
private fun Notice(
  text: String,
  hint: String,
  modifier: Modifier = Modifier,
  onDismiss: (() -> Unit)? = null,
  actions: @Composable () -> Unit = {},
) {
  Row(
    modifier
      .fillMaxWidth()
      .background(VdtColors.Surface)
      .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    FlowRow(
      Modifier.weight(1f),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      itemVerticalAlignment = Alignment.CenterVertically,
    ) {
      // Explicit line heights: a Text with only a font size still gets Material's 24dp line boxes.
      Column(Modifier.weight(1f).widthIn(min = 220.dp)) {
        Text(text, color = VdtColors.TextDark, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold)
        Text(hint, color = VdtColors.DarkGray, fontSize = 11.sp, lineHeight = 14.sp)
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
    }
    if (onDismiss != null) {
      ToolButton(Icons.Filled.Close, LocalStrings.current.profiles.dismiss, onClick = onDismiss)
    }
  }
}

@Composable
private fun NoticeButton(label: String, onClick: () -> Unit) {
  Row(
    Modifier
      .heightIn(min = 40.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(VdtColors.AccentText)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      label,
      color = VdtColors.OnFill,
      fontSize = 11.sp,
      lineHeight = 14.sp,
      fontWeight = FontWeight.Bold,
      softWrap = false,
    )
  }
}
