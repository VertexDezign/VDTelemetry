package net.vertexdezign.vdt.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import dev.nucleusframework.tray.Tray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.app.theme.VdtPalette
import net.vertexdezign.vdt.app.theme.VdtTheme
import net.vertexdezign.vdt.server.CloseAction
import net.vertexdezign.vdt.server.ThemeChoice
import java.awt.Dimension
import javax.imageio.ImageIO

/** The app's icon — the mod's own, copied into the resources by the build. */
internal fun loadIcon(): ImageBitmap = ServerController::class.java
  .getResourceAsStream("/vdterminal-icon.png")!!
  .use { ImageIO.read(it) }
  .toComposeImageBitmap()

/** The palette the player chose for the window, or the system's. */
@Composable
internal fun WindowTheme(choice: ThemeChoice, content: @Composable () -> Unit) {
  val dark =
    when (choice) {
      ThemeChoice.System -> isSystemInDarkTheme()
      ThemeChoice.Light -> false
      ThemeChoice.Dark -> true
    }
  VdtTheme(if (dark) VdtPalette.Dark else VdtPalette.Light, content)
}

/** Whether the close question is up, and which wording (see [DesktopApp]). */
private enum class CloseQuestion {
  None,
  WithTray,
  WithoutTray,

  /** No tray, and a second start could not find this copy either: hidden, the window would be lost. */
  NoWayBack,
}

/**
 * The window and the tray icon around one [ServerController].
 *
 * Closing the window hides it and the server keeps running — the dashboards on the tablet are the
 * point of this program, not the window. Unless the player chose otherwise in the settings
 * ([CloseAction]), the first close of a run asks, since a window that vanishes while the program
 * "keeps running somewhere" is otherwise a mystery; the answer can be remembered. Quit is in the tray
 * menu and at the foot of the rail.
 *
 * The tray is `nucleus.tray` rather than AWT's: AWT knows only the old XEmbed tray, which Wayland
 * compositors' bars (Waybar on Hyprland, sway) don't offer, so the icon never appeared there. Nucleus
 * registers a StatusNotifierItem and falls back to XEmbed itself. Whether anything shows it is asked
 * at the moment of closing ([Platform.trayAvailable]) — a bar started after VDTerminal counts. Without
 * one the question says so: hidden, the window comes back by starting VDTerminal again (see
 * [SingleInstance]). Minimising is no fallback — a tiling compositor has no such thing and ignores it.
 */
// The application's root: it places a window and a tray icon, which no caller lays out.
@Suppress("ktlint:compose:modifier-missing-check")
@Composable
fun ApplicationScope.DesktopApp(
  controller: ServerController,
  store: SettingsStore,
  log: LogBuffer,
  instance: SingleInstance,
  startHidden: Boolean,
  onQuit: () -> Unit,
) {
  val stored by store.stored.collectAsState()
  val strings = remember(stored.window.language) { DesktopStrings.of(stored.window.language) }
  val icon = remember { BitmapPainter(loadIcon()) }
  val windowState = rememberWindowState(size = DpSize(1120.dp, 760.dp))
  val scope = rememberCoroutineScope()
  var visible by remember { mutableStateOf(!startHidden) }
  // Bumped to bring the window to the front; a counter, so the same request twice still fires.
  var raise by remember { mutableIntStateOf(0) }
  var asked by remember { mutableStateOf(false) }
  var question by remember { mutableStateOf(CloseQuestion.None) }
  // One tray check at a time: a second click on close while the first is still asking would otherwise
  // bring the question back after it was answered.
  var checking by remember { mutableStateOf(false) }

  val show: () -> Unit = {
    visible = true
    windowState.isMinimized = false
    raise += 1
  }

  // Looks for a tray, then decides: from the close button, or from "Keep running" when a second start
  // could not bring the window back (the dialog may have stood open while the bar went away).
  fun closeAfterTrayCheck() {
    checking = true
    scope.launch {
      val tray = withContext(Dispatchers.IO) { Platform.trayAvailable() }
      checking = false
      // Read again: the choice may have changed in the Settings while the check ran.
      val decided = stored.window.onClose == CloseAction.KeepRunning || asked
      when {
        stored.window.onClose == CloseAction.Quit -> onQuit()
        !tray && !instance.reachable -> question = CloseQuestion.NoWayBack
        decided -> visible = false
        else -> question = if (tray) CloseQuestion.WithTray else CloseQuestion.WithoutTray
      }
    }
  }

  LaunchedEffect(instance) { instance.showRequests.collect { show() } }
  // This run's answer stands for this run's setting only: choosing "Ask" again in the settings asks.
  LaunchedEffect(stored.window.onClose) { asked = false }

  val update = availableUpdate(controller)
  CompositionLocalProvider(LocalDesktopStrings provides strings) {
    Tray(icon = icon, tooltip = strings.appName, primaryAction = show) {
      Item(strings.trayShowWindow, onClick = show)
      Item(strings.trayOpenDashboard, onClick = { controller.addresses()?.let { Platform.openUrl(it.local) } })
      Item(
        strings.trayCopyTabletAddress,
        onClick = { controller.addresses()?.forTablets?.firstOrNull()?.let(Platform::copy) },
      )
      update?.let { check ->
        Item(strings.trayGetUpdate(check.latest.orEmpty()), onClick = { check.url?.let(Platform::openUrl) })
      }
      Divider()
      Item(strings.quit, onClick = onQuit)
    }

    Window(
      onCloseRequest = {
        when {
          stored.window.onClose == CloseAction.Quit -> {
            onQuit()
          }

          // A check or the question is already under way; a second click must not start another.
          checking || question != CloseQuestion.None -> {
            Unit
          }

          else -> {
            // Hiding was chosen — in the settings, or answered this run. Safe at once when a second start
            // can bring the window back; otherwise only once a tray is seen.
            if ((stored.window.onClose == CloseAction.KeepRunning || asked) && instance.reachable) {
              visible = false
            } else {
              closeAfterTrayCheck()
            }
          }
        }
      },
      state = windowState,
      visible = visible,
      title = strings.appName,
      icon = icon,
    ) {
      LaunchedEffect(Unit) { window.minimumSize = Dimension(720, 560) }
      LaunchedEffect(raise) {
        if (raise > 0) {
          window.toFront()
          window.requestFocus()
        }
      }
      WindowTheme(stored.window.theme) {
        DesktopShell(controller = controller, store = store, log = log, icon = icon, window = window, onQuit = onQuit)
        if (question == CloseQuestion.NoWayBack) {
          NoWayBackDialog(onQuit = onQuit, onCancel = { question = CloseQuestion.None })
        } else if (question != CloseQuestion.None) {
          CloseDialog(
            withTray = question == CloseQuestion.WithTray,
            // Each returns false when the choice was to be remembered and could not be: the dialog
            // stays and says so, rather than act on a choice that the next start will have forgotten.
            onKeepRunning = { remember ->
              val kept =
                !remember || store.update { it.copy(window = it.window.copy(onClose = CloseAction.KeepRunning)) }
              if (kept) {
                question = CloseQuestion.None
                asked = true
                if (instance.reachable) visible = false else closeAfterTrayCheck()
              }
              kept
            },
            onQuit = { remember ->
              val kept = !remember || store.update { it.copy(window = it.window.copy(onClose = CloseAction.Quit)) }
              if (kept) onQuit()
              kept
            },
            onDismiss = { question = CloseQuestion.None },
          )
        }
      }
    }
  }
}

/**
 * Closing where nothing could bring the window back — no tray, and no way for a second start to reach
 * this copy. Hiding it would leave a server nobody can quit short of killing the process, so the only
 * offer is to quit, or to keep the window.
 */
@Composable
private fun NoWayBackDialog(onQuit: () -> Unit, onCancel: () -> Unit) {
  val strings = LocalDesktopStrings.current
  AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(strings.closeTitle) },
    text = { Text(strings.closeMessageNoWayBack) },
    confirmButton = { ActionButton(strings.quit, icon = null, onClick = onQuit, primary = true) },
    dismissButton = { ActionButton(strings.cancel, icon = null, onClick = onCancel) },
    containerColor = VdtColors.Surface,
    titleContentColor = VdtColors.TextDark,
    textContentColor = VdtColors.TextDark,
  )
}

/**
 * The close question: keep the server running without the window, or stop it — each with the offer to
 * remember the answer, which the Settings page can take back.
 */
@Composable
private fun CloseDialog(
  withTray: Boolean,
  onKeepRunning: (remember: Boolean) -> Boolean,
  onQuit: (remember: Boolean) -> Boolean,
  onDismiss: () -> Unit,
) {
  val strings = LocalDesktopStrings.current
  var remember by remember { mutableStateOf(false) }
  var notSaved by remember { mutableStateOf(false) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(strings.closeTitle) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (withTray) strings.closeMessageWithTray else strings.closeMessageWithoutTray)
        Row(
          Modifier.toggleable(value = remember, role = Role.Checkbox, onValueChange = { remember = it }),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(
            checked = remember,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(checkedColor = VdtColors.Green, checkmarkColor = VdtColors.OnFill),
          )
          Text(strings.rememberChoice, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
        }
        if (notSaved) StatusLine(DesktopIcons.ErrorOutline, VdtColors.Red, strings.closeChoiceNotSaved)
      }
    },
    confirmButton = {
      ActionButton(strings.keepRunning, icon = null, onClick = { notSaved = !onKeepRunning(remember) }, primary = true)
    },
    dismissButton = { ActionButton(strings.quit, icon = null, onClick = { notSaved = !onQuit(remember) }) },
    containerColor = VdtColors.Surface,
    titleContentColor = VdtColors.TextDark,
    textContentColor = VdtColors.TextDark,
  )
}
