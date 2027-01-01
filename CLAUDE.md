# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this repo is

A telemetry pipeline for **Farming Simulator 25**, in two independent parts joined only by a JSON file:

1. **`vdTelemetry/`** — the in-game mod (Lua). Reads live game state and writes it to `vdTelemetry.json` in the mod's own settings folder (`modSettings/FS25_vdTelemetry/telemetry/`), plus a sibling **export channel** file per subject (map, productions, contracts, finance, …), each on its own cadence. It also reads a command channel back (`commands/commands.xml`).
2. **`VDTerminal/`** — a standalone Kotlin Multiplatform app that watches those files and renders a live web dashboard.

The contract between the two is the shared Kotlin model (**`VDTerminal/shared/.../model/`**, one file per subject) plus the **`examples/json/`** fixtures. Changing the data shape means changing the Lua collectors/model and the Kotlin model together, and refreshing the fixtures. (The project previously used XML + an XSD; that has been fully migrated to JSON.)

## Planned and deferred work

**`FUTURE.md`** collects everything planned, deferred or still open across the whole repo — the
follow-ups the finished plans left behind and the in-game checks nobody has run. Read it before
proposing work that looks new; it may already be there, with the reason it was left. An *accepted*
limitation is a decision rather than future work, so it lives as a comment on the feature it belongs
to, not in `FUTURE.md`.

Feature plans live at the repo root as `<topic>-plan.md` while their feature is in progress, and are
**deleted once the feature is built** — the reasoning moves into the code, which is where it gets
read, and whatever the plan left undone moves to `FUTURE.md`. `isobus-plan.md` (issue #58) and
`streamdeck-plan.md` are live.

## Changelog

A change a player can notice adds a line under `[Unreleased]` in **`CHANGELOG.md`**, in the same branch: plain
English, what it means for the player, one unwrapped line. Refactors, tests, CI and docs don't. The release workflow
publishes the tag's section as the GitHub release text and fails without one; see `README.md` → "Changelog".

Nothing is committed to `main` directly, release preparation included: work on a branch and merge a pull request.

## Commit messages

Follow the commit-subject convention documented in `README.md` ("Commit messages"): `<issue> <modifier> <[area]> <subject>`, where the modifier is a gitmoji (a `commit-msg` hook rewrites the one-letter shorthands like `+`, `!`, `r`, `c` to their emoji).

## Formatting

Both subsystems are formatter-gated in CI (`.github/workflows/ci.yml`) — format before committing, or the build fails:

- **Kotlin (`VDTerminal/`)** → **Spotless** (ktlint). Run `./gradlew spotlessApply` from `VDTerminal/` (`spotlessCheck` is the CI gate). See `VDTerminal/README.md` → "Formatting".
- **Lua (`vdTelemetry/`)** → **StyLua** (config `vdTelemetry/stylua.toml`). Run `stylua .` from `vdTelemetry/` (`stylua --check .` is the CI gate). See `vdTelemetry/Readme.md`.

## Design rules (the app)

Four standing constraints on every panel, widget and mark — full version, with the worked answers, in `VDTerminal/README.md` → "Design rules":

- **Hue never carries a state on its own.** Two states must differ in brightness, shape or a word; colour may reinforce, never decide. (The user is colour blind and could not read the cluster's amber-armed against its green-engaged.)
- **A mark that carries meaning is an `Icon`, not a character.** The wasm build has no font fallback, so `▲ ▼ ✕ →` render as tofu; inside a sentence, host the `Icon` in an `InlineTextContent` so the line still ellipsizes as one `Text`.
- **A colour is a role, never a hex.** There is a light and a dark palette; ask `VdtColors` for a role. A raised surface is `Surface`, ink on a coloured fill is `OnFill` (never white — the dark palette's fills are light), and literal `White`/`Black` are only for the black shell and marks over the map or machine art.
- **A machine drawn from the side faces left.** One driving direction, right to left, across art, glyphs and the rig diagram alike — a Material icon with a nose on it is mirrored when it is part of a side view. (Views with no driving direction — the section strip, the heading-up map, the top-down steering glyphs — are exempt.)

## The mod (`vdTelemetry/`)

Plain Lua, no build system — the deliverable is `FS25_vdTelemetry.zip` (a zip of the folder's runtime files: the `.lua` files, `modDesc.xml`, `icon_vdTelemetry.dds`, `LICENSE`; `*.zip` is git-ignored). Packed with [FSTools](https://github.com/VertexDezign/FSTools) (`fs pack`), locally and in the release workflow alike: **`.fsignore` is the single definition of what does not ship**, and `fstools.toml` rewrites author/title into the packed `modDesc.xml`. The version is rewritten there too, but from `fs pack --mod-version`, which the release workflow derives from the git tag: the tag is the only place a version is authored, and `modDesc.xml`/`build.gradle.kts` both hold placeholders that a release never touches.

- `VDTelemetry.lua` — the mod entry point and main loop. It `source()`s the files listed in its `sourceFiles` table (order matters: dependencies first), then on a timer builds a model and writes `modSettings/<modName>/telemetry/vdTelemetry.json`; reads config from `vdTelemetrySettings.xml` at the root of that same `modSettings/<modName>/` folder (settings use the engine's XML API — unrelated to the telemetry output). Everything lives under `modSettings/<modName>/` because the engine only permits `deleteFile()` there (disabling export deletes the json). Export enabled, write interval and the performance profile are also editable in-game (General Settings) via `src/gui/SettingsFrame.lua`; per-channel enable/interval is XML-only.
- The exporter is a **collect → model → serialize** pipeline. `src/collect/` holds the collectors (`EnvironmentExporter`, `VehicleExporter`, `vehicle/` for motor/lights/steering/support, `aspects/` for collectors valid on any vehicle *or* implement, and one `*Exporter.lua` per non-vehicle channel — map, ground layers, GPS course, productions, storage, husbandry, fleet, contracts, finance, field info, prices); `src/export/ExportChannels.lua` is the registry every channel self-registers into (cadence, enable toggle, performance profile, farm scope); `src/command/` is the write side, one control per command type; `src/integrations/` holds optional third-party mod hooks (e.g. Enhanced Vehicle) run via a stage registry — for mods that may or may not be installed; **FS25_additionalInputs is a hard requirement, so its data is treated as core in `collect/`, not an integration**. `src/model/` holds annotation-only `---@class` shape defs; `src/utils/Json.lua` is the pure-Lua encoder. **All runtime modules live under a single `VDT.*` namespace table** to avoid clobbering FS25's bare-global specialization classes (`Lights`, `FillUnit`, …).
- `GrisuDebug.lua` — logging helper (`VDTelemetry.debugger`), levels configurable via the settings XML.
- `src/mapper/ValueMapper.lua` — value normalization (enums, unit conversions like m/s→km/h, percentages). Collectors run it through `tonumber()` where the JSON field is numeric.
- `fsTypes/` — EmmyLua/LuaLS **type stubs only** (`Vehicle`, `XMLFile`) for IDE type-checking against the FS25 engine API. Not sourced at runtime, not shipped.

Runtime dependency: **FS25_additionalInputs** (declared in `modDesc.xml`) — action-event/input handling lives there. `examples/json/` holds sample outputs — the vehicle captures at its root and under `telemetry/`, and one folder per channel — that double as VDTerminal parser fixtures. They are **real game captures, never hand-authored** (see FUTURE.md → "Captures wanted as fixtures").

When editing the JSON output, keep `VDTelemetry.VERSION` (in `VDTelemetry.lua`), the Lua model, and the Kotlin model in sync. Each secondary channel carries its **own** version, independent of `VDTelemetry.VERSION`. A bumped version is also bumped in `ModFormat.expected` (`VDTerminal/shared`), which the terminal checks to tell players whether the mod or the terminal needs updating; `ModFormatTest` fails until the two agree.

## VDTerminal (Kotlin Multiplatform)

Gradle (Kotlin DSL, version catalog in `gradle/libs.versions.toml`, wrapper). Six modules — see `VDTerminal/README.md` for the full dev/prod story:

- **`shared`** (`jvm` + `wasmJs` + `js`) — the single source of truth for the data layer: `model/` (the typed VDT model, `@Serializable`, one file per subject — `VdtData.kt` is the telemetry root, `Vehicle.kt` the bulk of it), `Protocol.kt` (`ServerMessage` WebSocket wire types, kotlinx.serialization), `VdtParser.kt` (one lenient `parseX` per channel), `control/` (the switches a dashboard button or a Stream Deck key can be: state, word, command). Server, app and the Stream Deck plugin depend on it.
- **`server`** (Kotlin/JVM, Ktor + Netty) — watches the mod's `telemetry/` folder (every channel file, not just the telemetry one), parses via `shared`, broadcasts model updates over a WebSocket, writes the app's commands back out as `commands/commands.xml` (`CommandWriter.kt`), decodes the map DDS image to PNG (`Dds.kt` / `ImagePipeline.kt` / `AssetResolver.kt`), accumulates the coverage ground layer it derives itself, and serves the built wasm app.
- **`app`** (Compose Multiplatform, `wasmJs`) — the dashboard UI: `apps/` (the launchable features, registered in `AppRegistry`), `pages/` + `widgets/` (the arrangeable tiles), `panels/`, `components/`, `alerts/`, and `TelemetryRepository.kt` consuming the WebSocket.
- **`desktop`** (Compose for Desktop, JVM) — what players download (issue #225): the `server` running in-process (`VdtServer`, built from `ServerSettings`), a window with the connection details, QR code, status and diagnostics, settings and log, and a tray icon that keeps it running with the window closed. One instance per user (`SingleInstance`); headless, it runs as the plain server.
- **`ui-core`** (`jvm` + `wasmJs`) — what `app` and `desktop` share: the palette, `VdtColors`/`VdtPalette`, still in package `net.vertexdezign.vdt.app.theme`.
- **`streamdeck`** (Kotlin/JS on Node 22+) — the Stream Deck plugin for OpenDeck and Elgato's software: a WebSocket client of the server like `app`, drawing its keys as SVG. `:streamdeck:packagePlugin` packs it. In no release yet; see `streamdeck-plan.md`.

Data flow: `vdTelemetry.json` → server file-watch → `VdtParser.parseJson` (shared) → `ServerMessage.Telemetry` JSON over WebSocket → app `TelemetryRepository` → Compose panels. Every other channel takes the same path with its own `parseX` and its own `ServerMessage` variant. Commands go the other way: app → WebSocket → server `CommandWriter` → `commands/commands.xml` → the mod's poll.

### Commands

Run from `VDTerminal/`.

```bash
./gradlew :server:run                              # telemetry server on :3001
./gradlew :app:wasmJsBrowserDevelopmentRun         # web dev server on :8080 (proxies /ws,/api -> :3001)
./gradlew :shared:jvmTest                           # JSON decode/round-trip + model assertions over examples/json/*
./gradlew :server:test                              # DDS decoder + ground-layer PNG golden tests
./gradlew :app:wasmJsBrowserTest                    # app-side unit tests (headless Chrome)
./gradlew check                                     # everything CI runs, spotlessCheck included
./gradlew :server:installDist                       # production build: embeds prod wasm bundle, one process serves all on :3001
./gradlew :desktop:run                              # the desktop app (window + tray), running the server in-process on :3001
./gradlew :desktop:packageRelease                   # release build: jpackage image of the desktop app + bundled JRE, for the OS you're on
```

`packageRelease` is what `.github/workflows/release.yml` runs on a Windows and a Linux runner when a `v*` tag is
pushed; it also builds the mod zip and publishes both as a GitHub prerelease. jpackage cannot cross-compile, which is
why the workflow is a matrix. User-facing setup instructions live in `docs/setup.en.md` and `docs/setup.de.md` — they
ship inside the release archive and are rendered on the project page as `/setup/` and `/de/setup/`, so keep the two
languages in step, and keep them plain Markdown without front matter.

Run a single test class: `./gradlew :shared:jvmTest --tests "net.vertexdezign.vdt.VdtModelTest"`.

Config is `settings.yml` in the data folder (written by the desktop app's Settings page, read by the headless server too) under env vars, which win: `ServerSettings.resolve` is env → file → default. The env vars: `VDT_PORT` (3001), `VDT_HTTPS_PORT` (3443, a self-signed HTTPS listener so a LAN tablet gets the Screen Wake Lock API; `0` = off), `VDT_DATA_DIR` (where its certificate is kept), `VDT_GAME_DIR`, `VDT_FILE` (the telemetry file, default `<gameDir>/modSettings/FS25_vdTelemetry/telemetry/vdTelemetry.json`; its folder is where the other channel files are read from), `VDT_COMMAND_FILE` (derived from `VDT_FILE` by stepping out of its `telemetry/` folder; off that layout it lands beside `VDT_FILE` with a warning, since the mod polls only its own folder), `VDT_DEBOUNCE_MS` (file-watch debounce, default 40), `VDT_UPDATE_CHECK` (`off` stops the daily GitHub release check). Requires JDK 25+.

The DDS golden fixtures in `server/src/test/resources/dds/` are reference outputs originally generated from the Go `bcn` library — treat them as golden data, don't hand-edit.

## The project page (`site/`)

A Hugo site (English at `/`, German at `/de/`), deployed to GitHub Pages by `.github/workflows/pages.yml`. Text is in `content/_index.<lang>.md`, the lists (features, apps, supported mods) in `data/*.yaml` with both languages side by side; screenshots are mounted from `screenshots/`, never copied. The setup guide pages are made from `docs/setup.<lang>.md` by `content/_content.gotmpl`. `site/hugo.toml` documents the layout; preview with `hugo server -s site`.
