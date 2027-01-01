# Stream Deck plugin

Live keys for the machine being driven, on a Stream Deck: a key shows the real state and a press changes it. The idea
came from StarDeck, Star Citizen's plugin. The first target is a Stream Deck Neo under
[OpenDeck](https://github.com/nekename/OpenDeck) on Linux; the plugin format is Elgato's, so Windows and macOS should
follow.

Status: **steps 1 to 4 are built and work in the game** on the real device (2027-01-01). The order of the steps is
settled. Which keys belong on a Neo's eight is not, and is best decided by driving with step 1.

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

- **A plugin cannot switch profiles.** OpenDeck drops the request unless it comes from its own starter pack. So every
  key keeps its place and its meaning, and goes dark where the machine has no such function.
- **The Neo's two touch points only glow** in the average colour of their image. They can trigger something but not show
  a state, since a colour alone never carries one here.
- **Every new image marks the profile as changed**, and OpenDeck writes changed profiles to disk every 30 s. Send an
  image only when it differs, as the test version does, and round what is shown.
- **OpenDeck draws the images in its own window**, but keys keep updating while that window is hidden.

## Steps

### 1. Switches (built)

The dashboard's action button and the plugin read one list, `Switches` in `shared`: what state a switch is in, which
word names it, and which absolute command a press sends. Each side has its own words and drawing for it. Left and right
indicators were added to it, so the dashboard has them too.

- Every switch is an entry of its own in OpenDeck's list. Fold, power and lower are one entry each, with the machine as
  a setting; the default is the selected one.
- A press that cannot be sent, or that the game has not followed after 2 s, flashes the warning mark. Folding is left
  out of the second: a machine that folds through a middle position can report the change late.
- The manifest and the icons are written from the same list while the plugin is packed.

### 2. Display views (built)

"Display" goes on the infobar or on a key and shows speed and cruise control, fuel, or a fill level of the selected
machine: one view for each thing it holds. "Next view" steps every display not fixed to a view in its settings; on a
key, pressing the display steps it too. The view reached is saved with the display.

### 3. Machine functions (built)

One key per function: unload, cover, pipe, tip side, straw, work mode, auto drop and bale size. They join the same
`Switches` list, so the dashboard's action button offers them too, and take the machine as a setting like fold.

- **A key keeps its meaning whatever is hitched.** Slots filled by what the selected machine can do were the first idea
  and were turned down: the same function would sit on a different key for every machine. A key for something the
  machine lacks is dark and reads "--".
- **Unload is shared.** It drops the bale on a baler or wrapper, the wrapped one first, and unloads everything else. It
  does what the game's own key would at that moment, including closing the tailgate.
- Tip side, straw, work mode and bale size are a choice rather than on or off: bright ink on black, and a press takes
  the next one. Where the glyph does not say what a key is for, the function is written under it.
- The stepping rules are shared with the ISOBUS panel's chips (`MachineSwitches.kt`).

### 4. VDTerminal's address (built)

Every key's settings page ends with the address, saved once for the whole plugin. It takes what VDTerminal's Connect page
shows, or just a name; empty means this PC on port 3001. This is what lets the deck sit on a second PC. It replaces
`VDT_URL`, which only a developer could set.

- **VDTerminal's own https address does not work**: Node refuses its self-made certificate. The page asks for the http one.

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
  channel though it reads only telemetry and AutoDrive. Harmless on one PC.
- **Ready-made profiles**, as StarDeck ships them: whether OpenDeck can import one from a plugin is not checked.
