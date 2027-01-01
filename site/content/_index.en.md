---
# All of the English page's text. Its German twin is _index.de.md: keep the two in step, as with
# docs/setup.*.md. The lists - features, apps, supported mods - are in data/, both languages side by
# side. Every text field is Markdown; the body below the front matter is the "Build your own" section.
title: VDTelemetry – a live terminal for Farming Simulator 25
description: VDTelemetry exports Farming Simulator 25's live game state, and VDTerminal turns it into a dashboard on any browser, tablet or phone - one that can also drive the machine and run the farm.

hero:
  heading: Your farm on a second screen
  lead: "VDTelemetry exports Farming Simulator 25's live game state, and VDTerminal turns it into a dashboard in any browser - on this PC, or on the tablet or phone next to you. It works both ways: the dashboard also drives the machine and runs the farm."
  # Once the mod is on ModHub, its page gets a button here and in the ModHub description.
  buttons:
    - label: Download
      url: https://github.com/VertexDezign/VDTelemetry/releases
      primary: true
    - label: Setup guide
      page: /setup
  facts: Free and open source · Windows and Linux · Singleplayer and multiplayer
  image: combine.png
  alt: "VDTerminal on a tablet, in a combine: map, harvest screen and AutoDrive"

features:
  nav: Features
  heading: In the cab and around the farm

apps:
  nav: Apps
  heading: Apps
  intro: Everything the farm runs on, one tap away. Tap a screenshot for the full size.

setup:
  nav: Setup
  heading: Get started
  steps:
    - heading: Install the mods
      text: Put `FS25_vdTelemetry` and [FS25_additionalInputs](https://github.com/VertexDezign/AdditionalInputs/releases) (1.2 or newer) into your mods folder and enable both.
    - heading: Start VDTerminal
      text: Download VDTerminal for Windows or Linux and start it on the PC the game runs on. Nothing to install - Java is included. Its window has the settings; closed, it keeps running in the tray.
    - heading: Open the dashboard
      text: "Open the address its window shows in any browser on this PC, or scan its QR code with a tablet or phone in the same network."
  outro: The [setup guide](setup.en.md) walks through every step, with what to check when something does not show up. Got a Stream Deck? There are [live keys for it](setup.en.md#keys-on-a-stream-deck), too.

mods:
  heading: Works with your mods
  intro: All optional. VDTelemetry picks each one up when it is installed and shows its data where it belongs.

build:
  nav: Build your own
  heading: Build your own
  excerpt: "Part of a real capture, [`examples/json/combine.json`](https://github.com/VertexDezign/VDTelemetry/blob/main/examples/json/combine.json): a combine at work."

# The closing band; its buttons are the hero's.
cta:
  heading: Put your farm on a second screen
  text: Free, for Windows and Linux. Three steps, and the dashboard is running.

# The setup guide page (made from docs/setup.en.md).
guide:
  toc: On this page

footer:
  - Found a bug, or have an idea? [Open an issue on GitHub](https://github.com/VertexDezign/VDTelemetry/issues).
  - Made by VertexDezign · MIT licence · [Source on GitHub](https://github.com/VertexDezign/VDTelemetry)
  - Farming Simulator and GIANTS are trademarks of GIANTS Software GmbH. VDTelemetry is an independent project, not affiliated with or endorsed by GIANTS Software.
---

VDTerminal is just one way to use the data. The mod writes everything as plain JSON files to
`modSettings/FS25_vdTelemetry/telemetry/` and reads commands back from a simple XML file - so your own
dashboard, stream overlay, button box or home cockpit can use them too.

The data format is documented in the [mod's readme](https://github.com/VertexDezign/VDTelemetry/blob/main/vdTelemetry/Readme.md),
with [real example files](https://github.com/VertexDezign/VDTelemetry/tree/main/examples/json) for every channel.
