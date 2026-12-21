package net.vertexdezign.vdt.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.server.UpdateCheck

/**
 * A newer release than this one, as the running server's update check last found it; null when up to
 * date, while no check has answered, when the check is switched off, and while no server runs.
 *
 * The check lives in the server so the headless one logs the same news; the window asks whichever
 * server runs now. A restart starts a new check, so for the first moments after Apply there is no
 * answer — the notice comes back with the next one.
 */
@Composable
fun availableUpdate(controller: ServerController): UpdateCheck? {
  val state by controller.state.collectAsState()
  val server = (state as? ServerState.Running)?.server
  val check by remember(server) { server?.update ?: MutableStateFlow(null) }.collectAsState()
  return check?.takeIf { it.latest != null && it.url != null }
}

/**
 * The banner above every page while a newer release is out. "Later" hides it for this run, until a
 * newer release is found or VDTerminal starts again; the rail keeps a link to it all along, so hiding it
 * loses nothing. With the window closed, the tray
 * menu has the entry: there is no OS notification, which Nucleus' tray does not offer (see FUTURE.md).
 */
@Composable
fun UpdateBanner(update: UpdateCheck, onLater: () -> Unit, modifier: Modifier = Modifier) {
  val strings = LocalDesktopStrings.current
  val latest = update.latest ?: return
  Card(modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      Icon(DesktopIcons.Download, contentDescription = null, tint = VdtColors.Green, modifier = Modifier.size(22.dp))
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(strings.updateTitle(latest), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = VdtColors.TextDark)
        Text(strings.updateText(update.current), fontSize = 13.sp, color = VdtColors.DarkGray)
      }
      ActionButton(strings.updateLater, icon = null, onClick = onLater)
      ActionButton(strings.updateGet, DesktopIcons.OpenInNew, primary = true, onClick = {
        update.url?.let(Platform::openUrl)
      })
    }
  }
}

/** The rail's link to a newer release, beside the version: always there while one is out. */
@Composable
fun UpdateLink(update: UpdateCheck, modifier: Modifier = Modifier) {
  val strings = LocalDesktopStrings.current
  val latest = update.latest ?: return
  Row(
    modifier
      .clip(RoundedCornerShape(4.dp))
      .clickable(role = Role.Button) { update.url?.let(Platform::openUrl) }
      .padding(horizontal = 4.dp, vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Icon(DesktopIcons.Download, contentDescription = null, tint = VdtColors.Green, modifier = Modifier.size(14.dp))
    Text(strings.updateOut(latest), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = VdtColors.Green)
  }
}
