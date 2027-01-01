---
# All of the German page's text. Its English twin is _index.en.md: keep the two in step, as with
# docs/setup.*.md. The lists - features, apps, supported mods - are in data/, both languages side by
# side. Every text field is Markdown; the body below the front matter is the "Build your own" section.
title: VDTelemetry – ein Live-Terminal für den Landwirtschafts-Simulator 25
description: VDTelemetry exportiert den laufenden Spielzustand des Landwirtschafts-Simulators 25, und VDTerminal macht daraus ein Dashboard in jedem Browser, auf Tablet oder Handy - eines, das Maschine und Hof auch bedienen kann.

hero:
  heading: Dein Hof auf dem zweiten Bildschirm
  lead: "VDTelemetry exportiert den laufenden Spielzustand des Landwirtschafts-Simulators 25, und VDTerminal macht daraus ein Dashboard in jedem Browser - auf diesem PC oder auf dem Tablet oder Handy neben dir. Das geht in beide Richtungen: Über das Dashboard bedienst du auch die Maschine und den Hof."
  # Once the mod is on ModHub, its page gets a button here and in the ModHub description.
  buttons:
    - label: Herunterladen
      url: https://github.com/VertexDezign/VDTelemetry/releases
      primary: true
    - label: Anleitung
      page: /setup
  facts: Kostenlos und Open Source · Windows und Linux · Einzel- und Mehrspieler
  image: combine.png
  alt: "VDTerminal auf einem Tablet im Mähdrescher: Karte, Ernteansicht und AutoDrive"

features:
  nav: Funktionen
  heading: In der Kabine und auf dem Hof

apps:
  nav: Apps
  heading: Apps
  intro: Alles, womit der Hof läuft, nur einen Tipp entfernt. Tippe auf einen Screenshot für die volle Grösse.

setup:
  nav: Einrichtung
  heading: Loslegen
  steps:
    - heading: Mods installieren
      text: Leg `FS25_vdTelemetry` und [FS25_additionalInputs](https://github.com/VertexDezign/AdditionalInputs/releases) (1.2 oder neuer) in deinen Mod-Ordner und aktiviere beide.
    - heading: VDTerminal starten
      text: Lade VDTerminal für Windows oder Linux herunter und starte es auf dem PC, auf dem das Spiel läuft. Keine Installation - Java ist dabei. Sein Fenster hat die Einstellungen; geschlossen läuft es im Tray weiter.
    - heading: Dashboard öffnen
      text: "Öffne die Adresse aus seinem Fenster in einem Browser auf diesem PC, oder scanne den QR-Code mit einem Tablet oder Handy im selben Netzwerk."
  outro: Die [Anleitung](setup.de.md) geht jeden Schritt durch, mit dem, was du prüfen kannst, wenn etwas nicht erscheint. Du hast ein Stream Deck? Auch dafür gibt es [Tasten, die den echten Zustand zeigen](setup.de.md#tasten-auf-einem-stream-deck).

mods:
  heading: Läuft mit deinen Mods
  intro: Alle optional. VDTelemetry erkennt jede davon, wenn sie installiert ist, und zeigt ihre Daten dort, wo sie hingehören.

build:
  nav: Selbst bauen
  heading: Selbst bauen
  excerpt: "Ausschnitt aus einer echten Aufzeichnung, [`examples/json/combine.json`](https://github.com/VertexDezign/VDTelemetry/blob/main/examples/json/combine.json): ein Mähdrescher bei der Arbeit."

# The closing band; its buttons are the hero's.
cta:
  heading: Hol deinen Hof auf den zweiten Bildschirm
  text: Kostenlos, für Windows und Linux. Drei Schritte, und das Dashboard läuft.

# The setup guide page (made from docs/setup.de.md).
guide:
  toc: Auf dieser Seite

footer:
  - Einen Fehler gefunden oder eine Idee? [Erstell ein Issue auf GitHub](https://github.com/VertexDezign/VDTelemetry/issues).
  - Von VertexDezign · MIT-Lizenz · [Quellcode auf GitHub](https://github.com/VertexDezign/VDTelemetry)
  - Landwirtschafts-Simulator und GIANTS sind Marken der GIANTS Software GmbH. VDTelemetry ist ein unabhängiges Projekt, weder mit GIANTS Software verbunden noch von ihr unterstützt.
---

VDTerminal ist nur eine Möglichkeit, die Daten zu nutzen. Die Mod schreibt alles als einfache
JSON-Dateien nach `modSettings/FS25_vdTelemetry/telemetry/` und liest Befehle aus einer einfachen
XML-Datei zurück - so kann auch dein eigenes Dashboard, Stream-Overlay, Button-Box oder Heim-Cockpit
damit arbeiten.

Das Datenformat ist im [Readme der Mod](https://github.com/VertexDezign/VDTelemetry/blob/main/vdTelemetry/Readme.md)
beschrieben (Englisch), mit [echten Beispieldateien](https://github.com/VertexDezign/VDTelemetry/tree/main/examples/json)
für jeden Kanal.
