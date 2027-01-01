# Changelog

What changed for players, newest first. The mod and the terminal share one version, so one entry covers both.

<!--
How this file is used (README.md, "Changelog"):
- A change a player can notice adds a line under "Unreleased", in the same pull request.
- To release, rename "Unreleased" to "[<version>] - <date>", add a fresh empty one above it, merge that through a pull request, then tag the merge commit.
- The release workflow puts the tag's section at the top of the GitHub release and fails if it is missing or empty.
- One line per entry, not wrapped: GitHub shows every line break inside a release's text.
- Groups: Added, Changed, Fixed, Removed.
-->

## [Unreleased]

### Added

- Pages per vehicle: in edit mode, give a page to the vehicle you sit in so it only shows there, and choose which page opens when you get in. Machines of the same model share their pages. (#242)
- Copy a page for the vehicle you sit in, or take over all pages of another vehicle from the launcher. (#242)
- Layout profiles: save a dashboard's pages on the PC under a name, use them on any device, and have changes saved by themselves. (#243)
- VDTerminal has a Profiles page: rename, copy and delete profiles, export and import them to share with friends, and choose which connected device uses which. (#243)
- Realistic Harvesting: harvest strategy, Auto-Trim and Anti-Slug can be switched from the tablet on a tier 4 machine. (#219)
- Realistic Harvesting: the settings show the loss from separation and cleaning, the tailings, the crop's quality class and its best moisture range, and a poor quality class shows on the combine screen. (#219)
- Realistic Harvesting: the Systems page shows moisture, dew and the drying forecast, where the engine power goes, fuel use, slope and wear on a machine of tier 3. (#219)
- Realistic Harvesting: a clogged feeder can be reversed from the tablet. (#219)
- Realistic Harvesting: the mod's factory profiles can be loaded, and your own profiles overwritten, from the tablet. (#219)
- A Stream Deck plugin for OpenDeck and Elgato's software (the latter untested): keys that show the machine's real state and switch it, from lights and engine to fold, unload, cover and pipe, and speed, fuel and fill levels on a key or the Neo's infobar. A key can have your own pictures for on and off. See the setup guide.
- The steering assist can be switched on and off from the navigation panel, the map's guidance strip, the action button and the Stream Deck, once the game has a line to follow.
- The action button can be a left or right indicator.
- The action button can unload, work the cover, pipe, tip side, straw, work mode, auto drop or bale size of the vehicle, the front, rear or selected machine.
- The action button and the Stream Deck can fold, lower or switch on the front and rear machine with one press, and select the next machine.

### Changed

- Realistic Harvesting: the settings have Harvest, Settings, Systems and Profiles pages like the mod's own window, and on a tablet the losses stand beside a card per setting, so the settings no longer scroll. (#219)
- Realistic Harvesting 1.6.6.0 or newer is now required; older versions are no longer read. (#219)
- Realistic Harvesting: each setting shows its factory value and the mod's advice to raise or lower it instead of an ideal range, as the mod's own window now does. (#219)

### Fixed

- A page dragged in the launcher lands where it is dropped, instead of a tile further on. (#242)
- Realistic Harvesting 1.6.6.0: its readouts and settings work again, and moisture, weeds, yield and throughput now need the tier 3 electronics package, as in the game. (#219)

## [0.6.0-beta.1] - 2026-12-28

### Added

- VDTerminal is now a desktop app: a window with the address and QR code for your tablet, the status of game folder, mod and channels, settings and the log. A tray icon keeps it running with the window closed. (#225)
- Settings such as the game folder, ports and language can be changed in that window instead of through environment variables. (#225)
- Realistic Harvesting: engine load, grain loss, moisture and a clogged feeder on the combine screen, and the mod's settings can be changed from the tablet. (#219)
- Realistic Crop Rotation: every field's rotation and diseases, an editable plan per field, and the disease map as map layers.
- Advanced Damage System: hydraulics, fuel readout and fan lamp.

### Changed

- Advanced Damage System support follows version 0.12.2: the lamps light by its new rules, and service hours read as the mod shows them.
- The notice about a newer release now appears in the VDTerminal window. (#225)

### Fixed

- On Windows, the game folder is found when the Documents folder has been moved. (#224)
- Map markers and field numbers no longer disappear before the edge of the map, and texts on the map no longer print over each other. (#214)
- The map hides work areas that cannot work: folded, empty or meant for another material. (#202)

## [0.5.0-beta.1] - 2026-12-08

### Added

- PnH BGA Control: a page per biogas plant with its process readings and setpoints.
- Variable Tire Pressure: the tyre pressure of the tractor and its implements, with a road / field switch. (#193)
- An action button widget that switches one thing on the vehicle and shows its state. (#194)
- A tablet can keep its screen on, over a self-signed HTTPS address.
- The console prints a QR code for the tablet's address.
- The terminal tells you when a newer release is out.

### Fixed

- The dashboard no longer stays a white page in Safari 27.2.

## [0.4.0-beta.1] - 2026-10-15

### Added

- The dashboard is available in German. It follows the game's language, and the number style can be chosen per device. (#132)
- AutoDrive: its HUD on the terminal, and its network on the map. (#97)
- Vehicle Speed Sync: its lamp, and a switch for it. (#145)
- More Vehicle Controls: diff lock, AWD and parking brake lamps.
- A loader screen with the tool's angle and height for front loaders, skid steers and forklifts, and a "set level" per tool. (#169, #174)
- Other players on the map, on foot and in vehicles. (#176)
- Speed limit, odometer, hitch, straps and a drowned machine show in the app.
- A warning when the mod and the terminal come from different releases. (#177)

### Changed

- The map legend lists every value a layer can show and dims the ones not on the map.
- The map shows a raised implement's work area too, dashed.
- Advanced Damage System support follows version 0.10.0.3 and is reduced to the dashboard lamps, readings and service interval.

## [0.3.0-alpha.1] - 2026-09-29

### Added

- A screen for balers and bale wrappers.
- Light and dark mode, and a UI size, both per device.
- A display's layout can be edited on the display itself.
- A tool's work mode can be switched from the terminal.
- The vehicle's brand logo in the header. (#161)

### Changed

- Pages are laid out by splitting tiles instead of on a fixed grid. Existing pages are converted.
- Buttons are easier to hit on a touch screen, and the map's controls sit on the map.
- A course line turns green right behind the machine. (#160)

### Fixed

- Commands given while the connection was down are no longer replayed afterwards.
- A single failing command no longer blocks all the following ones.

## [0.2.2-alpha.1] - 2026-09-19

### Added

- Pumps & Hoses: a biogas plant shows as one building in the Production app.
- More logging around the map image, to find out why it is missing on some maps.

## [0.2.1-alpha.1] - 2026-09-11

### Changed

- The mod's export is off by default.

### Fixed

- The map image is found for zipped maps wherever the game loaded them from.
- The map image is correct on 4x maps and is no longer cropped.

## [0.2.0-alpha.1] - 2026-09-04

### Added

- New apps: Fleet (#84), Calendar with crop calendar and weather (#96), Market with prices and stock (#112, #118), and Fields (#131).
- A machine screen for every rig: pick a machine on the diagram and control it, including pipe, cover and tipping. (#116)
- Screens for mixer wagons (#113) and combines (#141), with CombineXP's readings (#139).
- Selecting a machine on the terminal selects it in the game. (#119)
- Storage lists bunkers, loose bales and pallets. (#117)
- Mulched soil on the soil map. (#135)
- Engine load as a bar in the cluster.

### Changed

- Every machine in the app faces left. (#129)

### Fixed

- A switched-off machine shows a switched-off cluster, with zero rpm and load. (#93, #94)
- The map's legend and field info no longer cover each other. (#95)

## [0.1.0-alpha.1] - 2026-08-16

First public release.
