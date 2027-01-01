package net.vertexdezign.vdt.desktop

/** The desktop window in German, see [DesktopStrings]. */
object GermanDesktop : DesktopStrings {
  override val navConnect = "Verbinden"
  override val navProfiles = "Profile"
  override val profilesTitle = "Layout-Profile"
  override val profilesIntro =
    "Ein Profil bewahrt die Seiten eines Dashboards auf diesem PC auf. " +
      "Jedes Gerät, das es verwendet, zeigt dasselbe Layout."
  override val profilesCaption = "Profile"
  override val noProfiles =
    "Noch keine Profile. Öffne auf einem Dashboard oben die Anzeige-Einstellungen und wähle Layout-Profil, " +
      "um sein Layout als Profil zu speichern, oder importiere hier eines."
  override val importProfile = "Importieren"
  override val rename = "Umbenennen"
  override val duplicate = "Duplizieren"
  override val export = "Exportieren"
  override val delete = "Löschen"

  override fun profileDetail(devices: Int, savedAgoMs: Long): String {
    val used = when (devices) {
      0 -> "Nicht in Verwendung"
      1 -> "Von 1 verbundenen Gerät verwendet"
      else -> "Von $devices verbundenen Geräten verwendet"
    }
    return "$used \u00b7 gespeichert ${ago(savedAgoMs)}"
  }

  override val renameTitle = "Profil umbenennen"
  override val profileName = "Name"
  override val save = "Speichern"

  override fun deleteTitle(name: String) = "\u201e$name\u201c löschen?"

  override fun deleteMessage(devices: Int) = when (devices) {
    0 -> "Das Profil wird endgültig gelöscht. Ein Gerät, das es verwendet hat, behält sein Layout."

    1 -> "Das Profil wird endgültig gelöscht. Das Gerät, das es gerade verwendet, behält sein Layout als eigenes."

    else ->
      "Das Profil wird endgültig gelöscht. Die $devices Geräte, die es gerade verwenden, " +
        "behalten ihr Layout als eigenes."
  }

  override val keep = "Behalten"

  override fun profileExported(path: String) = "Exportiert nach $path"

  override fun profileExportExists(path: String) =
    "$path gibt es schon und wurde nicht verändert. Exportiere unter einem anderen Namen."

  override fun profileImported(name: String) = "\u201e$name\u201c hinzugefügt"

  override val exportTitle = "Profil exportieren"
  override val importTitle = "Profil importieren"
  override val profileNotOne = "Diese Datei ist kein VDTerminal-Profil."
  override val profileTooNew =
    "Dieses Profil stammt aus einem neueren VDTerminal. Aktualisiere dieses hier, um es zu importieren."
  override val profileFailed = "Das hat nicht geklappt; das Protokoll sagt, warum."
  override val devicesCaption = "Verbundene Geräte"
  override val devicesHelp =
    "Ein Gerät wechselt, sobald du wählst. Ein Layout, das es nur auf dem Gerät gab, wird vorher als Profil gespeichert."
  override val colProfile = "Profil"
  override val ownLayout = "Keines (eigenes Layout)"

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

  override fun qrCodeFor(url: String) = "QR-Code für $url"
  override val open = "Öffnen"
  override val showQr = "QR"
  override val qrShown = "QR angezeigt"
  override val noLanAddress = "Keine Netzwerkadresse gefunden, das Dashboard lässt sich nur auf diesem PC öffnen."
  override val startingDetail = "Server wird gestartet…"
  override val failedTitle = "Der Server ist nicht gestartet"
  override val failedHint =
    "Details stehen im Protokoll. Belegt ein anderes Programm den Port, beende es und versuche es " +
      "erneut, oder wähle in den Einstellungen einen anderen Port."
  override val tryAgain = "Erneut versuchen"

  override fun environmentRefused(reason: String) =
    "VDTerminal kann mit den gesetzten VDT_-Umgebungsvariablen nicht starten:\n$reason"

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

  override fun updateTitle(latest: String) = "VDTerminal $latest ist da"

  override fun updateText(current: String) =
    "Dies ist $current. Die Release-Seite hat den Download und was sich geändert hat. Die Mod wird über " +
      "den ModHub aktualisiert."

  override val updateGet = "Update holen"
  override val updateLater = "Später"

  override fun updateOut(latest: String) = "$latest ist da"

  override fun trayGetUpdate(latest: String) = "VDTerminal $latest holen"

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
      "geschlossenen Fenster nicht einrichten (das Protokoll sagt, warum). Das Schliessen des Fensters " +
      "beendet VDTerminal deshalb und trennt die Dashboards."
  override val cancel = "Fenster behalten"
  override val rememberChoice = "Auswahl merken (in den Einstellungen änderbar)"

  override val navSettings = "Einstellungen"
  override val settingsTitle = "Einstellungen"
  override val settingsIntro =
    "Gespeichert mit Übernehmen. Was \u201estartet den Server neu\u201c trägt, verbindet die Dashboards neu."
  override val sectionGame = "Spiel"
  override val gameFolder = "Profilordner von Landwirtschafts-Simulator 25"
  override val browse = "Durchsuchen\u2026"
  override val restartsServer = "Startet den Server neu"
  override val folderMissing = "Diesen Ordner gibt es nicht"
  override val folderNotAProfile = "Kein Profilordner: Es fehlt der Ordner modSettings"
  override val folderNoTelemetry =
    "Profilordner, aber die Mod hat hier noch nichts geschrieben \u2014 ist der Export an?"

  override fun folderWritten(ageMs: Long) = "Die Mod hat hier ${age(ageMs)} geschrieben"

  private fun age(ms: Long) = when {
    ms < 60_000 -> "vor %.1f s".format(java.util.Locale.GERMAN, ms / 1000.0)
    ms < 3_600_000 -> "vor ${ms / 60_000} min"
    ms < 86_400_000 -> "vor ${ms / 3_600_000} h"
    ms < 2 * 86_400_000L -> "vor 1 Tag"
    else -> "vor ${ms / 86_400_000} Tagen"
  }

  override val whereLooked = "Wo VDTerminal sucht"
  override val candidateFound = "gefunden"
  override val candidateMissing = "nicht vorhanden"
  override val sectionNetwork = "Netzwerk"
  override val dashboardPort = "Port des Dashboards"
  override val secureAddress = "Sichere Adresse anbieten"
  override val secureAddressHelp = "Über die https://-Adresse hält ein Tablet den Bildschirm an."
  override val securePort = "Sicherer Port"

  override fun lockedBy(variable: String) =
    "Gesetzt durch $variable in der Umgebung. Entferne die Variable, um es hier zu ändern."

  override val sectionApp = "Programm"
  override val language = "Sprache"
  override val languageSystem = "System"
  override val theme = "Design"
  override val themeSystem = "System"
  override val themeLight = "Hell"
  override val themeDark = "Dunkel"
  override val startMinimized = "Im Infobereich starten"
  override val startMinimizedHelp = "Der Server läuft; das Fenster bleibt zu, bis du es öffnest."
  override val whenClosed = "Beim Schliessen des Fensters"
  override val closeAsk = "Fragen"
  override val closeKeepRunning = "Weiterlaufen"
  override val closeQuit = "Beenden"
  override val updateCheck = "Auf GitHub nach Updates suchen"
  override val updateCheckHelp = "Beim Start und einmal am Tag. GitHub sieht dabei die Adresse dieses PCs."
  override val sectionTroubleshooting = "Fehlersuche"
  override val logDetail = "Ausführlichkeit des Protokolls"
  override val logDebug = "Ausführlich"
  override val logInfo = "Normal"
  override val logWarn = "Nur Warnungen"
  override val logDetailHelp =
    "Wirkt ohne Neustart. Vor dem Nachstellen eines Problems \u201eAusführlich\u201c wählen."
  override val openSettingsFolder = "Einstellungsordner öffnen"

  override fun savedTo(path: String) = "Gespeichert in $path"

  override fun unapplied(count: Int) =
    if (count == 1) "1 Änderung nicht übernommen" else "$count Änderungen nicht übernommen"

  override val discard = "Verwerfen"
  override val apply = "Übernehmen"
  override val applyAndRestart = "Übernehmen und Server neu starten"
  override val errorEmptyFolder = "Wähle den Spielordner"
  override val errorInvalidPort = "Ein Port ist eine Zahl von 1 bis 65535"
  override val errorSamePorts = "Die beiden Ports müssen sich unterscheiden"
  override val warnHttpsOff =
    "Übernommen, aber die HTTPS-Adresse konnte nicht eingerichtet werden; Tablets erhalten nur die einfache. " +
      "Das Protokoll sagt, warum."
  override val errorSaveFailed =
    "Die Einstellungen konnten nicht gespeichert werden, es hat sich also nichts geändert; das Protokoll sagt, warum."
  override val errorInvalidFolder = "Das ist kein Ordnerpfad"

  override fun errorRestartFailed(reason: String, savedBack: Boolean, runningAgain: Boolean) =
    "Der Server ist mit den neuen Einstellungen nicht gestartet ($reason). " +
      when {
        savedBack && runningAgain -> "Die bisherigen gelten wieder."

        runningAgain ->
          "Er läuft wieder mit den bisherigen, aber die konnten nicht zurückgespeichert werden (das " +
            "Protokoll sagt, warum): Übernimm funktionierende Einstellungen, bevor du beendest."

        savedBack ->
          "Die bisherigen sind wieder gespeichert, aber auch mit ihnen ist er nicht gestartet; das Protokoll " +
            "sagt, warum."

        else ->
          "Auch mit den bisherigen ist er nicht gestartet, und sie konnten nicht zurückgespeichert werden; " +
            "das Protokoll sagt, warum."
      }

  override val applying = "Wird übernommen…"
  override val portMoveHelp = "Auf anderen Geräten geöffnete Dashboards musst du danach unter der neuen Adresse öffnen."
  override val closeChoiceNotSaved =
    "Deine Auswahl konnte nicht gespeichert werden (das Protokoll sagt, warum). Entferne den Haken bei " +
      "\u201eAuswahl merken\u201c, um ohne sie weiterzumachen."

  override val navStatus = "Status"
  override val statusTitle = "Status"
  override val statusIntro = "Ob das Terminal das Spiel sieht und wie frisch jede Datei der Mod ist."
  override val copyDiagnostics = "Diagnose kopieren"
  override val saveBugReport = "Fehlerbericht speichern"
  override val savingBugReport = "Wird gespeichert\u2026"

  override fun bugReportSaved(path: String) = "Fehlerbericht gespeichert in $path"

  override val bugReportFailed = "Der Fehlerbericht konnte nicht gespeichert werden; das Protokoll sagt, warum."

  override fun bugReportExists(path: String) =
    "$path gibt es schon; die Datei wurde nicht überschrieben. Speichere unter einem anderen Namen."

  override val copyFailed = "Die Diagnose konnte nicht kopiert werden; die Zwischenablage hat sie abgelehnt."
  override val diagnosticsPrivacy =
    "Beide enthalten Ordnerpfade und Netzwerkadressen; der Fehlerbericht enthält dazu settings.yml und die " +
      "neuesten Protokolldateien. Dein Benutzerordner steht als ~, wo er gefunden wird; sieh sie trotzdem durch, " +
      "bevor du sie öffentlich postest."
  override val cardGameFolder = "Spielordner"
  override val openFolder = "Ordner öffnen"
  override val cardMod = "Mod"
  override val modWriting = "Schreibt"
  override val modIdle = "Schreibt nicht"
  override val modIdleHint = "Läuft das Spiel mit geladenem Spielstand?"
  override val modNotWritten = "Noch keine Telemetrie"
  override val modNotWrittenHint =
    "Starte das Spiel und lade einen Spielstand; der Export muss in den Spieleinstellungen an sein."

  override fun lastWrite(ageMs: Long) = "Zuletzt geschrieben ${age(ageMs)}"

  override fun formatLine(version: String, expected: Int) = "Format $version \u00b7 Terminal liest $expected"

  override val updateTheMod = "Einige Dateien sind älter, als dieses Terminal liest: Aktualisiere die Mod."
  override val updateTheTerminal = "Einige Dateien sind neuer, als dieses Terminal liest: Aktualisiere VDTerminal."
  override val openTelemetryFolder = "Telemetrie-Ordner öffnen"
  override val cardCommands = "Befehle"

  override fun commandsSent(ageMs: Long) = "Gesendet ${age(ageMs)}"

  override val commandsNone = "Nichts ausstehend"
  override val commandsNoneHint = "Die Mod holt die Datei ab, wenn sie eine Karte lädt; das Dashboard schreibt sie neu."
  override val channelsCaption = "Kanäle"
  override val channelsMeasured = "Vom Terminal gemessen, jede Sekunde aktualisiert"
  override val colChannel = "Datei"
  override val colFormat = "Format"
  override val colEvery = "Alle"
  override val colLastWrite = "Zuletzt"
  override val colState = "Zustand"

  override fun interval(ms: Long) = if (ms < 1_000) "$ms ms" else "%.1f s".format(java.util.Locale.GERMAN, ms / 1000.0)

  override fun ago(ms: Long) = age(ms)

  override fun duration(ms: Long) = when {
    ms < 60_000 -> "${ms / 1_000} s"
    ms < 3_600_000 -> "${ms / 60_000} min"
    else -> "${ms / 3_600_000} h"
  }

  override val healthLive = "Aktiv"
  override val healthQuiet = "Ruhig"
  override val healthNotWritten = "Nicht geschrieben"
  override val noChannels = "Der Server läuft nicht."
  override val dashboardsCaption = "Verbundene Dashboards"
  override val noDashboards = "Kein Dashboard verbunden. Öffne eine der Adressen oben."
  override val colDevice = "Gerät"
  override val colAddress = "Adresse"
  override val colConnected = "Verbunden seit"
  override val colScreen = "Bildschirm bleibt an"
  override val unknownBrowser = "Unbekannter Browser"
  override val screenNone = "Nicht nötig"
  override val screenNotReported = "Nicht gemeldet"
  override val screenOff = "Ausgeschaltet"
  override val screenHeld = "Gehalten"
  override val screenVideo = "Video läuft (nur iPad)"
  override val screenVideoMuted = "Video stumm: schläft bis zur ersten Berührung"
  override val screenNotHeld = "Nicht gehalten"
}
