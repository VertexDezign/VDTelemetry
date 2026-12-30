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
--   * moisture, weeds, yield and throughput need tier 3, and so does the advice in the settings.
-- The server can lift the sensor gates ("Free Telemetry", `tierProgressionMode` 2). The gates are the
-- HUD's code (ui/hud/RH_HudCellBuilder.lua), not the shop's text.
-- What the server's settings switch off altogether (crop loss, moisture, weeds) is absent as well.
--
-- MULTIPLAYER: everything here is in the mod's own stream (RH_Combine:onWriteUpdateStream) or, for
-- the moisture limit and mode, worked out on the client by the mod -- so unlike Combine XP's, the
-- speed limit is true on a joined client too.
--
-- Written against 1.6.6.0 and needs it: up to 1.6.5.5 every name began with RHM. An older one is not read,
-- and the log says so.
--
-- Deliberately NOT collected:
--   * the loss split by cause -- calculated on the server and never streamed, so a client would read zeros.
--   * the trip counter and the harvest history: each is its own feature (FUTURE.md).
--
-- `calibration` is the mod's settings window (Shift+K). Written to by command/HarvesterControl.lua. The
-- window's own tiers hold here too:
--   * every tier: what each part is set to and the factory setting it is measured against, the crop, the
--     profiles -- the player's and the factory's -- and loading them;
--   * tier 2: the losses per section, the quality class, saving a profile;
--   * tier 3: the advice, which way to move which part;
--     Its systems page is `systems` and takes this tier too;
--   * tier 4: the harvest strategy, auto-trim and anti-slug. "Free Telemetry" does not lift these.
-- It is worked out by the functions the window itself draws from, with the context the window builds, so
-- the two always agree; names, units and the advice come from the mod in the game's language.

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
---@field base number? 0..100, the factory setting for the crop; absent until the mod knows one
---@field advice string? RAISE | LOWER, from tier 3; absent on a part to leave alone

---@class HarvesterLossesModel percent of the crop, where it is lost
---@field separation number
---@field cleaning number
---@field tailings number? percent sent round again; grain combines only

---@class HarvesterQualityModel what is in the tank, or while that is empty what is being threshed
---@field grade number 1 (best) .. 4
---@field impurity number percent
---@field impurityName string localized by the mod; trash, dirt or leaves by the kind of machine
---@field damage number percent
---@field damageName string localized by the mod; cracked or bruised
---@field damp boolean the moisture is what keeps the grade down
---@field priceChange number? percent the grade does to the price; absent where the server does not price it

---@class HarvesterProfileModel
---@field id string
---@field name string
---@field crop string? localized
---@field active boolean the machine is set to this profile right now
---@field factory boolean? one of the mod's own: loaded, never changed

---@class HarvesterCalibrationModel
---@field machine number? network object id (NetworkUtil.getObjectId), so two of the same make stay apart
---@field crop string? the crop the machine is set for, localized; absent until it has met one
---@field parameters HarvesterParameterModel[]
---@field advice string? what to do, localized by the mod; from tier 3
---@field losses HarvesterLossesModel? from tier 2; absent on a machine without a loss sensor
---@field quality HarvesterQualityModel? from tier 2
---@field strategy string? BALANCED | QUALITY | THROUGHPUT, what the machine tunes itself for; tier 4
---@field autoTrim boolean? the machine keeps itself tuned; tier 4
---@field trimming boolean? auto-trim is moving a part right now
---@field antiSlug boolean? the machine slows down as it clogs; tier 4, absent where clogging is off
---@field canSave boolean? profiles can be saved
---@field profiles HarvesterProfileModel[]? the player's, then the factory's

---@field field number? the farmland field the machine is on or was last on
---@field width number? meters the header takes
---@field engine number? HP the engine has to give
---@field maxSpeed number? km/h the header allows
---@field area number? hectares of the mod's trip counter
---@field clogging HarvesterCloggingModel? absent where clogging is off

---@class HarvesterCloggingModel the window's bar, which starts at nothing; `clog` is what the HUD warns of
---@field level number 0..100
---@field canReverse boolean the feeder can be run backwards right now
---@field relief number? percent anti-slug takes off the speed right now

---@class HarvesterPowerModel HP, by what takes it
---@field base number
---@field header number
---@field process number
---@field processName string localized by the mod; threshing on a combine
---@field chopper number
---@field soil number
---@field available number what the engine has to give

---@class HarvesterSystemsModel the window's systems page; the moisture half is absent with moisture off
---@field condition string? OPTIMAL | DAMP | WET | DRY | FROZEN; absent while no moisture is measured
---@field conditionName string? localized by the mod
---@field forecast string? when the crop will be fit to harvest, in the mod's words
---@field dew number? 0..100
---@field soil number? percent moisture of the topsoil
---@field frost number? 0..100
---@field dryness number? 0..100
---@field air number? degrees Celsius
---@field power HarvesterPowerModel
---@field fuel number l/h, smoothed by the mod
---@field roll number degrees
---@field pitch number degrees
---@field autoLevel boolean the machine levels itself on a slope
---@field headerWear number percent
---@field headerWearLoss number percent of the crop it costs
---@field machineWear number percent
---@field machineWearLoss number percent of the crop it costs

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
---@field moistureMin number? percent, below which it is over-dry and shatters
---@field moistureMode string? what `moisture` measures: GRAIN | SOIL | SURFACE | FORAGE | WINDROW
---@field highMoisture boolean? moisture is over its limit
---@field weeds number? percent of weeds in what the header is taking
---@field clog RealisticHarvestingClogModel? absent while there is nothing the driver would see
---@field calibration HarvesterCalibrationModel?
---@field systems HarvesterSystemsModel? from tier 3

---@class HarvestModel
---@field realisticHarvesting RealisticHarvestingModel?

VDT = VDT or {}
VDT.RealisticHarvesting = {}

VDT.RealisticHarvesting.SPEC_NAME = "rh_Combine"
-- What it was called up to 1.6.5.5, which is no longer read.
local OUTDATED_SPEC_NAME = "rhm_Combine"

-- RH_CloggingSystem's state and cause codes.
local STATE_WARNING = 1
local STATE_SLIP_CLUTCH = 2
local STATE_BLOCKED = 3
local CAUSES = { "OVERLOAD", "MOISTURE", "WEEDS", "SETTINGS", "SURGE" }

-- The HUD's own thresholds: a clog is worth a badge from here, and a moisture below this is "--".
local CLOG_SHOWN_FROM = 15
local MOISTURE_SHOWN_FROM = 0.1
-- The first package with sensors: loss, a clog building up, the crop's quality, saving profiles.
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
  VDT.RealisticHarvesting.modName = VDT.Integrations.findSpecializationOwner(VDT.RealisticHarvesting.SPEC_NAME)
  local installed = VDT.RealisticHarvesting.modName ~= nil
  if not installed and VDT.Integrations.findSpecializationOwner(OUTDATED_SPEC_NAME) ~= nil then
    local debugger = g_vdTelemetry ~= nil and g_vdTelemetry.debugger or nil
    if debugger ~= nil then
      debugger:warn("RealisticHarvesting: this version is too old to be read, 1.6.6.0 or newer is needed")
    end
  end
  return installed
end

---The mod's own globals, through the env the game publishes under the mod's name.
---@return table empty when it cannot be reached
function VDT.RealisticHarvesting.env()
  local modName = VDT.RealisticHarvesting.modName
  local env = modName ~= nil and _G[modName] or nil
  return type(env) == "table" and env or {}
end

---The mod's settings window (Shift+K), as a class: its methods work on a stand-in for `self`.
---@return table|nil
function VDT.RealisticHarvesting.window()
  return VDT.RealisticHarvesting.env().RH_CombineTerminalController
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
  local spec = object ~= nil and object.spec_rh_Combine or nil
  if type(spec) == "table" and spec.isRhCombine == true then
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
  local database = VDT.RealisticHarvesting.env().RH_CombineSettingsDatabase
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

-- The window's own words for what harvestStrategy counts.
local STRATEGIES = { "BALANCED", "QUALITY", "THROUGHPUT" }
VDT.RealisticHarvesting.STRATEGIES = STRATEGIES
-- What a grade does to the price, in percent, where grainQualityMode is at its full setting.
local GRADE_PRICES = { 5, 0, -8, -16 }
local QUALITY_OFF, QUALITY_PRICED = 1, 3
local CLOGGING_OFF, CLOGGING_ON_FOOT = 1, 3
-- The window's button takes the feeder for clean up to here.
local CLOG_CLEARED = 0.5

---A text of the mod's, or the fallback.
---@param key string
---@param fallback string
---@return string
local function modText(key, fallback)
  local i18n = VDT.RealisticHarvesting.env().g_i18n
  return i18n ~= nil and i18n:hasText(key) and i18n:getText(key) or fallback
end

-- What costs the mod too much to be asked for with every export, per machine: its factory profiles, one
-- per crop the machine takes, and the header's width, for which it searches the whole rig. Both hang on
-- the header, so they are asked for again every few seconds.
local SLOW_REFRESH_MS = 5000
local factoryProfiles = setmetatable({}, { __mode = "k" })
local headerWidths = setmetatable({}, { __mode = "k" })

---@param store table one of the two above
---@param object table
---@param ask fun(): any
---@return any
local function slowly(store, object, ask)
  local now = g_time or 0
  local cached = store[object]
  if cached == nil or now - cached.at >= SLOW_REFRESH_MS or now < cached.at then
    cached = { at = now, value = ask() }
    store[object] = cached
  end
  return cached.value
end

---The profiles the mod's window lists for a machine: the player's own, then the factory's (`isFactory`).
---@param object table
---@param spec table
---@return table[]
function VDT.RealisticHarvesting.profilesFor(object, spec)
  local manager = VDT.RealisticHarvesting.profileManager()
  if manager == nil then
    return {}
  end
  local factory = slowly(factoryProfiles, object, function()
    return manager:getFactoryProfiles(spec.machineType or "grain", object)
  end)
  local all = {}
  for _, list in ipairs({ manager:getNamedProfiles(), factory }) do
    for _, profile in ipairs(list) do
      all[#all + 1] = profile
    end
  end
  return all
end

---Where the crop is lost, as the window's loss monitor has it.
---@param object table
---@param spec table
---@param memory table
---@param context table
---@param machineType string
---@return HarvesterLossesModel|nil
local function collectLosses(object, spec, memory, context, machineType)
  local view = VDT.RealisticHarvesting.env().RH_CombineTerminalView
  -- Leaves what the sections lose by their settings on the memory, as it does when the window draws. The
  -- shares are the window's: what overload and slope cost falls on both sections.
  local without, _, _, _, _, _, _, _, load, slope =
    view.computeLossSummary({ activeVehicle = object }, spec, memory, context, machineType)
  if without then
    return nil
  end
  load, slope = load or 0, slope or 0
  local data = spec.data or {}
  return {
    separation = number((memory.sepLossPct or 0) + load * 0.65 + slope * 0.30) or 0,
    cleaning = number((memory.clnLossPct or 0) + load * 0.35 + slope * 0.70) or 0,
    tailings = machineType == "grain" and number(data.tailingsRatio or memory.tailingsRatio) or nil,
  }
end

---The window's quality card.
---@param object table
---@param spec table
---@param memory table
---@param machineType string
---@return HarvesterQualityModel|nil
local function collectQuality(object, spec, memory, machineType)
  local env, settings, data = VDT.RealisticHarvesting.env(), modSettings(), spec.data or {}
  local mode = settings.grainQualityMode or QUALITY_PRICED
  if mode <= QUALITY_OFF or not (data.hasQualitySupport == true or machineType == "grain") then
    return nil
  end

  local impurity, damage, grade = memory.instantImpurityPct, memory.instantCrackedPct, memory.instantGrainGrade
  if (data.grainGrade or 0) >= 1 and env.RH_Combine.hasBunkerCrop(object) then
    impurity, damage, grade = data.impurityPct, data.crackedPct, data.grainGrade
  end
  if type(grade) ~= "number" or GRADE_PRICES[grade] == nil then
    return nil
  end

  -- Damp only counts where the mod itself prices the moisture, and never on root crops.
  local countsMoisture = settings.enableMoisture ~= false
    and machineType ~= "root"
    and data.moistureMode ~= "soil"
    and not env.RH_MoistureAdapter.hasExternalPricingProvider()
  local dryGrade = countsMoisture
      and env.RH_CombineMemory.computeCropQualityGrade(impurity or 0, damage or 0, 0, data.moistureLimit, true)
    or grade
  local impurityName, damageName = env.RH_GrainQualityManager.getQualityLabels(machineType)
  return {
    grade = grade,
    impurity = number(impurity) or 0,
    impurityName = impurityName,
    damage = number(damage) or 0,
    damageName = damageName,
    damp = grade > dryGrade,
    priceChange = mode == QUALITY_PRICED and GRADE_PRICES[grade] or nil,
  }
end

---What the top package does by itself.
---@param spec table
---@param memory table
---@param context table|nil
---@param result HarvesterCalibrationModel
local function collectAssists(spec, memory, context, result)
  if (spec.packageLevel or 1) < VDT.RealisticHarvesting.TIER_AUTO then
    return
  end
  result.strategy = STRATEGIES[memory.harvestStrategy or 1]
  result.autoTrim = memory.playerAutoTrim == true
  if result.autoTrim and context ~= nil then
    result.trimming = memory:isAutoTrimAdjusting(memory.currentCrop, context) == true
  end
  if (modSettings().cloggingMode or CLOGGING_OFF + 1) > CLOGGING_OFF then
    result.antiSlug = memory.antiSlugEnabled == true
  end
end

---The first of these that is a number above zero: the window's own way of picking between what it was
---streamed and what it works out itself.
---@vararg any
---@return number|nil
local function positive(...)
  for i = 1, select("#", ...) do
    local value = number((select(i, ...)))
    if value ~= nil and value > 0 then
      return value
    end
  end
  return nil
end

---HP the engine has to give.
---@param object table
---@param spec table
---@return number|nil
local function enginePower(object, spec)
  local calc = spec.loadCalculator or {}
  return positive(
    spec.data.effectiveHp,
    calc.lastEffectiveHp,
    calc.getEnginePowerHp ~= nil and calc:getEnginePowerHp(object) or nil
  )
end

---Whether the feeder can be run backwards right now, as the window's button asks: there is something in it,
---it is not a jam that has to be cleared on foot, and the machine stands.
---@param object table
---@return boolean
function VDT.RealisticHarvesting.canReverse(object)
  local spec = specOf(object)
  local data = spec ~= nil and spec.data or {}
  local onFoot = data.clogState == STATE_BLOCKED and modSettings().cloggingMode == CLOGGING_ON_FOOT
  return (data.clogLevel or 0) > CLOG_CLEARED
    and not onFoot
    and VDT.RealisticHarvesting.env().RH_Combine.canReverseFeederMotion(object) == true
end

---What the window's harvest page has beside the readouts.
---@param object table
---@param spec table
---@param window table the mod's
---@param result HarvesterCalibrationModel
local function collectHarvestPage(object, spec, window, result)
  local calc, trip = spec.loadCalculator or {}, spec.trip or {}
  result.field = positive(trip.fieldId)
  result.area = number(trip.harvestedAreaHa)
  result.width = positive(slowly(headerWidths, object, function()
    return window:getCutterWorkingWidth(object)
  end))
  result.engine = enginePower(object, spec)
  result.maxSpeed = positive(
    calc.vanillaWorkingSpeed,
    calc.genuineSpeedLimit,
    calc.getAttachedHeaderInfo ~= nil and select(2, calc:getAttachedHeaderInfo(object)) or nil
  )
  if (modSettings().cloggingMode or CLOGGING_OFF + 1) > CLOGGING_OFF then
    local active, relief = false, nil
    if calc.getAntiSlugRelief ~= nil then
      active, _, _, relief = calc:getAntiSlugRelief(object)
    end
    result.clogging = {
      level = number(spec.data.clogLevel) or 0,
      canReverse = VDT.RealisticHarvesting.canReverse(object),
      relief = active and number(relief) or nil,
    }
  end
end

-- The window's helpers keep their last forecast and the smoothed fuel use on the window. This stands in for
-- it, for the machine last asked about.
local systemsWindow = {}

---How damp the crop is, on the window's thresholds.
---@param value number
---@param limit number
---@param driest number
---@param mode string
---@param soilState string
---@return string
local function conditionOf(value, limit, driest, mode, soilState)
  local soil = mode == "soil"
  if soil and soilState == "frozen" then
    return "FROZEN"
  elseif value > limit + (soil and 6 or 4) then
    return "WET"
  elseif value > limit then
    return "DAMP"
  elseif driest > 0 and value < driest then
    return "DRY"
  end
  return "OPTIMAL"
end

---The window's systems page.
---@param object table
---@param spec table
---@param memory table
---@return HarvesterSystemsModel|nil
local function collectSystems(object, spec, memory)
  local view = VDT.RealisticHarvesting.env().RH_CombineTerminalView
  if view == nil then
    return nil
  end
  if systemsWindow.activeVehicle ~= object then
    systemsWindow = { activeVehicle = object }
  end
  local data, calc = spec.data, spec.loadCalculator or {}
  local machineType = spec.machineType or memory.machineType or "grain"

  local machineWear, headerWear, fuel = view.getMachineWearAndFuel(object)
  if calc.calculateWearLoss ~= nil then
    calc:calculateWearLoss(object)
  end
  local function tilt(live, own)
    return number(live ~= 0 and live or own) or 0
  end

  ---@type HarvesterSystemsModel
  local result = {
    power = {
      base = positive(data.powerBaseHp, calc.lastPowerBase) or 0,
      header = positive(data.powerHeaderHp, calc.lastPowerHeader) or 0,
      process = positive(data.powerProcessHp, calc.lastPowerProcess) or 0,
      processName = view.getProcessLabel(machineType),
      chopper = positive(data.chopperPowerHp, calc.lastPowerChopper) or 0,
      soil = positive(data.powerSoilHp, calc.lastPowerSoil) or 0,
      available = enginePower(object, spec) or 0,
    },
    fuel = number(view.getSmoothedFuelLh(systemsWindow, object, fuel)) or 0,
    roll = tilt(data.bodyRollDeg, calc.smoothedBodyRollDeg),
    pitch = tilt(data.bodyPitchDeg, calc.smoothedBodyPitchDeg),
    autoLevel = calc.hasSlopeCompensation == true or object.spec_slopeCompensation ~= nil,
    headerWear = number(headerWear) or 0,
    headerWearLoss = number(calc.cutterWearLoss) or 0,
    machineWear = number(machineWear) or 0,
    machineWearLoss = number(calc.combineWearLoss) or 0,
  }

  if modSettings().enableMoisture ~= false then
    local weather = modManager().moistureSystem or {}
    -- The tier is asked before this is called, so the window's own gate stays open.
    local _, value, limit, driest, mode, soilState, name = view.getMoistureDisplay(spec, machineType, false, 4)
    if value > MOISTURE_SHOWN_FROM then
      result.condition = conditionOf(value, limit, driest, mode, soilState)
      result.conditionName = name
    end
    result.forecast = view.formatForecastText(
      view.getCachedForecast(systemsWindow, object, memory.currentCrop, machineType, data.isPickup, value, limit)
    )
    result.dew = number(data.strawWetnessRatio or weather.strawWetness, 100)
    result.soil = number(data.soilMoisturePct)
    result.frost = number(data.soilFrost or weather.soilFrost, 100)
    result.dryness = number(data.drynessIndex or weather.drynessIndex, 100)
    result.air = number(weather.lastTempC)
  end
  return result
end

---@param object table
---@param spec table the mod's spec on it
---@param memory table
---@return HarvesterCalibrationModel|nil
local function collectCalibration(object, spec, memory)
  local env = VDT.RealisticHarvesting.env()
  local database, units, window = env.RH_CombineSettingsDatabase, env.RH_UnitConverter, VDT.RealisticHarvesting.window()
  if database == nil or units == nil or window == nil then
    return nil
  end

  local machineType = spec.machineType or memory.machineType or "grain"
  local sensors = VDT.RealisticHarvesting.hasSensors(spec, VDT.RealisticHarvesting.TIER_SENSORS)
  local crop = memory.currentCrop
  local context, factory, advisor
  if crop ~= nil then
    -- The window's own method, on a stand-in that has the one field it reads: the window itself knows
    -- a machine only while it is open.
    context = window.getHarvestContext({ activeVehicle = object }, machineType)
    factory = database:getFactoryPresetForCrop(crop, context)
    if VDT.RealisticHarvesting.hasSensors(spec, TIER_TELEMETRY) then
      advisor = memory:computeAdvisorHints(crop, context)
    end
  end

  ---@type HarvesterCalibrationModel
  local result = { parameters = {}, canSave = sensors }
  -- What the terminal tells two harvesters of the same make apart by; pcall as the fleet channel does.
  local okId, machine = pcall(NetworkUtil.getObjectId, object)
  result.machine = okId and machine or nil
  for _, id in ipairs(database:getParamsForMachineType(machineType)) do
    local value = number(memory.currentSettings[id])
    if value ~= nil then
      local range = units.getPhysicalRange(id, machineType) or {}
      local direction = advisor ~= nil and advisor.dirs[id] or 0
      result.parameters[#result.parameters + 1] = {
        id = id,
        name = modText(database:getParamLabel(machineType, id), id),
        section = sectionOf(machineType, id),
        value = value,
        min = range.min,
        max = range.max,
        step = range.step,
        unit = range.unit,
        base = factory ~= nil and number(factory[id]) or nil,
        advice = direction > 0 and "RAISE" or direction < 0 and "LOWER" or nil,
      }
    end
  end

  if crop ~= nil then
    result.crop = database:getCropDisplayName(crop)
    if advisor ~= nil then
      result.advice = modText(advisor.msgKey, advisor.msgFallback)
    end
    if sensors then
      result.losses = collectLosses(object, spec, memory, context, machineType)
      result.quality = collectQuality(object, spec, memory, machineType)
    end
  end
  collectAssists(spec, memory, context, result)
  collectHarvestPage(object, spec, window, result)

  local saved = VDT.RealisticHarvesting.profilesFor(object, spec)
  if #saved > 0 then
    result.profiles = {}
    for i, profile in ipairs(saved) do
      -- Set to it: the same crop, and every part within a percent.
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
        factory = profile.isFactory == true or nil,
      }
    end
  end
  return result
end

---What this collects, or nil when it fails. A good deal of the mod's own code runs in the window's pages, so
---an update that changes it costs the page and not the readouts. Said once.
---@param collect function
---@param object table
---@param spec table
---@param memory table
---@return table|nil
local function guarded(collect, object, spec, memory)
  local ok, result = pcall(collect, object, spec, memory)
  if ok then
    return result
  end
  if not VDT.RealisticHarvesting.calibrationFailed then
    VDT.RealisticHarvesting.calibrationFailed = true
    local debugger = g_vdTelemetry ~= nil and g_vdTelemetry.debugger or nil
    if debugger ~= nil then
      debugger:warn("RealisticHarvesting: settings incomplete, the mod may have changed: %s", tostring(result))
    end
  end
  return nil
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
  local telemetry = VDT.RealisticHarvesting.hasSensors(spec, TIER_TELEMETRY)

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
    result.calibration = guarded(collectCalibration, object, spec, memory)
    if telemetry then
      result.systems = guarded(collectSystems, object, spec, memory)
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
      local dry = number(data.moistureMinDry)
      if dry ~= nil and dry > 0 then
        result.moistureMin = dry
      end
    end
  end

  if telemetry and settings.enableWeedLoad ~= false then
    result.weeds = number(data.weedRatio, 100)
  end

  model.harvest.realisticHarvesting = result
end
