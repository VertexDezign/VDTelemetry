package net.vertexdezign.vdt.desktop

/** The desktop window in English — the catalogue outside a German system, see [DesktopStrings]. */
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
