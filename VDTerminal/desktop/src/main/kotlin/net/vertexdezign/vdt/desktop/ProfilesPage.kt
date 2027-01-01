package net.vertexdezign.vdt.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitDialogParent
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.dialogs.openFileSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.vertexdezign.vdt.ProfileInfo
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.server.DashboardSession
import net.vertexdezign.vdt.server.VdtServer
import java.awt.Window

private const val BROWSER_WEIGHT = 0.32f
private const val ADDRESS_WEIGHT = 0.26f
private const val PROFILE_WEIGHT = 0.42f

/**
 * The dashboards' saved layouts: name, copy, share and delete them, and say which connected device uses
 * which. Making one is the dashboard's side of it, where the layout is.
 */
@Composable
fun ProfilesPage(state: ServerState, parent: Window?, modifier: Modifier = Modifier) {
  val strings = LocalDesktopStrings.current
  Column(
    modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 28.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    PageHeading(strings.profilesTitle, strings.profilesIntro)
    when (state) {
      is ServerState.Running -> Profiles(state.server, parent)

      ServerState.Starting, ServerState.Stopped ->
        Text(strings.startingDetail, fontSize = 14.sp, color = VdtColors.DarkGray)

      // Why is the Connect page's to say, with the button that tries again.
      is ServerState.Failed -> StatusLine(DesktopIcons.ErrorOutline, VdtColors.Red, strings.failedTitle)
    }
  }
}

@Composable
private fun Profiles(server: VdtServer, parent: Window?) {
  val strings = LocalDesktopStrings.current
  val scope = rememberCoroutineScope()
  val profiles by server.profiles.profiles.collectAsState()
  val dashboards by server.dashboards.collectAsState()
  var outcome by remember { mutableStateOf<ProfileOutcome?>(null) }
  var renaming by remember { mutableStateOf<ProfileInfo?>(null) }
  var deleting by remember { mutableStateOf<ProfileInfo?>(null) }

  // [work] may open a dialog, which is the UI thread's; its file work goes to the IO one itself.
  fun run(work: suspend () -> ProfileOutcome?) {
    scope.launch { outcome = guarded(work) }
  }

  fun devicesOn(id: String) = dashboards.count { it.profile == id }

  Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
    ProfilesCard(
      profiles = profiles,
      devicesOn = ::devicesOn,
      onImport = {
        run {
          FileKit
            .openFilePicker(
              type = FileKitType.File(ProfileFiles.EXTENSION),
              dialogSettings = dialog(strings.importTitle, parent),
            )?.file
            ?.let { file -> withContext(Dispatchers.IO) { ProfileFiles.import(server.profiles, file) } }
        }
      },
      onRename = { renaming = it },
      onDuplicate = { profile -> run { silently { server.profiles.duplicate(profile.id) } } },
      onExport = { profile ->
        run {
          FileKit
            .openFileSaver(
              suggestedName = ProfileFiles.suggestedName(profile.name),
              defaultExtension = ProfileFiles.EXTENSION,
              dialogSettings = dialog(strings.exportTitle, parent),
            )?.file
            ?.let { file -> withContext(Dispatchers.IO) { ProfileFiles.export(server.profiles, profile.id, file) } }
        }
      },
      onDelete = { deleting = it },
    )
    outcome?.let { Outcome(it) }
    DevicesCard(
      dashboards.filterNot {
        it.isStreamDeck
      },
      profiles,
      onChoose = { dashboard, id -> server.requestProfile(dashboard.id, id) },
    )
  }

  renaming?.let { profile ->
    RenameDialog(
      profile.name,
      onRename = { name ->
        renaming = null
        run { silently { server.profiles.rename(profile.id, name) } }
      },
      onDismiss = { renaming = null },
    )
  }
  deleting?.let { profile ->
    DeleteDialog(
      profile.name,
      devicesOn(profile.id),
      onDelete = {
        deleting = null
        run { silently { server.profiles.delete(profile.id) } }
      },
      onDismiss = { deleting = null },
    )
  }
}

/** A change that needs no word when it worked: the list above shows it. */
private suspend fun silently(change: () -> Unit): ProfileOutcome? {
  withContext(Dispatchers.IO) { change() }
  return null
}

private fun dialog(title: String, parent: Window?) =
  FileKitDialogSettings(title = title, parent = parent?.let(FileKitDialogParent::awt))

@Composable
private fun Outcome(outcome: ProfileOutcome) {
  val strings = LocalDesktopStrings.current
  val (good, text) =
    when (outcome) {
      is ProfileOutcome.Exported -> true to strings.profileExported(outcome.path)
      is ProfileOutcome.Imported -> true to strings.profileImported(outcome.name)
      is ProfileOutcome.Exists -> false to strings.profileExportExists(outcome.path)
      ProfileOutcome.NotAProfile -> false to strings.profileNotOne
      ProfileOutcome.TooNew -> false to strings.profileTooNew
      ProfileOutcome.Failed -> false to strings.profileFailed
    }
  if (good) {
    StatusLine(DesktopIcons.Check, VdtColors.Green, text)
  } else {
    StatusLine(DesktopIcons.ErrorOutline, VdtColors.Red, text)
  }
}

@Composable
private fun ProfilesCard(
  profiles: List<ProfileInfo>,
  devicesOn: (String) -> Int,
  onImport: () -> Unit,
  onRename: (ProfileInfo) -> Unit,
  onDuplicate: (ProfileInfo) -> Unit,
  onExport: (ProfileInfo) -> Unit,
  onDelete: (ProfileInfo) -> Unit,
) {
  val strings = LocalDesktopStrings.current
  val now by rememberNow()
  Card(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 16.dp), spacing = 0.dp) {
    Row(
      Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Caption(strings.profilesCaption, Modifier.weight(1f))
      ActionButton(strings.importProfile, DesktopIcons.Download, onClick = onImport)
    }
    if (profiles.isEmpty()) Detail(strings.noProfiles, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
    profiles.forEach { profile ->
      HorizontalDivider(color = VdtColors.TrackGray)
      ProfileRow(
        profile,
        strings.profileDetail(devicesOn(profile.id), (now - profile.savedAtEpochMs).coerceAtLeast(0)),
        onRename = { onRename(profile) },
        onDuplicate = { onDuplicate(profile) },
        onExport = { onExport(profile) },
        onDelete = { onDelete(profile) },
      )
    }
  }
}

/** A profile and what can be done with it; the buttons drop under the name where the page is narrow. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileRow(
  profile: ProfileInfo,
  detail: String,
  onRename: () -> Unit,
  onDuplicate: () -> Unit,
  onExport: () -> Unit,
  onDelete: () -> Unit,
) {
  val strings = LocalDesktopStrings.current
  FlowRow(
    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f).widthIn(min = 220.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Plain(profile.name, bold = true)
      Text(detail, fontSize = 12.sp, color = VdtColors.DarkGray)
    }
    // A group of its own, so all four drop together.
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ActionButton(strings.rename, DesktopIcons.Edit, onClick = onRename)
      ActionButton(strings.duplicate, DesktopIcons.ContentCopy, onClick = onDuplicate)
      ActionButton(strings.export, DesktopIcons.Upload, onClick = onExport)
      ActionButton(strings.delete, DesktopIcons.Delete, onClick = onDelete)
    }
  }
}

/** Every connected dashboard with the profile it uses, which is chosen here as well as on the device. */
@Composable
private fun DevicesCard(
  dashboards: List<DashboardSession>,
  profiles: List<ProfileInfo>,
  onChoose: (DashboardSession, String?) -> Unit,
) {
  val strings = LocalDesktopStrings.current
  Card(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 16.dp), spacing = 0.dp) {
    Caption(strings.devicesCaption, Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp))
    if (dashboards.isEmpty()) {
      Detail(strings.noDashboards, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
      return@Card
    }
    TableRow {
      Heading(strings.colDevice, BROWSER_WEIGHT)
      Heading(strings.colAddress, ADDRESS_WEIGHT)
      Heading(strings.colProfile, PROFILE_WEIGHT)
    }
    dashboards.forEach { dashboard ->
      // By device, or an open menu would pass to the next one when its device goes away.
      key(dashboard.id) {
        HorizontalDivider(color = VdtColors.TrackGray)
        TableRow {
          Box(Modifier.weight(BROWSER_WEIGHT)) { Plain(dashboard.browser ?: strings.unknownBrowser, bold = true) }
          Box(Modifier.weight(ADDRESS_WEIGHT)) {
            if (isLoopback(dashboard.address)) Plain(strings.thisPc) else Plain(dashboard.address, mono = true)
          }
          Box(Modifier.weight(PROFILE_WEIGHT)) {
            ProfileChoice(profiles, dashboard.profile, onChoose = { onChoose(dashboard, it) })
          }
        }
      }
    }
    HorizontalDivider(color = VdtColors.TrackGray)
    Text(
      strings.devicesHelp,
      Modifier.padding(horizontal = 20.dp).padding(top = 12.dp),
      fontSize = 12.sp,
      lineHeight = 18.sp,
      color = VdtColors.DarkGray,
    )
  }
}

/**
 * The profile a device uses, and the menu to change it. The button goes on naming the old one until the
 * device says it has changed, which is the only one who knows. One using a deleted profile has its own layout.
 */
@Composable
private fun ProfileChoice(profiles: List<ProfileInfo>, inUse: String?, onChoose: (String?) -> Unit) {
  val strings = LocalDesktopStrings.current
  var open by remember { mutableStateOf(false) }
  val current = profiles.firstOrNull { it.id == inUse }
  Box {
    ActionButton(current?.name ?: strings.ownLayout, DesktopIcons.KeyboardArrowDown, onClick = { open = true })
    DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = VdtColors.Surface) {
      (listOf<ProfileInfo?>(null) + profiles).forEach { profile ->
        val chosen = profile?.id == current?.id
        DropdownMenuItem(
          text = {
            Text(
              profile?.name ?: strings.ownLayout,
              fontSize = 13.sp,
              fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
              color = VdtColors.TextDark,
            )
          },
          leadingIcon = if (chosen) {
            { Icon(DesktopIcons.Check, contentDescription = null, tint = VdtColors.TextDark) }
          } else {
            null
          },
          onClick = {
            open = false
            if (!chosen) onChoose(profile?.id)
          },
        )
      }
    }
  }
}

@Composable
private fun RenameDialog(current: String, onRename: (String) -> Unit, onDismiss: () -> Unit) {
  val strings = LocalDesktopStrings.current
  val name = rememberTextFieldState(current)
  val focus = remember { FocusRequester() }
  val entered = name.text.toString().trim()
  LaunchedEffect(Unit) { focus.requestFocus() }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(strings.renameTitle) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(strings.profileName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        BasicTextField(
          state = name,
          modifier = Modifier.fillMaxWidth().focusRequester(focus),
          lineLimits = TextFieldLineLimits.SingleLine,
          textStyle = fieldTextStyle(),
          cursorBrush = SolidColor(VdtColors.TextDark),
          onKeyboardAction = { if (entered.isNotEmpty()) onRename(entered) },
          decorator = { input -> FieldFrame(focused = true) { Box(Modifier.weight(1f)) { input() } } },
        )
      }
    },
    confirmButton = {
      ActionButton(
        strings.save,
        icon = null,
        onClick = { onRename(entered) },
        primary = true,
        enabled = entered.isNotEmpty(),
      )
    },
    dismissButton = { ActionButton(strings.discard, icon = null, onClick = onDismiss) },
    containerColor = VdtColors.Surface,
    titleContentColor = VdtColors.TextDark,
    textContentColor = VdtColors.TextDark,
  )
}

@Composable
private fun DeleteDialog(name: String, devices: Int, onDelete: () -> Unit, onDismiss: () -> Unit) {
  val strings = LocalDesktopStrings.current
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(strings.deleteTitle(name)) },
    text = { Text(strings.deleteMessage(devices)) },
    confirmButton = { ActionButton(strings.delete, DesktopIcons.Delete, onClick = onDelete, primary = true) },
    dismissButton = { ActionButton(strings.keep, icon = null, onClick = onDismiss) },
    containerColor = VdtColors.Surface,
    titleContentColor = VdtColors.TextDark,
    textContentColor = VdtColors.TextDark,
  )
}
