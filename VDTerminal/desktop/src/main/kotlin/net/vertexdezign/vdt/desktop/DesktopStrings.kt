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

/** The catalogue in scope; provided at the window's root. English outside a provider, so tests render. */
val LocalDesktopStrings = staticCompositionLocalOf<DesktopStrings> { EnglishDesktop }
