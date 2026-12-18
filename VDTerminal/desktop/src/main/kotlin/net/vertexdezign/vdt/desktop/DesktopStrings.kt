package net.vertexdezign.vdt.desktop

import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

/**
 * Every word the desktop window and its tray icon say, in one language — the same pattern as the
 * dashboard's `Strings`: an interface per catalogue, so a missing translation is a compile error
 * rather than an English word in a German window.
 *
 * The language follows the system's until the settings page lets the player choose (`desktop-plan.md`,
 * phase 3).
 */
interface DesktopStrings {
  val appName: String get() = "VDTerminal"

  // Navigation and the rail
  val navConnect: String
  val navLogs: String
  val serverRunning: String
  val serverStarting: String
  val serverFailed: String
  val serverStopped: String

  fun ports(port: Int, securePort: Int?): String

  fun dashboardsConnected(count: Int): String

  fun version(version: String?): String

  val quit: String

  // Connect
  val connectTitle: String
  val connectIntro: String
  val tabletCard: String
  val qrCaptionSecure: String
  val qrCaptionPlain: String
  val addresses: String
  val thisPc: String
  val otherDevices: String
  val otherDevicesScreenOn: String
  val copy: String
  val copied: String
  val open: String
  val showQr: String
  val qrShown: String
  val noLanAddress: String
  val startingDetail: String
  val failedTitle: String
  val failedHint: String

  // Logs
  val logsTitle: String
  val logsIntro: String
  val levelAll: String
  val levelWarnings: String
  val levelErrors: String
  val filterLines: String
  val followNewLines: String
  val copyLog: String
  val openLogFolder: String

  fun logCount(shown: Int, total: Int, capacity: Int): String

  // Tray
  val trayShowWindow: String
  val trayOpenDashboard: String
  val trayCopyTabletAddress: String

  // Closing the window, asked once per run
  val closeTitle: String
  val closeMessageWithTray: String
  val closeMessageWithoutTray: String
  val keepRunning: String
  val closeMessageNoWayBack: String
  val cancel: String

  companion object {
    /** The catalogue for the system's language: German for any German locale, else English. */
    fun forSystem(locale: Locale = Locale.getDefault()): DesktopStrings = if (locale.language ==
      "de"
    ) {
      GermanDesktop
    } else {
      EnglishDesktop
    }
  }
}

object EnglishDesktop : DesktopStrings {
  override val navConnect = "Connect"
  override val navLogs = "Logs"
  override val serverRunning = "Server running"
  override val serverStarting = "Server starting"
  override val serverFailed = "Server not running"
  override val serverStopped = "Server stopped"

  override fun ports(port: Int, securePort: Int?) = if (securePort ==
    null
  ) {
    "Port $port"
  } else {
    "Port $port · secure $securePort"
  }

  override fun dashboardsConnected(count: Int) = when (count) {
    0 -> "No dashboard connected"
    1 -> "1 dashboard connected"
    else -> "$count dashboards connected"
  }

  override fun version(version: String?) = if (version == null) "Development build" else "Version $version"

  override val quit = "Quit VDTerminal"

  override val connectTitle = "Connect a dashboard"
  override val connectIntro = "Open one of these addresses on this PC, or on a tablet or phone in the same network."
  override val tabletCard = "Tablet in the cab"
  override val qrCaptionSecure =
    "Scan with the tablet's camera. The secure address keeps the screen on; " +
      "the browser warns once about the certificate."
  override val qrCaptionPlain = "Scan with the tablet's camera to open the dashboard."
  override val addresses = "Addresses"
  override val thisPc = "This PC"
  override val otherDevices = "Other devices"
  override val otherDevicesScreenOn = "Other devices, screen kept on"
  override val copy = "Copy"
  override val copied = "Copied"
  override val open = "Open"
  override val showQr = "QR"
  override val qrShown = "QR shown"
  override val noLanAddress = "No network address found, so only this PC can open the dashboard."
  override val startingDetail = "Starting the server…"
  override val failedTitle = "The server did not start"
  override val failedHint =
    "The log has the details. If another program holds the port, close it, " +
      "or start VDTerminal with VDT_PORT set to another one."

  override val logsTitle = "Logs"
  override val logsIntro = "Everything the console window used to show, kept while the window is closed."
  override val levelAll = "All"
  override val levelWarnings = "Warnings"
  override val levelErrors = "Errors"
  override val filterLines = "Filter lines"
  override val followNewLines = "Follow new lines"
  override val copyLog = "Copy"
  override val openLogFolder = "Open log folder"

  override fun logCount(shown: Int, total: Int, capacity: Int) =
    "$shown of $total lines · the window keeps the last $capacity"

  override val trayShowWindow = "Show window"
  override val trayOpenDashboard = "Open dashboard"
  override val trayCopyTabletAddress = "Copy tablet address"
  override val closeTitle = "Keep VDTerminal running?"
  override val closeMessageWithTray =
    "Without the window the server keeps running and the dashboards stay connected. " +
      "The tray icon brings the window back."
  override val closeMessageWithoutTray =
    "This desktop shows no tray icon. Without the window the server still keeps running and the " +
      "dashboards stay connected — start VDTerminal again to bring the window back."
  override val keepRunning = "Keep running"
  override val closeMessageNoWayBack =
    "This desktop shows no tray icon, and VDTerminal could not set up the way back to a closed window " +
      "(the log says why). Closing the window therefore quits VDTerminal and disconnects the dashboards."
  override val cancel = "Keep the window"
}

object GermanDesktop : DesktopStrings {
  override val navConnect = "Verbinden"
  override val navLogs = "Protokoll"
  override val serverRunning = "Server läuft"
  override val serverStarting = "Server startet"
  override val serverFailed = "Server läuft nicht"
  override val serverStopped = "Server gestoppt"

  override fun ports(port: Int, securePort: Int?) = if (securePort ==
    null
  ) {
    "Port $port"
  } else {
    "Port $port · sicher $securePort"
  }

  override fun dashboardsConnected(count: Int) = when (count) {
    0 -> "Kein Dashboard verbunden"
    1 -> "1 Dashboard verbunden"
    else -> "$count Dashboards verbunden"
  }

  override fun version(version: String?) = if (version == null) "Entwicklungsversion" else "Version $version"

  override val quit = "VDTerminal beenden"

  override val connectTitle = "Dashboard verbinden"
  override val connectIntro =
    "Öffne eine dieser Adressen auf diesem PC oder auf einem Tablet oder Handy im selben Netzwerk."
  override val tabletCard = "Tablet in der Kabine"
  override val qrCaptionSecure =
    "Mit der Kamera des Tablets scannen. Die sichere Adresse hält den Bildschirm an; " +
      "der Browser warnt einmal wegen des Zertifikats."
  override val qrCaptionPlain = "Mit der Kamera des Tablets scannen, um das Dashboard zu öffnen."
  override val addresses = "Adressen"
  override val thisPc = "Dieser PC"
  override val otherDevices = "Andere Geräte"
  override val otherDevicesScreenOn = "Andere Geräte, Bildschirm bleibt an"
  override val copy = "Kopieren"
  override val copied = "Kopiert"
  override val open = "Öffnen"
  override val showQr = "QR"
  override val qrShown = "QR angezeigt"
  override val noLanAddress = "Keine Netzwerkadresse gefunden, das Dashboard lässt sich nur auf diesem PC öffnen."
  override val startingDetail = "Server wird gestartet…"
  override val failedTitle = "Der Server ist nicht gestartet"
  override val failedHint =
    "Details stehen im Protokoll. Belegt ein anderes Programm den Port, beende es " +
      "oder starte VDTerminal mit VDT_PORT auf einem anderen."

  override val logsTitle = "Protokoll"
  override val logsIntro = "Alles, was früher im Konsolenfenster stand – auch bei geschlossenem Fenster."
  override val levelAll = "Alle"
  override val levelWarnings = "Warnungen"
  override val levelErrors = "Fehler"
  override val filterLines = "Zeilen filtern"
  override val followNewLines = "Neuen Zeilen folgen"
  override val copyLog = "Kopieren"
  override val openLogFolder = "Protokollordner öffnen"

  override fun logCount(shown: Int, total: Int, capacity: Int) =
    "$shown von $total Zeilen · das Fenster behält die letzten $capacity"

  override val trayShowWindow = "Fenster anzeigen"
  override val trayOpenDashboard = "Dashboard öffnen"
  override val trayCopyTabletAddress = "Tablet-Adresse kopieren"
  override val closeTitle = "VDTerminal weiterlaufen lassen?"
  override val closeMessageWithTray =
    "Ohne Fenster läuft der Server weiter, die Dashboards bleiben verbunden. " +
      "Das Fenster kommt über das Symbol im Infobereich zurück."
  override val closeMessageWithoutTray =
    "Dieser Desktop zeigt kein Symbol im Infobereich. Ohne Fenster läuft der Server trotzdem weiter, " +
      "die Dashboards bleiben verbunden – ein erneuter Start von VDTerminal holt das Fenster zurück."
  override val keepRunning = "Weiterlaufen"
  override val closeMessageNoWayBack =
    "Dieser Desktop zeigt kein Symbol im Infobereich, und VDTerminal konnte den Weg zurück zu einem " +
      "geschlossenen Fenster nicht einrichten (das Protokoll sagt, warum). Das Schließen des Fensters " +
      "beendet VDTerminal deshalb und trennt die Dashboards."
  override val cancel = "Fenster behalten"
}

/** The catalogue in scope; provided at the window's root. English outside a provider, so tests render. */
val LocalDesktopStrings = staticCompositionLocalOf<DesktopStrings> { EnglishDesktop }
