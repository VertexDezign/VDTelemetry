package net.vertexdezign.vdt.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.server.WindowSettings

/**
 * Says [message] in a window of its own and returns once it is closed: for a start that ends before the
 * app's window exists.
 *
 * A Compose window like the app's rather than Swing's `JOptionPane`: that one stayed invisible on Hyprland,
 * and the process waited forever for a dialog nobody could see.
 */
fun showStartRefused(message: String, choices: WindowSettings) {
  val strings = DesktopStrings.of(choices.language)
  application(exitProcessOnExit = false) {
    Window(
      onCloseRequest = ::exitApplication,
      state = rememberWindowState(
        position = WindowPosition(Alignment.Center),
        size = DpSize(560.dp, 260.dp),
      ),
      title = strings.appName,
      icon = remember { BitmapPainter(loadIcon()) },
    ) {
      WindowTheme(choices.theme) {
        Column(
          Modifier.fillMaxSize().background(VdtColors.Surface).padding(24.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
              DesktopIcons.ErrorOutline,
              contentDescription = null,
              tint = VdtColors.Red,
              modifier = Modifier.size(20.dp),
            )
            Text(strings.failedTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = VdtColors.Red)
          }
          SelectionContainer(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            Text(message, fontSize = 13.sp, lineHeight = 19.sp, color = VdtColors.TextDark)
          }
          Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            ActionButton(strings.quit, icon = null, onClick = ::exitApplication, primary = true)
          }
        }
      }
    }
  }
}
