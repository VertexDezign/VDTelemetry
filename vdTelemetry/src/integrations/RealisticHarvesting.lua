-- Optional integration: Realistic Harvesting (FS25_RealisticHarvesting, "RHM"). Namespaced under
-- VDT.* (see aspects/TurnOn.lua).
--
-- The same idea as Combine XP -- the harvester has a capacity, and a limiter holds the speed to it --
-- taken a good deal further: the load is an engine power balance, driving past it costs grain, the
-- crop has a moisture and the header can clog until the machine stops. A player runs one of the two,
-- never both, and which one is decided once per session (see registry.lua, `isInstalled`).
--
-- Fields land in a `realisticHarvesting` table on the harvest aspect, for the reason Combine XP's do:
-- they are the MOD's model of the machine, not game state read back.
--
-- Read off `object.spec_rhm_Combine.data`, the table the mod's own HUD draws and the one its public
-- API hands out (RHM_Api.getTelemetry). The spec rather than the API, because every API getter first
-- searches the whole rig for a combine -- called for the header it would answer for the machine
-- behind it -- and this stage is already handed one object at a time.
--
-- THE ELECTRONICS TIER IS RESPECTED. RHM sells its readouts: a harvester is bought with a package
-- from 1 (mechanical) to 4, and the HUD leaves out what the installed one has no sensor for. The
-- terminal never knows more than the driver, so what the HUD withholds is absent here:
--   * grain loss needs tier 2, and is never shown on forage and cotton harvesters;
--   * a clog building up needs tier 2; the slip clutch, a jam and the feeder reversing are things you
--     hear and see, and are shown on every tier.
-- The gates are the HUD's code (hud/RHM_DraggableHUD.lua), which is looser than the shop's text: the
-- shop lists the moisture sensor under tier 3, but the HUD shows moisture, yield and load on all four.
-- What the server's settings switch off altogether (crop loss, moisture, weeds) is absent as well.
--
-- MULTIPLAYER: everything here is in the mod's own stream (rhm_Combine:onWriteUpdateStream) or, for
-- the moisture limit and mode, worked out on the client by the mod -- so unlike Combine XP's, the
-- speed limit is true on a joined client too.
--
-- Written against 1.6.5.5.
--
-- Deliberately NOT collected:
--   * the loss split by cause and the power split by consumer -- calculated on the server and never
--     streamed as live values, so a client would read zeros.
--   * the calibration, the trip counter and the harvest history: each is its own feature (FUTURE.md).

---@class RealisticHarvestingClogModel
---@field state string BUILDING | SLIPPING | JAMMED
---@field level number 0..100, how far the feeder has clogged; a jam is 100
---@field cause string? OVERLOAD | MOISTURE | WEEDS | SETTINGS | SURGE
---@field reversing boolean the driver is running the feeder backwards to clear it

---@class RealisticHarvestingModel
---@field tier number 1..4, the electronics package; what it has no sensor for is absent below
---@field load number? 1 is the engine's capacity, and it reads past 1 when overloaded
---@field targetLoad number? the load the limiter steers for, on the same scale
---@field throughput number? tonnes per hour
---@field yield number? tonnes per hectare
---@field speedLimit number? km/h the limiter recommends; absent while it has nothing to say
---@field loss number? percent of the crop being lost right now
---@field moisture number? percent
---@field moistureLimit number? percent, above which the crop counts as damp
---@field moistureMode string? what `moisture` measures: GRAIN | SOIL | SURFACE | FORAGE | WINDROW
---@field highMoisture boolean? moisture is over its limit
---@field weeds number? percent of weeds in what the header is taking
---@field clog RealisticHarvestingClogModel? absent while there is nothing the driver would see

---@class HarvestModel
---@field realisticHarvesting RealisticHarvestingModel?

VDT = VDT or {}
VDT.RealisticHarvesting = {}

VDT.RealisticHarvesting.SPEC_NAME = "rhm_Combine"

-- RHM_CloggingSystem's state and cause codes.
local STATE_WARNING = 1
local STATE_SLIP_CLUTCH = 2
local STATE_BLOCKED = 3
local CAUSES = { "OVERLOAD", "MOISTURE", "WEEDS", "SETTINGS", "SURGE" }

-- The HUD's own thresholds: a clog is worth a badge from here, and a moisture below this is "--".
local CLOG_SHOWN_FROM = 15
local MOISTURE_SHOWN_FROM = 0.1
-- The first package with loss sensors.
local TIER_LOSS_SENSORS = 2
-- Machine types the mod has no loss sensor for, whatever the package.
local NO_LOSS_SENSOR = { forage = true, cotton = true }

---Whether the mod is in this session. Asked once, at map load (see registry.lua).
---@return boolean
function VDT.RealisticHarvesting.isInstalled()
  VDT.RealisticHarvesting.modName = VDT.Integrations.findSpecializationOwner(VDT.RealisticHarvesting.SPEC_NAME)
  return VDT.RealisticHarvesting.modName ~= nil
end

---The mod's settings, for what the server switched off. They hang off a global of the mod's own
---environment, reached through the env the game publishes under the mod's name.
---@return table empty when they cannot be reached, which reads as "everything on" -- the mod's default
local function modSettings()
  local modName = VDT.RealisticHarvesting.modName
  local env = modName ~= nil and _G[modName] or nil
  local manager = type(env) == "table" and env.g_realisticHarvestManager or nil
  local settings = type(manager) == "table" and manager.settings or nil
  return type(settings) == "table" and settings or {}
end

---A finite number, rounded for export, or nil. The mod's limiter answers math.huge for "no limit".
---@param value any
---@param scale number? multiplied in before rounding
---@return number|nil
local function number(value, scale)
  if type(value) ~= "number" or value ~= value or value == math.huge or value == -math.huge then
    return nil
  end
  return tonumber(ValueMapper.mapFloat(value * (scale or 1)))
end

---What the driver can see of a clog, or nil while that is nothing.
---@param data table
---@param tier number
---@return RealisticHarvestingClogModel|nil
local function collectClog(data, tier)
  local level = number(data.clogLevel) or 0
  local code = data.clogState or 0
  local reversing = data.isClogReversing == true and level > 0

  local state
  if code == STATE_BLOCKED then
    state = "JAMMED"
  elseif code == STATE_SLIP_CLUTCH then
    state = "SLIPPING"
  elseif reversing or (tier >= TIER_LOSS_SENSORS and (code == STATE_WARNING or level >= CLOG_SHOWN_FROM)) then
    state = "BUILDING"
  else
    return nil
  end
  return { state = state, level = level, cause = CAUSES[data.clogCause], reversing = reversing }
end

-- Object stage: runs per vehicle/implement during the walk (see registry.lua). No-ops for anything
-- that is not a harvester the mod manages.
---@param object table a vehicle or implement
---@param model table the object's already core-collected model
function VDT.RealisticHarvesting.contributeObject(object, model)
  local spec = object.spec_rhm_Combine
  -- isRhmCombine is false on the balers and pelletizers the spec lands on and then stands down from
  if model.harvest == nil or type(spec) ~= "table" or spec.isRhmCombine ~= true then
    return
  end
  local data = spec.data
  if type(data) ~= "table" then
    return
  end

  local settings = modSettings()
  local tier = spec.packageLevel or 1

  ---@type RealisticHarvestingModel
  local result = {
    tier = tier,
    load = number(data.load, 0.01),
    throughput = number(data.tonPerHour),
    yield = number(data.yield),
    clog = collectClog(data, tier),
  }

  local memory = spec.combineMemory
  local calibration = type(memory) == "table" and memory.currentSettings or nil
  if type(calibration) == "table" then
    result.targetLoad = number(calibration.targetEngineLoad, 0.01)
  end

  -- Zero is the mod's "no recommendation": the drum is off, or the load model is on Arcade.
  local speedLimit = number(data.recommendedSpeed)
  if speedLimit ~= nil and speedLimit > 0 then
    result.speedLimit = speedLimit
  end

  if tier >= TIER_LOSS_SENSORS and not NO_LOSS_SENSOR[spec.machineType] and settings.enableCropLoss ~= false then
    result.loss = number(data.cropLoss)
  end

  local moisture = number(data.moisture)
  if moisture ~= nil and moisture > MOISTURE_SHOWN_FROM and settings.enableMoisture ~= false then
    result.moisture = moisture
    if type(data.moistureMode) == "string" then
      result.moistureMode = data.moistureMode:upper()
    end
    local limit = number(data.moistureLimit)
    if limit ~= nil and limit > 0 then
      result.moistureLimit = limit
      result.highMoisture = moisture > limit
    end
  end

  if settings.enableWeedLoad ~= false then
    result.weeds = number(data.weedRatio, 100)
  end

  model.harvest.realisticHarvesting = result
end
