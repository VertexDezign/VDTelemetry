# Desktop app — a window and a tray icon around the server (issue #225)

Plan for turning VDTerminal from a console window into a small desktop app: easy configuration, the
connection details, the log and the debugging aids in one window, the update check moved over from
the web app, and the window hiding to the system tray while the server keeps running.

Visual design: the canvas at <https://claude.ai/artifact/KRyseTUkGAAFDBYTEr2riW> (Connect, Status,
Logs, Settings, tray and notifications, and Connect in the dark palette).

Status: **phases 1–4 built** — the server as a start/stop-able `VdtServer`; the `:desktop` module
with window, tray, single instance, the Connect and Logs pages, `:ui-core`, and the release images
switched to it; `settings.yml` with the Settings page and Apply/restart; the Status page with the
diagnostics and the bug report. Phase 2 has been seen on Hyprland; phases 3 and 4 are unit-tested but
not yet looked at in a running window — see "Not yet seen".

## Decided with the user

- **Compose for Desktop, in-process.** A new `:desktop` module (JVM) runs the server inside its own
  JVM — one process, one jpackage image, one tray icon — and reads the server's state flows directly.
- **`:server` stays a headless program** with its own `main`, for `:server:run`, the portable
  `distZip` and anyone without a display. The desktop launcher also falls back to it when
  `GraphicsEnvironment.isHeadless()`.
- **The portable `distZip` stays headless and cross-platform.** Only the bundled-JRE downloads become
  the desktop app. A macOS app may come later; it is not part of this plan.
- **Settings live in `settings.yml`** (YAML, by the user's preference) in `Config.dataDir()`, read
  with kaml through kotlinx.serialization. Precedence: environment variable > `settings.yml` > the
  current probe/default, so every documented `VDT_*` variable keeps working. A field an env var sets
  shows locked in the window, naming the variable.
- **English and German from the start**, like the dashboard.
- **Update check moves to the desktop.** `ServerMessage.Update`, `UpdateCheck` in the protocol, the
  app's `UPDATE_AVAILABLE` alert rule and its strings go. App and server always ship together, so no
  version pairing breaks. The headless console keeps its log line.
- **The web app's `DiagnosticsPanel` stays**, although the desktop Status page shows the same
  cadence data: it is what is at hand when debugging from the tablet.
- **No autostart** ("start with Windows") — not now, and not as a `FUTURE.md` entry either.
- **`VdtColors` moves into a `:ui-core` module** (jvm + wasmJs) so both UIs share one palette and
  the design rules (`VDTerminal/README.md` → "Design rules") hold in the window too.

## Phases

1. **`VdtServer` refactor** — `main()` becomes a class with `start()` / `stop()` built from an
   immutable `ServerSettings`; the headless `main` is a few lines around it. `stop()` releases both
   ports, the watchers and the update check, so a second server can start on the same ports at once —
   which is what "Apply and restart server" will be. Behaviour unchanged. *Built.*
2. **`:desktop` skeleton** — window with the navigation rail, the tray (Show window / Open dashboard /
   Copy tablet address / Get update / Quit), close-hides-to-tray with a first-time notification,
   single instance (file lock in `dataDir` + loopback signal that brings the running window forward),
   the Connect page (addresses, QR from `qrcodegen`, Copy / Open), the Logs page (in-memory logback
   appender plus a rolling file in `dataDir/logs/`). jpackage moves to `:desktop`: main class
   switched, `--win-console` dropped, `--icon` added. `:ui-core` extracted.
3. **Settings** — `settings.yml`, the Settings page (game-folder picker validated live, with the
   probed candidates; ports; language; start minimised; update check; log level applied at runtime
   through logback's `LoggerContext`), and Apply = stop the running `VdtServer`, start a new one.
4. **Status and diagnostics** — game folder / mod / command file checks, the channel table, the
   connected dashboards with their wake-lock reports (today only a log line), "Copy diagnostics" and
   "Save bug report" (a zip of version, OS/JRE, resolved paths and probe results, channel stats,
   sessions and recent log lines). *Built:* the server keeps its dashboards as `DashboardSessions`
   (a wake-lock report is joined to them by address — it arrives over plain HTTP, not the socket) and
   publishes every channel's declared format version; the page judges a channel *Live* within three of
   its own intervals (5 s at least), else *Quiet* — not "stalled", since most channels write only on
   change. The diagnostics text is English whatever the window's language, with the home folder
   written `~`; the bug report zips it with `settings.yml` and the two newest log files.
5. **Update check moved, docs** — banner and tray notification in the desktop, the web side removed
   (see above). `docs/setup.en.md` / `setup.de.md`: the `start.bat` + `VDT_GAME_DIR` recipe becomes
   the folder picker, `VDT_UPDATE_CHECK` a checkbox, and the update notice moves from the Logs page to
   the banner. New screenshots for the site. (The console → window passages, the tray and the log
   file went in with phase 2, so that main stays releasable.)

## Pull requests

One per phase, stacked: `vdtelemetry-225-server-refactor` (phase 1 plus the server's addresses),
`vdtelemetry-225-desktop-app` (phase 2, with the setup guides it needs), `vdtelemetry-225-settings`
(phase 3), then one branch each for phases 4 and 5 on top.

## Open points to settle while building

- **The tray is Nucleus (`nucleus.tray`), decided after phase 2's first try on Hyprland.** AWT's tray
  speaks only XEmbed, which no Wayland compositor's bar offers, so the icon never appeared, and the
  no-tray fallback (minimise) did nothing on a tiling compositor. Nucleus registers a
  StatusNotifierItem with a DBusMenu, falls back to XEmbed, and covers macOS for later; it needs
  libsystemd on Linux and tracks Compose's version. Stellwerk's pure dbus-java StatusNotifierItem was
  the alternative (proven on Hyprland, but no menu and no macOS). Closing now asks once per run —
  keep running or quit — and says how to get the window back: from the tray, or, where
  `Platform.trayAvailable()` finds none (stock GNOME without AppIndicator), by starting VDTerminal
  again. The setup guide should mention the GNOME case.
- **A restart forgets the server's own derived state** — the coverage trail and the course progress
  live in the `VdtServer` instance. Acceptable for a settings change; say so on the Apply button if it
  turns out to surprise anyone.
- **Image size.** Compose adds about 38 MB to the bundled-JRE downloads (the Linux archive is
  119 MB), after the build keeps only its own platform's skiko and copies 13 icons instead of
  shipping Material Icons Extended. Netty's QUIC natives for four platforms (~10 MB) predate this.
- **The close question** (phase 3): asked once per run unless answered with "Remember my choice",
  which writes `window.onClose` to `settings.yml`; the Settings page can set it back to Ask.
- **No tray notifications.** Nucleus' tray has none (AWT's had `displayMessage`); phase 5's "update
  available" needs Nucleus' notification modules or stays in the window.
- **The setup guides' game-folder recipe** moved to the Settings page in phase 3 rather than 5, with
  the feature; `VDT_GAME_DIR` is mentioned as the alternative that wins.

## Not yet seen (phase 4)

- The Status page with a game running: the three cards, the channel table going Live/Quiet as the mod
  writes, a format mismatch (an older mod), the dashboards table with a tablet on the secure and on
  the plain address (Held / Video playing), and a refused wake lock showing the browser's error.
- Copy diagnostics, and Save bug report through FileKit's save dialog (the XDG portal on Linux) — the
  zip opens, and the dialog adds `.zip` or the page does.

## Not yet seen (phase 3)

- The Settings page: the folder field's status line as you type, Browse… (FileKit: the XDG portal's
  chooser on Linux, native on Windows; Swing's `JFileChooser` stayed invisible on Hyprland while
  holding the keyboard, and logged nothing), the candidate list, ports and the secure-port switch, a locked
  field (start with e.g. `VDT_PORT` set), Discard, and the Apply button saying when it restarts.
- Apply: the server restarts (the rail's status card goes Starting → Running), dashboards reconnect;
  language switches at once; log detail changes the Logs page's output without a restart.
- "Start in the tray" on the next start; "Remember my choice" in the close dialog, and setting it back.
- A hand-edited or broken `settings.yml` (set aside as `.broken`).

## Not yet seen (phase 2)

**Seen on CachyOS / Hyprland (2026-12-16):** the window, the pages, the Nucleus tray icon and its
menu, and the close question with Keep running hiding the window — all as intended. (The first try
with AWT's tray showed no icon there, which led to Nucleus.) Still to check elsewhere — Windows, KDE,
and GNOME with and without AppIndicator:

- The window: rail, Connect page (addresses, QR code scans on a tablet, Copy says "Copied", Open
  starts the browser), Logs page (follow, filter, copy, open folder), light and dark palette.
- The tray: the icon shows, its menu entries work, a click shows the window. The first close asks;
  "Keep running" hides the window, "Quit" stops. Without a tray the question says so, and starting
  VDTerminal again brings the window back.
- A second start brings the running window forward and exits.
- A taken port: the Connect page shows the failure, and the log says why.
- The packaged image on Windows (`--icon`, no console window, `.ico` sizes in the title bar, the
  taskbar and the tray).
