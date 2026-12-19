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
  val rememberChoice: String

  // Settings
  val navSettings: String
  val settingsTitle: String
  val settingsIntro: String
  val sectionGame: String
  val gameFolder: String
  val browse: String
  val restartsServer: String
  val folderMissing: String
  val folderNotAProfile: String
  val folderNoTelemetry: String

  fun folderWritten(ageMs: Long): String

  val whereLooked: String
  val candidateFound: String
  val candidateMissing: String
  val sectionNetwork: String
  val dashboardPort: String
  val secureAddress: String
  val secureAddressHelp: String
  val securePort: String

  fun lockedBy(variable: String): String

  val sectionApp: String
  val language: String
  val languageSystem: String
  val startMinimized: String
  val startMinimizedHelp: String
  val whenClosed: String
  val closeAsk: String
  val closeKeepRunning: String
  val closeQuit: String
  val updateCheck: String
  val updateCheckHelp: String
  val sectionTroubleshooting: String
  val logDetail: String
  val logDebug: String
  val logInfo: String
  val logWarn: String
  val logDetailHelp: String
  val openSettingsFolder: String

  fun savedTo(path: String): String

  fun unapplied(count: Int): String

  val discard: String
  val apply: String
  val applyAndRestart: String
  val errorEmptyFolder: String
  val errorInvalidPort: String
  val errorSamePorts: String
  val errorSaveFailed: String
  val errorInvalidFolder: String

  /** A failed restart, and how far the previous settings came back: into the file, and running. */
  fun errorRestartFailed(reason: String, savedBack: Boolean, runningAgain: Boolean): String

  val applying: String
  val portMoveHelp: String
  val closeChoiceNotSaved: String

  companion object {
    /** The catalogue for the system's language: German for any German locale, else English. */
    fun forSystem(locale: Locale = Locale.getDefault()): DesktopStrings = forCode(locale.language)

    /** The catalogue the player chose ([code] `en` or `de`), or the system's when there is no choice. */
    fun of(code: String?): DesktopStrings = if (code == null) forSystem() else forCode(code)

    private fun forCode(code: String): DesktopStrings = if (code == "de") GermanDesktop else EnglishDesktop
  }
}

/** The catalogue in scope; provided at the window's root. English outside a provider, so tests render. */
val LocalDesktopStrings = staticCompositionLocalOf<DesktopStrings> { EnglishDesktop }
