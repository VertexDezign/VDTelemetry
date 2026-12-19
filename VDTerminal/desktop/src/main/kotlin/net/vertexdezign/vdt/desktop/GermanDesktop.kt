package net.vertexdezign.vdt.desktop

/** The desktop window in German, see [DesktopStrings]. */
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
