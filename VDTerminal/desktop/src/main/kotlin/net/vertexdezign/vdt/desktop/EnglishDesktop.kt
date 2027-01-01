package net.vertexdezign.vdt.desktop

/** The desktop window in English — the catalogue outside a German system, see [DesktopStrings]. */
object EnglishDesktop : DesktopStrings {
  override val navConnect = "Connect"
  override val navProfiles = "Profiles"
  override val profilesTitle = "Layout profiles"
  override val profilesIntro =
    "A profile keeps a dashboard\u2019s pages on this PC. Every device that uses it shows the same layout."
  override val profilesCaption = "Profiles"
  override val noProfiles =
    "No profiles yet. On a dashboard, open the display settings in the header and choose Layout profile " +
      "to save its layout as one, or import one here."
  override val importProfile = "Import"
  override val rename = "Rename"
  override val duplicate = "Duplicate"
  override val export = "Export"
  override val delete = "Delete"

  override fun profileDetail(devices: Int, savedAgoMs: Long): String {
    val used = when (devices) {
      0 -> "Not in use"
      1 -> "Used by 1 connected device"
      else -> "Used by $devices connected devices"
    }
    return "$used \u00b7 saved ${ago(savedAgoMs)}"
  }

  override val renameTitle = "Rename profile"
  override val profileName = "Name"
  override val save = "Save"

  override fun deleteTitle(name: String) = "Delete \u201c$name\u201d?"

  override fun deleteMessage(devices: Int) = when (devices) {
    0 -> "The profile is gone for good. A device that used it keeps the layout it has."
    1 -> "The profile is gone for good. The device using it now keeps the layout it has, as its own."
    else -> "The profile is gone for good. The $devices devices using it now keep the layout they have, as their own."
  }

  override val keep = "Keep it"

  override fun profileExported(path: String) = "Exported to $path"

  override fun profileExportExists(path: String) =
    "$path already exists and was left as it is. Export under another name."

  override fun profileImported(name: String) = "\u201c$name\u201d added"

  override val exportTitle = "Export profile"
  override val importTitle = "Import profile"
  override val profileNotOne = "That file is not a VDTerminal profile."
  override val profileTooNew = "That profile is from a newer VDTerminal. Update this one to import it."
  override val profileFailed = "That did not work; the log says why."
  override val devicesCaption = "Connected devices"
  override val devicesHelp =
    "A device changes as soon as you choose. A layout that was only on the device is saved as a profile first."
  override val colProfile = "Profile"
  override val ownLayout = "None (own layout)"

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

  override fun qrCodeFor(url: String) = "QR code for $url"
  override val open = "Open"
  override val showQr = "QR"
  override val qrShown = "QR shown"
  override val noLanAddress = "No network address found, so only this PC can open the dashboard."
  override val startingDetail = "Starting the server…"
  override val failedTitle = "The server did not start"
  override val failedHint =
    "The log has the details. If another program holds the port, close it and try again, " +
      "or choose another port in Settings."
  override val tryAgain = "Try again"

  override fun environmentRefused(reason: String) =
    "VDTerminal cannot start with the VDT_ environment variables it was given:\n$reason"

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

  override fun updateTitle(latest: String) = "VDTerminal $latest is out"

  override fun updateText(current: String) =
    "This is $current. The release page has the download, and what changed. The mod updates through ModHub."

  override val updateGet = "Get the update"
  override val updateLater = "Later"

  override fun updateOut(latest: String) = "$latest is out"

  override fun trayGetUpdate(latest: String) = "Get VDTerminal $latest"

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
  override val rememberChoice = "Remember my choice (can be changed in Settings)"

  override val navSettings = "Settings"
  override val settingsTitle = "Settings"
  override val settingsIntro =
    "Saved on Apply. Changes marked \u201crestarts the server\u201d reconnect the dashboards."
  override val sectionGame = "Game"
  override val gameFolder = "Farming Simulator 25 profile folder"
  override val browse = "Browse\u2026"
  override val restartsServer = "Restarts the server"
  override val folderMissing = "There is no such folder"
  override val folderNotAProfile = "Not a profile folder: it has no modSettings folder"
  override val folderNoTelemetry = "Profile folder, but the mod has not written here yet \u2014 is the export on?"

  override fun folderWritten(ageMs: Long) = "The mod wrote here ${age(ageMs)}"

  private fun age(ms: Long) = when {
    ms < 60_000 -> "%.1f s ago".format(java.util.Locale.ROOT, ms / 1000.0)
    ms < 3_600_000 -> "${ms / 60_000} min ago"
    ms < 86_400_000 -> "${ms / 3_600_000} h ago"
    ms < 2 * 86_400_000L -> "1 day ago"
    else -> "${ms / 86_400_000} days ago"
  }

  override val whereLooked = "Where VDTerminal looks"
  override val candidateFound = "found"
  override val candidateMissing = "not there"
  override val sectionNetwork = "Network"
  override val dashboardPort = "Dashboard port"
  override val secureAddress = "Offer the secure address"
  override val secureAddressHelp = "The https:// address lets a tablet keep its screen on."
  override val securePort = "Secure port"

  override fun lockedBy(variable: String) =
    "Set by $variable in the environment. Remove the variable to change it here."

  override val sectionApp = "App"
  override val language = "Language"
  override val languageSystem = "System"
  override val theme = "Theme"
  override val themeSystem = "System"
  override val themeLight = "Light"
  override val themeDark = "Dark"
  override val startMinimized = "Start in the tray"
  override val startMinimizedHelp = "The server runs; the window stays closed until you open it."
  override val whenClosed = "Closing the window"
  override val closeAsk = "Ask"
  override val closeKeepRunning = "Keep running"
  override val closeQuit = "Quit"
  override val updateCheck = "Check GitHub for updates"
  override val updateCheckHelp = "At start and once a day. GitHub sees this PC's address."
  override val sectionTroubleshooting = "Troubleshooting"
  override val logDetail = "Log detail"
  override val logDebug = "Detailed"
  override val logInfo = "Normal"
  override val logWarn = "Warnings only"
  override val logDetailHelp = "Applies without a restart. Choose \u201cDetailed\u201d before reproducing a problem."
  override val openSettingsFolder = "Open settings folder"

  override fun savedTo(path: String) = "Saved to $path"

  override fun unapplied(count: Int) = if (count == 1) "1 change not applied" else "$count changes not applied"

  override val discard = "Discard"
  override val apply = "Apply"
  override val applyAndRestart = "Apply and restart server"
  override val errorEmptyFolder = "Choose the game folder"
  override val errorInvalidPort = "A port is a number from 1 to 65535"
  override val errorSamePorts = "The two ports must differ"
  override val warnHttpsOff =
    "Applied, but the HTTPS address could not be set up, so tablets get only the plain one; the log says why."
  override val errorSaveFailed = "The settings could not be saved, so nothing changed; the log says why."
  override val errorInvalidFolder = "This is not a folder path"

  override fun errorRestartFailed(reason: String, savedBack: Boolean, runningAgain: Boolean) =
    "The server did not start with the new settings ($reason). " +
      when {
        savedBack && runningAgain -> "The previous settings were put back."

        runningAgain ->
          "It runs on the previous ones again, but they could not be saved back (the log says why): " +
            "apply settings that work before quitting."

        savedBack -> "The previous settings were put back, but it did not start with them either; the log says why."

        else -> "It did not start with the previous ones either, and they could not be saved back; the log says why."
      }

  override val applying = "Applying…"
  override val portMoveHelp = "Dashboards open on other devices must then be opened at the new address."
  override val closeChoiceNotSaved =
    "Your choice could not be saved (the log says why). Untick \u201cRemember my choice\u201d to go on without it."

  override val navStatus = "Status"
  override val statusTitle = "Status"
  override val statusIntro = "Whether the terminal can see the game, and how fresh each file from the mod is."
  override val copyDiagnostics = "Copy diagnostics"
  override val saveBugReport = "Save bug report"
  override val savingBugReport = "Saving\u2026"

  override fun bugReportSaved(path: String) = "Bug report saved to $path"

  override val bugReportFailed = "The bug report could not be saved; the log says why."

  override fun bugReportExists(path: String) = "$path already exists and was left as it is. Save under another name."

  override val copyFailed = "The diagnostics could not be copied; the clipboard refused them."
  override val diagnosticsPrivacy =
    "Both hold folder paths and network addresses; the bug report adds settings.yml and the newest log files. " +
      "Your home folder is written ~ wherever it is found, but look them over before posting them in public."
  override val cardGameFolder = "Game folder"
  override val openFolder = "Open folder"
  override val cardMod = "Mod"
  override val modWriting = "Writing"
  override val modIdle = "Not writing"
  override val modIdleHint = "Is the game running with a savegame loaded?"
  override val modNotWritten = "No telemetry yet"
  override val modNotWrittenHint = "Start the game and load a savegame; the export must be on in the game's settings."

  override fun lastWrite(ageMs: Long) = "Last write ${ago(ageMs)}"

  override fun formatLine(version: String, expected: Int) = "Format $version \u00b7 terminal reads $expected"

  override val updateTheMod = "Some files are older than this terminal reads: update the mod."
  override val updateTheTerminal = "Some files are newer than this terminal reads: update VDTerminal."
  override val openTelemetryFolder = "Open telemetry folder"
  override val cardCommands = "Commands"

  override fun commandsSent(ageMs: Long) = "Sent ${ago(ageMs)}"

  override val commandsNone = "Nothing waiting"
  override val commandsNoneHint = "The mod takes the file when it loads a map; the dashboard writes it again."
  override val channelsCaption = "Channels"
  override val channelsMeasured = "Measured by the terminal, refreshed every second"
  override val colChannel = "File"
  override val colFormat = "Format"
  override val colEvery = "Every"
  override val colLastWrite = "Last write"
  override val colState = "State"

  override fun interval(ms: Long) = if (ms < 1_000) "$ms ms" else "%.1f s".format(java.util.Locale.ROOT, ms / 1000.0)

  override fun ago(ms: Long) = age(ms)

  override fun duration(ms: Long) = when {
    ms < 60_000 -> "${ms / 1_000} s"
    ms < 3_600_000 -> "${ms / 60_000} min"
    else -> "${ms / 3_600_000} h"
  }

  override val healthLive = "Live"
  override val healthQuiet = "Quiet"
  override val healthNotWritten = "Not written"
  override val noChannels = "The server is not running."
  override val dashboardsCaption = "Connected dashboards"
  override val noDashboards = "No dashboard is connected. Open one of the addresses above."
  override val colDevice = "Device"
  override val colAddress = "Address"
  override val colConnected = "Connected for"
  override val colScreen = "Screen kept on"
  override val unknownBrowser = "Unknown browser"
  override val screenNone = "Not needed"
  override val screenNotReported = "Not reported"
  override val screenOff = "Switched off"
  override val screenHeld = "Held"
  override val screenVideo = "Video playing (iPad only)"
  override val screenVideoMuted = "Video muted: sleeps until touched"
  override val screenNotHeld = "Not held"
}
