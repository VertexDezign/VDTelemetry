# Desktop app — a window and a tray icon around the server (issue #225)

Plan for turning VDTerminal from a console window into a small desktop app: easy configuration, the
connection details, the log and the debugging aids in one window, the update check moved over from
the web app, and the window hiding to the system tray while the server keeps running.

Visual design: the canvas at <https://claude.ai/artifact/KRyseTUkGAAFDBYTEr2riW> (Connect, Status,
Logs, Settings, tray and notifications, and Connect in the dark palette).

Status: **phase 1 built** (the server as a start/stop-able `VdtServer`).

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
   sessions and recent log lines).
5. **Update check moved, docs** — banner and tray notification in the desktop, the web side removed
   (see above). `docs/setup.en.md` / `setup.de.md` rewritten: every "console window" passage, the
   `start.bat` + `VDT_GAME_DIR` recipe becomes the folder picker, `VDT_UPDATE_CHECK` a checkbox, and
   the stale "The dashboard is in English only" goes. New screenshots for the site.

## Open points to settle while building

- **Linux tray.** AWT `SystemTray` is unsupported on stock GNOME without the AppIndicator extension.
  When `SystemTray.isSupported()` is false, closing minimises instead of hiding and the window says
  why once; the setup guide mentions it. KDE and Windows work as they are.
- **A restart forgets the server's own derived state** — the coverage trail and the course progress
  live in the `VdtServer` instance. Acceptable for a settings change; say so on the Apply button if it
  turns out to surprise anyone.
- **Image size.** skiko adds roughly 30–40 MB to the bundled-JRE downloads.
