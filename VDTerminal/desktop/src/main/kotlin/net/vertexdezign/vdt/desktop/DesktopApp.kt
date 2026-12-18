package net.vertexdezign.vdt.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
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
import java.awt.Dimension
import javax.imageio.ImageIO

/** The app's icon — the mod's own, copied into the resources by the build. */
private fun loadIcon(): ImageBitmap = ServerController::class.java
  .getResourceAsStream("/vdterminal-icon.png")!!
  .use { ImageIO.read(it) }
  .toComposeImageBitmap()

/** What closing the window would do, asked once per run (see [DesktopApp]). */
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
 * point of this program, not the window. The first close asks, since a window that vanishes while the
 * program "keeps running somewhere" is otherwise a mystery; after that it just hides. Quit is in the
 * tray menu and at the foot of the rail.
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
  log: LogBuffer,
  instance: SingleInstance,
  onQuit: () -> Unit,
) {
  val strings = remember { DesktopStrings.forSystem() }
  val icon = remember { BitmapPainter(loadIcon()) }
  val windowState = rememberWindowState(size = DpSize(1120.dp, 760.dp))
  val scope = rememberCoroutineScope()
  var visible by remember { mutableStateOf(true) }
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

  LaunchedEffect(instance) { instance.showRequests.collect { show() } }

  CompositionLocalProvider(LocalDesktopStrings provides strings) {
    Tray(icon = icon, tooltip = strings.appName, primaryAction = show) {
      Item(strings.trayShowWindow, onClick = show)
      Item(strings.trayOpenDashboard, onClick = { controller.addresses()?.let { Platform.openUrl(it.local) } })
      Item(
        strings.trayCopyTabletAddress,
        onClick = { controller.addresses()?.forTablets?.firstOrNull()?.let(Platform::copy) },
      )
      Divider()
      Item(strings.quit, onClick = onQuit)
    }

    Window(
      onCloseRequest = {
        // Hiding was answered this run. Safe at once when a second start can bring the window back;
        // otherwise only while a tray is still there to do it — the tray seen at the first close may
        // have gone since.
        if (asked && instance.reachable) {
          visible = false
        } else if (!checking && question == CloseQuestion.None) {
          checking = true
          scope.launch {
            val tray = withContext(Dispatchers.IO) { Platform.trayAvailable() }
            checking = false
            when {
              !tray && !instance.reachable -> question = CloseQuestion.NoWayBack
              asked -> visible = false
              else -> question = if (tray) CloseQuestion.WithTray else CloseQuestion.WithoutTray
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
      val palette = if (isSystemInDarkTheme()) VdtPalette.Dark else VdtPalette.Light
      VdtTheme(palette) {
        DesktopShell(controller = controller, log = log, icon = icon, onQuit = onQuit)
        if (question == CloseQuestion.NoWayBack) {
          NoWayBackDialog(onQuit = onQuit, onCancel = { question = CloseQuestion.None })
        } else if (question != CloseQuestion.None) {
          CloseDialog(
            withTray = question == CloseQuestion.WithTray,
            onKeepRunning = {
              question = CloseQuestion.None
              asked = true
              visible = false
            },
            onQuit = onQuit,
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

/** The first close's question: keep the server running without the window, or stop it. */
@Composable
private fun CloseDialog(withTray: Boolean, onKeepRunning: () -> Unit, onQuit: () -> Unit, onDismiss: () -> Unit) {
  val strings = LocalDesktopStrings.current
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(strings.closeTitle) },
    text = { Text(if (withTray) strings.closeMessageWithTray else strings.closeMessageWithoutTray) },
    confirmButton = { ActionButton(strings.keepRunning, icon = null, onClick = onKeepRunning, primary = true) },
    dismissButton = { ActionButton(strings.quit, icon = null, onClick = onQuit) },
    containerColor = VdtColors.Surface,
    titleContentColor = VdtColors.TextDark,
    textContentColor = VdtColors.TextDark,
  )
}
