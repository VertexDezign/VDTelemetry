-- Optional integration: Realistic Harvesting (FS25_RealisticHarvesting). Namespaced under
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
-- Read off `object.spec_rh_Combine.data`, the table the mod's own HUD draws and the one its public
-- API hands out (RH_Api.getTelemetry). The spec rather than the API, because every API getter first
-- searches the whole rig for a combine -- called for the header it would answer for the machine
-- behind it -- and this stage is already handed one object at a time.
--
-- THE ELECTRONICS TIER IS RESPECTED. The mod sells its readouts: a harvester is bought with a package
-- from 1 (mechanical) to 4, and the HUD leaves out what the installed one has no sensor for. The
-- terminal never knows more than the driver, so what the HUD withholds is absent here:
--   * grain loss needs tier 2, and is never shown on forage and cotton harvesters;
--   * a clog building up needs tier 2; the slip clutch, a jam and the feeder reversing are things you
--     hear and see, and are shown on every tier;
--   * moisture, weeds, yield and throughput need tier 3, and so does the diagnosis in the settings,
--     whose wording is the advice the mod's window gives from there. Since 1.6.6.0: before it the HUD
--     and the window showed all of them on every tier.
-- The server can lift the sensor gates ("Free Telemetry", `tierProgressionMode` 2). The gates are the
-- HUD's code (ui/hud/RH_HudCellBuilder.lua), not the shop's text.
-- What the server's settings switch off altogether (crop loss, moisture, weeds) is absent as well.
--
-- MULTIPLAYER: everything here is in the mod's own stream (RH_Combine:onWriteUpdateStream) or, for
-- the moisture limit and mode, worked out on the client by the mod -- so unlike Combine XP's, the
-- speed limit is true on a joined client too.
--
-- Written against 1.6.6.0, which renamed everything from RHM to RH: the specialization, its `isRhCombine`
-- flag and the globals. 1.6.5.5 and its names still work. The alias 1.6.6.0 leaves behind
-- (`spec_rhm_Combine`) is no help, as it is the same table with the new flag on it.
--
-- Deliberately NOT collected:
--   * the loss split by cause and the power split by consumer -- calculated on the server and never
--     streamed as live values, so a client would read zeros.
--   * the trip counter and the harvest history: each is its own feature (FUTURE.md).
--
-- `calibration` is the mod's settings window (Shift+K): what each part is set to, where the mod would
-- set it, and the saved profiles. Written to by command/HarvesterControl.lua. The window's own tiers
-- hold here too: the ideal range from tier 2, saving and loading profiles from tier 2, auto-tune at 4.
-- (1.6.6.0's window no longer draws the ideal range; see FUTURE.md.)
-- The ideal range is worked out with the context the window itself builds, so the two always agree;
-- names, units and the diagnosis come from the mod in the game's language.

---@class RealisticHarvestingClogModel
---@field state string BUILDING | SLIPPING | JAMMED
---@field level number 0..100, how far the feeder has clogged; a jam is 100
---@field cause string? OVERLOAD | MOISTURE | WEEDS | SETTINGS | SURGE
---@field reversing boolean the driver is running the feeder backwards to clear it

---@class HarvesterParameterModel
---@field id string what the setHarvesterParameter command takes
---@field name string localized by the mod
---@field section string SEPARATION | CLEANING
---@field value number 0..100, the scale the command takes; min and max say what it stands for
---@field min number? the physical value at 0
---@field max number? the physical value at 100
---@field step number? the physical step of one press in the mod's window
---@field unit string?
---@field optimal number? 0..100; from tier 2, once the mod knows the crop
---@field tolerance number? how far from optimal still costs nothing

---@class HarvesterDiagnosisModel
---@field text string localized by the mod
---@field severity number 0 fine, 1 slightly off, 2 badly off

---@class HarvesterProfileModel
---@field id string
---@field name string
---@field crop string? localized
---@field active boolean the machine is set to this profile right now

---@class HarvesterCalibrationModel
---@field machine number? network object id (NetworkUtil.getObjectId), so two of the same make stay apart
---@field crop string? the crop the machine is set for, localized; absent until it has met one
---@field parameters HarvesterParameterModel[]
---@field separation HarvesterDiagnosisModel?
---@field cleaning HarvesterDiagnosisModel?
---@field profiles HarvesterProfileModel[]? absent when none are saved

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
---@field calibration HarvesterCalibrationModel?

---@class HarvestModel
---@field realisticHarvesting RealisticHarvestingModel?

VDT = VDT or {}
VDT.RealisticHarvesting = {}

-- Since 1.6.6.0, and before it.
VDT.RealisticHarvesting.SPEC_NAMES = { "rh_Combine", "rhm_Combine" }

-- RH_CloggingSystem's state and cause codes.
local STATE_WARNING = 1
local STATE_SLIP_CLUTCH = 2
local STATE_BLOCKED = 3
local CAUSES = { "OVERLOAD", "MOISTURE", "WEEDS", "SETTINGS", "SURGE" }

-- The HUD's own thresholds: a clog is worth a badge from here, and a moisture below this is "--".
local CLOG_SHOWN_FROM = 15
local MOISTURE_SHOWN_FROM = 0.1
-- The first package with sensors: loss, a clog building up, the ideal settings, profiles.
VDT.RealisticHarvesting.TIER_SENSORS = 2
-- The first with the telemetry package: moisture, weeds, yield, throughput and the advice.
local TIER_TELEMETRY = 3
-- The server setting that shows every readout whatever the package.
local TIER_MODE_FREE = 2
-- The first (and only) one that tunes itself.
VDT.RealisticHarvesting.TIER_AUTO = 4
-- Machine types the mod has no loss sensor for, whatever the package.
local NO_LOSS_SENSOR = { forage = true, cotton = true }

---Whether the mod is in this session. Asked once, at map load (see registry.lua).
---@return boolean
function VDT.RealisticHarvesting.isInstalled()
  VDT.RealisticHarvesting.modName = nil
  for _, name in ipairs(VDT.RealisticHarvesting.SPEC_NAMES) do
    VDT.RealisticHarvesting.modName = VDT.RealisticHarvesting.modName or VDT.Integrations.findSpecializationOwner(name)
  end
  return VDT.RealisticHarvesting.modName ~= nil
end

---The mod's own globals, through the env the game publishes under the mod's name.
---@return table empty when it cannot be reached
function VDT.RealisticHarvesting.env()
  local modName = VDT.RealisticHarvesting.modName
  local env = modName ~= nil and _G[modName] or nil
  return type(env) == "table" and env or {}
end

---The class with the parts and the crops.
---@return table|nil
local function settingsDatabase()
  local env = VDT.RealisticHarvesting.env()
  return env.RH_CombineSettingsDatabase or env.RHM_CombineSettingsDatabase
end

---The mod's settings window (Shift+K), as a class: its methods work on a stand-in for `self`.
---@return table|nil
function VDT.RealisticHarvesting.window()
  local env = VDT.RealisticHarvesting.env()
  return env.RH_CombineTerminalController or env.RHMCombineCalibrationGUI
end

---@return table empty when it cannot be reached
local function modManager()
  local manager = VDT.RealisticHarvesting.env().g_realisticHarvestManager
  return type(manager) == "table" and manager or {}
end

---The mod's settings, for what the server switched off.
---@return table empty when they cannot be reached, which reads as "everything on" -- the mod's default
local function modSettings()
  local settings = modManager().settings
  return type(settings) == "table" and settings or {}
end

---The saved profiles: the player's own, in a file of theirs, shared by every machine.
---@return table|nil
function VDT.RealisticHarvesting.profileManager()
  local profiles = modManager().profileManager
  return type(profiles) == "table" and profiles or nil
end

---The mod's spec on a harvester it manages. Its flag is false on the balers and pelletizers the spec
---lands on and then stands down from.
---@param object table|nil
---@return table|nil
local function specOf(object)
  local spec = object ~= nil and (object.spec_rh_Combine or object.spec_rhm_Combine) or nil
  if type(spec) == "table" and (spec.isRhCombine == true or spec.isRhmCombine == true) then
    return spec
  end
  return nil
end

---Whether the driver of this machine is shown what takes a package of this tier.
---@param spec table
---@param tier number
---@return boolean
function VDT.RealisticHarvesting.hasSensors(spec, tier)
  return (spec.packageLevel or 1) >= tier or modSettings().tierProgressionMode == TIER_MODE_FREE
end

---The same for what the telemetry package has been needed for since 1.6.6.0.
---@param spec table
---@return boolean
local function hasTelemetry(spec)
  return spec.isRhmCombine == true or VDT.RealisticHarvesting.hasSensors(spec, TIER_TELEMETRY)
end

---A harvester's settings memory, and the spec it is on; nil on anything the mod does not manage.
---@param object table|nil
---@return table|nil memory
---@return table|nil spec
function VDT.RealisticHarvesting.memoryOf(object)
  local spec = specOf(object)
  local memory = spec ~= nil and spec.combineMemory or nil
  if type(memory) ~= "table" or type(memory.currentSettings) ~= "table" then
    return nil, nil
  end
  return memory, spec
end

---The parameters a kind of machine has, by id.
---@param machineType string
---@return string[]
function VDT.RealisticHarvesting.parametersOf(machineType)
  local database = settingsDatabase()
  if type(database) ~= "table" or type(database.getParamsForMachineType) ~= "function" then
    return {}
  end
  return database:getParamsForMachineType(machineType) or {}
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
---@param sensors boolean
---@return RealisticHarvestingClogModel|nil
local function collectClog(data, sensors)
  local level = number(data.clogLevel) or 0
  local code = data.clogState or 0
  local reversing = data.isClogReversing == true and level > 0

  local state
  if code == STATE_BLOCKED then
    state = "JAMMED"
  elseif code == STATE_SLIP_CLUTCH then
    state = "SLIPPING"
  elseif reversing or (sensors and (code == STATE_WARNING or level >= CLOG_SHOWN_FROM)) then
    state = "BUILDING"
  else
    return nil
  end
  return { state = state, level = level, cause = CAUSES[data.clogCause], reversing = reversing }
end

-- The mod's window groups the parameters by a table local to it. This is that table: cleaning is the
-- fan and the sieves, and on a root harvester the rollers too; everything else separates.
local CLEANING = { fan = true, blower = true, upperSieve = true, lowerSieve = true }

---@param machineType string
---@param id string
---@return string
local function sectionOf(machineType, id)
  if CLEANING[id] or (machineType == "root" and id == "rotor") then
    return "CLEANING"
  end
  return "SEPARATION"
end

---@param object table
---@param spec table the mod's spec on it
---@param memory table
---@return HarvesterCalibrationModel|nil
local function collectCalibration(object, spec, memory)
  local env = VDT.RealisticHarvesting.env()
  local database, window = settingsDatabase(), VDT.RealisticHarvesting.window()
  local units = env.RH_UnitConverter or env.RHM_UnitConverter
  if database == nil or units == nil or window == nil then
    return nil
  end

  local machineType = spec.machineType or memory.machineType or "grain"
  local crop = memory.currentCrop
  local context, ideal
  if crop ~= nil then
    -- The window's own method, on a stand-in that has the one field it reads: the window itself knows
    -- a machine only while it is open.
    context = window.getHarvestContext({ activeVehicle = object }, machineType)
    if VDT.RealisticHarvesting.hasSensors(spec, VDT.RealisticHarvesting.TIER_SENSORS) then
      ideal = database:getSettingsForCrop(crop, context)
    end
  end

  ---@type HarvesterCalibrationModel
  local result = { parameters = {} }
  -- What the terminal tells two harvesters of the same make apart by; pcall as the fleet channel does.
  local okId, machine = pcall(NetworkUtil.getObjectId, object)
  result.machine = okId and machine or nil
  for _, id in ipairs(database:getParamsForMachineType(machineType)) do
    local value = number(memory.currentSettings[id])
    if value ~= nil then
      local range = units.getPhysicalRange(id, machineType) or {}
      local label = database:getParamLabel(machineType, id)
      local target = ideal ~= nil and type(ideal[id]) == "table" and ideal[id] or {}
      result.parameters[#result.parameters + 1] = {
        id = id,
        name = env.g_i18n ~= nil and env.g_i18n:hasText(label) and env.g_i18n:getText(label) or id,
        section = sectionOf(machineType, id),
        value = value,
        min = range.min,
        max = range.max,
        step = range.step,
        unit = range.unit,
        optimal = number(target.optimal),
        tolerance = number(target.tolerance),
      }
    end
  end

  if crop ~= nil then
    result.crop = database:getCropDisplayName(crop)
    local diagnosis = hasTelemetry(spec) and memory:getSubsystemDiagnostics(crop, context) or nil
    if diagnosis ~= nil then
      result.separation = { text = diagnosis.sepStatus, severity = diagnosis.sepSeverity }
      result.cleaning = { text = diagnosis.clnStatus, severity = diagnosis.clnSeverity }
    end
  end

  local manager = VDT.RealisticHarvesting.profileManager()
  local saved = manager ~= nil and manager:getNamedProfiles() or {}
  if #saved > 0 then
    result.profiles = {}
    for i, profile in ipairs(saved) do
      -- As the window marks its active row: the same crop, and every part within a percent.
      local active = crop ~= nil and string.upper(tostring(profile.cropName)) == string.upper(crop)
      for _, parameter in ipairs(result.parameters) do
        local wanted = profile.settings ~= nil and profile.settings[parameter.id] or 50
        active = active and math.abs(wanted - parameter.value) <= 1
      end
      result.profiles[i] = {
        id = tostring(profile.id),
        name = tostring(profile.name or profile.cropName),
        crop = profile.cropName ~= nil and database:getCropDisplayName(profile.cropName) or nil,
        active = active,
      }
    end
  end
  return result
end

-- Object stage: runs per vehicle/implement during the walk (see registry.lua). No-ops for anything
-- that is not a harvester the mod manages.
---@param object table a vehicle or implement
---@param model table the object's already core-collected model
function VDT.RealisticHarvesting.contributeObject(object, model)
  local spec = specOf(object)
  if model.harvest == nil or spec == nil then
    return
  end
  local data = spec.data
  if type(data) ~= "table" then
    return
  end

  local settings = modSettings()
  local sensors = VDT.RealisticHarvesting.hasSensors(spec, VDT.RealisticHarvesting.TIER_SENSORS)
  local telemetry = hasTelemetry(spec)

  ---@type RealisticHarvestingModel
  local result = {
    tier = spec.packageLevel or 1,
    load = number(data.load, 0.01),
    throughput = telemetry and number(data.tonPerHour) or nil,
    yield = telemetry and number(data.yield) or nil,
    clog = collectClog(data, sensors),
  }

  local memory = VDT.RealisticHarvesting.memoryOf(object)
  if memory ~= nil then
    result.targetLoad = number(memory.currentSettings.targetEngineLoad, 0.01)
    -- A good deal of the mod's own code runs in here, so an update that changes it costs the settings
    -- screen and not the readouts.
    local ok, calibration = pcall(collectCalibration, object, spec, memory)
    if ok then
      result.calibration = calibration
    elseif not VDT.RealisticHarvesting.calibrationFailed then
      VDT.RealisticHarvesting.calibrationFailed = true
      local debugger = g_vdTelemetry ~= nil and g_vdTelemetry.debugger or nil
      if debugger ~= nil then
        debugger:warn("RealisticHarvesting: no calibration, the mod may have changed: %s", tostring(calibration))
      end
    end
  end

  -- Zero is the mod's "no recommendation": the drum is off, or the load model is on Arcade.
  local speedLimit = number(data.recommendedSpeed)
  if speedLimit ~= nil and speedLimit > 0 then
    result.speedLimit = speedLimit
  end

  if sensors and not NO_LOSS_SENSOR[spec.machineType] and settings.enableCropLoss ~= false then
    result.loss = number(data.cropLoss)
  end

  local moisture = telemetry and number(data.moisture) or nil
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

  if telemetry and settings.enableWeedLoad ~= false then
    result.weeds = number(data.weedRatio, 100)
  end

  model.harvest.realisticHarvesting = result
end
