package net.vertexdezign.vdt.desktop

import org.slf4j.LoggerFactory
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.createDirectories

/**
 * The few things the window asks of the operating system: put text on the clipboard, open a page in
 * the browser, open a folder. Each is best effort and says in the log when it could not — a button
 * that silently does nothing is the one outcome worse than one that fails.
 */
object Platform {
  private val log = LoggerFactory.getLogger(Platform::class.java)

  /** Puts [text] on the clipboard; false, and logged, when the clipboard refused it. */
  fun copy(text: String): Boolean = runCatching {
    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
  }.onFailure { log.warn("Could not copy to the clipboard: {}", it.toString()) }
    .isSuccess

  fun openUrl(url: String) {
    open(url) { Desktop.getDesktop().browse(URI(url)) }
  }

  /**
   * Opens a folder that is there. Never makes one: an empty game folder made by a click would be taken for
   * the real one by the next start's probe ([net.vertexdezign.vdt.server.Config.probedGameDir]).
   */
  fun openFolder(folder: Path) {
    open(folder.toString()) { Desktop.getDesktop().open(folder.toFile()) }
  }

  /** Opens one of VDTerminal's own folders (settings, log), made first when it is not there yet. */
  fun openOwnFolder(folder: Path) {
    runCatching { folder.createDirectories() }
    openFolder(folder)
  }

  /**
   * Whether the desktop will show the tray icon — and so whether a hidden window can be brought back
   * from it.
   *
   * Windows and macOS always have a tray. On Linux it is the desktop's choice: a StatusNotifierItem
   * host (KDE, Waybar, GNOME's AppIndicator extension) announces itself as the
   * `org.kde.StatusNotifierWatcher` on the session bus, and an old XEmbed tray is what AWT can see.
   * The bus is asked with `busctl`, which ships with systemd — the same library the tray itself
   * needs. Asked when it matters rather than once: a bar may start after VDTerminal.
   */
  fun trayAvailable(): Boolean {
    if (!System.getProperty("os.name").lowercase().contains("linux")) return true
    return statusNotifierHostRunning() || runCatching { java.awt.SystemTray.isSupported() }.getOrDefault(false)
  }

  private fun statusNotifierHostRunning(): Boolean = runCatching {
    val process =
      ProcessBuilder(
        "busctl",
        "--user",
        "get-property",
        "org.kde.StatusNotifierWatcher",
        "/StatusNotifierWatcher",
        "org.kde.StatusNotifierWatcher",
        "IsStatusNotifierHostRegistered",
      ).redirectErrorStream(true).start()
    if (!process.waitFor(2, TimeUnit.SECONDS)) {
      process.destroyForcibly()
      false
    } else {
      process.inputStream.bufferedReader().readText().trim() == "b true"
    }
  }.getOrDefault(false)

  /**
   * AWT's [Desktop] first; where it has no browse/open (a Linux desktop it doesn't recognise, which
   * is most of the ones that aren't GNOME), `xdg-open`, which every freedesktop system carries.
   */
  private fun open(target: String, viaAwt: () -> Unit) {
    val awt = runCatching { if (Desktop.isDesktopSupported()) viaAwt() else error("no AWT desktop") }
    if (awt.isSuccess) return
    // Output discarded: a browser it starts can hold an inherited pipe open for as long as it runs.
    val discard = ProcessBuilder.Redirect.DISCARD
    runCatching { ProcessBuilder("xdg-open", target).redirectOutput(discard).redirectError(discard).start() }
      .onSuccess { process ->
        // It starts whether or not anything can open the target; only its exit says so.
        process.onExit().thenAccept {
          if (it.exitValue() != 0) log.warn("xdg-open could not open {} (exit {})", target, it.exitValue())
        }
      }.onFailure { log.warn("Could not open {}: {}", target, awt.exceptionOrNull()?.toString() ?: it.toString()) }
  }
}
