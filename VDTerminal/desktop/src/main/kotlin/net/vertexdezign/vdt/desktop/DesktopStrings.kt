package net.vertexdezign.vdt.desktop

import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

/**
 * Every word the desktop window and its tray icon say, in one language — the same pattern as the
 * dashboard's `Strings`: an interface per catalogue, so a missing translation is a compile error
 * rather than an English word in a German window.
 *
 * The language is the player's choice on the Settings page, or the system's.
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

  fun qrCodeFor(url: String): String
  val open: String
  val showQr: String
  val qrShown: String
  val noLanAddress: String
  val startingDetail: String
  val failedTitle: String
  val failedHint: String
  val tryAgain: String

  /** Said in a window of its own ([showStartRefused]): the environment holds a value no server can be built from. */
  fun environmentRefused(reason: String): String

  // Profiles
  val navProfiles: String
  val profilesTitle: String
  val profilesIntro: String
  val profilesCaption: String
  val noProfiles: String
  val importProfile: String
  val rename: String
  val duplicate: String
  val export: String
  val delete: String

  /** Under a profile's name: how many connected dashboards use it, and when it was last saved. */
  fun profileDetail(devices: Int, savedAgoMs: Long): String
  val renameTitle: String
  val profileName: String
  val save: String

  fun deleteTitle(name: String): String

  fun deleteMessage(devices: Int): String
  val keep: String

  fun profileExported(path: String): String

  fun profileExportExists(path: String): String

  fun profileImported(name: String): String

  /** The dialogs' own titles, in the desktop's file chooser. */
  val exportTitle: String
  val importTitle: String
  val profileNotOne: String
  val profileTooNew: String
  val profileFailed: String
  val devicesCaption: String
  val devicesHelp: String
  val colProfile: String
  val ownLayout: String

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

  // A newer release: the banner, the rail's link and the tray entry
  fun updateTitle(latest: String): String

  fun updateText(current: String): String

  val updateGet: String
  val updateLater: String

  fun updateOut(latest: String): String

  fun trayGetUpdate(latest: String): String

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
  val theme: String
  val themeSystem: String
  val themeLight: String
  val themeDark: String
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
  val warnHttpsOff: String
  val errorInvalidFolder: String

  /** A failed restart, and how far the previous settings came back: into the file, and running. */
  fun errorRestartFailed(reason: String, savedBack: Boolean, runningAgain: Boolean): String

  val applying: String
  val portMoveHelp: String
  val closeChoiceNotSaved: String

  // Status
  val navStatus: String
  val statusTitle: String
  val statusIntro: String
  val copyDiagnostics: String
  val saveBugReport: String
  val savingBugReport: String

  fun bugReportSaved(path: String): String

  val bugReportFailed: String

  fun bugReportExists(path: String): String

  val copyFailed: String
  val diagnosticsPrivacy: String
  val cardGameFolder: String
  val openFolder: String
  val cardMod: String
  val modWriting: String
  val modIdle: String
  val modIdleHint: String
  val modNotWritten: String
  val modNotWrittenHint: String

  fun lastWrite(ageMs: Long): String

  fun formatLine(version: String, expected: Int): String

  val updateTheMod: String
  val updateTheTerminal: String
  val openTelemetryFolder: String
  val cardCommands: String

  fun commandsSent(ageMs: Long): String

  val commandsNone: String
  val commandsNoneHint: String
  val channelsCaption: String
  val channelsMeasured: String
  val colChannel: String
  val colFormat: String
  val colEvery: String
  val colLastWrite: String
  val colState: String

  /** A write interval: `100 ms`, `2.0 s`. */
  fun interval(ms: Long): String

  /** How long ago something was: `0.4 s ago`, `3 min ago`. */
  fun ago(ms: Long): String

  /** How long something has lasted: `12 s`, `3 min`, `2 h`. */
  fun duration(ms: Long): String

  val healthLive: String
  val healthQuiet: String
  val healthNotWritten: String
  val noChannels: String
  val dashboardsCaption: String
  val noDashboards: String
  val colDevice: String
  val colAddress: String
  val colConnected: String
  val colScreen: String
  val unknownBrowser: String
  val screenNone: String
  val screenNotReported: String
  val screenOff: String
  val screenHeld: String
  val screenVideo: String
  val screenVideoMuted: String
  val screenNotHeld: String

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
