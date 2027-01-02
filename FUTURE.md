# Future work

Everything planned, deferred or still open, in one place. Collected 2026-08-06 from the plan documents as they were
retired.

**What this file is.** A plan describes one feature and is deleted once that feature is built — the reasoning moves into
the code as it is written, which is where it is actually read. What a plan cannot hand to the code is the work it
*didn't* do: the deferred item, the open call, the check nobody ran. That is what lands here. Each entry says what the
work is and why it was left, not how to do it.

**What this file is not.** Standing rules and accepted limitations are *decisions*, not future work, and nobody reads a
backlog before writing a panel. So the two design rules — hue never carries a state on its own, and a mark that carries
meaning is an `Icon` rather than a character — live in `VDTerminal/README.md` → "Design rules" (summarised in
`CLAUDE.md`), and a limitation that belongs to one feature lives as a comment on that feature. The "Accepted
limitations" section that used to close this file was dissolved into those two homes on 2026-08-15.

Pruned 2026-08-13, 2026-08-15 and 2026-08-23: entries describing work that is now finished were removed, and the
"validated in-game" narratives compressed to a line. The 2026-08-15 pass went further and dropped the *design records*
of shipped features — why the invoice totals are computed the way they are, how the ELS detector works, what the
change-detection
hook funnels through. Every one of those was checked against the file it documents before it went: they live in the
module headers now, which is where the next reader is. What stays is what the work did **not** do. Nothing was lost that
the code does not already carry — `git log -p FUTURE.md` has the long form if a decision needs its original reasoning.

Retired plans, if the full reasoning is wanted (`git show <sha>:<file>`):

| plan                   | last content at                                    | covered                                         |
|------------------------|----------------------------------------------------|-------------------------------------------------|
| `gps-course-plan.md`   | `8e4cda3` (2026-08-02, the commit that removed it) | issue #43 — GPS course, section view, coverage  |
| `farm-page-plan.md`    | `3caa3e2` (2026-07-12)                             | the farm page, TaskList + CropRotation channels |
| `vehicle-data-plan.md` | `afe2585` (2026-07-25)                             | the vehicle export gaps, §1–§4                  |
| `map-layers-plan.md`   | `df511b3` (2026-07-25)                             | ground-layer overlays, per-plane split          |
| `mission-plan.md`      | `91e9fca` (2026-08-06)                             | issue #17 — contracts                           |
| `split-layout-plan.md` | `9798758` (2026-09-26)                             | pages as split trees instead of a cell grid     |
| `baler-plan.md`        | `b925d2a` (2026-09-29)                             | the baler and bale-wrapper ISOBUS screen        |
| `bga-control-plan.md`  | `bf8a8b7` (2026-11-07)                             | PnH BGA Control — the biogas plant page         |
| `desktop-plan.md`      | the parent of its removal (2026-12-19)¹            | issue #225 — the desktop app around the server  |
| `streamdeck-plan.md`   | `3e78937` (2027-01-01)                             | the Stream Deck plugin                          |

¹ The stacked pull requests of #225 were rebased while in review, so no hash is given:
`git log --diff-filter=D -- desktop-plan.md` finds the commit that removed it.

Still live: **`isobus-plan.md`** (issue #58). Its mod side is built; its app side is not, so the plan stays as the
working spec. It is indexed below rather than duplicated.

---

## The vehicle page never caught up with the export

The four rounds of `vehicle-data-plan.md` deliberately stopped at the data layer, on the rule *export first, UI later*,
and left every rendering decision to a redesign that was coming. The redesign happened — display modes, the pillar
cluster, pages, widget instances — **and did not consume that inbox.** Most of it was still undrawn as late as
2026-08-15.

**#116 consumed the bulk of it** (2026-08-23) and **#119 the rest of it bar the work aspects** — the rig diagram,
`selection` in all three of its parts, `pipe`, `cover`, `discharge`, `tipping` and the machine's own fill units are all
drawn on the ISOBUS screen, and pipe / cover / tip side / discharge / selection / control group became controls as well.
What those two left is under their own headings below. What is still untouched from this inbox:

- **The stepped fill bar.** `fillUnit.display == STEP` marks consumables, where capacity is a slot count: the game draws
  one segment per slot with the part-used roll's fraction inside the next one, and labels it `"2 / 2"` (a `ceil`, not a
  percentage). `components/FillUnitsDisplay.kt` carries the note and renders a continuous bar. The base game does use
  it: every baler capture's net, twine and film are `STEP`. The baler screen counts rolls the game's way (`rollsLabel`),
  so what is left is the generic bar on the vehicle page.

- **A drowned machine has not been seen drawn against a game**: a chip on the ISOBUS strip and on a rig slot, and a
  flag in the fleet list. The other four of export v27's cab reads are seen (2026-12-29): the speed limit, the
  odometer, the hitch and the straps. Two calls left open on purpose: **no alert for open straps** — the
  game cannot see an unstrapped load (see `TensionBelts`), so every empty flatbed would raise it. And **the straps chip
  is read-only**: the game's own key fastens every strap from the cab (`TOGGLE_TENSION_BELTS`, which steps through them
  one per frame in `TensionBelts:onUpdate`), so a strap command is a fair control to add — it just needs the mod side
  first.

### Two open calls on the mod side

- **`showOnHud` vs `showOnInfoHud`.** `aspects/FillUnit.lua` filters on `showOnInfoHud`, which is the *info-box* flag;
  the *fill-bar* flag a dashboard is mirroring is `showOnHud`. They are independent XML attributes, so today we drop
  units the game draws a bar for and show units it doesn't. Not taken, deliberately: the existing skip was added for a
  real symptom — a forage/carrot harvester's pass-through output showing up — and if those units carry
  `showOnHud="true"` the switch brings them straight back. It buys nothing observable today, so it waits on the in-game
  check below. If it is ever taken, keep our tolerance for zero-capacity units (mods that ship `capacity = 0`); that
  divergence from the game's `0 < capacity` gate is on purpose.
- **`Consumable` as a first-class block.** The fill unit already reports the right *level*. A dedicated block off
  `spec_consumable.types[]` would add which variation is loaded, `showWarning`,
  `allowRefillDialog` and the storage/consuming split — which is what a *"you're on your last roll"*
  alert needs, and nothing else. Do it only if that alert is wanted.

---

## Page layouts as split trees

Built 2026-09-26 on branch `new-layout` and driven on the tablet in both orientations and on the pillar
phone; what it left open:

- **Finer snapping along a wide screen's long side.** Driven on the iPad and on the pillar phone (2026-09-26): 24dp and
  twelfths are good enough for now. Twelfths of the tablet's long side are
  ~100dp apart, so eventually one more stop there (a finer division along the wider axis) would make
  sense. Dividers also stop where a neighbour just fits its floor — added for the pillar's service
  tile, which sat between two twelfths — so that stop is only as good as the floor behind it.
- **Widget floors are a mechanical conversion.** Each dp floor is what the old cell-span floor came to
  on the portrait grid's 56dp cell. Only the service tile has been corrected (56 → 80dp, driven on the
  pillar phone); the rest are unreviewed, and the map and the rig slot are the likely outliers.
- **No dock-on-edge drop.** Dragging a tile onto a leaf's *edge* to split that leaf and drop it beside
  it was deliberately left out of round 1: swap, split and close already reach every arrangement, and
  a second drag gesture with edge zones is the kind of thing that misfires on a tablet in a moving cab.
- **Edit mode on the smallest tiles.** Below ~60dp the four corner controls cover most of a tile,
  leaving little to grab for a drag. Not reported yet, only expected.

## The universal machine screen (#116)

Built 2026-08-23 and signed off in singleplayer and on a multiplayer client against a dedicated server: the rig
diagram, the generic machine detail, and the fold / power / raise / pipe / cover / tip-side / discharge controls, all
of them chips on one strip rather than buttons. The design lives in `panels/RigSchema.kt`,
`components/ImplementControls.kt` and the three controls it added under `vdTelemetry/src/command/`;
`examples/json/nested_trailers.json` was retaken for it and is named in `VdtModelTest`.

What it did not do:

- **One generic silhouette, not the game's ten** — and a front loader is the case that argues hardest against it. Its
  attacher joint reports `x = 0.8`, so its box genuinely overlaps the tractor's by a fifth: that is the game's own
  layout and it is right, because a loader mounts *onto* a tractor rather than being towed by one. The game can draw
  that as-is because its silhouettes are distinct shapes on transparent ground; two identical rectangles crossing read
  as one dented box instead, which is why they now get a ring of the panel's ground drawn around them. That is a
  legibility patch, not the answer.

  The answer, if it is wanted, is the game's own overlays, and it comes in two parts that can be taken separately:

    - **Geometry.** `dataS/vehicleSchemaOverlays.xml` carries `#size` per overlay name (`"26px 26px"` and the like). The
      mod can read it once at load and export width and height per schema name, and the boxes then have the game's
      proportions — a loader is a small box on a big tractor rather than two equal ones. Data, not artwork.
    - **The art itself.** The same file carries `#filename` (an atlas) and `#uvs` per overlay. The server already reads
      art out of the player's own game install and decodes it — `AssetResolver` resolves game-dir-relative paths and has
      a `mods` branch, `Dds.kt` and `ImagePipeline.kt` do the rest — which is exactly how the map image works. Slicing
      that atlas by its UVs is the same trick pointed at a different file, and nothing of Giants' ships. Two wrinkles:
      modded silhouettes — `loadVehicleSchemaOverlays` walks every active mod's `modDesc`, so full coverage means
      walking
      the mods directory too — and facing, since the game's silhouettes face right and our diagram faces left (#129), so
      the slices need mirroring on the way in.

  `schema.name` is already plumbed through to the drawing code and selects nothing, so either part is a lookup table
  rather than a rework. The vocabulary is `VEHICLE`, `HARVESTER`, `TRUCK`, `CAR`, `LOADER`, `IMPLEMENT`, `TRAILER`,
  `COMBINE_HEADER`, `FRONTLOADER`, `MOTORBIKE`; the captures report `VEHICLE`, `IMPLEMENT` and `FRONTLOADER`.
- **`getUseTurnedOnSchema()`** — the game swaps to a *turned-on* variant of the silhouette. We export `isTurnedOn`, so a
  running machine could read differently on the diagram even with one shape. Cheap; nobody has asked for it.
- **`getAdditionalSchemaText()`** — the game prints extra text on a schema node (bale counts and such). Not exported at
  all. Only worth adding if the diagram turns out to want it.
- **The rotated-offset and rotation arms of the layout are unverified.** Every joint in every capture reads `rotation`
  0 and both offsets 0, so those branches are written to the game's algorithm and have never run on real data. They are
  there because leaving them out would silently misplace the first machine that does use them. A front loader was the
  obvious candidate and turned out **not** to be one: `tractor_frontloader.json` mounts its loader over the tractor
  with `joint.x = 0.8` and a `y` of 0, like everything else. Whatever uses the rotated arms, it is not that.
- **Command outcomes still have nowhere to go**, the same as Missions and Finance. Prevention is the whole of the
  reporting: the app greys the tip-side button while the trough is open, and the mod drops what it cannot do. The one
  case that reaches neither is `setDischarging` refused by the ground under the machine — but the engine publishes its
  own verdict on `discharge.reason` and the panel is already showing it, so there is nothing to report that the driver
  is not looking at.
- **One unload control covers the game's two keybinds, and cannot express the rarer one.** The game
  binds `TOGGLE_TIPSTATE` (into an object) and `TOGGLE_TIPSTATE_GROUND` separately; the app has a
  single "Unload" and the mod picks, object first, which is the game's own priority — its
  `updateActionEvents` offers "start tip to ground" only where `getCanToggleDischargeToObject()` is
  false. That covers both ordinary cases: at a silo or a trough the object arm takes it, on open own
  land the ground arm does. What it cannot do is what a driver *can* do by pressing the ground key
  while parked at a trigger: dump on the floor anyway. Niche, and a second chip for it would cost the
  strip more than the case is worth — revisit if anyone misses it.
- **A refused tip gives the driver nothing back.** The unload control now applies the engine's full
  gate before it acts — `getCanDischargeToGround` is only "is this material physically tippable onto
  terrain" and says nothing about whose land it is, so `getCanDischargeToLand` and
  `getCanDischargeAtPosition` had to join it, which is what
  `actionEventToggleDischargeToGround` runs. Before that the trough opened on someone else's field
  and nothing came out. Now nothing happens at all, where the game blinks *"you don't have access to this land"* — and
  we have no way to blink. Preventing it instead would
  mean exporting the land check per tick, which `aspects/Discharge.lua` deliberately avoids along with
  every other positional query. `getCanDischargeToLand` is the cheap one of the three (two
  `localToWorld` and two farmland lookups, where `getCanDischargeAtPosition` runs a density-map line
  test), so it is the candidate if this turns out to matter.
- **A rig with no `schema` is drawn from `position` alone.** `schemaOverlay` is only assigned where a
  machine's XML declares `vehicle.base.schemaOverlay`, and the game gives up on the whole diagram when
  the root has none. We draw one generic box per machine either way, so the fallback places children
  ahead or behind by their `position` — the same fact `RigSlotPanel` works from, and coarser than the
  engine's geometry. Untested against a real machine that omits the element: every capture we hold
  declares one. If a modded vehicle turns up with a rig that draws in a plainly wrong order, this is
  where to look. No committed fixture exercises it any more: `nested_trailers.json`, which used to be
  the version-4-era capture with no schema at all, was retaken at version 19 and carries one on every node.

---

## ISOBUS (#58)

`isobus-plan.md` is still the spec; this is the index. Round 1's four aspects — `sowing`, `spraying`,
`plow`, `tillage` — are built, tested and captured against real machines. The app side now has both
halves of the terminal — the mixer wagon's section (#113) and the frame every machine gets (#116) —
but **none of round 1's four aspects has a section yet**.

- **Round 1's four sections.** Sowing, spraying, plough and tillage, rendered by aspect presence in the
  plan's order, added to `IsoBusPanel`'s stack next to the mixer's — the dispatch list is
  `IsoBusMachine.hasSection`, and each of the four has to be added to it and to the flattening the
  panel does out of `Vehicle` / `Implement`. Half of the refactoring that was to come first is done:
  #116 pulled the fold/power/raise trio out of `RigSlotPanel` into `components/ImplementControls.kt`.
  The **section-shutoff bar and the work-area readout are still in `RigSlotPanel`** and want the same
  treatment before a section reimplements them.
- **The machine art for those four** is 17 generated SVGs on the unmerged `58-isobus-aspects` branch,
  along with `tools/isobus-art/` and `tools/isobus-mockup/`. **Whether Compose Resources decodes SVG at
  runtime in the wasm build was never verified** — only accessor generation was. The mixer's art is a
  PNG and sidesteps it, so the question is still open and blocks that branch, not this one.
- **Round 2 classes**, in rough value order: trailer / forage wagon. The mixer wagon is done (#113), the
  harvesters are done (#141), and so are the balers and bale wrappers (branch `baler-isobus`, export v26).
- **A baler with a `Baler.platform` has never been seen.** The export and the art both handle one (`baler.platform`,
  `DROP_PLATFORM`), written to the engine and covered by the specs, but no base-game baler turned out to have it — the
  square baler's collector, which looked like one, is BaleLoader (below). The first capture of a modded machine with
  it is the first real test of that path.
- **Setting down a baler's bale collector.** A square baler with its collector configured (`balerLoader`,
  captured as `squareBaler_collector.json`) carries `BaleLoader` for the rack: the export counts the bales on
  it (`baler.collector`) but setting the stack down is the game's key only. `BaleLoader` is the same
  2700-line spec bale-collecting trailers use, with its own chain of `EMPTY_*` unload states, so the
  command belongs with a bale-loader trailer screen rather than bolted onto the baler one.
- **Round 2 controls.** Seed index (`setSeedIndex` / `changeSeedIndex` already send `SetSeedIndexEvent`), plough
  rotation (`setRotationMax` / `setRotationCenter`, both take `noEventSend` and own their event), the sprayer's
  doubled-amount toggle. None of them needs an MP event of our own.
- **A derived l/ha rate**, or not at all. `getSprayerUsage` scales by the machine's *speed limit* rather than its actual
  speed — that is how the game holds consumption per hectare constant — so what we export is `nominalUsagePerMin`, a
  rating rather than live draw. Turning it into a per-hectare figure means reasoning about what the engine is actually
  holding constant, checked against
  `processSprayerArea`. Precision Farming already publishes a true rate when it is installed.
- **Known gap:** `SaltSpreader` is a different specialization (WorkArea + TurnOnVehicle, no `Sprayer`), so road-salt
  equipment gets no aspect at all. Winter/road kit rather than a field implement — it needs its own collector if it ever
  matters.
- **Open:** whether the tillage aspect's `limitToField` is worth keeping. `Cultivator` registers no read/write stream,
  so on a client the field is whatever `onLoad` left behind. A call to make once it has been seen on a client.

---

## Missions (#17)

Built and validated in-game. Four things were left.

- **Command outcomes have nowhere to go — deliberately, for now.** The engine answers every action with a state
  (`MissionStartState` has 8 values, five of them ordinary refusals a user should see) and the mod can only log it. The
  call (2026-08-05) was to skip the reply path and revisit if it bites. It is mitigated rather than absent: the app
  greys accept at the farm's contract cap and hides the buttons without the `manageContracts` right, so the two
  likeliest refusals are prevented rather than reported, and the channel's next write is event-driven off
  `MISSION_STATUS_CHANGED` and lands within a tick. If it does bite, the options are a `lastCommand` block on the
  channel (cheap, fits the existing one-way plumbing) or a real mod→app reply channel (bigger — and every other control
  would then use it).
- **Mission vehicles.** Accepting with equipment spawns machines at the shop and `mission.vehicles` is on the object.
  Showing them, and where they are, is the natural round 2.
- **A time-out alert.** A running contract about to expire is an `AlertRule` candidate: `minutesLeft` is already on the
  wire, and `AlertEngine` / `KeyedAlertRule` already exist (`TasksApp` is the precedent).
- **How much detail belongs on a driving screen.** The panel is a menu; the widget is what someone glances at while
  working. The split wants the same review the ISOBUS layout got.
- **Out of scope, explicitly:** contracting (`MANAGE_CONTRACTING`). Working *for* another farm is a separate permission
  and a separate feature.

---

## Finance (#48, under #46)

Built and validated in-game, in singleplayer and on a multiplayer client. The design lives in the module headers of
`src/collect/FinanceExporter.lua` and `src/command/FinanceControl.lua`. Only a handful of month rollovers have been
watched, so the current period's column is still worth half an eye. What was left:

- **The graphs.** The issue's own "Bonus: draw some graphs" was deliberately deferred until there was real data in the
  panel to shape a chart around. The export already feeds it: the mod carries up to twelve periods where the game has
  them (the app shows the in-game five by default), and each column carries its own `total`, so a per-month
  income/expense chart needs no mod change at all.
- **The money log is session-scoped and in memory.** It starts empty on every game launch, and a cap of 100 entries
  drops the oldest. **The cap is settled for now (2026-08-11): 100 is enough in practice**, so neither raising it nor
  making it configurable is worth doing. Persisting the log is the same open question as everything under "VDT-owned
  data" below — it would be *savegame* state, and the FS25 sandbox makes reading anything back an XML problem. Worth
  doing only if the log turns out to be something people look back through.
- **Command outcomes have nowhere to go**, same as Missions. `setLoan`'s two guards are deliberately asymmetric — a
  too-large borrow is **clamped** to the ceiling, an unaffordable repayment is **refused** outright — and either outcome
  only reaches a log line. Mitigated the same way: the app greys the buttons using `canManageLoan` / `loanMax` / the
  balance, so both outcomes are prevented rather than reported, and the channel is event-driven off `ChangeLoanEvent`,
  which should land the result within a tick — that last part is an expectation, not a measurement; it is the open
  in-game check under "In-game checks" below. **The prevention half is confirmed (2026-08-11):** a non-`farmManager`'s
  controls disable with a reason rather than firing a command the server drops.
- **The too-large-borrow clamp in `FinanceControl` cannot be provoked from the app**, so it will never be seen to work:
  the app never asks for more than the ceiling. It still is not dead code — it covers a command built against a *stale*
  `loanMax` — but that race cannot be staged on demand, so don't delete the clamp on the strength of it never firing.
- **The stat-row set is not fixed**: the exporter walks the live `FinanceStats.statNames`, so a mod that appends a
  bucket (one savegame's `dryingCharge`) arrives with its localized title and a correct total for free. Never write a
  test asserting a row count.
- **Only five periods survive a save.** `FarmStats:saveToXMLFile` writes the current bucket plus four, so a long
  uninterrupted session accumulates more than five in memory and a reload drops back to five. Not a bug and not fixable
  from here — the app must simply cope with the column count changing.
- **`loanMax` on a freshly joined client may read `Farm.MIN_LOAN`.** `Farm:setInitialEconomy` calls
  `updateMaxLoan` before any farmland is known, and it is only recomputed on `FARM_PROPERTY_CHANGED`. The in-game screen
  reads the same cached field and has the identical quirk, so we match it rather than walking every placeable ourselves.
  If it bites in practice, say "up to 500,000" rather than recomputing equity.

---

## Enhanced Loan System (#47, under #46)

Built on top of #48 and validated in-game, in singleplayer and from a multiplayer client — including a terminal-created
loan surviving a server restart, which is the proof it reached the server's table rather than only the client's. How the
detector, the permission split and the re-derived bounds work is in `src/integrations/EnhancedLoanSystem.lua` and
`src/command/EnhancedLoanControl.lua`. What was left:

- **The borrowing ceiling is expensive.** `maxLoanAmountForFarm` walks every vehicle calling `getSellPrice()`
  plus every farmland — the same cost that made us read `farm.loanMax` rather than recompute equity for the base loan.
  Cached for 30 s. If that still shows up in a profile, the next step is to recompute it only while the app actually has
  the take-loan controls open.
- **Still open:** paid-off loans accumulate in the export (the mod keeps them forever, and the app only shows a count).
  If a long-running farm ends up with dozens, cap or summarise them mod-side.
- **Not built:** ELS's server settings (interest rate, mortgage ratios, max duration) are read-only here. They are a
  settings screen, not a finance one, and changing them from a terminal is a different feature.

---

## Invoices (#12, under #46)

The last child of #46, on top of #48. Billing between farms via FS25_Invoices, in its own event-driven
`invoices.json` channel (`src/integrations/Invoices.lua`) rendered as a second tab in the Finance app, plus five
commands (`src/command/InvoiceControl.lua`) — the mod's own server is the boundary throughout. Validated in a two-farm
multiplayer session on 2026-08-11 — raising an invoice and paying it, the core round trip. The reasoning (how the totals
and discounts are computed, why the direction inverts, what change detection hooks) is in those two module headers. What
that session did not cover, and what was left:

- **This feature has no singleplayer form.** An invoice needs two different farms and singleplayer has one, so the
  channel correctly exports the settings, the work-type catalogue, no farms and no invoices there. Every check below
  needs a **two-farm multiplayer session**, which is also the only place a fixture can be captured —
  `examples/json/invoices/invoices.json` came from the first one.
- **Not built: the three picker-backed line types.** Vehicle sale, consumable (pallet/bale) sale and product (fillType)
  sale transfer ownership of real objects on payment, which a command cannot assemble — each would need a new pick-list
  export of its own. They are exported with a `needsPicker`
  token and shown in the builder as in-game-only, rather than silently dropped.
- **Not built: writing the mod's settings** (VAT simulation, penalties, reminders). They are
  `serverOnly` and would be one more command, but they are a server-economy screen rather than a finance one — the same
  call as ELS's settings above.
- **Open: how long the list stays usable.** Paid invoices are never deleted by the mod, so a long-running server
  accumulates them. The app sinks them below the live ones and offers a direction filter; if that stops being enough,
  cap or summarise them mod-side (the same shape as ELS's paid-off-loan problem).
- **Command outcomes have nowhere to go**, same as Missions and the loans. `actions` is recomputed on every write and
  the channel writes on every mutation, so the window is one file write — but a proposal the other party validates
  between our write and the player's tap is simply refused by the mod's server, leaving only a log line. Mitigated the
  same way as `setLoan`: the app greys the button from `actions` and the balance, so the outcome is prevented rather
  than reported.
- **The builder's line cap is the mod's, not a usable one.** `ClientMessage.CreateInvoice` rejects more than 100 lines
  because that is where the mod's own server refuses, and the builder disables "Add line" at that point — but a terminal
  form gets unwieldy long before 100. If anyone ever fills one, the answer is a lower soft cap in the app, not a change
  to the contract.
- **Not built: per-line names.** The in-game wizard lets a player rename a line (`customLabel`, and
  `customLabelByField` for field work); the terminal sends the work type's own localized name. A free-text name is one
  more optional attribute on `<line/>` if it turns out to matter — the read side already carries `InvoiceLine.name` and
  displays it.

### In-game checks nobody has run

All of these need a **two-farm multiplayer session**. Creating and paying an invoice is done (2026-08-11); what is left
is everything that round trip does not touch.

- **Both creation paths.** The 2026-08-11 session exercised one of them. `createAndSendInvoice` is called directly on a
  **host** and nothing recomputes the totals, where a **client**'s goes through the mod's server-side sanitising — so
  the untested side of that asymmetry still wants a look, and it is the one place the two could disagree.
- The channel writes on join (the `applySyncData` path through `notifyUI`), and a savegame's existing invoices appear
  without waiting for a change (the first-sight `markDirty`).
- A payment shows up in the finance table under `invoiceExpense` / `invoiceIncome`. Should follow from the mod
  registering those as `FinanceStats` buckets — which is also why nothing of ours should ever account for invoice money
  a second time — but it is one glance at a panel that is already open.
- A proposal raised from the payer side can be validated, and refused, from the issuer side.
- Letting one go overdue (two period rollovers) lands `penalty`, `overdue` and the recomputed
  `totalDue`, and `daysUntilPenalty` counted down honestly on the way there.
- A non-`farmManager` player gets no `actions` at all rather than buttons that fail.
- The localized work-type and unit labels resolve through `customEnv` — no `Missing 'invoice_work_…'`
  strings reach the panel — on a non-English client too.

---

## Map layers

Both remaining items were declined on 2026-07-25. They are kept as the record of what they would cost, not as a queue.

- **Sub-value toggles inside a layer** — hide weeds, keep needs-plowing. The app has the legends but **not** the raster
  cell values; those exist only in the server-rendered PNG. So this is not app-only work. For **crops** and **growth**,
  where each cell holds exactly one value with its own legend colour, it is feasible as a server render-filter
  (`/api/map-layer/{id}?hide=…`, enabled values drawn and the rest transparent) with no data-model change. The
  alternative — raster rows to the app, which draws and filters the bitmap itself — is a big shift away from the
  deliberate "PNG server-side, legends-only over the WebSocket" design.
- **Independent soil toggles need the data de-collapsed first.** `classifySoil` returns *one* value per cell by priority
  (weeds > stones > needs-plow > mulched > needs-lime > fertilized), mirroring the game, so a cell that is both weedy
  and
  needs plowing stores only "weeds" — the plough state underneath was never captured, and hiding weeds cannot reveal it.
  Doing
  it properly means promoting each soil sub-state to its own single-value plane: mod classification, wire model, and
  stacking order in the app. Only if independent soil visibility is actually wanted; if it is picked up, fold it into
  one coherent re-model of the layer set rather than two passes.
- **The per-frame tick.** The per-plane split left VDTelemetry's own tick at 0.5–0.6% of script time — the scheduler
  itself, not any one channel. `0b391c7` trimmed the idle path (skip channels with neither cadence nor tick, bail out of
  `writeDirty` while nothing is queued, throttle the offered-layer recheck to 5 s), and it is worth re-reading the
  profiler after that. The mod has to run *something* every frame, so this entry never goes away entirely.

---

## Channel cadence and profiles

The scheduler, per-channel `enabled`/`intervalMs`, the profile presets and the Kotlin cadence measurement all shipped.
One thing was left, and it is a trap rather than a feature:

- **There is no app→mod config push.** Per-channel config is read from the settings XML **at load only**, and the mod
  rewrites that XML on any in-game change — so an app that edits it live gets clobbered. Wiring per-channel tuning into
  the app needs a push channel of its own, the way the command channel works. Re-checked 2026-08-15: `shared` carries
  the *observed* cadence (the diagnostics feed) and no channel config at all.
- Related, if that is built: a per-channel `intervalOverride` is **ignored unless the profile is
  `custom`**, so an app doing the tuning has to stamp `profile = custom` as it goes.

---

## VDT-owned data

Every write path but one drives a *mod's* own state through its own multiplayer events. The exception is the loader
tool's "set level" (#169): `src/store/LoaderReferences.lua` keeps a per-tool-*model* reference in
`modSettings/<modName>/loaderReferences.xml`, client-local and outside the savegame because it describes the tool's
geometry rather than the farm. It is the precedent, not the template, for what follows: the case below is savegame
state and argues the other way.

### Assigning a CropRotation plan to a field

CropRotation's planner stores plans as a flat list and carries **nothing that ties a plan to a field** — there is no
notion of "field 7 follows the *Heavy Soil* rotation"; you read the plan and apply it by hand. A VDT-owned map of
`fieldId → rotation index` (plus, plausibly, the current position in the rotation, so the app can say *what to plant
next*) is exactly the kind of data VDT can own without fighting the mod. Field ids come from `g_fieldManager`; joining
our map against `cropRotations[index]`
gives a per-field "assigned rotation" view, and against the field's current fruit a "next crop" hint. The write side is
a VDT command against a VDT store, **not** a mutation of the mod.

Four things to work out when it is picked up:

- **Persistence location and lifetime.** This is *savegame* state, not client settings — two savegames must not share a
  field→rotation map. Keying by savegame id inside `modSettings/<modName>/`, versus writing into the savegame directory
  the way both target mods do (both hook off
  `FSBaseMission.saveSavegame`), is an open choice. The latter matches the neighbours and gets save/load timing for
  free.
- **Reading it back is XML, not JSON.** The FS25 Lua sandbox restricts `io.open` to write mode — which is why the
  command channel is XML in the first place (see `CommandChannel.lua`). Any store the mod has to *read* has the same
  constraint, whatever we emit for telemetry.
- **Referential integrity.** Plans are referenced by `index`, and `addDeleteCropRotations` deletes by clearing the slot,
  so an assignment can dangle. Resolve dangling references on load and treat a missing plan as "unassigned" rather than
  an error.
- **Multiplayer.** Unlike task and rotation edits, this state has no mod event to ride on. Either scope it to the local
  client — simplest, and consistent with telemetry being client-side only — or build a VDT sync event. Start local.

### CropRotation position / field data

Sampling the crop-history density map at the player's position (`historyStateManager.historyStates[i].map:getState`,
`YieldCalculator:potentialYieldAtPosition`,
`:getYieldMultiplier`), or sweeping `g_fieldManager:getFields()` for a per-field table. Both need a timer, because the
position changes as you drive, and both need in-game profiling before they are trusted. The channel registry already
supports it: a channel whose `markDirty()` is driven by a position bucket rather than by a message.

---

## In-game checks nobody has run

Each one is cheap to do while playing and settles something above.

- **A southern-hemisphere map**, to confirm the calendar's column labels really shift: `g_i18n:formatPeriod` keys off
  `environment.daylight.latitude < 0` and should label period 1 September rather than March. This is the whole reason
  the labels cross the wire instead of being a lookup table in the app.

- Does a multi-state pipe report sensibly — an auger wagon should give `pipe.numStates > 2`? Read the JSON; nothing
  renders it.
- Does a multi-cover vehicle really report `cover.state > 1`? Parked for want of such a vehicle, and low risk: a
  single-cover vehicle only ever has state 0 or 1, where the old and new mappers agree exactly, so the only changed
  behaviour is `state >= 2`, which used to return `UNKNOWN` and was wrong by construction. The tell that you are looking
  at one is the action prompt reading **"Next cover"** rather than "Open/Close cover" — `Cover:updateActionText` uses
  that string only while `0 < state < #covers`.
- **Does the rig diagram match the game's own?** Compared against the HUD during #116 and corrected three times from
  it — the band now anchors on the root the way the game's does, draws a lone tractor, and leaves a trailer level with
  what tows it. What has *not* been checked is a rig whose joints carry a non-zero `rotation` or `offset`, since no
  capture has one. (The narrower question this replaces — whether `schema` and
  `jointDescIndex` come out populated and line up — is **answered** by the committed captures: the Puma exports five
  joints, the Kaweco carries index 3, the Bomech carries 1 into the Kaweco's single joint.)
- Do `controlGroup.names` and `workMode.name` resolve on a **modded** machine? Both come from vehicle XML and may be
  unresolved i18n keys there. The base game is answered — `subSelection.json`'s turntable ladder reports three
  localized German names — so this is only about mods now.
- Does `discharge.reason` read `NO_FREE_CAPACITY` when the game refuses to unload? Back a trailer up to a full silo.
  This is the highest-value single check of the work aspects.
- Do any fill units in normal use differ between `showOnHud` and `showOnInfoHud` — in particular, does a forage/carrot
  harvester's pass-through output carry `showOnHud="true"`? This gates the filter switch above.
- **Does the HTTPS address give an Android tablet its wake lock?** The video fallback does not (a Honor Pad 10 on
  Android 16 dims in Chrome and Firefox alike), so the server now offers a self-signed HTTPS listener instead (see
  `VDTerminal/README.md` → display mode). It rests on a page whose certificate the user waved through still counting
  as a secure context, so that `navigator.wakeLock` exists there — which holds on iOS (confirmed on a device
  2026-12-08: the HTTPS address takes the screen API, and the screen stays on) and in desktop Chromium, but not yet
  seen on Android, where it is the whole point. On the tablet, open `http://<lan-ip>:3001`, tap **SECURE ADDRESS** under
  the header, get past the warning, tap the coffee
  cup and leave it past the screen timeout — in Chrome and in Firefox. Two more things to watch on the way: whether the
  pages came along (the hand-over rides in the URL fragment; desktop Chromium keeps it through the certificate warning,
  and if a browser doesn't, the retry is to go back to the `http://` page and tap **SECURE ADDRESS** again — the
  secure page doesn't offer it — *before* saving any page there, since a secure page with pages of its own refuses the
  hand-over), and how long the browser remembers the exception before it warns again.
- **Does a multi-bay bunker placeable really hand over one silo per bay (#117)?** The collector reads
  `spec_multiBunkerSilo.bunkerSilos` and appends the bay number to the id and the name; nothing has
  confirmed that the bay order matches what you see left-to-right, or that base-game maps even ship
  such a placeable. `basic.json` looks like it answers this and does not: its three bunkers that share
  a name are three separate single-bay placeables, which is why they carry no bay suffix.
- **What does the loose-stock walk cost on a farm that leaves its bales out (#117)?** It walks the
  item list and the vehicle list every 2 s alongside the placeable list the channel already walked.
  The captured farm ran it without a murmur in the script debug, but it only had 22 loose bales — that
  farm keeps its 361 bales in barns, where they cost nothing to count. The number that matters is a
  farm that leaves a season's worth lying on the ground. If it bites, the fix is a slower recompute
  for the two loose blocks, not a slower channel — silo fill levels want to stay at 2 s.
- **Does a great demand come through on a multiplayer client (#112)?** The premium and the countdown come from
  `economyManager.greatDemands`, which reaches a client only by `GreatDemandsEvent` on the in-game hour; the
  `greatDemand` flag itself rides in the synced price bits and should always be there. So the check is whether a client
  ever shows the flag *without* the premium beside it, and for how long — the exporter reports the flag alone in that
  case by design, but nobody has seen how often it happens.
- **Does a withered crop read as withered on the field list?** Let a crop go past harvest, then compare
  the field's row against the game's own growth overlay. Two things ride on it. `withered` drives the
  only **Warning** alert the Fields app raises and the only suggestion that destroys a crop (`Cultivate`), so it is the
  one growth kind that costs something in both directions. And it is the
  one where our classifier's order and the game's can part company: `MapOverlayGenerator:buildGrowthStateMapOverlay`
  writes the withered colour **first** and lets later writes overwrite it, while
  `classifyGrowthFromFruit` returns first-match-wins with withered checked second. For `cut` the two
  agree (cut wins either way, which is why `harvestTransitions` is tested first). For harvest, topping
  and growing they do not: a fruit whose `witheredState` fell inside one of those ranges would read
  `withered` from us and that range's colour on the game's map. No base-game fruit does — witheredState
  sits above the harvest range — but that is the collision the classifier's own comment says cannot be
  proven from static source.
- Does borrowing from the terminal land without waiting out the 5 s interval? It should: the mod subscribes to
  `ChangeLoanEvent`, which the engine publishes on both sides of the wire. Note it is about the *base-game* loan, so an
  ELS save cannot answer it.

## Steering (#57)

Built and driven in-game, layout derivation included, against a machine with dog-walk modes and sides:
`vehicle.steering` (mod version 10) and its two marks in the pillar readout. What is left:

- **`CRAB` has never been seen on a real machine.** It is the sideless dog walk — the rear axle steered along with the
  front rather than held over — and it is in the model because the engine's data allows it (a mode may set a steering
  node's `rotScale` negative with no offset), not because anything is known to be built that way. The machines checked
  so far all use the offset, which is `CRAB_LEFT` /
  `CRAB_RIGHT`. If it never turns up, the value and its share of the left glyph can go.
- **A frame that steers on its own joint reports no layout.** `spec_articulatedAxis` is a third mechanism the derivation
  doesn't read, so an articulated machine falls back to printing the mode's number. Left out deliberately: it needs its
  own geometry and there is no way to tell here whether any machine with steering modes actually uses it.
- **Neither half is controllable.** `setCrabSteering(state)` and `setIsReverseDriving(state)` each take an absolute
  value and each own their multiplayer event (`SetCrabSteeringEvent`,
  `ReverseDrivingSetStateEvent`) — the same shape as `LightControl`, and the same reasoning as the pipe and cover
  controls above. Not built because #57 asked to *see* them. `setIsReverseDriving` refuses while an implement on a
  disabling attacher joint is fitted (`getIsReverseDrivingAllowed`), which a control would want to reflect rather than
  fire and ignore.

## Precision Farming rates (#77)

Built, and validated in singleplayer and from a multiplayer client across all five of PF's rate units and both modes.
The reasoning lives in `src/integrations/PrecisionFarming.lua` and
`components/SectionView.kt`; the captures that pin it are in `examples/json/telemetry/precisionFarming/`
and are named in `VdtModelTest`. What it did not do:

- **A nested implement has no slot of its own.** The mod reports the Bomech's `position` as an empty string, so
  `RigSlotPanel` can never address it directly; it is seen through its parent's tile or not at all. Fine for a section
  view, and the thing to fix properly whenever the rig diagram in the first section of this file gets built.
- **PF's third keybind is not mirrored.** In auto with no crop in the ground, `TOGGLE_SEEDS` cycles which fruit the tool
  fertilises *for* (`setSprayAmountDefaultFruitRequirementIndex`, off
  `nApplyAutoModeFruitRequirementDefaultIndex`). It changes the auto target, so it belongs beside the auto toggle and
  the step if auto mode is ever given more than a badge — and it would need the fruit list exported, which nothing does
  today.
- **The step is a rig-wide command.** It addresses whatever PF calls the rig's valid sprayer rather than a slot, so a
  hypothetical rig with two PF machines is driven as one. That is PF's own model (`getValidSprayerToUse` returns the
  first valid machine), and a rig you would tow two sprayers on is not a rig anyone drives — but it is the assumption to
  revisit if one ever turns up.

## Advanced Damage System (#79)

Built: all eight dashboard lamps with ADS's severity and its production-year gating, the engine temperature as ADS's,
the
engine load it wears the engine on, the service interval and system voltage. The reasoning is in
`src/integrations/AdvancedDamageSystem.lua` and
`panels/ClusterService.kt`. Brought up to **ADS 0.9.9.3** on 2026-10-02, a rewrite of that mod, by cutting the
integration back rather than following it: the inspection result, the fleet's breakdowns, workshop times and price, log
dates and maintenance cost were removed (export v28, fleet v3). That cut is a decision and is explained in the
integration's header; bringing any of it back waits on ADS settling. What it did not do:

- **The pre-shift chores are not exported, and that is the decision rather than an omission.**
  Radiator and air-intake clogging and the lubrication level were collected at first, in ADS's own coarse bands, and
  then dropped: a driver learns them by getting out and walking round the machine, so a dashboard that printed them
  would hand over the walk. The bands were not enough to save them — the objection is to knowing at all, not to knowing
  exactly. The Lua spec pins it (`pre-shift
  checks`), and reversing it means the collector, `AdsChecks`/`AdsCheck` and a row on the service tile — all of which
  `ba4d8e4` removed, so `git show ba4d8e4` is where they are.

- **Little has been checked in game.** The integration is written against ADS's source rather than against a running
  session. On 0.9.9.3 the lamps (the two new ones included) and the transmission temperature were seen working on
  2026-10-03. The one exception is the bulb check on the starter, driven on
  2026-08-14 both with ADS and without (#85) on 0.9.2.8: the band lights whole for the crank and goes back to reporting
  when the engine catches. First check on 0.9.9.3: that the lamps carry CRIT and COLD again (the colour table moved to
  `ADS_VehiclePerformance.COLORS`; a lookup that missed would show every lit lamp as WARN). Still worth watching
  for specifically: whether the coolant lamp reads COLD for a plausible length of time after a cold start, whether a
  lamp latched by a breakdown clears when the breakdown is repaired, and whether an ADS-managed machine's engine
  temperature really does arrive on an MP client (which is the whole claim about the vanilla figure being unsynced).
  Also that the lamps turn up on every machine: the year gate is read from `ADS_Main.hud.indicators` and there is no
  mirrored fallback any more, so anywhere that table is not built the band is simply empty — an empty band with the rest
  of the `ads` block present is that case, not a machine with no lamps.
- **The 0.12.2.2 lamp rules are unseen in game.** ADS rewrote them (checked 2026-11-30) and the integration
  follows: the coolant lamp reads the engine alone and goes red at 110 °C over any breakdown colour, the
  transmission lamp lights off its own oil temperature (orange at ADS's overheat threshold, red at 110 °C), the
  engine lamp and the load reading come with an engine control unit rather than a year, the service lamp sits
  out the bulb check (in the band too, `Telltale.bulbChecked`), and an unknown production year hides nothing.
  Worth one drive: a hot CVT lighting the transmission lamp and not the coolant one, and a pre-1995 tractor
  losing its engine lamp. Not followed, by choice: the shared status cell the oil, brake, general and
  service lamps take turns in on ADS's dashboard — the band keeps them as separate lamps. The service hours are reported
  on ADS's display scale (its
  `getServiceIntervalDisplayHours`, time-scaled with FS25_ingameTimeOperatingHours installed); nobody here
  runs that mod, so the scaled case will not be seen working.
- **ADS's fan lamp and the v37 instruments on an MP client are unchecked.** The hydraulic rings (with ADS's
  500 ms display lag), the fuel readout and the hydraulic oil bar match ADS's HUD in singleplayer (2026-12-06).
  Still open: a reversible fan cycling (the fan-reversal lamp), and all of it once on an MP client. ADS drives its
  fuel readout per peer and syncs the hydraulic readings, so a client should have both. Not followed: ADS's
  mpg / km/l units (a HUD preference; litres here) and its cold-oil state, which no bar shows.
- **The fleet carries only ADS's state and service interval** (fleet v3, `contributeFleetVehicle`). It reads the
  per-vehicle spec rather than `ADS_Main.vehicles` (keyed by `uniqueId`, nil on an MP client). The ADS machines have no
  condition in the fleet list at all, since vanilla damage is pinned to 0 under ADS and the inspection is no longer
  read.
- **A fixture is wanted.** No committed capture has the driven vehicle's `ads` block — the fleet captures carry the
  *fleet* one (`examples/json/fleet/`), and predate fleet v3 besides — so `AdsModelTest` decodes the shape with inline
  JSON and says so at the top. See the section below for the rule those follow.

---

## The combine screen (#141), what it left

- **Seen working in a game** (2026-12-29). Not confirmed one by one: the straw toggle refused on a maize header, with
  the panel saying why, and a forage harvester.
- **`canToggleSwath` has no capture.** Both committed harvester fixtures are export v21 and predate it, so every test
  of it is a stub of the engine's two lookups. The field is what the straw control gates on, so a capture with it
  present — ideally one of each verdict — is what would turn that from argued to shown.
- **The header's cut width is read off its `CUTTER` work area**, which is the only place it appears. A header that
  reports no work areas at all shows no width; no capture has one, and whether that machine exists is unknown.
- **No swath *size* anywhere.** `cutter.strawRatio` is a machine constant and the panel prints it as a percentage while
  the swath is on, which says how one header compares with another and not how much straw is actually on the ground.
  The engine's `workAreaParameters.droppedLiters` is the real figure and it is written inside server-side work-area
  processing, so it would be another `isServer` field with nothing behind it on a client.
- **The two rain states are drawn but never seen.** Both captures are dry. The wording ("Rain coming" at the engine's
  early warning, "Rain — stopped" once it bites) is a guess at what reads best in a cab and wants one rainy harvest.

## Realistic Harvesting (#219), what it left

- **The harvest history and the moisture map**, each a channel of its own.

## Loader tools (#169), what it left

The tool's angle and height, the loader's cylinders, "set level" per tool model, and a loader screen in the ISOBUS
panel and as its own app. Captured on a front loader (shovel, pallet fork, bale spike, bale grab), a wheel loader, a
telehandler (pallet fork, log grab) and a skid steer, all vanilla singleplayer; set and clear level checked in game,
and the whole of it checked on a multiplayer client against a dedicated server. The tool's root node turned out to be
level on every tool tried, so automatic level detection is not wanted.

- **The mast rules are argued from two machines** (issue #174). A forklift's forks are read off its own
  `DynamicMountAttacher` node; what tilts and what shifts is read off which cylinder carries the lift (see MASTS in
  `LoaderCylinders.lua`). Both captures read as the rules say — the Jungheinrich EFG S50's sideshift and leaning
  mast, the Hubtex MAXX 45's reach — and both are seen drawn right in game. A forklift that builds its mast any
  other way, or binds something else to ARM2, is unexplored.
- **"Set level" from the cab.** A hotkey would mean registering an input action, and input belongs to
  FS25_additionalInputs — so it is an additionalInputs change, not ours.
- **What a fork or grab is carrying is not shown.** A pallet or bale is a separate object the game mounts, not a fill
  level, so the side view draws an empty fork. `DynamicMountAttacher` knows what it holds; drawing it is a design
  call, not a data gap.
- **A tile pinned to a rig position cannot set level.** The command is addressed by the rig diagram's path to the
  tool, and a pinned ISOBUS tile has no diagram; the Loader app always has one.

## AutoDrive (#97), what it left

Built: the HUD as a panel (mode, both destinations, fill type, loop counter, start/stop), an AutoDrive app with its
own map of the network, and the network behind a filter row on the ordinary map. Left out of round one, each by
choice rather than by blocker:

- **Park and refuel.** AutoDrive's `input_parkVehicle` / `input_refuelVehicle`; both are a plain input through the
  same `ADInputManager:onInputCall` path the start/stop uses, so the mod side is a line each.
- **Other machines.** Everything here addresses the machine you are in. AutoDrive drives machines nobody sits in,
  and the fleet list is the natural place to start one — the commands would need a vehicle address (the fleet's
  network id) instead of the current vehicle.
- **Picking a destination on the map.** Tapping a diamond could set it; the map has no tap-to-command path yet.
- **The route itself.** `drivePathModule:getWayPoints()` is the path it is driving; drawing it would be a polyline
  channel of its own, at a cadence the network does not need.
- **Several fill types at once.** AutoDrive's list also toggles extra fill types into a selection
  (`TYPE_TOGGLE_FILLTYPE_SELECTION`); that event is a toggle, so an absolute command would have to diff against the
  selection the state module streams. Single selection — what a plain click in its HUD does — is built.
- **The mode command counts from the last synced mode.** Two mode taps on a multiplayer client faster than the
  server's answer can overshoot; the panel shows the server's mode, so a third tap corrects it.

## PnH BGA Control, what it left

Built: the plant page in the Production app, with the process readings and the setpoint steppers (merged with #200).
Validated in single player; `examples/json/production/pnhControl/` holds those captures. Three checks nobody has run:

- **A multiplayer client on a dedicated server.** The `control` block should appear with the server's first broadcast,
  the steppers should reach the server, and a write before that broadcast should be refused rather than lost. A capture
  from the client is wanted as a fixture beside the single-player ones.
- **The separator's state on a client.** Expected to be absent, since the flags live on the server's object.
- **A slurry pit.** Does the plant's `parts[]` miss one? The plant page does not depend on it: it adds the liquid feed
  up the way the mod's own screen does. If it is missing, `PumpsAndHoses.lua` wants a role for it.

## The desktop app (#225), what it left

Built: the server as a start/stop-able `VdtServer`, the `:desktop` window (Connect, Status, Logs, Settings) with its
Nucleus tray icon, `settings.yml`, the diagnostics and bug report, and the update notice. Seen on CachyOS / Hyprland
(2026-12-16 and 2026-12-22): the Connect, Logs and Settings pages, the tray and the close question, "Start in the tray",
a field locked by `VDT_PORT`, and the window that refuses an unusable `VDT_` value. Seen on Windows, from the packaged
download (2026-12-29): the window, its icon in the taskbar, the tray icon and its menu, closing the window, a second
start, and the order of the addresses behind the QR code. The rest is unit-tested only.

- **Not seen anywhere yet:** on the Settings page, Browse through the XDG portal, Apply going Starting → Running with
  dashboards reconnecting, a failed Apply rolling back, setting the close choice back to Ask, and a broken
  `settings.yml`
  set aside; the Status page with a game running (channels going Live/Quiet, a format mismatch) and Save bug report; the
  Connect page's dashboard table with a tablet on the secure and on the plain address, and with a refused wake lock, and
  its "Try again" after a taken port; a second start while the first copy is still quitting; the update banner, the
  rail's link and the tray entry against a real newer release.
- **Not seen on KDE or GNOME** (with and without AppIndicator): the tray icon and its menu, the close question without a
  tray, and a second start bringing the window forward.
- **The `.ico` in Windows Explorer**, at its larger sizes, has not been looked at.
- **An OS notification for a new release.** Nucleus' tray has none, so the update shows in the window and the tray menu
  only. `nucleus.notification-linux` / `-windows` / `-macos` exist; whether a notice is worth three native modules was
  left open.
- **A macOS app.** The portable `distZip` runs there headless; a packaged app with a tray was kept out of #225.

## Stream Deck plugin, what it left

Built and used in the game on a Stream Deck Neo under OpenDeck 2.14 on Linux (2027-01-01): every switch, the machine
functions, the display views and the address setting.

- **The steering assist switch** (`setGpsSteering`) is checked in singleplayer only. On a client the engine's setter sends
  its own event, as for the game's key; to see: that it engages there, and that the key follows.
- **Elgato's own software and Windows are untested.** The manifest and the infobar's layout pass Elgato's published
  schemas, and the infobar is drawn as its docs describe (`setFeedback`, from Stream Deck 7.6), but nobody has run it
  there. To see first: whether it installs, whether the keys draw, and whether the SVG fills the Neo's infobar.
- **Dials and touch strips** (Stream Deck + and + XL, Corsair's Galleon 100 SD) have no actions of ours. Planned: cruise
  control, where turning sets the speed and pressing switches it, and a display that turns through the views, each drawn on
  the strip above its dial. Needs somebody with such a deck to try it.
- **OpenDeck's plugin store**, a pull request to its registry, once a release carries the plugin.
- **The plugin is sent every channel** though it reads only telemetry and AutoDrive. Harmless on one PC.
- **Ready-made profiles**, as StarDeck ships them: whether OpenDeck can import one from a plugin is not checked.

## Languages (#132), what it left

- **Clipping at the smaller UI sizes** has not been looked at on purpose, above all where space is short: the header
  controls (ÄNDERN/FERTIG, WACH/SCHLAF), the cluster captions (U/MIN, GANG, ADBLUE, TEMPOMAT), the field badges and the
  ISOBUS chips. The language export and the German wording are in daily use in a German game.
- **The pseudo-locale pass was skipped**: German itself is the long-text test now that it exists. A
  padded third catalogue is still worth having if a third language is on the way.
- **The web manifest's description** is English; it is only read when the app is installed.
- **A capture with `environment.language`** for the fixtures (see "Captures wanted as fixtures").

## Realistic Crop Rotation, what it left

Built: the `realisticCropRotation.json` channel (per owned field: history, plan, cover plan, grade, next step,
residue, outbreaks, risk, treatment cover), plan editing, and the mod's view inside the Crop Rotation app, plus its
grade and outbreaks on the Fields app and the field-info popup. Reading and plan editing validated in singleplayer and
on a multiplayer client (2026-12-06), where the capture was taken; recaptured on the same client after the repack
(2026-12-12), which carries `CROP_NOT_IN_PLAN` from the game; the app's advice for it was seen there too.

- **In-game check.** A harvest moving the history at once (the signature) rather than at the next 10 s pass.
- **The treatment-cover cost, measured.** The cover reads (four full-field native passes per field where a
  disease can matter) moved out of the collect into the tick, one field a frame, one round per channel
  interval (`stepCover`), so a frame never pays for more than one field. Still unmeasured: how long one big
  field's read takes. If even that shows in the Diagnostics app, the next steps are a slower round than the
  channel's, or re-reading only after the mod's `grid.protectionRevision` moves.
- **Both crop-rotation mods at once.** The app stacks the two views; whether anyone runs both is open.
- **The disease map planes, in game.** Infected fields, disease risk and treatments are map planes
  (`src/integrations/RealisticCropRotationLayers.lua`). Seen on a multiplayer client on a fresh farm (2026-12-12): all
  three offered, risk drawn as the game draws it, infections and treatments empty as they are
  in game. Still to see with something on them: an outbreak (lining up with the mod's own page, and appearing once
  the repaint settles rather than at the next day) and a sprayed treatment (also what the per-frame cover reads
  need). Then a capture of each plane as a fixture.
- **A fuller capture** (see "Captures wanted as fixtures").

## Captures wanted as fixtures

The work aspects are still tested synthetically, because none of the committed captures contains a machine that has
them. (The schema and selection aspects were in this list until #116 and #119 captured them.)

- **A combine mid-pass captured on the HOST**, for `combineXp.speedLimit`. The client half is committed:
  `examples/json/combine_combineXP.json` (a T670 in soybean) and `forageHarvester_combineXP.json` (a 9900i chopping
  silage maize into chaff, so the fruit type and the fill type differ), both taken on a dedicated server's client with
  FS25_CombineXP installed — between them they pin `harvest`, `cutter`, `harvest.combineXp` and, by their absence, the
  `isServer` gate on `cutter.load` and `combineXp.speedLimit`. `cutter.load` is *present* in the Realistic Harvesting
  captures; `combineXp.speedLimit` is in no committed file, which needs a singleplayer or host capture with Combine XP —
  and since #141 that is a visible gap rather than a theoretical one: the combine screen's load bar falls back from the
  drum to the header where Combine XP is absent, and on a client neither number exists, so the bar is simply not drawn.
  Mid-pass either way: CombineXP's measurement resets to zero the moment the drum stops being fed, so a headland capture
  shows nothing.
- **A harvester with FS25_RealisticHarvesting (#219)**: `examples/json/realisticHarvesting/` has a tier 4 combine
  mid-pass on the host, with crop loss switched off and on, with its settings and profiles (v40), and with the feeder
  clogging, slipping and jammed; and a combine of each lower tier, all with version 1.6.5.5 of the mod, and
  a tier 4 combine with 1.6.6.0 (v41). Wanted: one with the advisor asking for a change, and one on a multiplayer
  client.
- **Export v27's cab reads**, all inline JSON in `VdtModelTest.decodesTheV27CabReads` meanwhile: a tractor with a
  lowered three-point implement (for `hitch`, ideally mid-travel) pulling or carrying something strapped (for
  `tensionBelts`), while the implement is working (for `speed.limit`). Once on the host and once on a multiplayer
  client — the hitch's travel and the odometer are both worked out locally on a client (see `vehicle/Hitch.lua` and
  `VehicleExporter.collectOdometer`), so the two files are the check that they agree.
- **FS25_RealisticCropRotation**, `realisticCropRotation.json` version 1. The committed client capture is a fresh
  farm: plans, grades, risk and every next-step status, but no history, outbreak or treatment; those are inline JSON
  in `RealisticCropRotationModelTest` meanwhile. Wanted: a farm with a harvested history and a crop with
  an outbreak and a sprayed treatment, on the host as well, since everything is synced and the two should agree.
- **Other players on the map (#176)**, `mapVehicles.json` version 2, unseen in game and covered by inline JSON in
  `MapVehiclesModelTest.parsesOtherPlayers` meanwhile. Wanted from a multiplayer session with one other player on foot
  and one in a vehicle (ideally a passenger too), taken **on a client**: what is to confirm is that a remote player's
  state machine reports the vehicle there as it does on the host, and that `getPosition` on a remote player on foot
  follows them rather than sitting at their last synced spot. The exporter's header has the reasoning for which players
  are listed.
- **AutoDrive (#97), two states no capture has yet.** Every command is checked in singleplayer and from a multiplayer
  client, and `examples/json/autodrive/` pins the reads. Not yet seen in a file: a round counter that is not endless
  (`loops` > 0 with `loopsDone` counting) and a moment where `heading` differs from `target`.
- **A tipping trailer.** It covers `tipping` and `discharge`, and would give `jointDescIndex` its first real chain. (The
  balers are captured, all singleplayer: `examples/json/telemetry/vanilla/baler/`.)
- **A baler from a multiplayer client.** Every baler command was driven from a client and works, but no committed file
  shows `baler` / `baleWrapper` as a client exports them. Nothing is expected to differ — the door, the bales, the
  sizes and auto-drop all ride Baler's own events and streams, and the wrap time advances on every peer — which is
  exactly what one capture would confirm. Wanted mid-bale, so the fill level and `working` are live.
- **More finance captures.** `examples/json/finance/vanilla.json` is a fresh singleplayer save, so it has one period and
  an empty log. Still wanted: **a played-in save** (several archived periods, to see how many a real game carries), **an
  MP client** (does the history really stop at five?), and **one with notifications in the log** — the hook itself is
  confirmed working in singleplayer, so this is now wanted as a fixture rather than as proof. `FinanceModelTest` covers
  those three shapes with inline JSON meanwhile.
- **A capture with Advanced Damage System 0.12 installed**, for the `ads` block — ideally a CVT machine (so
  `transmissionTemperatur` is present) that is a little overdue for service and carrying a breakdown or two, so the
  lamps, the interval and the load are all non-trivial in the one file — and working a field with an implement
  lifted, so `hydraulics` and all three `fuel` figures are there too (export v37).
  `AdsModelTest` covers the shape with inline JSON meanwhile.
- **A fleet capture with a machine actually in trouble**, on fleet v3 and ADS 0.9.9.3 — wanted, but nothing to chase:
  the playthrough these came from has not produced one yet, so it waits on the game rather than on anyone.
  Two are committed —
  `examples/json/fleet/fleet.json` (fresh singleplayer: a helper's rig, the player's own rig, contract equipment, a
  leased tractor, an electric loader ADS excludes, four machines parked) and `mp.json` (a played-in multiplayer client:
  real wear, consumables in slots). Both predate fleet v3 and still carry the ADS fields it dropped, which the parser
  ignores. Neither has a machine overdue for service or in a workshop, so those two states are still inline JSON in
  `FleetModelTest`.
- **More invoices captures.** `examples/json/invoices/invoices.json` came out of the 2026-08-11 two-farm session and
  drives `InvoicesModelTest.parsesTheTwoFarmCapture`: three invoices from farm 1's side, one of them a proposal showing
  the direction inversion, a discounted line, and the full 56-entry German work-type catalogue. What it does not
  contain, because that session never got there: an **incoming** invoice, a **paid** one, and one that has **accrued a
  penalty**. `InvoicesModelTest`
  covers those three with inline JSON meanwhile, and says so at the top.
- **A prices capture with a great demand running.** Two boards are committed. `vanilla.json` is a played-in
  singleplayer board, 44 stations against 121 commodities, and covers the sell/buy/pallet mix on one placeable and the
  station the game reaches only by train (`PricesModelTest.parsesTheVanillaCapture` /
  `theCaptureCarriesEveryStationShape`). `mp_modded.json` is a modded map from a multiplayer client, 26 stations
  against 166 commodities, and covers what a base-game board cannot: five stations sharing one name, a curve that is
  zero in ten of twelve months, and — held against `examples/json/map/mp_modded.json` from the same session — five
  stations the map puts no marker on at all. What neither can contain, because a demand only runs for a few in-game
  hours and has to be caught while it is happening: a **running great demand**, ideally captured on both the host and a
  client in the same session, since only the host has the premium and the countdown. A **commodity with no economy**
  (no twelve-month curve at all) is still missing too — every fill type on both boards has one, the modded chain
  commodities included, they just have not been priced in most months. `PricesModelTest` covers both with inline JSON
  meanwhile, and says so at the top.
- The rule these follow: fixtures are **real game captures, never hand-authored**. A hand-written file claiming to be a
  capture was rejected before, and fill-type names live in `fillTypes.xml`, which is not readable from here — inventing
  them would put made-up game data in `examples/json`.

## Releasing (#80)

The first alpha's packaging is built: a tag drives `.github/workflows/release.yml`, which zips the mod, builds a
bundled-JRE app image per OS with jpackage, and publishes a prerelease. What it does not do yet:

- **Nothing is signed.** Windows SmartScreen warns on every download, and the setup guides spend a bullet each
  explaining that away. A code-signing certificate costs money and buys less than it used to: since EV lost its
  automatic bypass, SmartScreen goes by reputation earned per publisher over many downloads, so signing would only
  start that clock rather than end the warning. Until then the warning is the honest answer, not a bug to hide.
- **The bundled runtime is jpackage's default**, i.e. every JDK module — ~70 MB compressed per OS. A `jlink`
  `--add-modules` set trimmed to what Netty and Ktor actually touch (`jdk.unsupported` and `java.management` among
  them) would roughly halve it. Worth doing once the module set can be verified by running the result, not guessed.
- **No icon on the app image.** jpackage takes `--icon`, which wants a `.ico` on Windows; the repo has only the mod's
  `.dds`. Until then the launcher wears the stock Java icon.
- **macOS is not built**, deliberately: the server reads files as the game writes them, so it has to live on the
  machine running FS25. Only worth revisiting if someone actually wants to point `VDT_FILE` at a network share.
- **Nothing has run the packaged archive on a JDK newer than the one it ships.** The floor is 25 and the release bundles
  25, so the combination a player gets is the one CI smoke-tests; a developer's own `installDist` on 26 is not. The
  smoke test's "no `WARNING:` on startup" check is what would catch the next JDK tightening its native-access defaults,
  and it only runs on the release path.
- **The release pins [FSTools](https://github.com/VertexDezign/FSTools) to `v0.2.0`.** CI packs the mod with the same
  `fs pack` used locally, so `.fsignore` is the one definition of what ships; tracking `main` instead would mean a
  change over there silently changing what is released from here. Bumping the pin is a deliberate step, and worth a
  `workflow_dispatch` dry run when it happens. The release also runs `fs validate`, which the mod otherwise gets no CI
  coverage from.
- **In-game there is still no warning when FS25_additionalInputs is missing** — the mod logs it and silently disables
  the export, so the symptom is an empty dashboard. `VDTelemetry:loadMap` carries the `TODO display warning in ui`.
  Both setup guides currently route around it by telling the player to read `log.txt`, which is not a fix.

## Layout profiles (#243)

Built 2026-12-29. What nobody has checked yet:

- **On real devices.** Driven in two desktop browsers against a captured telemetry file, never on a tablet or
  a phone in the cab.
- **The Profiles page's dialogs.** The page was only rendered offscreen: import and export through the system's
  file dialogs are untried on Windows and Linux, and so is changing a device's profile by clicking there (the
  request itself is covered by `VdtServerTest`).

## Pages per vehicle (#242), what it left

- **One machine instead of one model.** Two identical tractors share their pages. Asked for as the nicer version, left
  because the only lasting id, `uniqueId`, is nil on a multiplayer client. It could be exported where there is one and
  refine the model's key there; `PageVehicle` can take another field without breaking stored pages.
- **Pages of a vehicle one no longer has** can only be edited or deleted by sitting in that model again. The issue wanted
  editing in the vehicle only, for now.

## The Safari 27.2 skiko workaround

Safari 27.2 (iOS and macOS) left the app a white page: a JIT bug turns a float argument of a JS *tail call* into wasm
into NaN, and every Skia call goes through such a wrapper in `skiko.mjs` (WebKit bug 329421, Compose CMP-10986). The
webpack loader in `VDTerminal/app/webpack/skiko-no-tail-call.cjs` rewrites the wrappers, and the build fails if one
survives; confirmed on the iPad that showed the white page (iOS 27.2.1) on 2026-11-30. Left open:

- **Remove it once Safari ships the WebKit fix** (on WebKit main since 2026-11-03, not in 27.2.x), or once skiko stops
  emitting the tail-call shape; the loader fails the build when it finds no wrapper, so a skiko change is noticed.
