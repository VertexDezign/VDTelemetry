package net.vertexdezign.vdt.desktop

import androidx.compose.ui.window.application
import net.vertexdezign.vdt.server.Config
import net.vertexdezign.vdt.server.LogLevels
import net.vertexdezign.vdt.server.ServerSettings
import org.slf4j.LoggerFactory
import java.awt.GraphicsEnvironment
import kotlin.system.exitProcess

/**
 * VDTerminal as a desktop app: the server in-process, a window showing where to open the dashboard and
 * what the server is saying, and a tray icon that keeps it running with the window closed.
 *
 * Without a display there is nothing to draw on, so it runs exactly as the headless server does — the
 * console its only output. That also keeps a CI runner's smoke test of the download meaningful.
 */
fun main() {
  if (GraphicsEnvironment.isHeadless()) {
    net.vertexdezign.vdt.server.main()
    return
  }

  val dataDir = Config.dataDir()

  // A second copy would only fail on the port the first one holds. It hands over instead: the running
  // one brings its window forward, and this one leaves — before it opens the log file the first one
  // is writing to.
  val instance = SingleInstance.acquire(dataDir)
  if (instance == null) {
    LoggerFactory.getLogger("VDTerminal").info("VDTerminal is already running; asked it to show its window")
    exitProcess(0)
  }
  val log = DesktopLogging.install(dataDir)

  val store = SettingsStore(dataDir)
  LogLevels.apply(store.stored.value.logLevel)
  val controller = ServerController(ServerSettings.resolve(store.stored.value, dataDir))
  controller.start()

  // Starting hidden only where the tray can bring the window back; asked before the first frame.
  val startHidden = store.stored.value.window.startMinimized && Platform.trayAvailable()

  application(exitProcessOnExit = false) {
    DesktopApp(controller, store, log, instance, startHidden, onQuit = ::exitApplication)
  }

  controller.stop()
  instance.close()
  exitProcess(0)
}
