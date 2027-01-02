# VDTelemetry — Einrichtung

*[This guide in English](setup.en.md)*

VDTelemetry zeigt live an, was deine Maschine und dein Hof im Landwirtschafts-Simulator 25 gerade
machen — auf einem zweiten Bildschirm, im Browser auf demselben PC oder auf einem Tablet oder Handy
in der Kabine. Es besteht aus zwei Teilen, und du brauchst beide:

- eine **Mod**, die den Spielzustand auf die Festplatte schreibt, und
- **VDTerminal**, ein kleines Programm, das diese Dateien liest und das Dashboard bereitstellt.

![Das Dashboard](https://raw.githubusercontent.com/VertexDezign/VDTelemetry/main/screenshots/combine.png)

## Was du brauchst

| | |
|---|---|
| **Das Spiel** | Landwirtschafts-Simulator 25, unter Windows oder unter Linux mit Proton |
| **Eine zweite Mod** | [FS25_additionalInputs](https://github.com/VertexDezign/AdditionalInputs/releases), Version **1.2 oder neuer** (jede 1.x). Ohne sie kann VDTelemetry nicht laufen und schaltet sich selbst ab |
| **Einen Browser** | Ein aktueller Browser wie Chrome, Edge oder Firefox — auf dem Spiele-PC, und auf dem Tablet oder Handy, falls du eines nutzen möchtest |

Alles läuft auf deinem eigenen Rechner. Es wird nichts hochgeladen.

## 1. Die beiden Mods installieren

Lade beide Zip-Dateien herunter:

- `FS25_vdTelemetry.zip` — aus den [Releases dieses Projekts](https://github.com/VertexDezign/VDTelemetry/releases)
- `FS25_additionalInputs.zip` — von [der eigenen Releases-Seite](https://github.com/VertexDezign/AdditionalInputs/releases)

Kopiere **beide Zip-Dateien, ungeöffnet**, in deinen FS25-`mods`-Ordner:

- **Windows:** `Documents\My Games\FarmingSimulator2025\mods` — der Ordner heisst auf der Platte
  `Documents`, auch wenn der Explorer ihn als **Dokumente** anzeigt.
  Wenn dein Dokumente-Ordner mit OneDrive synchronisiert wird, liegt er stattdessen in deinem
  OneDrive-Ordner, und dort heisst er auch auf der Platte `Dokumente` (`OneDrive\Dokumente\...`).
  Das ist normal: VDTerminal fragt Windows, wo dein Dokumente-Ordner liegt.
- **Linux (Steam/Proton):** tief im Proton-Prefix. So findest du ihn:
  ```bash
  find ~ -type d -path '*FarmingSimulator2025/mods' 2>/dev/null
  ```

Starte das Spiel, lade oder erstelle einen Spielstand und **hake beide Mods** in der Mod-Auswahl an.

## 2. VDTerminal starten

Lade das Archiv für dein System von derselben Releases-Seite herunter und entpacke es, wohin du
möchtest — der Desktop reicht völlig. Es gibt kein Installationsprogramm, und es wird nichts an
deinem System verändert.

- **Windows** — starte `VDTerminal\VDTerminal.exe`.
  Windows warnt, dass das Programm nicht signiert ist („Der Computer wurde durch Windows
  geschützt“). Wähle **Weitere Informationen → Trotzdem ausführen**. Das Fenster von VDTerminal
  öffnet sich.
  Beim ersten Start fragt die Windows-Firewall nach Netzwerkzugriff. **Erlaube ihn für private
  Netzwerke** — ohne das erreicht das Tablet das Dashboard nicht.
- **Linux** — entpacke das `.tar.gz` und starte `VDTerminal/bin/VDTerminal`.

Du musst **kein** Java installieren. Das Paket bringt sein eigenes mit.

Die Seite **Verbinden** im Fenster zeigt die Adressen, die du im nächsten Schritt brauchst, und einen
QR-Code für das Tablet:

- **Dieser PC** — `http://localhost:3001`
- **Andere Geräte** — z. B. `http://192.168.1.42:3001`
- **Andere Geräte, Bildschirm bleibt an** — z. B. `https://192.168.1.42:3443`

![Die Seite Verbinden im Fenster von VDTerminal](https://raw.githubusercontent.com/VertexDezign/VDTelemetry/main/screenshots/desktop/connect_de.png)

**Das Schliessen des Fensters beendet VDTerminal nicht.** Die Dashboards bleiben verbunden, und
VDTerminal läuft im Infobereich weiter (das Symbol neben der Uhr), wo du das Fenster zurückholst. Zum
Beenden wählst du **VDTerminal beenden** im Menü des Symbols oder unten im Fenster. Beim ersten
Schliessen fragt das Fenster, was von beidem du willst. Antwortest du **Beenden** und setzt den Haken
bei *Auswahl merken*, beendet das Schliessen VDTerminal von da an; *Beim Schliessen des Fensters* in den
**Einstellungen** stellt das zurück. Startest du VDTerminal ein zweites Mal, kommt einfach das laufende
Fenster wieder nach vorne.

Unter Linux braucht das Symbol einen Desktop, der es anzeigt: KDE und die meisten Wayland-Leisten
(z. B. Waybar) tun das, ein unverändertes GNOME braucht die Erweiterung *AppIndicator*. Ohne
Infobereich holt ein erneuter Start von VDTerminal das geschlossene Fenster zurück. Konnte VDTerminal
in seltenen Fällen auch diesen Weg nicht einrichten, versteckt es das Fenster gar nicht: Das Schliessen
fragt dann, ob es beendet werden soll.

## 3. Das Dashboard öffnen

- **Auf dem Spiele-PC:** <http://localhost:3001>
- **Auf Tablet oder Handy:** den QR-Code auf der Seite **Verbinden** mit der Kamera des Geräts
  scannen, oder die Adresse unter *Andere Geräte* eintippen, also z. B. `http://192.168.1.42:3001`.
  Der Code zeigt die sichere Adresse (siehe *Die sichere Adresse* unten), ausser du wählst mit dem
  Knopf **QR** daneben eine andere; beim ersten Mal kommt also die Zertifikatswarnung. Ist die sichere
  Adresse in den Einstellungen abgeschaltet, zeigt er die einfache. Das Gerät muss im selben Netzwerk
  (WLAN) sein wie der PC.

Auf dem Tablet lohnt sich **Zum Startbildschirm hinzufügen**: das gibt ein eigenes Symbol und ein
Vollbild ohne Browserleisten.

**Damit der Bildschirm anbleibt.** Tipp einmal auf das Kaffeetassen-Symbol in der Kopfzeile: Es zeigt
**AWAKE**, solange das Dashboard den Bildschirm wachhält; ein weiterer Tipp lässt ihn wieder schlafen.
Dieser eine Tipp ist wichtig — auf iPad und iPhone kann das Dashboard den Bildschirm erst wachhalten,
nachdem du es einmal berührt hast; ein Tablet, das du nur anschaust, wird also dunkel. Im
Anzeigemodus (siehe unten) gibt es keine Kopfzeile, dort genügt eine Berührung irgendwo.

Drei Dinge, die du wissen solltest:

- Über die normale `http://`-Adresse läuft dafür auf Handy und Tablet ein **stummer** Videoclip, den
  das Gerät als Wiedergabe zählt — das kann Musik oder einen Podcast unterbrechen, der gerade lief. Auf
  dem iPad funktioniert das; **Android-Tablets ignorieren es**, die Kopfzeile zeigt **AWAKE** und der
  Bildschirm wird trotzdem dunkel. Die sichere Adresse unten behebt beides.
- Es gilt nur, solange du das Dashboard auch ansiehst. Wechselst du die App oder den Tab, gilt wieder
  der normale Bildschirm-Timeout des Geräts.
- Auf dem Spiele-PC betrifft dich das alles nicht: `localhost` kann den Bildschirm immer richtig
  wachhalten.

**Die sichere Adresse.** Der Browser lässt eine Seite den Bildschirm nur dann richtig wachhalten, wenn
sie über `https://` geöffnet wurde. VDTerminal bietet das ebenfalls an — die Adresse *Andere Geräte,
Bildschirm bleibt an* auf der Seite **Verbinden**, z. B. `https://192.168.1.42:3443`. Auf einem Tablet, das sie braucht, zeigt das
Dashboard unter der Kopfzeile einen Balken mit dem Knopf **SICHERE ADRESSE**, der dich mitsamt deinen
Seiten und Einstellungen dorthin bringt.

Unterwegs zeigt der Browser eine ganzseitige Warnung, die Verbindung sei nicht privat. Das ist so
gewollt: Das Zertifikat hat VDTerminal sich selbst ausgestellt, und kein Browser kennt es. Wähle
**Erweitert** und dann **Weiter zu 192.168.1.42 (unsicher)** in Chrome bzw. **Risiko akzeptieren und
fortfahren** in Firefox. Der Browser merkt sich das; die Warnung kommt erst wieder, wenn sich die
Adresse des PCs ändert oder der Browser es nach einiger Zeit vergisst. In der Adressleiste steht
weiterhin „Nicht sicher“ — das bezieht sich auf das Zertifikat, die Verbindung selbst ist verschlüsselt.

Hast du das Dashboard schon zum Startbildschirm hinzugefügt, füge es von der sicheren Adresse aus neu
hinzu: Das alte Symbol öffnet weiterhin die normale Adresse.

Die Seite **Verbinden** listet auch jedes verbundene Dashboard und ob es seinen Bildschirm anhält: *Gehalten*
ist der richtige Weg, *Video läuft* der über die normale Adresse, den nur ein iPad beachtet. Die Seite
**Protokoll** hat dasselbe als Zeile, und die gehört in jede Fehlermeldung:
`Wake lock on 192.168.1.50 (Chrome 143 on Android): screen API, held`.

Die Einstellung, die immer funktioniert und sich für ein Tablet in der Kabine lohnt: *Einstellungen →
Anzeige & Helligkeit → Automatische Sperre → Nie* unter iOS, *Einstellungen → Display →
Bildschirm-Timeout* unter Android. Am Ladekabel hängt es dort oben ohnehin meistens.

## 4. Den Export einschalten

Die Mod wird mit **ausgeschaltetem** Export ausgeliefert, damit sie nichts kostet, solange niemand die
Daten tatsächlich haben will. Einmal einschalten genügt, danach bleibt es so.

Im Spiel: *Einstellungen → Allgemeine Einstellungen*, nach unten zu **VDTelemetry** scrollen und
**Export aktiviert** einschalten. Das wirkt sofort — es muss nichts neu gestartet werden.

Die Einstellung gehört zu deiner Spielinstallation und nicht zu einem Spielstand, du machst das also
einmal pro PC. Im Mehrspieler heisst das: nur wer ein Dashboard will, schaltet ein; für alle anderen
entstehen keine Kosten, denn jeder Client schreibt seine eigenen Dateien auf seinem eigenen Rechner.

## 5. Prüfen, ob Daten ankommen

Lade einen Spielstand und setz dich in ein Fahrzeug. Das Dashboard sollte sich innerhalb von ein bis
zwei Sekunden füllen.

Wenn das klappt, bist du fertig — der Rest dieser Seite wird nur gebraucht, wenn etwas fehlt. Die
Seite **Status** im Fenster von VDTerminal zeigt die Mod als *Schreibt*, sobald Daten ankommen.

## Wenn das Dashboard leer bleibt

Arbeite die Liste von oben nach unten ab; sie ist danach sortiert, wie häufig der jeweilige Punkt
die Ursache ist.

**Die Seite meldet, dass sie nicht verbinden kann, oder lädt gar nicht**

- VDTerminal läuft nicht — es wurde beendet, oder der PC wurde neu gestartet. Starte es erneut.
  (Das Schliessen seines Fensters beendet es nicht, ausser du hast es so eingestellt.)
- Auf dem Tablet: falsche Adresse, falsches Netzwerk, oder die Firewall-Abfrage wurde weggeklickt.
  Prüfe unter Windows in der Windows Defender Firewall → *App zulassen*, ob `VDTerminal` für
  **private** Netzwerke angehakt ist.

**Das Dashboard lädt, zeigt aber keine Daten**

1. **Ist der Export an?** Er ist anfangs aus, bei einer frischen Installation ist das also die
   übliche Ursache — siehe Schritt 4 oben. Im Spiel unter *Einstellungen → Allgemeine Einstellungen*
   den Eintrag **VDTelemetry** suchen und prüfen, ob **Export aktiviert** eingeschaltet ist.
2. **Ist FS25_additionalInputs installiert und aktiviert?** Ohne diese Mod schaltet sich VDTelemetry
   stillschweigend ab — eine Meldung im Spiel gibt es dafür noch nicht. Such in der `log.txt` des
   Spiels nach: `FS25_additionalInputs is required but not present`.
   Die Logdatei liegt bei den Spielständen im Ordner `FarmingSimulator2025`.
3. **Hat VDTerminal deinen Spielordner gefunden?** Das sagt die Karte *Spielordner* auf der Seite
   **Status**, und die Karte *Mod*, ob die Mod schreibt. Auf der Seite **Protokoll** steht es so:
   ```text
   Game directory not found: C:\Users\du\Documents\My Games\FarmingSimulator2025
   ```
   Ist der Ordner falsch, musst du ihn selbst angeben (siehe unten).

**VDTerminal den Spielordner mitteilen**

Gesucht ist der Ordner, in dem `modSettings`, `mods` und `savegame1` liegen. Öffne im Fenster von
VDTerminal die **Einstellungen**, wähle unter *Spiel* den Ordner mit **Durchsuchen…** und drücke
**Übernehmen und Server neu starten**. Die Zeile unter dem Feld sagt, ob der Ordner stimmt: *Die Mod
hat hier … geschrieben* heisst ja. Dass der Export noch an ist, heisst es nicht — die Datei bleibt
liegen, wenn er abgeschaltet wird; eine alte Zeit dort führt also zurück zu Punkt 1 oben. *Wo
VDTerminal sucht* zeigt die Orte, die es von sich aus prüft.

(Die Umgebungsvariable `VDT_GAME_DIR` funktioniert weiterhin und hat dann Vorrang vor den
Einstellungen, die das Feld gesperrt anzeigen. Beende VDTerminal, bevor du es mit der Variable
startest: Ein erneuter Start, während es läuft, holt nur sein Fenster nach vorne, und die Variable
würde nicht verwendet.)

## Dein Layout behalten und teilen

Die Seiten, die du einrichtest, liegen im Browser dieses einen Geräts. Um sie auf dem PC aufzubewahren,
speicherst du sie als **Profil**: Tippe oben im Dashboard auf die Anzeige-Einstellungen, dann auf
**Layout-Profil**, gib einen Namen ein und drücke **SPEICHERN**. Ab dann wird jede Änderung an einer Seite
oder an den angehefteten Knöpfen von selbst gespeichert; Zoom und Filter einer Kachel erst zusammen mit der
nächsten solchen Änderung. Jedes andere Gerät kann dasselbe Profil verwenden — oder ein eigenes, eines fürs
Tablet und eines fürs Handy.

Die Seite **Profile** in VDTerminal auf dem PC zeigt sie alle. Dort benennst du sie um, duplizierst und
löschst sie, wählst, welches verbundene Gerät welches verwendet, und gibst eines mit **Exportieren** als
Datei weiter. Wer sie bekommt, fügt sie mit **Importieren** hinzu.

## Tasten auf einem Stream Deck

Auf einem Stream Deck zeigen die Tasten den echten Zustand der Maschine und schalten ihn um. Dafür gibt es ein Plugin für
[OpenDeck](https://github.com/nekename/OpenDeck), ein freies Programm für Stream Decks, und für Elgatos eigene Software.
Getestet ist es unter Linux, in OpenDeck mit einem Stream Deck Neo. **Unter Windows und in Elgatos Software hat es noch
niemand ausprobiert** — wenn du es tust, [sag uns](https://github.com/VertexDezign/VDTelemetry/issues) bitte, wie es lief.

In **Elgatos Software** (ab Version 7.6) lädst du die Datei aus Schritt 2 unten herunter und öffnest sie mit einem
Doppelklick; Node.js brauchst du dafür nicht. In **OpenDeck**:

1. Installiere [Node.js](https://nodejs.org) **22 oder neuer**. Damit führt OpenDeck das Plugin aus. (Stammt OpenDeck von
   Flathub, muss Node.js im System selbst installiert sein, nicht als Flatpak.)
2. Lade `VDTerminal-….streamDeckPlugin` von den
   [Releases](https://github.com/VertexDezign/VDTelemetry/releases) herunter.
3. Öffne in OpenDeck **Plugins → Aus Datei installieren** und wähle die Datei. Die Tasten stehen danach rechts in der
   Liste unter *VDTerminal*. Ihre Namen dort sind englisch; auf dem Deck sind sie deutsch, wenn das Spiel deutsch ist.
4. Zieh die gewünschten Tasten auf das Deck. VDTerminal muss laufen, und du musst in einem Fahrzeug sitzen.

Das gibt es:

- **Schalter:** Motor, Licht, Tempomat und alles andere, was der Aktionsknopf im Dashboard anbietet.
- **Maschinenfunktionen:** Klappen, Absenken, Entladen, Abdeckung, Rohr und mehr. Eine Taste wirkt auf die im Spiel
  ausgewählte Maschine; in ihren Einstellungen legst du sie auf das Fahrzeug, vorne oder hinten fest. Lege beim
  Mähdrescher Rohr und Stroh auf das Fahrzeug fest, sonst sind sie dunkel, solange das Schneidwerk ausgewählt ist.
  Klappen, Absenken und Einschalten gehen auch für vorne und hinten zusammen.
- **Next machine:** zeigt, welche Maschine ausgewählt ist, und wählt die nächste aus.
- **Display:** Geschwindigkeit, Kraftstoff oder ein Füllstand, auf einer Taste oder der Infoleiste des Neo. **Next view**
  schaltet sie durch.

**Eigene Bilder:** Jede Taste, die an oder aus ist, hat zwei Zustände, und jeder kann sein eigenes Bild haben. Klicke die
Taste in OpenDeck mit der rechten Maustaste an und wähle **Bearbeiten**: Zustand 1 ist aus, Zustand 2 ist an. Dein Bild
ersetzt unseres, die Taste sagt dann also nicht mehr „Offline“ oder „Nicht bereit“, sondern zeigt dein Bild für aus.

Eine Taste zeigt `--`, wenn die Maschine diese Funktion nicht hat, und **Offline**, wenn VDTerminal nicht antwortet. Ein
Warnzeichen nach einem Druck heisst, dass er nichts bewirkt hat. Läuft VDTerminal auf einem anderen PC,
klicke in OpenDeck eine seiner Tasten an und trage die `http://`-Adresse von der Seite **Verbinden** ein; die mit
`https://` funktioniert hier nicht.

**Alle Tasten tot?** Meist fehlt Node.js oder ist zu alt. **Protokollordner öffnen** in den Einstellungen von OpenDeck
zeigt den Ordner; die Datei des Plugins ist `plugins/net.vertexdezign.vdterminal.sdPlugin.log`.

## Einstellungen, die sich lohnen

Im Spiel unter *Einstellungen → Allgemeine Einstellungen → VDTelemetry*:

- **Export aktiviert** — der Hauptschalter, und aus, bis du ihn einschaltest. Beim Wiederausschalten
  werden die exportierten Dateien gelöscht, damit das Terminal erkennt, dass der Export gestoppt
  wurde, statt alte Daten zu zeigen.
- **Schreibintervall** — wie oft die Fahrzeugdaten geschrieben werden. 100 ms läuft am flüssigsten;
  erhöhe den Wert, wenn seltener geschrieben werden soll. Bei 100 ms sind das rund 140 MB pro Stunde
  — wenig im Vergleich zu dem, wofür eine moderne SSD ausgelegt ist. Wenn du trotzdem lieber gar
  nicht auf die Platte schreiben möchtest, stehen in der Readme der Mod
  [Anleitungen, den Ordner in den Arbeitsspeicher zu legen](https://github.com/VertexDezign/VDTelemetry/blob/main/vdTelemetry/Readme.md#keeping-telemetry-writes-off-the-ssd-optional)
  — für Linux und Windows.
- **Leistungsprofil** — wie oft *alles andere* (Karte, Produktionen, Tiere, …) aktualisiert wird.
  **Niedrig** schaltet zusätzlich die Bodenkarten-Overlays komplett ab, die mit Abstand am meisten
  Leistung kosten. Fang mit **Hoch** an und geh runter, wenn das Spiel ruckelt.

Alles Weitere stellst du im Terminal selbst ein oder in
`modSettings/FS25_vdTelemetry/vdTelemetrySettings.xml`.

## Das hier ist eine Beta — bitte lesen

- **Die Programme sind nicht signiert.** Windows SmartScreen und manche Virenscanner melden sich bei
  jeder neuen unsignierten Anwendung. Genau das bedeutet die Warnung — nicht mehr.
- **Gib die Ports 3001 und 3443 nicht ins Internet frei.** Das Dashboard hat kein Passwort und ist
  nur für dein eigenes Netzwerk gedacht. Richte im Router für keinen der beiden eine
  Portweiterleitung ein.
- **Das Dashboard und das Fenster von VDTerminal gibt es auf Deutsch und Englisch**, ebenso die
  Einstellungen der Mod im Spiel.
- **„MOD OUTDATED" oder „TERMINAL OUTDATED"?** Das Terminal prüft, ob die Mod das Datenformat
  schreibt, das es erwartet, und sagt dir bei einem Unterschied, welches von beiden du aktualisieren
  musst. Updates der Mod erscheinen auf dem ModHub etwas nach dem Terminal, ein neues Terminal kann
  deiner Mod also ein paar Tage voraus sein.
- **Updates:** VDTerminal schaut beim Start und danach einmal am Tag auf GitHub nach einer neueren
  Version. Gibt es eine, sagt das Fenster es über jeder Seite, mit einem Knopf zum Download, und das
  Menü des Tray-Symbols bekommt einen Eintrag **VDTerminal … holen**. Eine Beta erfährt auch von neuen
  Betas, eine fertige Version nur von fertigen Versionen. Dabei sieht GitHub die
  Adresse deines PCs; abschalten lässt sich das in den Einstellungen von VDTerminal: Haken bei
  **Auf GitHub nach Updates suchen** entfernen und **Übernehmen und Server neu starten** drücken.
  (Ist die Umgebungsvariable `VDT_UPDATE_CHECK` gesetzt, entscheidet sie, und der Haken ist gesperrt.)
- **Mehrspieler:** Die Telemetrie wird auf deinem eigenen PC geschrieben. Wer ein Dashboard möchte,
  lässt also seine eigene Kopie laufen. Auf einem Dedicated Server ist nichts zu installieren.
- **Das Protokoll** steht auch in einer Datei, und die gehört an jede Fehlermeldung:
  `%APPDATA%\VDTerminal\logs\vdterminal.log` unter Windows, `~/.config/VDTerminal/logs/vdterminal.log`
  unter Linux. Der Knopf **Protokollordner öffnen** auf der Seite Protokoll führt dorthin. Noch
  einfacher: **Fehlerbericht speichern** auf der Seite Status packt, was VDTerminal sieht, deine
  `settings.yml` und die neuesten Protokolldateien in ein Zip, und **Diagnose kopieren** legt den ersten
  Teil zum Einfügen in ein Issue in die Zwischenablage. Alles davon enthält Ordnerpfade und
  Netzwerkadressen. Im Zip und im kopierten Text schreibt VDTerminal deinen Benutzerordner als `~`, wo
  es ihn findet, aber verlassen kannst du dich darauf nicht, und die Protokolldatei im Protokollordner
  bleibt, wie sie ist: Schau durch, was du anhängst, bevor du es postest.
- Einen Fehler gefunden, oder passt etwas in dieser Anleitung nicht zu dem, was du siehst? Dann
  bitte ein Issue aufmachen unter <https://github.com/VertexDezign/VDTelemetry/issues>.
