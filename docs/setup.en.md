# VDTelemetry — Setup

*[Diese Anleitung auf Deutsch](setup.de.md)*

VDTelemetry shows what your Farming Simulator 25 machine and farm are doing, live, on a second
screen — a browser on the same PC, or a tablet or phone clamped in the cab. It comes in two halves,
and you need both:

- a **mod** that writes the game's state to disk, and
- **VDTerminal**, a small program that reads those files and serves the dashboard.

![The dashboard](https://raw.githubusercontent.com/VertexDezign/VDTelemetry/main/screenshots/combine.png)

## Before you start

| | |
|---|---|
| **The game** | Farming Simulator 25, on Windows or on Linux under Proton |
| **A second mod** | [FS25_additionalInputs](https://github.com/VertexDezign/AdditionalInputs/releases), version **1.2 or newer** (any 1.x). VDTelemetry cannot run without it and will switch itself off if it is missing |
| **A browser** | Any recent Chrome, Edge or Firefox — on the gaming PC, and on the tablet or phone if you want one |

Everything runs on your own machine. Nothing is uploaded anywhere.

## 1. Install the two mods

Download both zips:

- `FS25_vdTelemetry.zip` — from this project's [releases](https://github.com/VertexDezign/VDTelemetry/releases)
- `FS25_additionalInputs.zip` — from [its own releases page](https://github.com/VertexDezign/AdditionalInputs/releases)

Copy **both zip files, unopened**, into your FS25 `mods` folder:

- **Windows:** `Documents\My Games\FarmingSimulator2025\mods`
  If your Documents folder is synced to OneDrive, it is inside your OneDrive folder instead, and
  there it carries your Windows language's name (`OneDrive\Documentos\...`, `OneDrive\Dokumente\...`).
  That is normal: VDTerminal asks Windows where your Documents folder is.
- **Linux (Steam/Proton):** buried in the Proton prefix. Find it with:
  ```bash
  find ~ -type d -path '*FarmingSimulator2025/mods' 2>/dev/null
  ```

Start the game, load or create a savegame, and **tick both mods** in the mod selection.

## 2. Start VDTerminal

Download the archive for your system from the same releases page and unpack it anywhere you like —
your Desktop is fine. There is no installer and nothing is written to your system.

- **Windows** — run `VDTerminal\VDTerminal.exe`.
  Windows will warn that the app is unsigned ("Windows protected your PC"). Choose **More info →
  Run anyway**. The VDTerminal window opens.
  On the first start Windows Firewall will ask whether to allow network access. **Allow it on
  private networks** — without that, the tablet cannot reach the dashboard.
- **Linux** — extract the `.tar.gz` and run `VDTerminal/bin/VDTerminal`.

You do **not** need to install Java. The download brings its own.

The window's **Connect** page shows the addresses to use, and a QR code for the tablet — you need
them in the next step:

- **This PC** — `http://localhost:3001`
- **Other devices** — e.g. `http://192.168.1.42:3001`
- **Other devices, screen kept on** — e.g. `https://192.168.1.42:3443`

![The Connect page of the VDTerminal window](https://raw.githubusercontent.com/VertexDezign/VDTelemetry/main/screenshots/desktop/connect_en.png)

**Closing the window does not stop VDTerminal.** The dashboards stay connected, and VDTerminal keeps
running in the system tray (the icon next to the clock), where you get the window back. To stop it,
choose **Quit VDTerminal** in the tray icon's menu or at the bottom of the window. The first time you
close the window it asks which of the two you want. If you answer **Quit** and tick *Remember my
choice*, closing the window stops VDTerminal from then on; *Closing the window* in **Settings** changes
that back. Starting VDTerminal a second time just brings the running window back.

On Linux the tray icon needs a desktop that shows one: KDE and most Wayland bars (e.g. Waybar) do;
stock GNOME needs the *AppIndicator* extension. Without a tray, starting VDTerminal again is the way
back to a closed window. In the rare case that VDTerminal could not set up that way back either, it
does not hide the window at all: closing it then asks whether to quit.

## 3. Open the dashboard

- **On the gaming PC:** <http://localhost:3001>
- **On a tablet or phone:** scan the QR code on the **Connect** page with the device's camera, or
  type the *Other devices* address, e.g. `http://192.168.1.42:3001`. The code shows the secure
  address (see *The secure address* below) unless you pick another one with the **QR** button beside
  it, so expect the certificate warning
  the first time. With the secure address switched off in Settings, it shows the plain one. The device has to be on the same network (same Wi-Fi) as the PC.

On the tablet, use your browser's **Add to Home Screen** to get an icon and a full screen without
browser chrome.

**Keeping the screen on.** Tap the coffee-cup icon in the header once: it says **AWAKE** while the
dashboard is keeping the screen on, and tapping again lets it sleep. The tap matters — on an iPad or
iPhone the dashboard cannot hold the screen until you've touched it once, so a tablet you only ever
look at will dim. On a display (see below) there's no header, so one touch anywhere does the same job.

Three things worth knowing:

- Over the plain `http://` address a phone or tablet does this by playing a **silent** clip, which the
  device counts as playback — so it can pause music or a podcast you had running. That works on an
  iPad; **Android tablets ignore it**, so the header says **AWAKE** and the screen dims anyway. The
  secure address below fixes both.
- It only holds while the dashboard is the app you're looking at. Switch apps or tabs and the screen
  goes back to its normal timeout.
- On the gaming PC none of this applies: `localhost` always has the proper wake lock.

**The secure address.** The browser only lets a page keep the screen on properly when it is opened over
`https://`. VDTerminal offers that too — the *Other devices, screen kept on* address on the
**Connect** page, e.g. `https://192.168.1.42:3443`. On a tablet that needs it, the dashboard shows a bar under the header with
a **SECURE ADDRESS** button that takes you there, along with your pages and settings.

On the way the browser shows a full-page warning that the connection is not private. That is expected:
the certificate is one VDTerminal made for itself, and no browser knows it. Choose **Advanced**, then
**Proceed to 192.168.1.42 (unsafe)** in Chrome or **Accept the Risk and Continue** in Firefox. The
browser remembers that, so you see the warning again only when the PC's address changes or the browser
forgets after a while. The address bar keeps saying "Not secure" — that is about the certificate, and
the connection itself is encrypted.

If you added the dashboard to the home screen before, add it again from the secure address: the old
icon still opens the plain one.

The **Connect** page also lists every connected dashboard and whether it keeps its screen on: *Held* is the
proper route, *Video playing* the plain-address one, which only an iPad honours. The **Logs** page has
the same as a line, worth pasting into a bug report:
`Wake lock on 192.168.1.50 (Chrome 143 on Android): screen API, held`.

The setting that always works, and is worth doing on a tablet that lives in the cab: *Settings →
Display & Brightness → Auto-Lock → Never* on iOS, *Settings → Display → Screen timeout* on Android.
It's on a charger up there anyway.

## 4. Switch the export on

The mod ships with its export **off**, so that having it in the folder costs a session nothing until
someone actually wants the data. Turn it on once and it stays on.

In the game: *Settings → General Settings*, scroll down to **VDTelemetry**, and switch **Export
enabled** on. It applies immediately — nothing to restart.

The setting belongs to your game installation rather than to a savegame, so you do this once per PC.
In multiplayer that means only the players who want a dashboard switch it on; the others carry no
cost, since each client writes its own files on its own machine.

## 5. Check that data arrives

Load a savegame and get into a vehicle. The dashboard should fill within a second or two.

If it does, you're done — the rest of this page is only needed when something is missing. The
**Status** page in VDTerminal's window shows the mod as *Writing* once data arrives.

## When the dashboard stays empty

Work down this list; it's ordered by how often each one is the answer.

**The page says it can't connect, or doesn't load at all**

- VDTerminal isn't running — it was quit, or the PC restarted. Start it again. (Closing its window
  does not stop it, unless you told it to.)
- On a tablet: wrong address, wrong network, or the firewall prompt was dismissed. On Windows,
  check Windows Defender Firewall → *Allow an app* and make sure `VDTerminal` is ticked for
  **Private** networks.

**The dashboard loads but shows no data**

1. **Is the export on?** It starts off, so this is the usual answer on a fresh install — step 4
   above. In game: *Settings → General Settings*, find **VDTelemetry** and check that
   **Export enabled** is on.
2. **Is FS25_additionalInputs installed and enabled?** Without it, VDTelemetry disables itself
   silently — there is no in-game message yet. Check the game's `log.txt` for:
   `FS25_additionalInputs is required but not present`.
   The log is next to your savegames, in the `FarmingSimulator2025` folder.
3. **Did VDTerminal find your game folder?** The **Status** page says so in its *Game folder* card,
   and whether the mod writes in its *Mod* card. The **Logs** page has it as:
   ```text
   Game directory not found: C:\Users\you\Documents\My Games\FarmingSimulator2025
   ```
   If the folder is wrong, point it at the right one yourself (see below).

**Telling VDTerminal where the game folder is**

The folder you want is the one containing `modSettings`, `mods` and `savegame1`. In VDTerminal's
window, open **Settings**, choose the folder with **Browse…** under *Game*, and press **Apply and
restart server**. The line under the field says whether the folder is right: *The mod wrote here …*
means it is. It does not prove the export is still on — the file stays when the export is switched
off, so an old time there points back to step 1 above. *Where VDTerminal looks* lists the places it checks by itself.

(Setting the environment variable `VDT_GAME_DIR` still works too, and then wins over the Settings
page, which shows the field locked. Quit VDTerminal before starting it with the variable: starting it
again while it runs only brings its window forward, and the variable would not be used.)

## Keep your layout, and share it

The pages you arrange are stored in the browser of that one device. To keep them on the PC, save them as
a **profile**: tap the display settings in the dashboard's header, then **Layout profile**, enter a name
and press **SAVE**. From then on every change to a page or to the pinned buttons is saved by itself; the
zoom and filters of a tile are only saved along with the next such change. Any other device can use the
same profile — or its own, one for the tablet and one for the phone.

VDTerminal's **Profiles** page on the PC lists them all. There you rename, copy and delete them, choose
which connected device uses which, and **Export** one to a file for a friend, who adds it with **Import**.

## Keys on a Stream Deck

With a Stream Deck, its keys can show the machine's real state and change it. There is a plugin for
[OpenDeck](https://github.com/nekename/OpenDeck), a free program for Stream Decks, and for Elgato's own software. It is
tested on Linux, in OpenDeck with a Stream Deck Neo. **On Windows and in Elgato's software nobody has tried it yet** — if
you do, please [tell us](https://github.com/VertexDezign/VDTelemetry/issues) how it went.

In **Elgato's software** (version 7.6 or newer), download the file from step 2 below and double-click it; you do not need
Node.js. In **OpenDeck**:

1. Install [Node.js](https://nodejs.org) **22 or newer**. OpenDeck runs the plugin with it. (With OpenDeck from Flathub,
   install Node.js on the system itself, not as a Flatpak.)
2. Download `VDTerminal-….streamDeckPlugin` from the
   [releases](https://github.com/VertexDezign/VDTelemetry/releases).
3. In OpenDeck, open **Plugins → Install from file** and choose it. Its keys are then in the list on the right, under
   *VDTerminal*.
4. Drag the keys you want onto the deck. VDTerminal has to be running, and you have to sit in a vehicle.

What is there:

- **Switches:** the engine, lights, cruise control and everything else the dashboard's action button offers.
- **Machine functions:** fold, lower, unload, cover, pipe and more. A key acts on the machine selected in the game; in
  its settings you can fix it to the vehicle, the front or the rear. On a combine, fix pipe and straw to the vehicle, or
  they go dark while the header is selected. Fold, lower and power can also work the front and rear together.
- **Next machine:** shows which machine is selected and selects the next one.
- **Display:** speed, fuel or a fill level, on a key or on the Neo's infobar. **Next view** steps through them.

**Your own pictures:** every key that is on or off has two states, and you can give each its own picture. In OpenDeck,
right-click the key and choose **Edit**: state 1 is off, state 2 is on. Your picture replaces ours, so the key then no
longer says "Offline" or "Not ready"; it shows your picture for off.

A key reads `--` when the machine does not have that function, and **Offline** when VDTerminal does not answer. A warning
mark after a press means it did nothing. If VDTerminal runs on another PC, click any of its keys in OpenDeck and
enter the `http://` address from the **Connect** page; the `https://` one does not work here.

**All keys dead?** Usually Node.js is missing or too old. **Open logs** in OpenDeck's settings shows the folder; the
plugin's file is `plugins/net.vertexdezign.vdterminal.sdPlugin.log`.

## Settings worth knowing

In game, under *Settings → General Settings → VDTelemetry*:

- **Export enabled** — the master switch, and off until you turn it on. Turning it off again deletes
  the exported files, so the terminal can tell that it stopped rather than showing stale data.
- **Write interval** — how often the vehicle data is written. 100 ms is the smoothest; raise it if
  you want fewer writes. At 100 ms this is roughly 140 MB an hour — small next to what a modern SSD
  is rated for, but if you'd rather it never touched the drive at all, the mod's readme has
  [recipes for backing the folder with RAM](https://github.com/VertexDezign/VDTelemetry/blob/main/vdTelemetry/Readme.md#keeping-telemetry-writes-off-the-ssd-optional)
  on Linux and Windows.
- **Performance profile** — how often everything *else* (map, productions, animals, …) is refreshed.
  **Low** also switches the ground-layer map overlays off completely, which is by far the most
  expensive part. Start at **High**, drop it if the game stutters.

Everything else is tuned from the terminal itself or from
`modSettings/FS25_vdTelemetry/vdTelemetrySettings.xml`.

## This is a beta — please read

- **The programs are unsigned.** Windows SmartScreen and some antivirus tools will complain about
  any new unsigned executable. That's what the warning means; nothing more.
- **Don't expose ports 3001 and 3443 to the internet.** The dashboard has no password and is meant
  for your own network only. Do not forward either port on your router.
- **The dashboard and VDTerminal's window are in English and German**, as are the mod's in-game
  settings.
- **"MOD OUTDATED" or "TERMINAL OUTDATED"?** The terminal checks that the mod writes the data
  format it expects, and says which of the two to update when they don't match. Mod updates reach
  ModHub a little after the terminal's release, so a new terminal can be ahead of your mod for a
  few days.
- **Updates:** VDTerminal looks at GitHub once at startup and once a day for a newer release. When
  there is one, its window says so above every page, with a button to the download, and its tray menu
  gets a **Get VDTerminal …** entry. A beta hears about new betas too; a full release only about full
  releases. The look shows GitHub your PC's address; to switch
  it off, untick **Check GitHub for updates** in VDTerminal's Settings and press **Apply and restart
  server**. (When the environment variable `VDT_UPDATE_CHECK` is set, it decides instead, and the
  checkbox is locked.)
- **Multiplayer:** the telemetry is written on your own PC, so each player who wants a dashboard
  runs their own copy. On a dedicated server there is nothing to install.
- **The log** is also kept in a file, which is the thing to attach to a bug report:
  `%APPDATA%\VDTerminal\logs\vdterminal.log` on Windows, `~/.config/VDTerminal/logs/vdterminal.log`
  on Linux. The **Open log folder** button on the Logs page takes you there. Easier still: **Save bug
  report** on the Status page puts what VDTerminal sees, your `settings.yml` and the newest log files
  in one zip, and **Copy diagnostics** puts the first part on the clipboard for pasting into an issue.
  All of it contains folder paths and network addresses. In the zip and the copied text VDTerminal
  writes your home folder as `~` where it finds it, but that is no guarantee, and the log file in the
  log folder is left as it is: look over whatever you attach before you post it.
- Found a bug, or something in this guide that didn't match what you saw? Please open an issue at
  <https://github.com/VertexDezign/VDTelemetry/issues>.
