package net.vertexdezign.vdt.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import net.vertexdezign.vdt.app.theme.VdtPalette
import net.vertexdezign.vdt.app.theme.VdtTheme
import java.awt.Dimension
import javax.imageio.ImageIO

/** The app's icon — the mod's own, copied into the resources by the build. */
private fun loadIcon(): ImageBitmap = ServerController::class.java
  .getResourceAsStream("/vdterminal-icon.png")!!
  .use { ImageIO.read(it) }
  .toComposeImageBitmap()

/**
 * The window and the tray icon around one [ServerController].
 *
 * Closing the window hides it and the server keeps running — the dashboards on the tablet are the
 * point of this program, not the window. The first close says so with a tray notification, since a
 * window that vanishes while the program "keeps running somewhere" is otherwise a mystery. Quit is in
 * the tray menu and at the foot of the rail.
 *
 * Where the desktop has no tray (stock GNOME without the AppIndicator extension), hiding the window
 * would leave no way back to it, so closing minimises instead.
 */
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
  val trayState = rememberTrayState()
  var visible by remember { mutableStateOf(true) }
  // Bumped to bring the window to the front; a counter, so the same request twice still fires.
  var raise by remember { mutableIntStateOf(0) }
  var hintShown by remember { mutableStateOf(false) }

  val show: () -> Unit = {
    visible = true
    windowState.isMinimized = false
    raise += 1
  }

  LaunchedEffect(instance) { instance.showRequests.collect { show() } }

  CompositionLocalProvider(LocalDesktopStrings provides strings) {
    if (isTraySupported) {
      Tray(
        icon = icon,
        state = trayState,
        tooltip = strings.appName,
        onAction = show,
      ) {
        Item(strings.trayShowWindow, onClick = show)
        Item(strings.trayOpenDashboard, onClick = { controller.addresses()?.let { Platform.openUrl(it.local) } })
        Item(
          strings.trayCopyTabletAddress,
          onClick = { controller.addresses()?.forTablets?.firstOrNull()?.let(Platform::copy) },
        )
        Separator()
        Item(strings.quit, onClick = onQuit)
      }
    }

    Window(
      onCloseRequest = {
        if (isTraySupported) {
          visible = false
          if (!hintShown) {
            hintShown = true
            trayState.sendNotification(
              Notification(strings.stillRunningTitle, strings.stillRunningMessage, Notification.Type.Info),
            )
          }
        } else {
          windowState.isMinimized = true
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
      }
    }
  }
}
