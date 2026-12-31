package net.vertexdezign.vdt.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.server.TerminalVersion
import net.vertexdezign.vdt.server.UpdateCheck
import java.awt.Window

/** The window's pages, in rail order. */
enum class Page { Connect, Profiles, Status, Logs, Settings }

/** The whole window: the rail on the left, the chosen page beside it. */
@Composable
fun DesktopShell(
  controller: ServerController,
  store: SettingsStore,
  log: LogBuffer,
  icon: Painter,
  window: Window?,
  onQuit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var page by rememberSaveable { mutableStateOf(Page.Connect) }
  val state by controller.state.collectAsState()
  // Outlives the Settings page, so an Apply finishes — rollback included — when the player moves on.
  val scope = rememberCoroutineScope()
  val settingsApply = remember { SettingsApply(scope) }
  val update = availableUpdate(controller)
  // The release "Later" was said to; a newer one shows again. Kept for this run only, not in
  // settings.yml, on purpose: "later" is a reminder, and the next start is when it comes back.
  var later by rememberSaveable { mutableStateOf<String?>(null) }
  Row(modifier.fillMaxSize().background(VdtColors.Light)) {
    Rail(page = page, onPage = { page = it }, state = state, update = update, icon = icon, onQuit = onQuit)
    Column(Modifier.weight(1f).fillMaxHeight()) {
      if (update != null && update.latest != later) {
        UpdateBanner(update, onLater = {
          later = update.latest
        }, Modifier.padding(start = 32.dp, end = 32.dp, top = 20.dp))
      }
      Box(Modifier.weight(1f).fillMaxWidth()) {
        PageContent(page, controller, store, log, settingsApply, window, state)
      }
    }
  }
}

@Composable
private fun PageContent(
  page: Page,
  controller: ServerController,
  store: SettingsStore,
  log: LogBuffer,
  settingsApply: SettingsApply,
  window: Window?,
  state: ServerState,
) {
  when (page) {
    // Not while an Apply runs: between its failed start and its rollback the controller still holds the
    // refused settings, and a retry would start those again after the previous ones were put back.
    Page.Connect -> ConnectPage(
      state,
      canRetry = !settingsApply.applying,
      onRetry = { if (!settingsApply.applying) controller.restart(controller.settings.value) },
    )

    Page.Profiles -> ProfilesPage(state, parent = window)

    Page.Status -> StatusPage(controller, store, parent = window)

    Page.Logs -> LogsPage(log, logFolder = DesktopLogging.logFolder(controller.dataDir))

    Page.Settings -> SettingsPage(controller, store, settingsApply, parent = window)
  }
}

@Composable
private fun Rail(
  page: Page,
  onPage: (Page) -> Unit,
  state: ServerState,
  update: UpdateCheck?,
  icon: Painter,
  onQuit: () -> Unit,
) {
  val strings = LocalDesktopStrings.current
  Column(
    Modifier
      .width(232.dp)
      .fillMaxHeight()
      .background(VdtColors.Panel)
      .padding(horizontal = 14.dp, vertical = 20.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Row(Modifier.padding(start = 6.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
      Image(icon, contentDescription = null, modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)))
      Spacer(Modifier.width(10.dp))
      Text(strings.appName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = VdtColors.TextDark)
    }
    NavItem(strings.navConnect, DesktopIcons.Link, selected = page == Page.Connect) { onPage(Page.Connect) }
    NavItem(strings.navProfiles, DesktopIcons.DashboardCustomize, selected = page == Page.Profiles) {
      onPage(Page.Profiles)
    }
    NavItem(strings.navStatus, DesktopIcons.MonitorHeart, selected = page == Page.Status) { onPage(Page.Status) }
    NavItem(strings.navLogs, DesktopIcons.ListAlt, selected = page == Page.Logs) { onPage(Page.Logs) }
    NavItem(strings.navSettings, DesktopIcons.Settings, selected = page == Page.Settings) { onPage(Page.Settings) }
    Spacer(Modifier.weight(1f))
    ServerStatusCard(state)
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(
        strings.version(TerminalVersion.raw?.takeUnless { "-dev" in it }),
        fontSize = 12.sp,
        color = VdtColors.DarkGray,
        modifier = Modifier.weight(1f),
      )
      update?.let { UpdateLink(it) }
    }
    QuitButton(onQuit)
  }
}

/**
 * One rail entry. The chosen one is filled and bold — weight and fill, not the green alone, tell it
 * from the others (the design rules: hue never carries a state on its own).
 */
@Composable
private fun NavItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
  val fill = if (selected) VdtColors.Green else Color.Transparent
  val ink = if (selected) VdtColors.OnFill else VdtColors.TextDark
  Row(
    Modifier
      .fillMaxWidth()
      .height(44.dp)
      .clip(RoundedCornerShape(8.dp))
      .background(fill)
      .semantics { this.selected = selected }
      .clickable(role = Role.Tab, onClick = onClick)
      .padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
    Text(label, color = ink, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
  }
}

/** The server's state in a word and an icon, with its ports and how many dashboards it is feeding. */
@Composable
private fun ServerStatusCard(state: ServerState) {
  val strings = LocalDesktopStrings.current
  val (icon, label, tint) =
    when (state) {
      is ServerState.Running -> Triple(DesktopIcons.CheckCircle, strings.serverRunning, VdtColors.Green)
      ServerState.Starting -> Triple(DesktopIcons.HourglassTop, strings.serverStarting, VdtColors.DarkGray)
      is ServerState.Failed -> Triple(DesktopIcons.ErrorOutline, strings.serverFailed, VdtColors.Red)
      ServerState.Stopped -> Triple(DesktopIcons.StopCircle, strings.serverStopped, VdtColors.DarkGray)
    }
  Card(contentPadding = PaddingValues(12.dp), spacing = 6.dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
      Text(label, color = tint, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
    if (state is ServerState.Running) {
      val addresses by state.server.addresses.collectAsState()
      val dashboards by state.server.dashboards.collectAsState()
      addresses?.let { Text(strings.ports(it.port, it.securePort), fontSize = 12.sp, color = VdtColors.DarkGray) }
      Text(strings.dashboardsConnected(dashboards.size), fontSize = 12.sp, color = VdtColors.DarkGray)
    }
  }
}

@Composable
private fun QuitButton(onQuit: () -> Unit) {
  val strings = LocalDesktopStrings.current
  Row(
    Modifier
      .fillMaxWidth()
      .height(40.dp)
      .clip(RoundedCornerShape(8.dp))
      .clickable(role = Role.Button, onClick = onQuit)
      .padding(horizontal = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      DesktopIcons.PowerSettingsNew,
      contentDescription = null,
      tint = VdtColors.DarkGray,
      modifier = Modifier.size(16.dp),
    )
    Text(strings.quit, fontSize = 13.sp, color = VdtColors.DarkGray)
  }
}

// --- Building blocks the pages share ------------------------------------------------------------

/** A state in an icon and words; the colour only reinforces them. */
@Composable
fun StatusLine(icon: ImageVector, tint: Color, text: String, modifier: Modifier = Modifier) {
  Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = tint)
  }
}

/** A raised panel: the window's card. */
@Composable
fun Card(
  modifier: Modifier = Modifier,
  contentPadding: PaddingValues = PaddingValues(20.dp),
  spacing: androidx.compose.ui.unit.Dp = 12.dp,
  content: @Composable ColumnScope.() -> Unit,
) {
  val shape = RoundedCornerShape(10.dp)
  Column(
    modifier
      .clip(shape)
      .background(VdtColors.Surface)
      .border(1.dp, VdtColors.PanelBorder, shape)
      .padding(contentPadding),
    verticalArrangement = Arrangement.spacedBy(spacing),
    content = content,
  )
}

/** The small capitals that name a card. */
@Composable
fun Caption(text: String, modifier: Modifier = Modifier) {
  Text(
    text.uppercase(),
    modifier = modifier,
    fontSize = 11.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = 0.5.sp,
    color = VdtColors.DarkGray,
  )
}

/** A page's heading and the line under it. */
@Composable
fun PageHeading(title: String, intro: String, modifier: Modifier = Modifier) {
  Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = VdtColors.TextDark)
    Text(intro, fontSize = 14.sp, color = VdtColors.DarkGray)
  }
}

private val buttonShape = RoundedCornerShape(6.dp)
private val buttonPadding = PaddingValues(horizontal = 12.dp)

/**
 * The window's button: [primary] is the one green action of its row; the rest are outlined. Both
 * carry a word — an icon-only button is a guess for anyone who hasn't used it before.
 */
@Composable
fun ActionButton(
  label: String,
  icon: ImageVector?,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  primary: Boolean = false,
  enabled: Boolean = true,
) {
  val content: @Composable () -> Unit = {
    if (icon != null) {
      Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(6.dp))
    }
    Text(
      label,
      fontSize = 13.sp,
      fontWeight = if (primary) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
  if (primary) {
    Button(
      onClick = onClick,
      modifier = modifier.height(36.dp),
      enabled = enabled,
      shape = buttonShape,
      contentPadding = buttonPadding,
      colors = ButtonDefaults.buttonColors(containerColor = VdtColors.Green, contentColor = VdtColors.OnFill),
    ) { content() }
  } else {
    OutlinedButton(
      onClick = onClick,
      modifier = modifier.height(36.dp),
      enabled = enabled,
      shape = buttonShape,
      contentPadding = buttonPadding,
      colors = ButtonDefaults.outlinedButtonColors(
        containerColor = VdtColors.Surface,
        contentColor = VdtColors.TextDark,
      ),
      border = androidx.compose.foundation.BorderStroke(1.dp, VdtColors.PanelBorder),
    ) { content() }
  }
}

/** One of a few choices. The chosen one is dark and bold, not merely another colour. */
@Composable
fun <T> Segmented(
  options: List<Pair<T, String>>,
  selected: T,
  onSelect: (T) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val shape = RoundedCornerShape(6.dp)
  Row(
    modifier.clip(shape).border(1.dp, VdtColors.PanelBorder, shape).background(VdtColors.Surface).selectableGroup(),
  ) {
    options.forEach { (option, label) ->
      val chosen = option == selected
      Box(
        Modifier
          .height(36.dp)
          .background(if (chosen) VdtColors.TextDark else VdtColors.Surface)
          .selectable(selected = chosen, enabled = enabled, role = Role.RadioButton, onClick = { onSelect(option) })
          .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          label,
          fontSize = 13.sp,
          fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
          color =
          when {
            chosen -> VdtColors.Surface
            enabled -> VdtColors.TextDark
            else -> VdtColors.TextDisabled
          },
        )
      }
    }
  }
}
