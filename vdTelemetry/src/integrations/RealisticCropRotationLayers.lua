-- Optional integration: FS25_RealisticCropRotation's disease map, as planes of the mapLayers channel
-- (see collect/MapLayersExporter.lua, which this file is a provider for, as PrecisionFarming is). The
-- mod adds a "Diseases" page to the in-game map with three views, and each is a map the mod keeps per
-- pixel of the terrain, so each is one plane here:
--
--   rcrInfections  where an outbreak is visible, and of which pathogen (the mod's `grid.mapId`, one
--                  pathogen state per cell: the patch it paints on a field once an outbreak shows)
--   rcrRisk        each field's disease-risk band, low / moderate / high (`grid.riskMapId`: the mod
--                  paints one band across a farmland's worked ground; below "low" it paints nothing)
--   rcrTreatment   where fungicide and nematicide cover the ground (the two protection maps, one bit
--                  each; a cell under both is its own value here, where the mod draws one over the other)
--
-- Per-field numbers for the same things -- the outbreaks, the risk band, the treatment cover as a
-- percentage -- are on the realisticCropRotation channel (RealisticCropRotation.lua). This file is the
-- picture of it, and the two are sourced apart because this one has to be in place before
-- MapLayersExporter registers its planes, long before that channel's file is.
--
-- On a multiplayer client all three are there: the protection maps are registered with the mission's
-- density-map syncer, and the mod rebuilds the infection and risk maps from the state it syncs. A
-- client receives the synced maps near-to-far like every other density map, which the channel's
-- staleness audit already covers.
--
-- **Written against FS25_RealisticCropRotation 1.1.0.1**, whose internals are free to change: every
-- read is guarded, and a map that isn't there is a plane that isn't offered.
--
-- Namespaced under VDT.* (see aspects/TurnOn.lua).

VDT = VDT or {}
VDT.RealisticCropRotationLayers = {}

local MOD_NAME = "FS25_RealisticCropRotation"

-- The mod's runtime table, or nil. Reached through the mod's own environment: its globals are nil from
-- ours (mod-environment isolation, see CropRotation.lua).
local function rcr()
  local env = type(FS25_RealisticCropRotation) == "table" and FS25_RealisticCropRotation or nil
  local mod = env ~= nil and env.RealisticCropRotation or nil
  return type(mod) == "table" and mod or nil
end

local function modClass(name)
  local env = type(FS25_RealisticCropRotation) == "table" and FS25_RealisticCropRotation or nil
  local class = env ~= nil and env[name] or nil
  return type(class) == "table" and class or nil
end

local function grid()
  local mod = rcr()
  local g = mod ~= nil and mod.grid or nil
  return type(g) == "table" and g or nil
end

---A text from the mod's own l10n. Its keys live in its namespace, which a plain g_i18n:getText can't
---resolve from ours, so the lookup names the mod (see VDT.Invoices.modText).
---@param key string
---@param fallback string
---@return string
local function modText(key, fallback)
  if g_i18n == nil or type(g_i18n.hasText) ~= "function" or type(g_i18n.getText) ~= "function" then
    return fallback
  end
  local okHas, has = pcall(g_i18n.hasText, g_i18n, key, MOD_NAME)
  if not okHas or has ~= true then
    return fallback
  end
  local ok, text = pcall(g_i18n.getText, g_i18n, key, MOD_NAME)
  return ok and type(text) == "string" and text ~= "" and text or fallback
end

local function isMap(id)
  return type(id) == "number" and id ~= 0
end

---A point reader over one of the mod's bit-vector maps, with the mod's own world-to-cell conversion
---(its HUD reads the protection maps under the player exactly this way). nil when the terrain size
---isn't known yet.
---@param mapId number
---@param mapSize number cells per side
---@param numChannels number
---@return fun(x: number, z: number): number|nil
local function reader(mapId, mapSize, numChannels)
  local terrainSize = g_currentMission ~= nil and tonumber(g_currentMission.terrainSize) or nil
  if terrainSize == nil or terrainSize <= 0 or type(mapSize) ~= "number" or mapSize <= 0 then
    return nil
  end
  local scale = mapSize / terrainSize
  local half = terrainSize * 0.5
  return function(x, z)
    local cellX = math.floor((x + half) * scale)
    local cellZ = math.floor((z + half) * scale)
    if cellX < 0 or cellZ < 0 or cellX >= mapSize or cellZ >= mapSize then
      return 0
    end
    return getBitVectorMapPoint(mapId, cellX, cellZ, 0, numChannels) or 0
  end
end

-- Treatment values: one bit per product, so a cell under both is its own value.
local TREATED_FUNGICIDE, TREATED_NEMATICIDE, TREATED_BOTH = 1, 2, 3

-- Our colours, not the mod's, for the two planes whose values are an order or a pair. The mod draws the
-- risk bands green / amber / red and the two treatments dark teal / dark blue, so each pair differs by
-- hue alone -- unreadable to a colour-blind player (the terminal's first design rule; see
-- VDTerminal/README.md), and the mod offers no colour-blind variant for either. These step in
-- brightness instead: risk light to dark as it rises, treatment light (fungicide) to dark (both). The
-- infection plane keeps the mod's palette -- nine pathogens are a set of names, not an order, and the
-- mod does carry a colour-blind variant of those, which the game's own setting selects.
local RISK_COLORS = {
  { 0.965, 0.835, 0.361, 1 }, -- low, #f6d55c
  { 0.910, 0.467, 0.180, 1 }, -- moderate, #e8772e
  { 0.620, 0.106, 0.106, 1 }, -- high, #9e1b1b
}
local TREATMENT_COLORS = {
  [TREATED_FUNGICIDE] = { 0.561, 0.851, 0.769, 1 }, -- #8fd9c4
  [TREATED_NEMATICIDE] = { 0.227, 0.471, 0.761, 1 }, -- #3a78c2
  [TREATED_BOTH] = { 0.075, 0.188, 0.369, 1 }, -- #13305e
}

---The infection legend: every pathogen the mod knows, by the state id it paints, with its name and the
---colour its own map gives it.
---@param colorBlind boolean
---@return table<number, table> state -> { label, color }
local function infectionLegend(colorBlind)
  local legend = {}
  local diseaseClass = modClass("RealisticCropRotationDisease")
  local mapClass = modClass("RealisticCropRotationDiseaseMap")
  local mod = rcr()
  local disease = mod ~= nil and mod.disease or nil
  if diseaseClass == nil or type(diseaseClass.getOrderedGroups) ~= "function" then
    return legend
  end
  local ok, groups = pcall(diseaseClass.getOrderedGroups)
  if not ok or type(groups) ~= "table" then
    return legend
  end
  local colors = mapClass ~= nil and type(mapClass.STATE_COLORS) == "table" and mapClass.STATE_COLORS or {}
  local fallbackPair = mapClass ~= nil and mapClass.STATE_COLOR_FALLBACK or nil
  for _, entry in ipairs(groups) do
    local state = type(entry) == "table" and tonumber(entry.state) or nil
    if state ~= nil and state > 0 then
      local group = tostring(entry.group)
      local label = group
      if disease ~= nil and type(disease.getDisplayName) == "function" then
        local okName, name = pcall(disease.getDisplayName, disease, entry.group)
        if okName and type(name) == "string" and name ~= "" then
          label = name
        end
      end
      local pair = colors[state] or fallbackPair
      local color = type(pair) == "table" and (pair[colorBlind] or pair[false]) or nil
      legend[state] = { label = label, color = color }
    end
  end
  return legend
end

-- The planes, in the order of the mod's own sub-page selector. Each entry:
--   id         wire id, also the file name (mapLayers/<id>.json) and the /api/map-layer path segment
--   labelKey   the mod's l10n key for its sub-page, and `fallback` for when it can't be resolved
--   available  (grid) -> boolean: the map exists on this save
--   build      (grid, colorBlind) -> { sample, legend } | nil
--   revision   (grid) -> the mod's repaint counter for this map
-- A cell value of 0 is "nothing here" -- no outbreak, risk under "low", no cover -- and renders
-- transparent, as in every other plane.
VDT.RealisticCropRotationLayers.LAYERS = {
  {
    id = "rcrInfections",
    labelKey = "rcr_disease_sub_infections",
    fallback = "Infected fields",
    available = function(g)
      return isMap(g.mapId)
    end,
    build = function(g, colorBlind)
      local sample = reader(g.mapId, tonumber(g.size), tonumber(g.numChannels) or 4)
      return sample ~= nil and { sample = sample, legend = infectionLegend(colorBlind) } or nil
    end,
    revision = function(g)
      return g.changeRevision
    end,
  },
  {
    id = "rcrRisk",
    labelKey = "rcr_disease_sub_pressure",
    fallback = "Disease risk",
    available = function(g)
      return isMap(g.riskMapId)
    end,
    build = function(g)
      local sample = reader(g.riskMapId, tonumber(g.riskMapSize), tonumber(g.riskNumChannels) or 2)
      if sample == nil then
        return nil
      end
      return {
        sample = sample,
        legend = {
          { label = modText("rcr_disease_risk_low", "Low"), color = RISK_COLORS[1] },
          { label = modText("rcr_disease_risk_moderate", "Moderate"), color = RISK_COLORS[2] },
          { label = modText("rcr_disease_risk_high", "High"), color = RISK_COLORS[3] },
        },
      }
    end,
    revision = function(g)
      return g.riskRevision
    end,
  },
  {
    id = "rcrTreatment",
    labelKey = "rcr_disease_sub_treatment",
    fallback = "Treatments",
    available = function(g)
      return isMap(g.fungicideProtectionMapId) or isMap(g.nematicideProtectionMapId)
    end,
    build = function(g)
      local gridClass = modClass("RealisticCropRotationDiseaseGrid")
      local channels = gridClass ~= nil and tonumber(gridClass.PROTECTION_NUM_CHANNELS) or 1
      local fungicide = isMap(g.fungicideProtectionMapId)
          and reader(g.fungicideProtectionMapId, tonumber(g.fungicideProtectionMapSize), channels)
        or nil
      local nematicide = isMap(g.nematicideProtectionMapId)
          and reader(g.nematicideProtectionMapId, tonumber(g.nematicideProtectionMapSize), channels)
        or nil
      if fungicide == nil and nematicide == nil then
        return nil
      end
      local fungicideName = modText("rcr_fillType_fungicide", "Fungicide")
      local nematicideName = modText("rcr_fillType_nematicide", "Nematicide")
      return {
        sample = function(x, z)
          local value = 0
          if fungicide ~= nil and fungicide(x, z) > 0 then
            value = value + TREATED_FUNGICIDE
          end
          if nematicide ~= nil and nematicide(x, z) > 0 then
            value = value + TREATED_NEMATICIDE
          end
          return value
        end,
        legend = {
          [TREATED_FUNGICIDE] = { label = fungicideName, color = TREATMENT_COLORS[TREATED_FUNGICIDE] },
          [TREATED_NEMATICIDE] = { label = nematicideName, color = TREATMENT_COLORS[TREATED_NEMATICIDE] },
          [TREATED_BOTH] = {
            label = fungicideName .. " + " .. nematicideName,
            color = TREATMENT_COLORS[TREATED_BOTH],
          },
        },
      }
    end,
    revision = function(g)
      return g.protectionRevision
    end,
  },
}

---Whether this plane's map is there to be read: the mod installed, its grid built for this save (the
---mod builds it while the terrain loads), and this plane's map in it.
---@param layer table an entry of LAYERS
---@return boolean
function VDT.RealisticCropRotationLayers.isLayerAvailable(layer)
  local g = grid()
  if g == nil then
    return false
  end
  local ok, available = pcall(layer.available, g)
  return ok and available == true
end

---Display name for a plane: the mod's own sub-page name, in the player's language.
---@param layer table an entry of LAYERS
---@return string
function VDT.RealisticCropRotationLayers.layerLabel(layer)
  return modText(layer.labelKey, layer.fallback)
end

---Resolve one plane against the live maps: a sampler and its legend, or nil when the map is missing or
---no longer looks like this. Once per sweep.
---@param layer table an entry of LAYERS
---@param colorBlind boolean|nil the game's colour-blind setting (the infection palette follows it)
---@return table|nil { sample = fun(x, z): number, legend = table<number, table> }
function VDT.RealisticCropRotationLayers.resolveLayer(layer, colorBlind)
  if not VDT.RealisticCropRotationLayers.isLayerAvailable(layer) then
    return nil
  end
  local ok, built = pcall(layer.build, grid(), colorBlind == true)
  if not ok or type(built) ~= "table" or type(built.sample) ~= "function" then
    return nil
  end
  -- Probe once at the map centre, as the Precision Farming planes do: the sweep has no per-cell guard,
  -- so a read that throws must turn into "no such plane" here rather than abort every sweep.
  if not pcall(built.sample, 0, 0) then
    return nil
  end
  return built
end

---The mod's repaint counter for this plane's map; the mapLayers channel resweeps the plane once it
---moves and settles (see MapLayersExporter's maybeWatchRevisions).
---@param layer table an entry of LAYERS
---@return any
function VDT.RealisticCropRotationLayers.revision(layer)
  local g = grid()
  if g == nil then
    return nil
  end
  local ok, value = pcall(layer.revision, g)
  return ok and value or nil
end
