package net.vertexdezign.vdt.desktop

import org.slf4j.LoggerFactory
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI
import java.nio.file.Path
import kotlin.io.path.createDirectories

/**
 * The few things the window asks of the operating system: put text on the clipboard, open a page in
 * the browser, open a folder. Each is best effort and says in the log when it could not — a button
 * that silently does nothing is the one outcome worse than one that fails.
 */
object Platform {
  private val log = LoggerFactory.getLogger(Platform::class.java)

  fun copy(text: String) {
    runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) }
      .onFailure { log.warn("Could not copy to the clipboard: {}", it.toString()) }
  }

  fun openUrl(url: String) {
    open(url) { Desktop.getDesktop().browse(URI(url)) }
  }

  fun openFolder(folder: Path) {
    runCatching { folder.createDirectories() }
    open(folder.toString()) { Desktop.getDesktop().open(folder.toFile()) }
  }

  /**
   * AWT's [Desktop] first; where it has no browse/open (a Linux desktop it doesn't recognise, which
   * is most of the ones that aren't GNOME), `xdg-open`, which every freedesktop system carries.
   */
  private fun open(target: String, viaAwt: () -> Unit) {
    val awt = runCatching { if (Desktop.isDesktopSupported()) viaAwt() else error("no AWT desktop") }
    if (awt.isSuccess) return
    runCatching { ProcessBuilder("xdg-open", target).start() }
      .onFailure { log.warn("Could not open {}: {}", target, awt.exceptionOrNull()?.toString() ?: it.toString()) }
  }
}
