-- Ground-layer export channels: grid-sample the field/soil state across the whole map (the FieldState
-- per-world-position read pattern) and write the mapLayers/ folder -- three raster planes (crops
-- planted, growth state, soil condition) the server renders into translucent PNG overlays.
-- Classification and colors replicate the game's own MapOverlayGenerator (MapOverlayGenerator.lua) so the
-- dashboard overlay matches the in-game map overlay exactly; the constants and transition rules below
-- are transcribed from that class (and from FruitTypeDesc's getIsGrowing/getIsPreparable/etc., which
-- MapOverlayGenerator itself reimplements inline).
--
-- Sampling is spread over many frames (CELLS_PER_FRAME per tick) rather than done in one pass, since a
-- full GRID_SIZE^2 sweep is tens of thousands of engine density-map reads. tick() runs every frame
-- (ExportChannels.tick has no pcall around channel ticks), so the sweep batch is pcall'd here -- an
-- engine hiccup mid-sweep aborts that sweep (retried on the next resweep event), rather than killing
-- the whole mod's update loop.
--
-- Nothing here runs unless a plane is SUBSCRIBED: the terminal sends the union of what its connected
-- dashboards are showing (the setMapLayers command), and only those planes are classified, encoded and
-- written. A dashboard shows one overlay at a time, so this is most of the channel's cost -- and with
-- no terminal running, or nobody on the map page, the whole channel is free. See setSubscription().
--
-- Cadence is event-driven, not a wall-clock timer: the overlay only meaningfully changes when growth
-- advances (MessageType.PERIOD_CHANGED, GrowthSystem's own trigger) and, for player tillage/harvest,
-- across a day (DAY_CHANGED). We resweep on those, so an idle map costs nothing between in-game days
-- instead of a full sweep every real-time minute. See tick()/subscribeEvents().
--
-- Between full sweeps, the cells around active (player/AI) vehicles -- the only places the field state
-- changes -- are re-sampled every PATCH_INTERVAL_MS and patched into the retained model in place, so
-- mid-day tillage/harvest/fertilizing shows up promptly at a fraction of a full sweep's cost. Growth
-- advance stays on the full-sweep path (it's global, not local to a vehicle). See runPatch()/maybePatch().
--
-- That whole cadence assumes the density maps we read are the same ones the server has, which is only
-- true in singleplayer. On a client, FieldGroundSystem/WeedSystem/StoneSystem register their maps with
-- the shared DensityMapSyncer, and FSBaseMission streams them per connection inside a per-tick packet
-- budget, prioritised by player position (writeUpdateStream(connection, maxPacketSize, x, y, z,
-- viewCoeff, ...)). A joining client therefore receives the map near-to-far over minutes: our first
-- sweep reads land that has not arrived yet, and nothing above would ever revisit it -- the overlay
-- stays wrong until the next in-game day, or until the player drives the whole map.
--
-- The engine offers no "sync complete" signal to Lua (and setDensityMapSyncerCellChangedCallback is a
-- single per-map callback slot on the shared syncer that VineSystem already owns, opted in cell by
-- cell, covering only fruit foliage). So instead of asking, we check: maybeAudit() re-samples a small
-- stratified sample of the grid on an idle timer and compares it to the retained model. Any
-- disagreement means the world moved under us and arms a full resweep. See runAudit().
--
-- Wire format: one one-byte-per-cell plane per FILE, rows as right-trimmed hex strings (see
-- encodeRow). Legends list every value the plane can carry on this save -- every crop the map grows,
-- every state the save has switched on, as the game's own map legend does -- each flagged `present`
-- when the sweep actually found it. See possibleEntries/toLegend.
--
-- The planes are separate files (mapLayers/crops.json, .../growth.json, .../soil.json) plus a small
-- catalogue (mapLayers/index.json) naming the planes that exist, and each is its own export channel.
-- One file per plane is what keeps a patch from rewriting planes it did not touch: a fertilizer pass
-- changes soil and nothing else, but a single combined file re-serializes every plane on every write
-- (the megabyte-per-patch cost that shows up as Json.lua in the in-game profiler). It also gives each
-- plane its own content version on the server, so the app refetches the overlay it is showing only
-- when that overlay actually changed. The catalogue is written without sweeping anything, so the app
-- can offer a layer before any raster for it exists.
--
-- Namespaced under VDT.* (see aspects/TurnOn.lua).

VDT = VDT or {}
VDT.MapLayers = {}

-- The catalogue/driver channel: owns the sweep (tick), the settings toggle and the profile gate, and
-- writes index.json. The per-plane channels are registered alongside it at the bottom of this file and
-- are `hidden`, so the settings UI keeps offering "mapLayers" once rather than once per plane.
VDT.MapLayers.CHANNEL = "mapLayers"
VDT.MapLayers.SUBDIR = "mapLayers/" -- created from ExportChannels.subDirs(); see VDTelemetry:loadMap
VDT.MapLayers.FILE_NAME = VDT.MapLayers.SUBDIR .. "index.json"
-- Own version, evolving independently of VDTelemetry.VERSION and the shared Kotlin MapLayersData.
-- 2: one file per plane + the catalogue (was a single mapLayers.json holding all three).
-- 3: every legend entry carries a semantic `kind` token (see LEGEND_KIND).
-- 4: the soil plane reports the game's MULCHED state (wire value 22, kind `mulched`).
-- 5: legends list every possible value, not only those seen; each entry carries `present`.
VDT.MapLayers.VERSION = 5

-- The planes this channel exports, in wire order. `label` mirrors the game's own map overlay selector
-- (InGameMenuMapFrame's mapSelectorTexts), so the app can name a plane it has never heard of -- which
-- is what the Precision Farming planes will be when they land: adding one is then an entry here plus
-- its classification, with the file/channel/dirty plumbing already generic over this list.
--
-- `channel` and `fileName` are filled in at registration (see the bottom of this file).
VDT.MapLayers.LAYERS = {
  -- The crops label is a format string in the game ("%s" for the fruit filter); formatted empty and
  -- trimmed, exactly as the game's own selector builds it.
  { id = "crops", labelKey = "ui_mapOverviewFruitTypes", labelFallback = "Crops", labelFormat = true },
  { id = "growth", labelKey = "ui_mapOverviewGrowth", labelFallback = "Growth" },
  { id = "soil", labelKey = "ui_mapOverviewSoil", labelFallback = "Soil" },
}

-- Other mods' own maps, appended as further planes: Precision Farming's value maps (see
-- integrations/PrecisionFarming) and FS25_RealisticCropRotation's disease map (see
-- integrations/RealisticCropRotationLayers). They are ordinary entries from here on: the same files,
-- channels, dirty tracking, subscription gate and legends -- the only difference is that each carries
-- a `provider` (the integration) and its `def`, which is what says how to sample it and where its label
-- and legend come from. A provider answers, per def:
--   isLayerAvailable(def)          the map is there to be read on this save
--   layerLabel(def)                the name the mod's own map selector gives it
--   resolveLayer(def, colorBlind)  { sample = fun(x, z): number, legend = { [v] = { label, color } } }
--   revision(def)                  optional: a value that changes when the mod repaints the map, for a
--                                  map that changes on the mod's own schedule (see maybeWatchRevisions)
-- Registered unconditionally (registration happens at load, long before the mission knows which mods
-- are installed); an entry whose map isn't there is simply never offered by the catalogue and never
-- swept.
VDT.MapLayers.PROVIDERS = { VDT.PrecisionFarming, VDT.RealisticCropRotationLayers }
for _, provider in ipairs(VDT.MapLayers.PROVIDERS) do
  for _, def in ipairs(provider.LAYERS) do
    VDT.MapLayers.LAYERS[#VDT.MapLayers.LAYERS + 1] = { id = def.id, provider = provider, def = def }
  end
end

-- The game's own overlay base resolution (MapOverlayGenerator.OVERLAY_RESOLUTION.FOLIAGE_STATE) --
-- fixed, not terrain-scaled, so a bigger map just means bigger cells.
VDT.MapLayers.GRID_SIZE = 512
-- ~256 frames per full sweep at this budget (512*512/1024), roughly 4-9s depending on frame rate.
VDT.MapLayers.CELLS_PER_FRAME = 1024

-- Localized between-sweep refresh: how often to re-sample around active vehicles, and how many meters
-- around each to cover (implement working width + how far it moves in that interval). The radius is
-- converted to a cell radius per map (cells scale with map size); kept modest so a patch stays far
-- cheaper than a full sweep -- cost is #activeVehicles * (2r+1)^2 classifyCells.
VDT.MapLayers.PATCH_INTERVAL_MS = 4000
VDT.MapLayers.PATCH_RADIUS_M = 32

-- Staleness audit (multiplayer only -- see shouldAudit): how often to check, how many cells to sample,
-- and how long to wait after a check that tripped.
--
-- AUDIT_CELLS is a stratified sample: the grid is split into that many equal-area strata and one cell
-- is drawn at random from each, so a round always spans the whole map and successive rounds look at
-- different cells. It is a detector, not a survey -- with a fraction f of the map stale, a round
-- catches it with probability 1-(1-f)^AUDIT_CELLS, which is ~1 for the case that motivates it (a
-- freshly joined client, where most of the map has not arrived) and merely likely for a small patch,
-- picked up over a few rounds. Cost is a quarter of ONE sweep frame per round.
--
-- BACKOFF is what keeps a still-streaming map from resweeping back to back: the timer only advances
-- while no sweep is running, so it is a floor on idle time between audit-driven resweeps. Raise it if
-- the join phase ever feels heavy; that is the knob, not the sample size.
-- How often the set of offered planes is re-examined once a catalogue exists. Only a load-time race
-- can change it (a Precision Farming value map built after our first tick), so this is slow on
-- purpose: the check itself is the per-frame cost, not the rebuild it almost never triggers.
VDT.MapLayers.CATALOGUE_RECHECK_MS = 5000

VDT.MapLayers.AUDIT_INTERVAL_MS = 10000
VDT.MapLayers.AUDIT_CELLS = 256
VDT.MapLayers.AUDIT_BACKOFF_MS = 30000

-- A plane whose mod repaints it on the mod's own schedule (a provider with `revision`, see PROVIDERS)
-- is checked this often for a new revision, and resweeps once the revision has stood still for SETTLE.
-- The settle is what keeps a burst of repaints -- an outbreak painted field by field over the frames
-- after a day change, a sprayer painting cover all the way across a field -- down to one sweep after
-- it, rather than a sweep per repaint; the vehicle patch keeps the overlay fresh under the sprayer
-- meanwhile.
VDT.MapLayers.REVISION_POLL_MS = 2000
VDT.MapLayers.REVISION_SETTLE_MS = 6000

-- Mutable state, on the table so specs can reset it (see MapVehicles.timerMs).
VDT.MapLayers.sweep = nil -- in-progress sweep context, nil when idle
-- A resweep is wanted. True on startup so the first available tick populates the channel; re-armed by
-- the PERIOD_CHANGED / DAY_CHANGED subscriptions (see tick). Cleared the moment a sweep is started.
VDT.MapLayers.dirty = true
VDT.MapLayers.subscribed = false -- one-shot guard for the message-center subscription
-- Last completed model PER PLANE (layer id -> model); each plane's channel collects its own entry.
-- Held per plane rather than as one model so a sweep or patch can replace the planes it touched and
-- leave the rest -- including their files -- exactly as they were.
VDT.MapLayers.models = {}
VDT.MapLayers.catalogue = nil -- index.json's model; built once the world size resolves (see tick)
VDT.MapLayers.catalogueTimerMs = 0 -- accumulates dt toward the next offered-layer recheck
VDT.MapLayers.warnedPfUnreachable = false -- one-shot guard for the Precision Farming visibility warning
-- Layer ids something is actually looking at (id -> true), set by the setMapLayers command -- the
-- server sends the union of what its connected dashboards have selected. EMPTY BY DEFAULT, and empty
-- means this channel does nothing at all: no sweep, no patch, no audit, no writes. The dashboard shows
-- one overlay at a time, so with the Precision Farming planes on top of these three, classifying and
-- encoding the ones nobody is looking at would be nearly the whole cost of the channel.
VDT.MapLayers.subscribedLayers = {}
-- Retained after each full sweep so between-sweep patches reuse its classification state + row tables;
-- patchTimerMs accumulates dt toward PATCH_INTERVAL_MS. nil until the first sweep completes.
VDT.MapLayers.patchCtx = nil
VDT.MapLayers.patchTimerMs = 0
-- Accumulates dt toward AUDIT_INTERVAL_MS. Driven to a negative value after an audit trips, which is
-- how AUDIT_BACKOFF_MS is spent (see maybeAudit).
VDT.MapLayers.auditTimerMs = 0
-- Accumulates dt toward REVISION_POLL_MS. revisionQuietMs is nil while no repaint is pending, else how
-- long the revisions have stood still since the last one moved (see maybeWatchRevisions).
VDT.MapLayers.revisionTimerMs = 0
VDT.MapLayers.revisionQuietMs = nil

-- Largest value a cell can carry: one byte per cell on the wire (see encodeRow).
local MAX_WIRE_VALUE = 255

-- Every plane, as a wanted-set (see classifyCell). Only for a ctx that carries no set of its own.
local ALL_LAYERS = {}
for _, layer in ipairs(VDT.MapLayers.LAYERS) do
  ALL_LAYERS[layer.id] = true
end

-- Wire values for the "growth" plane. These are our own wire vocabulary, not
-- MapOverlayGenerator.GROWTH_STATE_INDEX (that enum keys the game's own UI filter checkboxes and has
-- no bearing on how we encode a cell).
local GROWTH_NONE = 0
local GROWTH_CULTIVATED = 1
local GROWTH_STUBBLE_TILLAGE = 2
local GROWTH_SEEDBED = 3
local GROWTH_PLOWED = 4
local GROWTH_GRADIENT_BASE = 9 -- + gradient index (1..#GROWTH_GRADIENT_COLORS) => 10..17
local GROWTH_TOPPING = 20
local GROWTH_HARVEST = 21
local GROWTH_CUT = 22
local GROWTH_WITHERED = 23

-- Wire values for the "soil" plane. Weeds and stones each get a fixed band; a color group beyond its
-- band is CLAMPED to the last value in it (see classifySoil) rather than allowed to run past, which
-- would silently re-label a weed cell as a stone one (or as needs-plowing). Base-game weed/stone
-- systems define ~3 groups each, so the clamp is headroom for a soil mod, not a live concern: the
-- cost is that the two most severe groups would share the most-severe color.
local SOIL_NONE = 0
local SOIL_WEED_BASE = 1 -- + weed color group index (1-based) => 1..9
local SOIL_WEED_MAX_GROUPS = 9
local SOIL_STONE_BASE = 10 -- + stone color group index (1-based) => 10..19
local SOIL_STONE_MAX_GROUPS = 10
local SOIL_NEEDS_PLOWING = 20
local SOIL_NEEDS_LIME = 21
local SOIL_MULCHED = 22
local SOIL_FERTILIZED_BASE = 30 -- + spray level (1..maxSprayLevel) => 31..

-- Semantic kind per legend entry -- what a value MEANS, as opposed to what it is called (`label`,
-- which is localized) or which number carries it (`v`, which is this module's private vocabulary and
-- renumbering it must stay a mod-internal matter).
--
-- This exists so a consumer can group a plane's cells by meaning without hardcoding our wire values.
-- Reading them from the other side would make an internal enumeration a cross-subsystem contract by
-- accident: inserting a value between two existing ones is a one-line change here and a silent
-- misclassification there. Matching on `label` is worse still -- it is whatever language the player
-- runs the game in.
--
-- The tokens are OURS, not the game's: they name the states a field can be in, deliberately coarser
-- than the wire values (the eight growing-gradient steps are all `growing`, every fertilized level is
-- `fertilized`). A consumer that wants the finer detail still has `v`.
--
-- There is no token for "nothing here": wire value 0 is never recorded as `seen`, so it never gets a
-- legend entry to carry one. A consumer reads the absence of a cell's value from the legend, not a
-- kind.
local LEGEND_KIND = {
  CULTIVATED = "cultivated",
  STUBBLE = "stubble",
  SEEDBED = "seedbed",
  PLOWED = "plowed",
  GROWING = "growing",
  TOPPING = "topping",
  HARVEST = "harvest",
  CUT = "cut",
  WITHERED = "withered",
  CROP = "crop", -- the crops plane: every entry is a fruit type, told apart by `label`
  WEED = "weed",
  STONE = "stone",
  NEEDS_PLOWING = "needsPlowing",
  NEEDS_LIME = "needsLime",
  MULCHED = "mulched",
  FERTILIZED = "fertilized",
}

-- Color constants transcribed from MapOverlayGenerator.lua (linear RGB), keyed [false]/[true] exactly
-- as the game keys them: the game ships a second palette for its colorblind mode, and the overlay is
-- supposed to look like the in-game map whichever the player has chosen. Which set a sweep uses is
-- snapshotted on its ctx (see startSweep); converted to sRGB hex on use via
-- VDT.MapExporter.linearToSrgbHex, same as every other color this mod exports.
--
-- Note the colorblind growing gradient is SHORTER (4 steps, not 8) -- the game trades resolution for
-- distinguishability there, and so do we: the gradient's wire values are computed against whichever
-- palette is active (see classifyGrowthFromFruit), which is why changing the setting re-sweeps rather
-- than just re-coloring.
local GROWTH_GRADIENT_COLORS = {
  [false] = {
    { 0.227, 0.5711, 0.0176 },
    { 0.1683, 0.4678, 0.0152 },
    { 0.1221, 0.3813, 0.013 },
    { 0.0823, 0.3006, 0.011 },
    { 0.0529, 0.2346, 0.0091 },
    { 0.0296, 0.1746, 0.0075 },
    { 0.0144, 0.1248, 0.006 },
    { 0.0048, 0.0844, 0.0048 },
  },
  [true] = {
    { 1, 0.9473, 0.227 },
    { 1, 0.9046, 0.013 },
    { 0.5583, 0.4735, 0.007 },
    { 0.2122, 0.1779, 0.0027 },
  },
}
local COLOR_HARVEST_READY = { [false] = { 0.7758, 0.3095, 0.013 }, [true] = { 0.0561, 0.1384, 0.5841 } }
-- The one color the game does NOT vary: getDisplayGrowthStates hands FRUIT_COLOR_CUT to both modes.
local COLOR_CUT = { [false] = { 0.2647, 0.1038, 0.358 }, [true] = { 0.2647, 0.1038, 0.358 } }
local COLOR_WITHERED = { [false] = { 0.1441, 0.0452, 0.0123 }, [true] = { 0.1195, 0.1144, 0.0908 } }
local COLOR_TOPPING = { [false] = { 0.7011, 0.0452, 0.0123 }, [true] = { 0.3231, 0.3467, 0.4621 } }
local COLOR_CULTIVATED = { [false] = { 0.0967, 0.3758, 0.7084 }, [true] = { 0.2918, 0.3564, 0.7011 } }
local COLOR_STUBBLE_TILLAGE = { [false] = { 0.1967, 0.4758, 0.3084 }, [true] = { 0.3918, 0.4564, 0.3011 } }
local COLOR_SEEDBED = { [false] = { 0.0815, 0.6584, 0.4198 }, [true] = { 0.6795, 0.6867, 0.7231 } }
local COLOR_PLOWED = { [false] = { 0.0908, 0.0467, 0.0865 }, [true] = { 0.0469, 0.0484, 0.0597 } }
local COLOR_NEEDS_PLOWING = { [false] = { 0.6172, 0.051, 0.051 }, [true] = { 1, 0.8632, 0.0232 } }
local COLOR_NEEDS_LIME = { [false] = { 0.0815, 0.6584, 0.4198 }, [true] = { 0.6795, 0.6867, 0.7231 } }
-- The game ships MULCHED and PLOWED the same triplet in both palettes (FRUIT_COLOR_MULCHED ==
-- FRUIT_COLOR_PLOWED), which costs it nothing: plowed is a growth-plane state and mulched a
-- soil-plane one, so the two never appear on the same overlay. Transcribed as it is, duplication and
-- all, rather than picked apart -- the overlay is supposed to look like the game's.
local COLOR_MULCHED = { [false] = { 0.0908, 0.0467, 0.0865 }, [true] = { 0.0469, 0.0484, 0.0597 } }
local FERTILIZED_COLORS = {
  [false] = {
    { 0.0595, 0.2086, 0.8227 },
    { 0.0091, 0.0931, 0.5841 },
    { 0.0018, 0.0382, 0.2961 },
  },
  [true] = {
    { 0.0976, 0.2086, 0.8148 },
    { 0.0086, 0.0976, 0.5776 },
    { 0, 0.0409, 0.2918 },
  },
}

-- Fixed-value legend entries: l10n key (mirrors MapOverlayGenerator.L10N_SYMBOL), an English fallback
-- for when g_i18n can't resolve it, and the color. Gradient/fertilized/weed/stone entries are built
-- separately since their color (and, for weed/stone, label) depends on sweep context.
local GROWTH_LABELS = {
  [GROWTH_CULTIVATED] = {
    key = "ui_growthMapCultivated",
    fallback = "Cultivated",
    color = COLOR_CULTIVATED,
    kind = LEGEND_KIND.CULTIVATED,
  },
  [GROWTH_STUBBLE_TILLAGE] = {
    key = "ui_growthMapStubbleTillage",
    fallback = "Stubble tillage",
    color = COLOR_STUBBLE_TILLAGE,
    kind = LEGEND_KIND.STUBBLE,
  },
  [GROWTH_SEEDBED] = {
    key = "ui_growthMapSeedbed",
    fallback = "Seedbed",
    color = COLOR_SEEDBED,
    kind = LEGEND_KIND.SEEDBED,
  },
  [GROWTH_PLOWED] = {
    key = "ui_growthMapPlowed",
    fallback = "Plowed",
    color = COLOR_PLOWED,
    kind = LEGEND_KIND.PLOWED,
  },
  [GROWTH_TOPPING] = {
    key = "ui_growthMapReadyToPrepareForHarvest",
    fallback = "Ready to prepare",
    color = COLOR_TOPPING,
    kind = LEGEND_KIND.TOPPING,
  },
  [GROWTH_HARVEST] = {
    key = "ui_growthMapReadyToHarvest",
    fallback = "Ready to harvest",
    color = COLOR_HARVEST_READY,
    kind = LEGEND_KIND.HARVEST,
  },
  [GROWTH_CUT] = {
    key = "ui_growthMapCut",
    fallback = "Harvested",
    color = COLOR_CUT,
    kind = LEGEND_KIND.CUT,
  },
  [GROWTH_WITHERED] = {
    key = "ui_growthMapWithered",
    fallback = "Withered",
    color = COLOR_WITHERED,
    kind = LEGEND_KIND.WITHERED,
  },
}
local SOIL_LABELS = {
  [SOIL_NEEDS_PLOWING] = {
    key = "ui_growthMapNeedsPlowing",
    fallback = "Needs plowing",
    color = COLOR_NEEDS_PLOWING,
    kind = LEGEND_KIND.NEEDS_PLOWING,
  },
  [SOIL_NEEDS_LIME] = {
    key = "ui_growthMapNeedsLime",
    fallback = "Needs lime",
    color = COLOR_NEEDS_LIME,
    kind = LEGEND_KIND.NEEDS_LIME,
  },
  [SOIL_MULCHED] = {
    key = "ui_growthMapMulched",
    fallback = "Mulched",
    color = COLOR_MULCHED,
    kind = LEGEND_KIND.MULCHED,
  },
}

---sRGB hex for one of this module's linear-RGB triplet constants.
---@param color number[] {r, g, b}
---@return string
local function hex(color)
  return VDT.MapExporter.linearToSrgbHex(color[1], color[2], color[3])
end

---sRGB hex for one of the [false]/[true] keyed constants above, in the mode this sweep is exporting.
---@param colors table { [false] = {r,g,b}, [true] = {r,g,b} }
---@param colorBlind boolean
---@return string
local function modeHex(colors, colorBlind)
  return hex(colors[colorBlind == true])
end

---Whether the player has the game's colorblind mode on. Read per sweep (and snapshotted on the ctx),
---so every color in one file comes from one palette; a change re-arms a sweep (see subscribeEvents),
---because the growing gradient's wire values depend on which palette is active.
---@return boolean
local function colorBlindEnabled()
  if g_gameSettings == nil or GameSettings == nil or GameSettings.SETTING == nil then
    return false
  end
  local ok, value = pcall(g_gameSettings.getValue, g_gameSettings, GameSettings.SETTING.USE_COLORBLIND_MODE)
  return ok and value == true
end

---Localized text for an l10n key, or fallback when g_i18n is unavailable / doesn't know the key
---(getText echoes unknown keys back verbatim, which is treated the same as "unavailable").
---@param key string
---@param fallback string
---@return string
local function l10nText(key, fallback)
  if g_i18n ~= nil then
    local ok, text = pcall(g_i18n.getText, g_i18n, key)
    if ok and type(text) == "string" and text ~= "" and text ~= key then
      return text
    end
  end
  return fallback
end

---Display name for a plane, taken from the game's own map overlay selector, so a layer is labelled in
---the app exactly as the player sees it in-game (and localized). The crops entry is a format string
---there ("%s" carries the fruit filter); it's formatted empty and trimmed, as the game's own selector
---builds it.
---@param layer table an entry of VDT.MapLayers.LAYERS
---@return string
local function layerLabel(layer)
  if layer.provider ~= nil then
    return layer.provider.layerLabel(layer.def)
  end
  local text = l10nText(layer.labelKey, layer.labelFallback)
  if layer.labelFormat then
    local ok, formatted = pcall(string.format, text, "")
    text = ok and formatted or layer.labelFallback
  end
  return (string.gsub(text, "^%s*(.-)%s*$", "%1"))
end

---Whether this plane can be sampled on this map at all. Base-game planes always can; another mod's
---plane only when that mod is installed and has built its map for this save.
---@param layer table an entry of VDT.MapLayers.LAYERS
---@return boolean
local function layerAvailable(layer)
  return layer.provider == nil or layer.provider.isLayerAvailable(layer.def)
end

-- Precomputed 2-char hex for every byte value, for encodeRow. The `% 256` at the call site is a
-- backstop only: every wire value is already clamped into a byte where it is produced (see
-- MAX_WIRE_VALUE in classifyCell, and the weed/stone bands in classifySoil), so that the legend is
-- keyed on exactly the value the row encodes. Letting a value wrap here instead would strand the
-- cell with no legend entry at all -- the server renders an unlisted value fully transparent, so it
-- would vanish rather than merely take a wrong color.
local HEX = {}
for i = 0, 255 do
  HEX[i] = string.format("%02x", i)
end

---Encode a row buffer (1-based, values 0..255) as a right-trimmed hex string; an all-zero row encodes
---as "" (the decoder zero-pads short/missing rows).
---@param buf number[]
---@param n number
---@return string
function VDT.MapLayers.encodeRow(buf, n)
  local last = 0
  for i = 1, n do
    if buf[i] ~= 0 then
      last = i
    end
  end
  if last == 0 then
    return ""
  end
  local parts = {}
  for i = 1, last do
    parts[i] = HEX[buf[i] % 256]
  end
  return table.concat(parts)
end

---Decode a right-trimmed hex row (encodeRow's inverse) into buf[1..n] (0..255 each), zero-padding the
---trailing cells that encodeRow trimmed. Fills a caller-supplied buffer so scratch tables are reused.
---@param row string
---@param n number
---@param buf number[]
---@return number[] buf
function VDT.MapLayers.decodeRow(row, n, buf)
  local len = #row
  for i = 1, n do
    local p = (i - 1) * 2
    if p + 2 <= len then
      buf[i] = tonumber(string.sub(row, p + 1, p + 2), 16) or 0
    else
      buf[i] = 0
    end
  end
  return buf
end

---Color groups for a weed/stone system: state -> 1-based group index, and group index -> color
---({r,g,b,a} table, not a Color object -- these come straight from XML VECTOR_4 parsing). nil when the
---system doesn't expose a states/color table (unavailable / malformed data).
---@param system table weedSystem or stoneSystem
---@param colorBlind boolean use the system's colorblind palette
---@return table<number, number>|nil stateToGroup
---@return table<number, number[]>|nil groupColors
local function buildColorGroups(system, colorBlind)
  -- getColors returns BOTH palettes, the colorblind one second -- the same pair the game's own
  -- getDisplaySoilStates picks from.
  local ok, mapColor, mapColorBlind = pcall(system.getColors, system)
  if colorBlind and type(mapColorBlind) == "table" then
    mapColor = mapColorBlind
  end
  if not ok or type(mapColor) ~= "table" then
    return nil, nil
  end
  local stateToGroup = {}
  local groupColors = {}
  for k, data in ipairs(mapColor) do
    groupColors[k] = data.color
    if type(data.states) == "table" then
      for _, state in ipairs(data.states) do
        stateToGroup[state] = k
      end
    end
  end
  return stateToGroup, groupColors
end

---Growth-state bucket for one fruit cell, per MapOverlayGenerator:buildGrowthStateMapOverlay's
---per-state color assignment: later writes overwrite earlier
---ones for the same density-state number, and by construction the growing/topping/harvest ranges are
---mutually exclusive, so a single first-match-wins pass here is faithful as long as witheredState /
---harvestTransitions don't numerically collide with those ranges -- true for real fruit data, not
---provable from static source alone. nil when the state isn't in any bucket (caller falls back to
---ground-type classification, matching "no shown fruit" behavior).
---@param desc table fruitTypeDesc
---@param growthState number
---@param gradientCount number steps in the active growing gradient (4 colorblind, 8 otherwise)
---@return number|nil
local function classifyGrowthFromFruit(desc, growthState, gradientCount)
  if type(desc.harvestTransitions) == "table" then
    for _, cutState in pairs(desc.harvestTransitions) do
      if cutState == growthState then
        return GROWTH_CUT
      end
    end
  end
  if desc.witheredState ~= nil and desc.witheredState == growthState then
    return GROWTH_WITHERED
  end
  if
    desc.minHarvestingGrowthState >= 0
    and growthState >= desc.minHarvestingGrowthState
    and growthState <= desc.maxHarvestingGrowthState
  then
    return GROWTH_HARVEST
  end
  if
    desc.minPreparingGrowthState >= 0
    and growthState >= desc.minPreparingGrowthState
    and growthState <= desc.maxPreparingGrowthState
  then
    return GROWTH_TOPPING
  end
  local maxGrowing = desc.minHarvestingGrowthState - 1
  if desc.minPreparingGrowthState >= 0 then
    maxGrowing = math.min(maxGrowing, desc.minPreparingGrowthState - 1)
  end
  if maxGrowing > 0 and growthState >= 1 and growthState <= maxGrowing then
    local index = math.max(math.floor(gradientCount / maxGrowing * growthState), 1)
    return GROWTH_GRADIENT_BASE + index
  end
  return nil
end

---Growth-state fallback when no shown fruit applies at this cell: ground-type-only classification
---(MapOverlayGenerator's CULTIVATED/PLOWED/STUBBLE_TILLAGE/SEEDBED paint calls, which run unconditional
---of any fruit).
---@param ctx table sweep context
---@param groundTypeValue number raw FieldDensityMap.GROUND_TYPE value
---@return number
local function classifyGrowthFromGround(ctx, groundTypeValue)
  if groundTypeValue == ctx.cultivatedValue then
    return GROWTH_CULTIVATED
  end
  if groundTypeValue == ctx.plowedValue then
    return GROWTH_PLOWED
  end
  if groundTypeValue == ctx.stubbleTillageValue then
    return GROWTH_STUBBLE_TILLAGE
  end
  if groundTypeValue == ctx.seedbedValue or groundTypeValue == ctx.rolledSeedbedValue then
    return GROWTH_SEEDBED
  end
  return GROWTH_NONE
end

---Soil-state bucket for one cell, priority high->low: weeds > stones > needs-plowing > mulched >
---needs-lime > fertilized -- the order MapOverlayGenerator:buildSoilStateMapOverlay paints them in.
---Weed/stone use the raw density STATE (not the "level" FieldState reads) since that's what the
---game's color groups key on.
---@param ctx table sweep context
---@param x number world x
---@param z number world z
---@param groundTypeValue number raw FieldDensityMap.GROUND_TYPE value
---@return number
local function classifySoil(ctx, x, z, groundTypeValue)
  -- Every soil layer is a field-ground phenomenon, so a cell off any field (groundType 0) has no soil
  -- state and needs no density reads at all -- and most of the map isn't field, so this early-out is
  -- the bulk of the sweep's read savings. Faithful to the game: it masks plow/lime/spray to the
  -- groundType field mask (see MapOverlayGenerator:buildSoilStateMapOverlay), and while it doesn't
  -- field-mask weeds/stones, those density maps are only ever nonzero on fields in practice (never
  -- observed off-field). If a counterexample ever turns up, move the weed/stone blocks above this guard.
  if groundTypeValue == nil or groundTypeValue == 0 then
    return SOIL_NONE
  end

  -- No per-cell pcall on the weed/stone reads: runBatch is already pcall'd at the tick (see tick()), so
  -- an engine hiccup still aborts the sweep rather than the mod -- the per-cell guard was redundant
  -- overhead across ~GRID^2 cells. The type-checks below still degrade a garbage return to "no group".
  if ctx.weedAvailable then
    local state = ctx.weedSystem:getWeedStateAtWorldPos(x, z)
    if type(state) == "number" then
      local group = ctx.weedStateToGroup[state]
      if group ~= nil then
        return SOIL_WEED_BASE + math.min(group, SOIL_WEED_MAX_GROUPS) - 1
      end
    end
  end

  if ctx.stoneAvailable then
    local state = ctx.stoneSystem:getStoneStateAtWorldPos(x, z)
    if type(state) == "number" then
      local group = ctx.stoneStateToGroup[state]
      if group ~= nil then
        return SOIL_STONE_BASE + math.min(group, SOIL_STONE_MAX_GROUPS) - 1
      end
    end
  end

  -- The remaining checks all read the field-ground system; resolve the method + density-map ids once
  -- here rather than re-indexing ctx/FieldDensityMap on every read in the hot loop. All are past the
  -- on-field guard above, so no per-check onField test is needed (and spray, which the game also masks
  -- to fields, is now correctly field-gated too).
  local fgs = ctx.fieldGroundSystem
  local getValueAtWorldPos = fgs.getValueAtWorldPos
  local FDM = FieldDensityMap

  if ctx.plowingRequiredEnabled then
    local plowLevel = getValueAtWorldPos(fgs, FDM.PLOW_LEVEL, x, 0, z)
    if plowLevel == 0 then
      return SOIL_NEEDS_PLOWING
    end
  end

  -- Mulch sits here because that is where the game paints it: after plowing (and rolling, which we
  -- don't carry) and before lime, so a field that is both mulched and unplowed reads as needs-plowing
  -- in our overlay exactly as it does in the game's. Precision Farming leaves stubble alone, so
  -- unlike the two below this one is not gated on it.
  --
  -- The game paints state 1 exactly; we take anything above 0, which is the same thing on a stock map
  -- (the density map is one bit, so getMaxValue is 1) and the honest read on a mod that made it
  -- deeper -- partly-shredded stubble is still shredded, which is how the engine itself totals it
  -- (FSDensityMapUtil.getStubbleFactor filters on GREATER 0).
  if ctx.maxStubbleShredLevel > 0 then
    local mulchLevel = getValueAtWorldPos(fgs, FDM.STUBBLE_SHRED_LEVEL, x, 0, z)
    if type(mulchLevel) == "number" and mulchLevel >= 1 then
      return SOIL_MULCHED
    end
  end

  -- Lime + fertilizer are the two layers Precision Farming supersedes with its own soil maps, so skip
  -- them (and their reads) when PF is installed -- as the game's own HUD does. Plowing/weeds/stones,
  -- which PF leaves alone, are unaffected.
  if ctx.limeRequired and not ctx.precisionFarming then
    local limeLevel = getValueAtWorldPos(fgs, FDM.LIME_LEVEL, x, 0, z)
    if limeLevel == 0 then
      return SOIL_NEEDS_LIME
    end
  end

  if ctx.maxSprayLevel > 0 and not ctx.precisionFarming then
    local sprayLevel = getValueAtWorldPos(fgs, FDM.SPRAY_LEVEL, x, 0, z)
    if type(sprayLevel) == "number" and sprayLevel >= 1 then
      return SOIL_FERTILIZED_BASE + sprayLevel
    end
  end

  return SOIL_NONE
end

---Fruit label for the crops legend: the fill type's title (matches MapOverlayGenerator's
---getDisplayCropTypes, minus its extra fruitType->fillTypeIndex->fillType hop -- FruitTypeDesc already
---holds the fillType directly), falling back to the fruit's internal name.
---@param desc table fruitTypeDesc
---@return string
local function fruitLabel(desc)
  local ok, title = pcall(function()
    return desc.fillType ~= nil and desc.fillType.title or nil
  end)
  if ok and type(title) == "string" and title ~= "" then
    return title
  end
  return desc.name or "?"
end

---Fruit color for the crops legend: defaultMapColor is a Color object (unlike this module's own
---{r,g,b} constants), so it needs :unpack() rather than index access.
---@param desc table fruitTypeDesc
---@return string|nil
local function fruitColorHex(desc, colorBlind)
  local ok, r, g, b = pcall(function()
    -- Fruit types carry both, exactly like the constants above (MapOverlayGenerator reads
    -- defaultMapColor / colorBlindMapColor into its [false] / [true] entries).
    local color = colorBlind and desc.colorBlindMapColor or nil
    return (color or desc.defaultMapColor):unpack()
  end)
  if ok and type(r) == "number" then
    return VDT.MapExporter.linearToSrgbHex(r, g, b)
  end
  return nil
end

---Legend entry for a growth wire value: the gradient range shares one label/color-per-step, everything
---else is a fixed lookup.
---@param ctx table sweep context (for the active palette)
---@param value number
---@return table
local function growthLegendEntry(ctx, value)
  local gradient = GROWTH_GRADIENT_COLORS[ctx.colorBlind == true]
  if value > GROWTH_GRADIENT_BASE and value <= GROWTH_GRADIENT_BASE + #gradient then
    local index = value - GROWTH_GRADIENT_BASE
    -- Every step of the gradient is one class: how far along it is lives in `v`, and the palette in
    -- use decides how many steps there are (4 in colorblind mode, 8 otherwise) -- so the step index is
    -- not a stable unit to group by across two players' captures. "Growing" is.
    return {
      v = value,
      label = l10nText("ui_growthMapGrowing", "Growing"),
      color = hex(gradient[index]),
      kind = LEGEND_KIND.GROWING,
    }
  end
  local entry = GROWTH_LABELS[value]
  if entry == nil then
    -- A value we produced but cannot name. No kind either: guessing one would be worse than the
    -- consumer's own "unknown" bucket, which is at least visibly unknown.
    return { v = value, label = "?" }
  end
  return {
    v = value,
    label = l10nText(entry.key, entry.fallback),
    color = modeHex(entry.color, ctx.colorBlind),
    kind = entry.kind,
  }
end

---Legend entry for a soil wire value: weed/stone groups take their label from the system's title
---(suffixed with the group number -- the game itself only has one description per system, not per
---severity), fertilized levels share one label, everything else is a fixed lookup.
---@param ctx table sweep context
---@param value number
---@return table
local function soilLegendEntry(ctx, value)
  if value >= SOIL_WEED_BASE and value < SOIL_STONE_BASE then
    local group = value - SOIL_WEED_BASE + 1
    local color = ctx.weedGroupColors and ctx.weedGroupColors[group]
    -- Severity stays in `v` (and in the label's group suffix); the class says only "this is weed".
    return {
      v = value,
      label = ctx.weedTitle .. " " .. group,
      color = color and VDT.MapExporter.linearToSrgbHex(color[1], color[2], color[3]) or nil,
      kind = LEGEND_KIND.WEED,
    }
  end
  if value >= SOIL_STONE_BASE and value < SOIL_NEEDS_PLOWING then
    local group = value - SOIL_STONE_BASE + 1
    local color = ctx.stoneGroupColors and ctx.stoneGroupColors[group]
    return {
      v = value,
      label = ctx.stoneTitle .. " " .. group,
      color = color and VDT.MapExporter.linearToSrgbHex(color[1], color[2], color[3]) or nil,
      kind = LEGEND_KIND.STONE,
    }
  end
  if value >= SOIL_FERTILIZED_BASE then
    local level = value - SOIL_FERTILIZED_BASE
    local fertilized = FERTILIZED_COLORS[ctx.colorBlind == true]
    local color = fertilized[math.min(level, #fertilized)]
    return {
      v = value,
      label = l10nText("ui_growthMapFertilized", "Fertilized"),
      color = hex(color),
      kind = LEGEND_KIND.FERTILIZED,
    }
  end
  local entry = SOIL_LABELS[value]
  if entry == nil then
    return { v = value, label = "?" }
  end
  return {
    v = value,
    label = l10nText(entry.key, entry.fallback),
    color = modeHex(entry.color, ctx.colorBlind),
    kind = entry.kind,
  }
end

---Classify one world cell into (crops, growth, soil) wire values, and record any newly-seen legend
---entries into ctx's seen-maps. Fruit lookups are guarded: an unavailable/nil dataPlaneId or manager
---degrades to ground-type-only classification, never an error.
---@param ctx table sweep context
---@param x number world x
---@param z number world z
---@return number cropsV, number growthV, number soilV
function VDT.MapLayers.classifyCell(ctx, x, z)
  -- Which planes this cell is being classified FOR (see VDT.MapLayers.subscribedLayers). Skipping a
  -- plane skips its engine reads, which is where the cost is: crops/growth share the fruit reads and
  -- soil pays for weed/stone/plow/mulch/lime/spray on its own. A ctx with no set classifies everything --
  -- startSweep always sets one, so that's the direct callers (the specs).
  local wanted = ctx.wanted or ALL_LAYERS
  local wantCrops, wantGrowth, wantSoil = wanted.crops == true, wanted.growth == true, wanted.soil == true

  -- Ground type feeds growth's fallback classification and gates every soil read; crops comes from the
  -- fruit plane alone, so a crops-only sweep never touches it.
  local groundTypeValue = nil
  if wantGrowth or wantSoil then
    groundTypeValue = ctx.fieldGroundSystem:getValueAtWorldPos(FieldDensityMap.GROUND_TYPE, x, 0, z)
  end

  local cropsV = 0
  local growthV = nil
  local desc = nil
  local dataPlaneId = (wantCrops or wantGrowth) and ctx.dataPlaneId or nil
  if dataPlaneId ~= nil then
    local densityTypeIndex = getDensityTypeIndexAtWorldPos(dataPlaneId, x, 0, z)
    -- Memoize per raw fruit density-type: getFruitTypeByDensityTypeIndex + shownOnMap/index are pure
    -- functions of it, so each distinct fruit resolves once per sweep instead of once per cell (there
    -- are a few dozen fruit types but ~GRID^2 cells). Lazily created so a direct classifyCell call
    -- (the specs) works without a startSweep-built ctx.
    local fruitCache = ctx.fruitCache
    if fruitCache == nil then
      fruitCache = {}
      ctx.fruitCache = fruitCache
    end
    local fruit = densityTypeIndex ~= nil and fruitCache[densityTypeIndex] or nil
    if fruit == nil and densityTypeIndex ~= nil then
      local d = g_fruitTypeManager:getFruitTypeByDensityTypeIndex(densityTypeIndex)
      fruit = {
        desc = d,
        shown = d ~= nil and d.shownOnMap == true,
        -- Clamped to a byte, because that is what encodeRow can carry: the legend is keyed on this
        -- same number, so letting it exceed the range the row encodes would leave the cell with no
        -- legend entry (invisible). Needs 256+ shownOnMap fruit types on one map to ever bite; the
        -- degradation is then that those fruits share the 255th one's color, which is at least drawn.
        index = math.min((d ~= nil and d.index) or 0, MAX_WIRE_VALUE),
        growthByState = {},
      }
      fruitCache[densityTypeIndex] = fruit
    end
    if fruit ~= nil then
      desc = fruit.desc
      if fruit.shown then
        cropsV = wantCrops and fruit.index or 0
        -- The growth STATE is a second density read, and only the growth plane needs it: a crops-only
        -- sweep stops at which fruit is planted.
        local state = wantGrowth and getDensityStatesAtWorldPos(dataPlaneId, x, 0, z) or nil
        if type(state) == "number" then
          -- Memoize growth per (fruit, raw state): classifyGrowthFromFruit walks harvestTransitions on
          -- every call, so caching collapses it to a table hit for repeat pairs. `false` stores a nil
          -- result (meaning "fall through to ground-type classification"), which a table can't hold.
          local gv = fruit.growthByState[state]
          if gv == nil then
            local growthState = desc:getGrowthStateByDensityState(state)
            local computed =
              classifyGrowthFromFruit(desc, growthState, ctx.gradientCount or #GROWTH_GRADIENT_COLORS[false])
            gv = computed == nil and false or computed
            fruit.growthByState[state] = gv
          end
          if gv ~= false then
            growthV = gv
          end
        end
      end
    end
  end
  if growthV == nil then
    growthV = wantGrowth and classifyGrowthFromGround(ctx, groundTypeValue) or GROWTH_NONE
  end

  -- An unwanted plane reports its "nothing here" value rather than nil: callers store what they get,
  -- and the legend guards below are written against those values.
  local soilV = wantSoil and classifySoil(ctx, x, z, groundTypeValue) or SOIL_NONE

  local seen = ctx.seen
  if cropsV ~= 0 and seen.crops[cropsV] == nil then
    -- Every entry on this plane is the same KIND of thing -- a fruit type -- so they share one kind
    -- and are told apart by `label`. (`v` is the fruit-type index, which is map- and mod-order
    -- dependent and means nothing to a consumer.)
    seen.crops[cropsV] = {
      v = cropsV,
      label = fruitLabel(desc),
      color = fruitColorHex(desc, ctx.colorBlind),
      kind = LEGEND_KIND.CROP,
    }
  end
  if growthV ~= GROWTH_NONE and seen.growth[growthV] == nil then
    seen.growth[growthV] = growthLegendEntry(ctx, growthV)
  end
  if soilV ~= SOIL_NONE and seen.soil[soilV] == nil then
    seen.soil[soilV] = soilLegendEntry(ctx, soilV)
  end

  return cropsV, growthV, soilV
end

VDT.MapLayers.isAvailable = function()
  return g_currentMission ~= nil
    and g_currentMission.isMissionStarted == true
    and g_currentMission.fieldGroundSystem ~= nil
    and g_fruitTypeManager ~= nil
end

---A copy of the current subscription, for a sweep to hold onto.
---@return table<string, boolean>
local function wantedSnapshot()
  local wanted = {}
  for _, layer in ipairs(VDT.MapLayers.LAYERS) do
    -- Availability is part of "wanted": a subscription naming a plane this map can't produce (an app
    -- that saw Precision Farming on another save) must not make the sweep try to sample it.
    if VDT.MapLayers.subscribedLayers[layer.id] and layerAvailable(layer) then
      wanted[layer.id] = true
    end
  end
  return wanted
end

---A fresh { [layerId] = {} } table, for the per-plane row/buffer/legend state a sweep carries.
---@return table<string, table>
local function newLayerTables()
  local t = {}
  for _, layer in ipairs(VDT.MapLayers.LAYERS) do
    t[layer.id] = {}
  end
  return t
end

---Resolve the other mods' planes this sweep wants into samplers, bound to the row buffers and legend
---maps they write. Once per sweep, so the mod's internals are looked up (and its legend tables walked)
---once rather than per cell.
---@param ctx table the sweep context being built
---@return table[] { id, provider, def, sample, buf, rows, seen, legend } per wanted, available plane
local function resolveProvidedLayers(ctx)
  local resolved = {}
  for _, layer in ipairs(VDT.MapLayers.LAYERS) do
    if layer.provider ~= nil and ctx.wanted[layer.id] then
      local built = layer.provider.resolveLayer(layer.def, ctx.colorBlind)
      if built ~= nil then
        resolved[#resolved + 1] = {
          id = layer.id,
          provider = layer.provider,
          def = layer.def,
          sample = built.sample,
          legend = built.legend,
          buf = ctx.buf[layer.id],
          rows = ctx.rows[layer.id],
          seen = ctx.seen[layer.id],
        }
      end
    end
  end
  return resolved
end

---One cell's value for another mod's plane: read, clamped to what a row can carry, with anything
---unreadable degrading to "no data" rather than throwing. Also records the value's legend entry on
---first sight, which is what marks it `present` in the legend -- same rule as every other plane.
---@param plane table an entry from resolveProvidedLayers
---@param x number world x
---@param z number world z
---@return number
local function sampleProvided(plane, x, z)
  local value = plane.sample(x, z)
  if type(value) ~= "number" then
    return 0
  end
  value = math.min(math.max(math.floor(value), 0), MAX_WIRE_VALUE)
  if value ~= 0 and plane.seen[value] == nil then
    local entry = plane.legend[value]
    local color = entry ~= nil and entry.color or nil
    -- No `kind`, deliberately. LEGEND_KIND names the states a FIELD can be in; another mod's plane
    -- speaks that mod's vocabulary -- a PF measurement (pH, kg N/ha, a yield potential, a seed rate)
    -- whose meaning is the number itself, a pathogen, a risk band -- not buckets we would have to
    -- invent. A consumer reads `v` and `label` here, which is what the mod's own overview does.
    plane.seen[value] = {
      v = value,
      -- A value with no legend entry is data the mod knows and we don't (a soil mod's extra type, say):
      -- exported so the raster stays honest, labelled so it is visibly unnamed rather than absent.
      label = entry ~= nil and entry.label or "?",
      color = type(color) == "table" and #color >= 3 and hex(color) or nil,
    }
  end
  return value
end

---The mod's repaint counter for a plane, or nil when its provider keeps none (or the read failed).
---@param plane table an entry from resolveProvidedLayers
---@return any
local function revisionOf(plane)
  local revision = plane.provider.revision
  if type(revision) ~= "function" then
    return nil
  end
  local ok, value = pcall(revision, plane.def)
  return ok and value or nil
end

---Snapshot everything a sweep needs once, up front: world size, ground-type values, weed/stone
---availability + color groups, spray-level and stubble-shred caps. nil when the world size can't be
---resolved yet (the caller retries next tick).
---@return table|nil
local function startSweep()
  local sizeX, sizeZ = VDT.MapExporter.resolveWorldSize()
  if sizeX == nil then
    return nil
  end

  local mission = g_currentMission
  local fieldGroundSystem = mission.fieldGroundSystem
  local missionInfo = mission.missionInfo or {}
  -- Snapshotted once so every color in this sweep's files -- and the gradient's wire values, which
  -- depend on the palette's length -- come from one palette.
  local colorBlind = colorBlindEnabled()

  local weedSystem = mission.weedSystem
  local weedAvailable = weedSystem ~= nil and missionInfo.weedsEnabled == true
  if weedAvailable then
    local ok, hasWeed = pcall(weedSystem.getMapHasWeed, weedSystem)
    weedAvailable = ok and hasWeed == true
  end
  local weedStateToGroup, weedGroupColors
  local weedTitle = "Weeds"
  if weedAvailable then
    weedStateToGroup, weedGroupColors = buildColorGroups(weedSystem, colorBlind)
    weedAvailable = weedStateToGroup ~= nil
    local ok, title = pcall(weedSystem.getTitle, weedSystem)
    if ok and type(title) == "string" and title ~= "" then
      weedTitle = title
    end
  end

  local stoneSystem = mission.stoneSystem
  local stoneAvailable = stoneSystem ~= nil and missionInfo.stonesEnabled == true
  if stoneAvailable then
    local ok, hasStones = pcall(stoneSystem.getMapHasStones, stoneSystem)
    stoneAvailable = ok and hasStones == true
  end
  local stoneStateToGroup, stoneGroupColors
  local stoneTitle = "Stones"
  if stoneAvailable then
    stoneStateToGroup, stoneGroupColors = buildColorGroups(stoneSystem, colorBlind)
    stoneAvailable = stoneStateToGroup ~= nil
    local ok, title = pcall(stoneSystem.getTitle, stoneSystem)
    if ok and type(title) == "string" and title ~= "" then
      stoneTitle = title
    end
  end

  local maxSprayLevel = 0
  local ok, value = pcall(fieldGroundSystem.getMaxValue, fieldGroundSystem, FieldDensityMap.SPRAY_LEVEL)
  if ok and type(value) == "number" then
    maxSprayLevel = value
  end

  -- Whether this save has a stubble-shred (mulch) density map at all, asked the only way that
  -- matters: FieldGroundSystem loads it only where Platform.gameplay.useStubbleShred is set, and
  -- getMaxValue is nil for a map it never loaded -- so one read answers both the platform question
  -- and "does this map define the layer", the way maxSprayLevel does above.
  local maxStubbleShredLevel = 0
  local mulchOk, mulchMax = pcall(fieldGroundSystem.getMaxValue, fieldGroundSystem, FieldDensityMap.STUBBLE_SHRED_LEVEL)
  if mulchOk and type(mulchMax) == "number" then
    maxStubbleShredLevel = mulchMax
  end

  local ctx = {
    sizeX = sizeX,
    sizeZ = sizeZ,
    cellSize = sizeX / VDT.MapLayers.GRID_SIZE,
    row = 0,
    col = 0,
    dataPlaneId = g_fruitTypeManager:getDefaultDataPlaneId(),
    fieldGroundSystem = fieldGroundSystem,
    cultivatedValue = FieldGroundType.getValueByType(FieldGroundType.CULTIVATED),
    plowedValue = FieldGroundType.getValueByType(FieldGroundType.PLOWED),
    stubbleTillageValue = FieldGroundType.getValueByType(FieldGroundType.STUBBLE_TILLAGE),
    seedbedValue = FieldGroundType.getValueByType(FieldGroundType.SEEDBED),
    rolledSeedbedValue = FieldGroundType.getValueByType(FieldGroundType.ROLLED_SEEDBED),
    colorBlind = colorBlind,
    -- Steps in the active growing gradient, read by classifyGrowthFromFruit for every fruit cell.
    gradientCount = #GROWTH_GRADIENT_COLORS[colorBlind],
    plowingRequiredEnabled = missionInfo.plowingRequiredEnabled == true,
    limeRequired = missionInfo.limeRequired == true,
    maxSprayLevel = maxSprayLevel,
    maxStubbleShredLevel = maxStubbleShredLevel,
    -- Precision Farming replaces the base lime + fertilizer model with its own soil maps, so drop
    -- those two soil layers when it's installed (see VDT.PrecisionFarming). Captured once per sweep.
    precisionFarming = VDT.PrecisionFarming.isActive(),
    weedSystem = weedSystem,
    weedAvailable = weedAvailable,
    weedStateToGroup = weedStateToGroup,
    weedGroupColors = weedGroupColors,
    weedTitle = weedTitle,
    stoneSystem = stoneSystem,
    stoneAvailable = stoneAvailable,
    stoneStateToGroup = stoneStateToGroup,
    stoneGroupColors = stoneGroupColors,
    stoneTitle = stoneTitle,
    -- The planes this sweep is FOR, snapshotted here so the whole sweep -- and the patches and audits
    -- that run off its retained context afterwards -- works to one consistent set even if the
    -- subscription changes underneath (which drops the sweep anyway; see setSubscription).
    wanted = wantedSnapshot(),
    -- Per-plane state, keyed by layer id: the row buffer a row is classified into, the encoded rows
    -- (which the published model points AT, so a patch updates it in place), and the legend values
    -- seen. Keyed rather than named per plane so everything downstream loops over LAYERS.
    buf = newLayerTables(),
    rows = newLayerTables(),
    seen = newLayerTables(),
    -- Per-sweep classification memo: raw fruit density-type -> resolved fruit info (see classifyCell).
    fruitCache = {},
  }
  -- Bound after the tables above exist, since each resolved plane holds its own buffer/rows/legend.
  ctx.provided = resolveProvidedLayers(ctx)
  -- The revision each plane is swept AT: a repaint after this point -- even one landing mid-sweep, in
  -- rows already walked -- shows as a moved revision afterwards and earns the plane another sweep.
  for i = 1, #ctx.provided do
    local plane = ctx.provided[i]
    plane.revision = revisionOf(plane)
  end
  VDT.MapLayers.revisionQuietMs = nil
  return ctx
end

---Run up to `budget` cells of the current sweep, encoding each row as it completes.
---@param ctx table sweep context
---@param budget number
---@return boolean done sweep has covered every row
local function runBatch(ctx, budget)
  local gridSize = VDT.MapLayers.GRID_SIZE
  local halfX = ctx.sizeX / 2
  local halfZ = ctx.sizeZ / 2
  local row, col = ctx.row, ctx.col
  -- Hoisted out of the per-cell loop: these tables are fixed for the whole sweep, and this loop runs
  -- GRID_SIZE^2 times, so re-indexing ctx per cell is measurable.
  local buf, rows, wanted, provided = ctx.buf, ctx.rows, ctx.wanted, ctx.provided
  local cropsBuf, growthBuf, soilBuf = buf.crops, buf.growth, buf.soil
  local wantCrops, wantGrowth, wantSoil = wanted.crops == true, wanted.growth == true, wanted.soil == true

  for _ = 1, budget do
    if row >= gridSize then
      break
    end

    local worldX = -halfX + (col + 0.5) * ctx.cellSize
    local worldZ = -halfZ + (row + 0.5) * ctx.cellSize
    local cropsV, growthV, soilV = VDT.MapLayers.classifyCell(ctx, worldX, worldZ)
    cropsBuf[col + 1] = cropsV
    growthBuf[col + 1] = growthV
    soilBuf[col + 1] = soilV
    for i = 1, #provided do
      local plane = provided[i]
      plane.buf[col + 1] = sampleProvided(plane, worldX, worldZ)
    end

    col = col + 1
    if col >= gridSize then
      -- Only the subscribed planes are encoded: an unwanted plane's buffer holds nothing but the
      -- "nothing here" values classifyCell returned for it, and its rows table stays empty so the
      -- model published for it earlier -- pointing at the PREVIOUS sweep's rows -- is left intact.
      if wantCrops then
        rows.crops[row + 1] = VDT.MapLayers.encodeRow(cropsBuf, gridSize)
      end
      if wantGrowth then
        rows.growth[row + 1] = VDT.MapLayers.encodeRow(growthBuf, gridSize)
      end
      if wantSoil then
        rows.soil[row + 1] = VDT.MapLayers.encodeRow(soilBuf, gridSize)
      end
      for i = 1, #provided do
        local plane = provided[i]
        plane.rows[row + 1] = VDT.MapLayers.encodeRow(plane.buf, gridSize)
      end
      col = 0
      row = row + 1
    end
  end

  ctx.row, ctx.col = row, col
  return row >= gridSize
end

---Every value a plane CAN carry on this save, whether or not the sweep found it: value -> legend entry.
---The game's own map legend lists the whole vocabulary -- every crop the map grows, every growth and
---soil state the save has switched on -- and a legend that only listed what happened to be on the
---ground read to testers as "this crop is missing". So the file carries the same list, and `present`
---(see toLegend) says which of them the raster actually shows.
---
---Each plane's list follows the gates its classification follows, so a value that cannot occur on this
---save (lime with lime off, any fertilizer level under Precision Farming) is not offered either.
---@param ctx table sweep context
---@param id string layer id
---@return table<number, table>
local function possibleEntries(ctx, id)
  local entries = {}
  if id == "crops" then
    -- The game's crop legend is MapOverlayGenerator's missionFruitTypes filtered on shownOnMap, and
    -- missionFruitTypes is every fruit type the terrain has a data plane for -- which is exactly the
    -- fruit types FSBaseMission gave a terrainDataPlaneId. Keyed by the same clamped index classifyCell
    -- writes, so a planted cell finds its own entry.
    local ok, fruitTypes = pcall(function()
      return g_fruitTypeManager:getFruitTypes()
    end)
    if ok and type(fruitTypes) == "table" then
      for _, desc in ipairs(fruitTypes) do
        if desc.shownOnMap == true and desc.terrainDataPlaneId ~= nil and desc.index ~= nil then
          local v = math.min(desc.index, MAX_WIRE_VALUE)
          if v > 0 and entries[v] == nil then
            entries[v] = {
              v = v,
              label = fruitLabel(desc),
              color = fruitColorHex(desc, ctx.colorBlind),
              kind = LEGEND_KIND.CROP,
            }
          end
        end
      end
    end
  elseif id == "growth" then
    for v in pairs(GROWTH_LABELS) do
      entries[v] = growthLegendEntry(ctx, v)
    end
    -- The game lists withered only where the platform can wither at all; mirrored, and kept when the
    -- platform can't be asked (the specs), since a PC save always can.
    local gameplay = Platform ~= nil and Platform.gameplay or nil
    if gameplay ~= nil and gameplay.supportsWithering == false then
      entries[GROWTH_WITHERED] = nil
    end
    for index = 1, ctx.gradientCount or #GROWTH_GRADIENT_COLORS[false] do
      local v = GROWTH_GRADIENT_BASE + index
      entries[v] = growthLegendEntry(ctx, v)
    end
  elseif id == "soil" then
    local function add(v)
      entries[v] = soilLegendEntry(ctx, v)
    end
    if ctx.weedAvailable and ctx.weedGroupColors ~= nil then
      for group = 1, math.min(#ctx.weedGroupColors, SOIL_WEED_MAX_GROUPS) do
        add(SOIL_WEED_BASE + group - 1)
      end
    end
    if ctx.stoneAvailable and ctx.stoneGroupColors ~= nil then
      for group = 1, math.min(#ctx.stoneGroupColors, SOIL_STONE_MAX_GROUPS) do
        add(SOIL_STONE_BASE + group - 1)
      end
    end
    if ctx.plowingRequiredEnabled then
      add(SOIL_NEEDS_PLOWING)
    end
    if ctx.maxStubbleShredLevel > 0 then
      add(SOIL_MULCHED)
    end
    if ctx.limeRequired and not ctx.precisionFarming then
      add(SOIL_NEEDS_LIME)
    end
    if not ctx.precisionFarming then
      for level = 1, math.min(ctx.maxSprayLevel, MAX_WIRE_VALUE - SOIL_FERTILIZED_BASE) do
        add(SOIL_FERTILIZED_BASE + level)
      end
    end
  else
    for _, plane in ipairs(ctx.provided or {}) do
      if plane.id == id then
        for v, entry in pairs(plane.legend) do
          if type(v) == "number" and v > 0 and v <= MAX_WIRE_VALUE then
            local color = entry.color
            entries[v] = {
              v = v,
              label = entry.label,
              color = type(color) == "table" and #color >= 3 and hex(color) or nil,
            }
          end
        end
      end
    end
  end
  return entries
end

---One plane's legend: every value it can carry (see possibleEntries) plus anything the sweep saw that
---the list doesn't name, each flagged `present` when the raster holds at least one such cell, sorted by
---v. nil when empty (Json.lua can't distinguish {} from an empty array -- see MapExporter.lua's
---collect()).
---
---`present` follows ctx.seen, which only grows between full sweeps (see the patch and audit paths), so a
---value worked off the map mid-day stays present until the next sweep rebuilds it.
---@param ctx table sweep context
---@param id string layer id
---@return table[]|nil
local function toLegend(ctx, id)
  local seen = ctx.seen[id] or {}
  local list = {}
  local listed = {}
  for v, entry in pairs(possibleEntries(ctx, id)) do
    list[#list + 1] = {
      v = v,
      label = entry.label,
      color = entry.color,
      kind = entry.kind,
      present = seen[v] ~= nil,
    }
    listed[v] = true
  end
  for v, entry in pairs(seen) do
    if not listed[v] then
      list[#list + 1] = { v = v, label = entry.label, color = entry.color, kind = entry.kind, present = true }
    end
  end
  table.sort(list, function(a, b)
    return a.v < b.v
  end)
  return #list > 0 and list or nil
end

---Publish one plane's file model from the sweep that just finished. Each file is self-contained --
---it repeats the grid geometry rather than referring to the catalogue -- because the server parses
---and renders it on its own, and a raster whose cell size depended on a second file would be
---undecodable whenever the two disagreed.
---@param ctx table completed sweep context
---@param layer table an entry of VDT.MapLayers.LAYERS
---@return table model
local function layerModel(ctx, layer)
  return {
    version = tostring(VDT.MapLayers.VERSION),
    -- The frame the grid was ACTUALLY sampled in (resolveWorldSize, which prefers the HUD map's
    -- worldSizeX over mission.terrainSize), not mission.terrainSize -- the contract is "gridSize
    -- cells span terrainSize meters", so reading it from a second source would be a lie wherever
    -- the two disagree.
    terrainSize = ctx.sizeX,
    gridSize = VDT.MapLayers.GRID_SIZE,
    id = layer.id,
    legend = toLegend(ctx, layer.id),
    rows = ctx.rows[layer.id],
  }
end

local function finishSweep(ctx)
  for _, layer in ipairs(VDT.MapLayers.LAYERS) do
    -- Planes this sweep skipped keep the model (and the file) they already had -- stale, but a stale
    -- overlay the moment you switch to it beats a blank one until the next sweep lands.
    if ctx.wanted[layer.id] then
      VDT.MapLayers.models[layer.id] = layerModel(ctx, layer)
      VDT.ExportChannels.markDirty(layer.channel)
    end
  end
  -- Retain the completed context so between-sweep patches reuse its classification state (ground-type
  -- values, weed/stone systems, fruit memo) and its row tables -- each model's `rows` are those same
  -- tables, so a patch updates the live model in place. Reset the patch timer off the fresh baseline.
  VDT.MapLayers.patchCtx = ctx
  VDT.MapLayers.patchTimerMs = 0
end

---World positions {x, z} of vehicles actively working the ground -- controlled (the player's rig) or
---AI-active -- i.e. the only places the field state changes between full sweeps. Guarded/pcall'd like
---the collectors; an unreadable vehicle is just skipped.
---@return table[] list of { x = number, z = number }
local function activeVehiclePositions()
  local system = g_currentMission ~= nil and g_currentMission.vehicleSystem or nil
  if system == nil then
    return {}
  end
  local positions = {}
  for _, vehicle in ipairs(system.vehicles or {}) do
    local spec = vehicle.spec_enterable
    local active = spec ~= nil and spec.isControlled == true
    if not active then
      local okAi, isAi = pcall(vehicle.getIsAIActive, vehicle)
      active = okAi and isAi == true
    end
    if active and vehicle.rootNode ~= nil then
      local okPos, x, _, z = pcall(getWorldTranslation, vehicle.rootNode)
      if okPos and type(x) == "number" and type(z) == "number" then
        positions[#positions + 1] = { x = x, z = z }
      end
    end
  end
  return positions
end

---Re-sample the cells within PATCH_RADIUS_M of each active vehicle and patch them into the retained
---model in place, re-encoding only the touched rows. Catches player/AI tillage/harvest/fertilizing
---between full sweeps; growth advance is global and stays on the full-sweep path. Legends are refreshed
---additively (a value that vanished from a patched region lingers until the next full sweep -- harmless
----- rather than pay a full-grid rescan to prune it).
---@param ctx table the retained sweep context (VDT.MapLayers.patchCtx)
---@return table<string, boolean> changed layer ids whose rows actually changed (empty when none did)
local function runPatch(ctx)
  local changed = {}
  local positions = activeVehiclePositions()
  if #positions == 0 then
    return changed
  end

  local gridSize = VDT.MapLayers.GRID_SIZE
  local halfX, halfZ = ctx.sizeX / 2, ctx.sizeZ / 2
  local cellSize = ctx.cellSize
  local radius = math.max(1, math.ceil(VDT.MapLayers.PATCH_RADIUS_M / cellSize))

  -- Union of affected columns per row, so overlapping vehicle boxes re-sample each cell only once.
  local byRow = {}
  for _, p in ipairs(positions) do
    local centerCol = math.floor((p.x + halfX) / cellSize)
    local centerRow = math.floor((p.z + halfZ) / cellSize)
    for row = centerRow - radius, centerRow + radius do
      if row >= 0 and row < gridSize then
        local cols = byRow[row]
        if cols == nil then
          cols = {}
          byRow[row] = cols
        end
        for col = centerCol - radius, centerCol + radius do
          if col >= 0 and col < gridSize then
            cols[col] = true
          end
        end
      end
    end
  end

  local buf, rows, wanted, provided = ctx.buf, ctx.rows, ctx.wanted, ctx.provided
  local cropsBuf, growthBuf, soilBuf = buf.crops, buf.growth, buf.soil
  local wantCrops, wantGrowth, wantSoil = wanted.crops == true, wanted.growth == true, wanted.soil == true
  for row, cols in pairs(byRow) do
    VDT.MapLayers.decodeRow(rows.crops[row + 1] or "", gridSize, cropsBuf)
    VDT.MapLayers.decodeRow(rows.growth[row + 1] or "", gridSize, growthBuf)
    VDT.MapLayers.decodeRow(rows.soil[row + 1] or "", gridSize, soilBuf)
    for i = 1, #provided do
      local plane = provided[i]
      VDT.MapLayers.decodeRow(plane.rows[row + 1] or "", gridSize, plane.buf)
    end
    local worldZ = -halfZ + (row + 0.5) * cellSize
    for col in pairs(cols) do
      local worldX = -halfX + (col + 0.5) * cellSize
      local cropsV, growthV, soilV = VDT.MapLayers.classifyCell(ctx, worldX, worldZ)
      cropsBuf[col + 1] = cropsV
      growthBuf[col + 1] = growthV
      soilBuf[col + 1] = soilV
      for i = 1, #provided do
        local plane = provided[i]
        plane.buf[col + 1] = sampleProvided(plane, worldX, worldZ)
      end
    end
    -- Only overwrite (and flag a write) when a cell actually changed: a vehicle driving over a road or
    -- already-classified field re-samples the same values, and re-encoding/rewriting/re-rendering the
    -- whole file for an unchanged raster is exactly the cost that shows up in the profiler. Comparing
    -- the re-encoded row to the stored one costs one string compare per touched row.
    --
    -- Compared and flagged PER PLANE, which is what the file split buys: a field operation touches one
    -- or two of the three (fertilizing moves soil alone, cultivating leaves crops alone), so the planes
    -- it didn't touch are neither re-published nor re-rendered. Under one combined file any single
    -- changed cell rewrote all three.
    --
    -- Unsubscribed planes are skipped here as they were in the sweep: classifyCell didn't read them,
    -- so their buffers hold zeros that would encode an empty row over the retained raster.
    if wantCrops then
      local newCrops = VDT.MapLayers.encodeRow(cropsBuf, gridSize)
      if newCrops ~= rows.crops[row + 1] then
        rows.crops[row + 1] = newCrops
        changed.crops = true
      end
    end
    if wantGrowth then
      local newGrowth = VDT.MapLayers.encodeRow(growthBuf, gridSize)
      if newGrowth ~= rows.growth[row + 1] then
        rows.growth[row + 1] = newGrowth
        changed.growth = true
      end
    end
    if wantSoil then
      local newSoil = VDT.MapLayers.encodeRow(soilBuf, gridSize)
      if newSoil ~= rows.soil[row + 1] then
        rows.soil[row + 1] = newSoil
        changed.soil = true
      end
    end
    -- Other mods' planes patch on the same terms. They move for different reasons than the base ones
    -- -- nitrogen on a fertilizer pass, yield only under a harvester, soil type never, a fungicide's
    -- cover under a sprayer -- which is exactly the case the per-plane comparison exists for.
    for i = 1, #provided do
      local plane = provided[i]
      local encoded = VDT.MapLayers.encodeRow(plane.buf, gridSize)
      if encoded ~= plane.rows[row + 1] then
        plane.rows[row + 1] = encoded
        changed[plane.id] = true
      end
    end
  end

  -- Refresh only the changed planes' legends: they're additive (classifyCell records into ctx.seen as
  -- it goes), so a plane whose rows didn't move can't have gained an entry that matters.
  for id in pairs(changed) do
    local model = VDT.MapLayers.models[id]
    if model ~= nil then
      model.legend = toLegend(ctx, id)
    end
  end
  return changed
end

---Throttled between-sweep patch: accumulate dt, and every PATCH_INTERVAL_MS re-sample around active
---vehicles. Contained in a pcall (like the sweep batch) so an engine read can't take down the update
---loop. Only marks the channel dirty when something was actually patched.
---@param debugger GrisuDebug
---@param dt number? frame delta in ms
local function maybePatch(debugger, dt)
  if VDT.MapLayers.patchCtx == nil then
    return -- no completed sweep to patch yet
  end
  if type(dt) == "number" then
    VDT.MapLayers.patchTimerMs = VDT.MapLayers.patchTimerMs + dt
  end
  if VDT.MapLayers.patchTimerMs < VDT.MapLayers.PATCH_INTERVAL_MS then
    return
  end
  VDT.MapLayers.patchTimerMs = 0

  local ok, changed = pcall(runPatch, VDT.MapLayers.patchCtx)
  if not ok then
    debugger:error("mapLayers channel: patch failed (%s)", tostring(changed))
    return
  end
  for _, layer in ipairs(VDT.MapLayers.LAYERS) do
    if changed[layer.id] then
      VDT.ExportChannels.markDirty(layer.channel)
    end
  end
end

---Value stored for one cell, read straight out of its encoded row. Deliberately not decodeRow: an
---audit touches scattered single cells, and decoding a whole 512-cell row to look at one of them
---would cost more than the engine read being verified.
---@param rows string[] a layer's encoded rows
---@param row number 0-based
---@param col number 0-based
---@return number
local function storedCell(rows, row, col)
  local s = rows[row + 1]
  if s == nil then
    return 0
  end
  local p = col * 2
  if p + 2 > #s then
    return 0 -- encodeRow right-trims, so anything past the end is a zero cell
  end
  return tonumber(string.sub(s, p + 1, p + 2), 16) or 0
end

---Re-sample a stratified sample of the grid and report whether the world still matches the retained
---model. Returns on the FIRST disagreement: the answer is "resweep or not", and one stale cell is
---already the whole answer -- there is nothing to gain from sampling the rest.
---@param ctx table the retained sweep context (VDT.MapLayers.patchCtx)
---@return boolean stale
local function runAudit(ctx)
  local gridSize = VDT.MapLayers.GRID_SIZE
  local total = gridSize * gridSize
  local budget = math.min(VDT.MapLayers.AUDIT_CELLS, total)
  local stratum = total / budget
  local halfX, halfZ = ctx.sizeX / 2, ctx.sizeZ / 2
  local cellSize = ctx.cellSize

  for i = 0, budget - 1 do
    local index = math.min(math.floor(i * stratum + math.random() * stratum), total - 1)
    local row = math.floor(index / gridSize)
    local col = index % gridSize
    local worldX = -halfX + (col + 0.5) * cellSize
    local worldZ = -halfZ + (row + 0.5) * cellSize
    -- classifyCell records anything newly seen into ctx's legend maps, so a stale cell can leave one
    -- entry behind that no row references. Harmless (an unlisted value renders transparent, a listed
    -- one that never appears just isn't drawn) and the resweep this triggers rebuilds them anyway.
    -- Only the planes this sweep actually read are compared: classifyCell reports 0 for the rest, and
    -- an unswept plane's rows are empty, so including them would compare nothing against nothing.
    local cropsV, growthV, soilV = VDT.MapLayers.classifyCell(ctx, worldX, worldZ)
    local rows, wanted = ctx.rows, ctx.wanted
    if
      (wanted.crops and cropsV ~= storedCell(rows.crops, row, col))
      or (wanted.growth and growthV ~= storedCell(rows.growth, row, col))
      or (wanted.soil and soilV ~= storedCell(rows.soil, row, col))
    then
      return true
    end
    -- Other mods' planes are streamed to a client like every other density map (or rebuilt there from
    -- synced state), so they go stale the same way and are audited the same way.
    for i = 1, #ctx.provided do
      local plane = ctx.provided[i]
      if sampleProvided(plane, worldX, worldZ) ~= storedCell(plane.rows, row, col) then
        return true
      end
    end
  end
  return false
end

---Whether the staleness audit is worth running. Singleplayer reads the authoritative density maps
---directly, so the retained model can only go stale where this module already looks (growth, via the
---event resweep; player/AI work, via the patch) -- an audit there would buy nothing and its cost is a
---full resweep. A client's maps arrive in bandwidth-limited batches instead, which is the case the
---audit exists for, and it doubles there as the only thing that notices ANOTHER player's work.
---@return boolean
local function shouldAudit()
  local info = g_currentMission ~= nil and g_currentMission.missionDynamicInfo or nil
  return info ~= nil and info.isMultiplayer == true
end

---Throttled staleness audit: every AUDIT_INTERVAL_MS of idle time, verify a sample of the grid and arm
---a full resweep if the world has moved on. pcall'd like the sweep batch and the patch, so an engine
---read can't take down the update loop.
---@param debugger GrisuDebug
---@param dt number? frame delta in ms
local function maybeAudit(debugger, dt)
  if VDT.MapLayers.patchCtx == nil or not shouldAudit() then
    return -- nothing to compare against yet, or singleplayer
  end
  if type(dt) == "number" then
    VDT.MapLayers.auditTimerMs = VDT.MapLayers.auditTimerMs + dt
  end
  if VDT.MapLayers.auditTimerMs < VDT.MapLayers.AUDIT_INTERVAL_MS then
    return
  end
  VDT.MapLayers.auditTimerMs = 0

  local ok, stale = pcall(runAudit, VDT.MapLayers.patchCtx)
  if not ok then
    debugger:error("mapLayers channel: audit failed (%s)", tostring(stale))
    return
  end
  if stale then
    VDT.MapLayers.dirty = true
    -- Start the next audit a full backoff away, not one interval: on a client that is still streaming
    -- the map in, the very next audit would trip again the moment this resweep lands, and the channel
    -- would do nothing but resweep for the whole join phase.
    VDT.MapLayers.auditTimerMs = VDT.MapLayers.AUDIT_INTERVAL_MS - VDT.MapLayers.AUDIT_BACKOFF_MS
    debugger:debug("mapLayers channel: audit found stale cells, resweeping")
  end
end

---Throttled repaint watch for the planes another mod repaints on its own schedule: the disease map's
---outbreaks are painted one field per frame after a day change, and its risk bands at a period change
---or whenever the mod re-rates a field -- neither of which our own PERIOD/DAY resweep is ordered
---against. Every REVISION_POLL_MS of idle time, compare each swept plane's revision with the one it was
---swept at; a resweep is armed once they have stood still for REVISION_SETTLE_MS (see the constants).
---A few table reads per poll, and nothing at all while no such plane is subscribed.
---@param debugger GrisuDebug
---@param dt number? frame delta in ms
local function maybeWatchRevisions(debugger, dt)
  local ctx = VDT.MapLayers.patchCtx
  if ctx == nil or ctx.provided == nil or #ctx.provided == 0 or type(dt) ~= "number" then
    return
  end
  VDT.MapLayers.revisionTimerMs = VDT.MapLayers.revisionTimerMs + dt
  if VDT.MapLayers.revisionTimerMs < VDT.MapLayers.REVISION_POLL_MS then
    return
  end
  local elapsed = VDT.MapLayers.revisionTimerMs
  VDT.MapLayers.revisionTimerMs = 0

  local moved = false
  for i = 1, #ctx.provided do
    local plane = ctx.provided[i]
    local revision = revisionOf(plane)
    if revision ~= nil and revision ~= plane.revision then
      plane.revision = revision
      moved = true
    end
  end
  if moved then
    VDT.MapLayers.revisionQuietMs = 0
    return
  end
  if VDT.MapLayers.revisionQuietMs == nil then
    return -- nothing pending
  end
  VDT.MapLayers.revisionQuietMs = VDT.MapLayers.revisionQuietMs + elapsed
  if VDT.MapLayers.revisionQuietMs >= VDT.MapLayers.REVISION_SETTLE_MS then
    VDT.MapLayers.revisionQuietMs = nil
    VDT.MapLayers.dirty = true
    debugger:debug("mapLayers channel: a mod repainted its map, resweeping")
  end
end

-- MessageCenter invokes callback(target, ...); flag that a resweep is wanted. The sweep itself runs
-- over the following ticks (not synchronously here), so it doesn't matter that our PERIOD_CHANGED
-- handler may run before GrowthSystem's -- by the time the sweep reads the maps, growth has advanced.
function VDT.MapLayers.markDirty()
  VDT.MapLayers.dirty = true
end

---Whether any plane is subscribed. Empty means the channel is idle: no viewer, or every viewer with
---the ground overlay switched off.
---@return boolean
local function anySubscribed()
  return next(VDT.MapLayers.subscribedLayers) ~= nil
end

---Republish the catalogue with the current subscription, so what this mod is sweeping is READABLE
---rather than only ever told to it.
---
---The subscription is session state that starts empty, and the command channel is one-way and lossy
---by design: the mod deletes commands.xml at every map load (see VDTelemetry:loadMap), so a
---subscription the server sent before this session started was thrown away unread -- and the server,
---which only writes when its side changes, would have no reason to ever say it again. Reporting the
---active set turns that into something the server can reconcile against.
local function republishCatalogue()
  local catalogue = VDT.MapLayers.catalogue
  if catalogue == nil then
    return -- not built yet; publishCatalogue will pick the current subscription up
  end
  for _, entry in ipairs(catalogue.layers) do
    entry.active = VDT.MapLayers.subscribedLayers[entry.id] == true
  end
  VDT.ExportChannels.markDirty(VDT.MapLayers.CHANNEL)
end

---Set which planes are being looked at (the setMapLayers command, carrying the server's union over its
---connected dashboards). Absolute, not a delta -- like every other control, so a lost or duplicated
---command is self-correcting rather than leaving the mod sweeping a plane nobody asked for.
---
---A change arms a full resweep and drops any sweep in flight: the in-flight one was walking the
---previous set, so finishing it would publish a plane that is no longer wanted while the newly wanted
---one waited for the sweep after it. The planes that drop out keep their last model AND their file, so
---switching back shows that raster immediately while the resweep runs, rather than a blank map.
---@param ids string[] layer ids
---@param debugger GrisuDebug
function VDT.MapLayers.setSubscription(ids, debugger)
  local wanted = {}
  for _, id in ipairs(ids or {}) do
    if ALL_LAYERS[id] then
      wanted[id] = true
    elseif debugger ~= nil then
      debugger:warn("mapLayers channel: ignoring unknown layer id %s", tostring(id))
    end
  end

  local changed = false
  for id in pairs(ALL_LAYERS) do
    if (wanted[id] == true) ~= (VDT.MapLayers.subscribedLayers[id] == true) then
      changed = true
    end
  end
  if not changed then
    return
  end

  VDT.MapLayers.subscribedLayers = wanted
  VDT.MapLayers.sweep = nil
  VDT.MapLayers.dirty = anySubscribed()
  republishCatalogue()
  if debugger ~= nil then
    local names = {}
    for id in pairs(wanted) do
      names[#names + 1] = id
    end
    table.sort(names)
    debugger:debug("mapLayers channel: subscribed to [%s]", table.concat(names, ", "))
  end
end

-- Lazy subscribe to the events that change this channel's data: growth advances on PERIOD_CHANGED
-- (GrowthSystem's own trigger), and DAY_CHANGED gives a regular in-game cadence so player tillage /
-- harvest during a day is picked up at the next day rollover. Both are base-game messages, guarded
-- anyway (fail-soft house rule). One-shot: the message ids exist once the game is loaded.
local function subscribeEvents()
  if VDT.MapLayers.subscribed then
    return
  end
  if MessageType == nil or g_messageCenter == nil then
    return
  end
  for _, message in ipairs({ "PERIOD_CHANGED", "DAY_CHANGED" }) do
    if MessageType[message] ~= nil then
      g_messageCenter:subscribe(MessageType[message], VDT.MapLayers.markDirty, VDT.MapLayers)
    end
  end
  -- Colorblind mode decides both the colors and (through the gradient's length) the growth plane's
  -- wire values, so a toggle has to re-sweep rather than wait for the next in-game day -- the player
  -- flipped that switch to see a difference now. SETTING_CHANGED is a table keyed by setting id.
  if type(MessageType.SETTING_CHANGED) == "table" and GameSettings ~= nil and GameSettings.SETTING ~= nil then
    local message = MessageType.SETTING_CHANGED[GameSettings.SETTING.USE_COLORBLIND_MODE]
    if message ~= nil then
      g_messageCenter:subscribe(message, VDT.MapLayers.markDirty, VDT.MapLayers)
    end
  end
  VDT.MapLayers.subscribed = true
end

---Build and publish the catalogue (index.json) once per session: the planes this map offers plus the
---grid geometry they share. Deliberately independent of the sweep -- it is what tells the app a layer
---EXISTS, so it has to be there before (and whether or not) any raster for that layer has been swept.
---Retried every tick until the world size resolves, which is the only thing that can fail here.
---Ids of every plane this map can currently produce, in wire order.
---@return string[]
local function availableLayerIds()
  local ids = {}
  for _, layer in ipairs(VDT.MapLayers.LAYERS) do
    if layerAvailable(layer) then
      ids[#ids + 1] = layer.id
    end
  end
  return ids
end

---Whether the published catalogue already lists exactly these planes.
---@param ids string[]
---@return boolean
local function catalogueLists(ids)
  local catalogue = VDT.MapLayers.catalogue
  if catalogue == nil or #catalogue.layers ~= #ids then
    return false
  end
  for i, id in ipairs(ids) do
    if catalogue.layers[i].id ~= id then
      return false
    end
  end
  return true
end

---@param debugger GrisuDebug
---@param dt number? frame delta in ms
local function publishCatalogue(debugger, dt)
  -- Once a catalogue is out, the recheck below is throttled: it exists only to catch a value map that
  -- appears late (Precision Farming building its maps after our first tick), which is a one-off during
  -- load, while this runs on every frame for the rest of the session. Walking eight layers through
  -- PF's env every frame is exactly the kind of idle cost that shows up in the script profiler.
  if VDT.MapLayers.catalogue ~= nil then
    if type(dt) == "number" then
      VDT.MapLayers.catalogueTimerMs = VDT.MapLayers.catalogueTimerMs + dt
    end
    if VDT.MapLayers.catalogueTimerMs < VDT.MapLayers.CATALOGUE_RECHECK_MS then
      return
    end
    VDT.MapLayers.catalogueTimerMs = 0
  end
  -- Rechecked every tick rather than built once, because we don't control when a plane's data source
  -- appears: Precision Farming builds its value maps during mission load, and taking the first tick's
  -- answer as final would mean a plane that wasn't ready yet is missing for the whole session -- with
  -- no error, and nothing that would ever revisit it. The check is a handful of table reads; the
  -- rebuild only happens when the offered set actually changes.
  local ids = availableLayerIds()
  if catalogueLists(ids) then
    return
  end
  -- Said once, because it is the failure that looks like nothing at all: Precision Farming installed,
  -- its planes silently missing from the app's layer list. The usual cause is mod-environment
  -- isolation (see VDT.PrecisionFarming), which no amount of staring at the app would reveal.
  if VDT.PrecisionFarming.isUnreachable() and not VDT.MapLayers.warnedPfUnreachable then
    VDT.MapLayers.warnedPfUnreachable = true
    debugger:warn("mapLayers channel: Precision Farming is loaded but unreachable; its layers are off")
  end
  local sizeX = VDT.MapExporter.resolveWorldSize()
  if sizeX == nil then
    return
  end
  -- Only the planes this map can actually produce: with Precision Farming absent (or a value map it
  -- didn't build for this save) its planes are not layers at all here, so the app never offers them
  -- and the server never asks for them.
  local layers = {}
  for _, layer in ipairs(VDT.MapLayers.LAYERS) do
    if layerAvailable(layer) then
      layers[#layers + 1] = {
        id = layer.id,
        label = layerLabel(layer),
        active = VDT.MapLayers.subscribedLayers[layer.id] == true,
      }
    end
  end
  if #layers == 0 then
    return -- nothing to offer yet; the world size resolved but no plane is readable
  end
  VDT.MapLayers.catalogue = {
    version = tostring(VDT.MapLayers.VERSION),
    terrainSize = sizeX,
    gridSize = VDT.MapLayers.GRID_SIZE,
    layers = layers,
  }
  VDT.ExportChannels.markDirty(VDT.MapLayers.CHANNEL)
end

---Advance the current sweep, one CELLS_PER_FRAME batch per tick, starting a fresh sweep when one is
---wanted (dirty). Gated on export being enabled -- tick still runs while export is off (ExportChannels
---.tick has no such gate), so this bails early rather than burning CPU on a sweep never written.
---@param debugger GrisuDebug
---@param dt number? frame delta in ms (drives only the between-sweep patch throttle; full-sweep cadence
---is event-driven, see subscribeEvents)
function VDT.MapLayers.tick(debugger, dt)
  if g_vdTelemetry == nil or g_vdTelemetry.exportEnabled ~= true then
    return
  end
  if not VDT.MapLayers.isAvailable() then
    return
  end

  subscribeEvents()
  -- Before the subscription gate: the catalogue is what tells the app which layers it CAN subscribe
  -- to, so waiting for a subscription to publish it would deadlock the two.
  publishCatalogue(debugger, dt)

  if not anySubscribed() then
    -- Nothing is looking at any plane. Not a pause -- there is no work to catch up on later, since a
    -- subscription arriving arms its own resweep (setSubscription). An event that fired meanwhile has
    -- left `dirty` set, and that resweep will honour it.
    return
  end

  if VDT.MapLayers.sweep == nil then
    if not VDT.MapLayers.dirty then
      -- No full sweep wanted; keep the overlay fresh around active vehicles between sweeps, and check
      -- (multiplayer only) that the rest of the map still matches what we last read.
      maybePatch(debugger, dt)
      maybeAudit(debugger, dt)
      maybeWatchRevisions(debugger, dt)
      return
    end
    VDT.MapLayers.sweep = startSweep()
    if VDT.MapLayers.sweep == nil then
      return -- world size not resolvable yet; still dirty, retry next frame
    end
    VDT.MapLayers.dirty = false -- claimed; a later event re-arms it
    if next(VDT.MapLayers.sweep.wanted) == nil then
      -- Subscribed, but to nothing this map can produce (a Precision Farming plane on a save without
      -- PF). anySubscribed() above can't see that -- it doesn't know availability, and asking it to
      -- would put a walk of every layer back on the per-frame path. Caught here instead, once per
      -- dirty event, before the sweep walks GRID_SIZE^2 cells to classify nothing.
      VDT.MapLayers.sweep = nil
      return
    end
  end

  local ok, doneOrErr = pcall(runBatch, VDT.MapLayers.sweep, VDT.MapLayers.CELLS_PER_FRAME)
  if not ok then
    debugger:error("mapLayers channel: sweep batch failed (%s)", tostring(doneOrErr))
    VDT.MapLayers.sweep = nil
    -- Leave dirty false: a deterministic per-cell error would otherwise tight-loop restarting the
    -- sweep every frame. The next PERIOD/DAY event re-arms it.
    return
  end
  if doneOrErr then
    finishSweep(VDT.MapLayers.sweep)
    VDT.MapLayers.sweep = nil
  end
end

---@return table|nil the catalogue model (index.json), nil until the world size resolves
function VDT.MapLayers.collect()
  return VDT.MapLayers.catalogue
end

---@param id string layer id
---@return table|nil that plane's last completed model, nil before its first sweep finishes
function VDT.MapLayers.collectLayer(id)
  return VDT.MapLayers.models[id]
end

---The profile switched this channel off (see ExportChannels.setProfile): tick() stops being called,
---so an in-progress sweep would freeze mid-grid and then resume whenever the profile comes back up,
---finishing a raster that is half pre-gap and half post-gap. Throw the partial sweep away and re-arm
---instead, so re-enabling starts a clean one. The completed models + patchCtx are kept: they're the
---baseline the app is already showing, and they stay valid. Their files go, though -- each plane's
---isAvailable asks whether this channel is enabled, so the profile change's own cleanup pass drops
---them (see VDTelemetry:setProfile).
function VDT.MapLayers.onDisabled()
  VDT.MapLayers.sweep = nil
  VDT.MapLayers.dirty = true
  VDT.MapLayers.auditTimerMs = 0
  VDT.MapLayers.revisionTimerMs = 0
  VDT.MapLayers.revisionQuietMs = nil
end

-- Self-register the channels (see ExportChannels). This is the mod's most expensive channel by a wide
-- margin -- a full sweep is GRID_SIZE^2 engine density-map reads, and each plane's write is ~0.5 MB of
-- raster -- so it's the one gated on the performance profile: off under "low", where the whole point
-- of the preset is to keep the mod out of the frame budget.
--
-- The driver channel writes the catalogue and owns the tick (i.e. the sweep), so the sweep runs on the
-- driver's enable state rather than on any one plane's.
VDT.ExportChannels.register({
  name = VDT.MapLayers.CHANNEL,
  fileName = VDT.MapLayers.FILE_NAME,
  isAvailable = VDT.MapLayers.isAvailable,
  collect = VDT.MapLayers.collect,
  tick = VDT.MapLayers.tick,
  minProfile = "medium",
  onDisabled = VDT.MapLayers.onDisabled,
})

-- One channel per plane, hidden from the settings UI: they are parts of the one "mapLayers" feature,
-- so they follow the driver's toggle (isEnabled below) instead of offering three more of their own.
-- No tick and no onDisabled -- the driver owns the sweep for all of them.
for _, layer in ipairs(VDT.MapLayers.LAYERS) do
  layer.channel = VDT.MapLayers.CHANNEL .. layer.id:sub(1, 1):upper() .. layer.id:sub(2)
  layer.fileName = VDT.MapLayers.SUBDIR .. layer.id .. ".json"
  local id = layer.id
  VDT.ExportChannels.register({
    name = layer.channel,
    fileName = layer.fileName,
    -- Unavailable until this plane has been swept at least once, which is also what gets a previous
    -- session's file deleted at startup (see VDTelemetry:deleteStaleChannelFiles) rather than left
    -- for the app to render as if it were this map's.
    isAvailable = function()
      return VDT.MapLayers.models[id] ~= nil and VDT.ExportChannels.isEnabled(VDT.MapLayers.CHANNEL)
    end,
    collect = function()
      return VDT.MapLayers.collectLayer(id)
    end,
    minProfile = "medium",
    hidden = true,
  })
end
