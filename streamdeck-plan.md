# Stream Deck plugin

Live keys for the machine being driven, on a Stream Deck: a key shows the real state and a press changes it. The idea
came from StarDeck, Star Citizen's plugin. The first target is a Stream Deck Neo under
[OpenDeck](https://github.com/nekename/OpenDeck) on Linux; the plugin format is Elgato's, so Windows and macOS should
follow.

Status: **test version works on the real device** (2027-01-01). The order of the steps is settled. Which keys belong on
a Neo's eight is not, and is best decided by driving with step 1.

## What the test version settled

`VDTerminal/streamdeck` is a beacon key and a speed readout, written in Kotlin/JS on top of `shared`.

- **Kotlin/JS works as an OpenDeck plugin**, as one `plugin.js` with no `node_modules`. It needs Node 22 for the global
  `WebSocket`; OpenDeck itself accepts 20.
- **The infobar can be drawn on.** Its controller is `"Infobar"`, which OpenDeck does not document, and its image is
  248x58.
- **A press is fast enough to need no pending state.** From the press until the game reported the change, six presses
  took 116 to 206 ms, 162 on average. That leaves out OpenDeck drawing the key.

Nothing changed in the mod or the server.

## Limits that shape the design

Read in OpenDeck's 2.14.4 source.

- **A plugin cannot switch profiles.** OpenDeck drops the request unless it comes from its own starter pack. So the keys
  change with the machine (step 3), not the page.
- **The Neo's two touch points only glow** in the average colour of their image. They can trigger something but not show
  a state, since a colour alone never carries one here.
- **Every new image marks the profile as changed**, and OpenDeck writes changed profiles to disk every 30 s. Send an
  image only when it differs, as the test version does, and round what is shown.
- **OpenDeck draws the images in its own window.** Not checked separately: whether keys keep updating while that window
  is hidden.

## Steps

### 1. Switches

The dashboard's action button already has the list this needs: `TileActions` (`app/widgets/TileActions.kt`) says for
each switch what state it is in, which word names it, and which absolute command a press sends, null where the game
would refuse. It covers the engine, Speed Sync, cruise control, AutoDrive, guide lines, tyre pressure, the lights and
hazards, and fold / power / lower for the vehicle, front, rear and selected machine.

- **Move that list to `shared`** and let the dashboard and the plugin both read it. What ties it to the app is
  `ImageVector` and `Strings`; replace them with a glyph enum and the `StateWord` enum, which each side maps to its own
  drawing and wording. `TireRig`, `RigSlot` and `findImplement` move along. The ids are saved in page layouts and must
  not change.
- **One entry per switch in OpenDeck's list.** Fold, power and lower are one entry each, with the machine as a setting;
  the default is the selected machine.
- **Indicators left and right** are not in the list yet. Add them there, so the dashboard gets them too.
- **A press the game ignores must show.** If the state has not followed after about a second, flash the warning mark.
  Folding needs a check first: its state may only change once the machine has finished moving.
- **Glyphs.** `ClusterIcons` are path strings already and can be shared as such. The Material icons need their path data
  copied in.
- **Languages.** English and German, following the game's language as the dashboard does.

### 2. Infobar views

Speed and cruise target, fuel, and the fill level of the selected machine, with a key that steps through them. The chosen
view is saved in the action's settings. The same views work on a normal key, for decks without an infobar.

### 3. Keys that follow the machine

"Machine action 1" to "4": placed once, filled by what the selected machine can do. The ISOBUS panel already decides this
for its chips (`IsoBusPanel.kt`: pipe, cover, unload, tip side, work mode, swath, the baler's bale actions). Move those
decisions to `shared` next to the switches; the chips keep only their drawing.

- **A key must not change its meaning under a finger.** Actions keep a fixed order per kind of machine, a refused action
  stays in place and is dimmed, and a key that has just changed ignores presses for a moment.
- Left empty, a slot is black and does nothing.

### 4. Settings

VDTerminal's address in OpenDeck's settings panel instead of `VDT_URL`. This is also what lets the deck sit on a second
PC. The panel is plain HTML inside the plugin.

### 5. Release

- `packagePlugin` runs in the release workflow and the file joins the release assets, with its version taken from the
  tag like everything else. OpenDeck and Elgato disagree on the format (Elgato wants four numbers), so check both.
- A section in `docs/setup.en.md` and `docs/setup.de.md`, a changelog line, and the project page.
- A clear log line when Node is older than 22.
- Remove the press timing from the log.
- The OpenDeck plugin store comes after that, as a pull request to its registry.

## Open

- **Elgato's own software is untested.** It may reject a manifest that names the `Infobar` controller. OpenDeck merges a
  `manifest.linux.json` over the manifest, which would be the place to keep it apart.
- **Two things the server does not know about yet:** the plugin counts as a connected dashboard, and it is sent every
  channel though it reads only telemetry (AutoDrive's as well, from step 1). Harmless on one PC.
- **Ready-made profiles**, as StarDeck ships them: whether OpenDeck can import one from a plugin is not checked.
