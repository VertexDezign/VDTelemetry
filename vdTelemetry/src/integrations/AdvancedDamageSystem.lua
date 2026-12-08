-- Optional integration: FS25_AdvancedDamageSystem ("ADS", by id577) — the maintenance mod the
-- cluster's warning lamps were drawn for (see VDTerminal panels/Telltales.kt, issue #79).
--
-- ADS replaces the vanilla damage model outright: every motorized vehicle is split into eight systems
-- (engine, transmission, hydraulics, cooling, electrical, chassis, work process, fuel), each wearing
-- at its own rate, each able to break down, and the whole thing serviced in a workshop that takes
-- game time. It attaches to motorized vehicles only, so an implement keeps its vanilla wear.
--
-- WHAT IT MEANS FOR DATA WE ALREADY EXPORT. Two things quietly change under ADS:
--
--   * `wearable.damage` is pinned to 0. ADS overwrites `updateDamageAmount` to return 0 and the
--     server re-zeroes it every tick, so the vanilla damage figure stops meaning anything on a
--     vehicle (an implement's is still real). Condition lives in ADS's own systems instead — and is
--     deliberately not readable at a glance, see WHAT WE DELIBERATELY DO NOT EXPORT below.
--   * engine temperature becomes ADS's, and is the only one worth having. ADS mirrors its thermal
--     model into `spec_motorized.motorTemperature.value`, but only through `updateMotorTemperature`,
--     which the engine calls **on the server only, and only while the motor runs**. FS25 never syncs
--     that field either (`motorTemperature.valueSend` is dead code in Motorized.lua) — so on a
--     multiplayer client the vanilla figure sits at its initial 20 °C forever, with or without ADS.
--     ADS *does* replicate its own thermal state, and smooths it client-side every frame, so reading
--     `spec.engineTemperature` here is both the ADS answer and the first correct engine temperature
--     this mod has ever exported to an MP client.
--
-- WHAT WE DELIBERATELY DO NOT EXPORT. ADS hides exact numbers on purpose: condition, per-component
-- condition/stress and service level are known to the player only from a workshop inspection.
-- Exporting `spec.conditionLevel` to a dashboard would hand out a permanent free diagnostic and
-- delete that mechanic, so no condition of any kind is on the wire.
--
-- The pre-shift chores -- radiator and air-intake clogging, lubrication -- are out for the same
-- reason, and coarse bands were not enough to save them: they are learned by getting out and walking
-- round the machine, so a dashboard that printed them would hand the player that walk for free.
-- Having to go and look is what they are for. The dashboard never knows more than the driver does.
--
-- Mod-environment isolation: ADS's `ADS_VehiclePerformance` / `ADS_Config` / `ADS_Main` are globals in
-- *its own* Lua environment, so from ours they are reachable only as
-- `FS25_AdvancedDamageSystem.ADS_VehiclePerformance` (see EnhancedLoanSystem.lua, where the same
-- trap already bit). The per-vehicle spec table and the
-- functions ADS registers on the vehicle type are on the vehicle itself, so those are called
-- directly.
--
-- **Written against FS25_AdvancedDamageSystem 0.9.9.3, checked against 0.12.2.2** -- everything here
-- reads that mod's internals, which it is free to rename in any release, and it does: 0.9.2.7 turned
-- the exclusion flag into the method `getIsADSExcluded()`, and 0.9.9.3 rewrote the mod (breakdowns
-- became component conditions, `ADS_Breakdowns` was folded into `ADS_VehiclePerformance`, the config
-- was regrouped under `ADS_Config.FACTORS`, and most workshop jobs became work orders). 0.10.0.3
-- left everything read here as it was; only the service getters were moved onto their new names.
-- 0.12.2.2 kept every name and rewrote the lamp rules instead: the coolant lamp follows the engine
-- alone, the transmission lamp lights off its own oil temperature, the engine lamp comes with an
-- engine control unit rather than a year, the service lamp sits out the bulb check, and an unknown
-- production year no longer hides anything.
-- One version is tracked rather than several, as with every other integration here; a player on an
-- older ADS gets no `vehicle.ads` block rather than a plausible wrong one.
--
-- DELIBERATELY SMALL. After 0.9.9.3 we cut this integration down to the parts that read ADS's
-- vehicle-facing surface, which survived the rewrite, rather than its internal model, which did
-- not: the dashboard (its eight lamps, engine temperature, load, voltage, transmission temperature,
-- and since 0.12 its hydraulic instruments, fuel readout and reversing-fan lamp), the service
-- interval, and for the fleet just the workshop state and the service interval. The
-- inspection result, the breakdown list, the workshop's times and price, the log dates and the
-- maintenance cost are gone on purpose -- each sat on a structure 0.9.9.3 replaced, and nobody knows
-- whether that rework was the last one. Not future work: bring one back only once ADS settles.
--
-- So fail soft, never throw: a missing field means "no ADS data", because a throw in a collector takes
-- the whole telemetry write down with it.
--
-- Namespaced under VDT.* (see aspects/TurnOn.lua).

VDT = VDT or {}
VDT.AdvancedDamageSystem = {}

-- Fields this integration adds to the model, declared here next to the code that sets them (see
-- EnhancedVehicle.lua for why). Mirrored on the shared Kotlin `Ads`.

-- One dashboard lamp: "OFF", "COLD", "WARN" or "CRIT" — ADS's own four indicator colours (its
-- DEFAULT / COOL / WARNING / CRITICAL), by name rather than by hue. A lamp this machine does not
-- have is absent, not "OFF" (see lampYears).
---@alias AdsLampModel string

---@class AdsLampsModel
---@field engine AdsLampModel?
---@field warning AdsLampModel?
---@field brakes AdsLampModel?
---@field battery AdsLampModel?
---@field coolant AdsLampModel?
---@field service AdsLampModel?
---@field transmission AdsLampModel?
---@field oil AdsLampModel?

-- Where this machine is in its service interval. Both in operating hours, both player-visible in
-- game (the shop, the vehicle info panel and ADS's fleet menu all print them).
---@class AdsServiceModel
---@field hours number hours since the last maintenance
---@field interval number hours the manufacturer recommends between them

---@class AdsElectricalModel
---@field systemVoltage number as ADS's dashboard prints it, 24 V systems included
---@field lowBelow number the voltage under which ADS's dashboard warns, on the same scale
---@field unit string

-- The load ADS wears the engine on, as a percentage. NOT the same quantity as `motor.load`, which is
-- the plain engine load and stays exported unchanged: this is that load plus what the driveline is
-- doing under it, so it can read past 100 (see collectLoad). `overloadAt` is where ADS starts
-- charging wear for it, and is configurable, so it travels with the value rather than being a number
-- the terminal knows.
---@class AdsLoadModel
---@field value number
---@field overloadAt number
---@field unit string

-- The work hydraulics' three dashboard instruments (ADS 0.12). `warnAt` / `critAt` are where ADS's
-- dashboard turns the oil temperature orange and red, both "at or above" and both depending on the
-- circuit (a separate one runs cooler), so they travel with the value rather than being numbers the
-- terminal knows. Each part is absent on its own when ADS has nothing for it.
---@class AdsHydraulicTemperatureModel
---@field temperatur TemperaturModel
---@field warnAt number?
---@field critAt number?

-- Flow in l/min: what the pump delivers now, what the functions in use ask of it, and the most it can
-- deliver. `warning` is ADS's own flag (a load-sensing pump near its maximum).
---@class AdsHydraulicFlowModel
---@field value number
---@field demand number?
---@field max number?
---@field warning boolean
---@field unit string

-- Pump outlet pressure in bar, and the relief pressure it is capped at. `warning` is ADS's own flag.
---@class AdsHydraulicPressureModel
---@field value number
---@field max number?
---@field warning boolean
---@field unit string

---@class AdsHydraulicsModel
---@field oil AdsHydraulicTemperatureModel?
---@field flow AdsHydraulicFlowModel?
---@field pressure AdsHydraulicPressureModel?

-- ADS's fuel readout: now, the moving average over its window (5 minutes by default), and per hectare
-- while working a field. Each is absent while ADS has no figure for it.
---@class AdsFuelModel
---@field current number?
---@field average number?
---@field perHectare number?
---@field unit string
---@field areaUnit string

---@class AdsModel
---@field lamps AdsLampsModel?
---@field service AdsServiceModel?
---@field electrical AdsElectricalModel?
---@field load AdsLoadModel?
---@field transmissionTemperatur TemperaturModel?
---@field hydraulics AdsHydraulicsModel?
---@field fuel AdsFuelModel?
---@field fanReversal boolean? present on a machine with a reversible fan; true while a cycle runs

---@class VehicleModel
---@field ads AdsModel?

-- The fleet-channel counterpart of AdsModel: whether a machine NOBODY is sitting in is in the
-- workshop, and where it is in its service interval (see src/collect/FleetExporter.lua). Shapes live
-- in src/model/FleetModel.lua; `service` is the very same block the driven vehicle carries, on
-- purpose -- a machine must not read differently depending on which screen is asking.
---@class FleetVehicleModel
---@field ads FleetAdsModel?

-- ADS's mod name, which is also its env global's key.
VDT.AdvancedDamageSystem.MOD_NAME = "FS25_AdvancedDamageSystem"

-- The lamps we carry, as ids of ADS's HUD indicators (which is also how spec.activeIndicators is
-- keyed), in the order they read on the band.
--
-- All eight ADS's HUD draws. Three have a gate beyond the production year, all ADS's own: a plain
-- manual gearbox has no `transmission` lamp (see gearboxHasLamp), an electric machine no `coolant`
-- one, and the `engine` lamp comes with an engine control unit and only with it (see engineLampFitted).
-- `service` is not a breakdown lamp since 0.9.9.3 (it left ADS's DASHBOARD enum) -- only the overdue
-- test below lights it, exactly as ADS's HUD does.
--
-- Accepted limitation: with FS25_CVTaddon installed, ADS's HUD also promotes its general-warning lamp
-- off that mod's own `spec_CVTaddon.forDBL_*` flags, which we do not read -- another mod's internals,
-- behind a mod nobody here runs, so it would never be seen working.
local LAMPS = { "engine", "warning", "brakes", "battery", "coolant", "service", "transmission", "oil" }

-- ADS's gearbox token for a plain manual (AdvancedDamageSystem.TRANSMISSION_TYPES.MANUAL), the one
-- gearbox its HUD gives no transmission lamp or temperature. Fallback for when that table is out of
-- reach.
local GEARBOX_MANUAL = "manual"

-- MotorState (the engine's own enum, values from vehicles/specializations/enums/MotorState.lua):
-- OFF = 1, IGNITION = 2, STARTING = 3, ON = 4. Named locally because the enum is a base-game global
-- the specs do not stand up.
local MOTOR_OFF = 1
local MOTOR_IGNITION = 2
local MOTOR_STARTING = 3

-- Coolant-lamp temperatures, in °C, as ADS's own HUD applies them: warm-but-watch (above), then
-- trouble (at or above). Literals in the mod too — unlike the cold threshold, which is configurable
-- and read from its config.
local COOLANT_WARN_C = 99
local COOLANT_CRIT_C = 110

-- Transmission-lamp temperatures, in °C, both "at or above". The critical one is a literal in ADS's
-- HUD; the warning one is its configurable overheat threshold, and this is only its shipped default.
local TRANSMISSION_WARN_C = 95
local TRANSMISSION_CRIT_C = 110

-- Fallback for the cold-engine threshold when ADS's config is out of reach; its shipped default.
local COLD_ENGINE_C = 50

-- ... and for the load above which ADS starts charging the engine wear for being overloaded.
local MOTOR_OVERLOADED = 0.85

-- Below this the system voltage is low: ADS's HUD warns on it, against the 12 V scale every machine
-- is simulated on (a hard-coded figure in its HUD, not a config value).
local LOW_VOLTAGE_V = 12

-- Below this much service left, ADS treats the machine as running on spent consumables.
local SERVICE_OVERDUE_RATIO = 1.0

-- The gauge frame the transmission temperature is reported against — the same 20..120 °C the base
-- game gives the coolant gauge, so a second temperature bar reads on the same scale as the first.
local TEMP_GAUGE_MIN_C = 20
local TEMP_GAUGE_MAX_C = 120

-- At or below this, ADS's transmission temperature is not a reading. Its "no such temperature"
-- sentinel is -99, but the value DRIFTS off it once the thermal smoothing has touched it -- it turns
-- up in the -80s on machines that have no CVT at all. ADS's own syncBlinkingWarning tests `> -90`
-- rather than the sentinel for exactly that reason, so this is its number, not one we picked.
--
-- It is only a sanity floor. Whether a machine HAS a transmission temperature is a question about the
-- machine (see gearboxHasLamp), never about the value: a sentinel that drifts cannot be a presence
-- test.
local NO_TRANSMISSION_TEMP_C = -90

-- Our own latch for the indicator lamps, per vehicle. ADS's `activeIndicators[id].isActive` is the
-- same latch, but it is driven from ADS's HUD draw and only for the vehicle the local player is
-- sitting in — so it stands still whenever that HUD is not running. The lamps are a state machine
-- (switchOn latches them, only switchOff clears them), so we keep our own and seed it from theirs.
--
-- Weak-keyed: a vehicle that has been sold or unloaded must not be held alive by this table.
local latches = setmetatable({}, { __mode = "k" })

-- The mod's env global (keyed by the exact mod name); nil when ADS isn't installed.
local function env()
  return type(FS25_AdvancedDamageSystem) == "table" and FS25_AdvancedDamageSystem or nil
end

---ADS's spec on an object, or nil when there is nothing to read: no ADS, not a motorized vehicle
---(ADS attaches to those only), or a vehicle ADS excludes (electric machines and the bikes by
---default, plus anything the player has switched off).
---
---The exclusion question goes to ADS's own `getIsADSExcluded`, and a machine that cannot answer it is
---one we report nothing for. That is stricter than it looks, and deliberately so:
---
---  * An excluded machine still CARRIES the spec table -- ADS's `onPostLoad` returns before populating
---    it -- so its fields sit at their `onLoad` defaults rather than at nothing: `engineTemperature`
---    is -99 and `year` is 2000. A gate that lets one through does not export a gap, it exports
---    fiction: -99 °C on the cluster's temperature gauge, a coolant lamp latched cold, and the full
---    lamp band lit on an electric loader.
---  * The answer stopped being a stored flag in 0.9.2.8, so there is nothing to fall back TO. A
---    machine excluded by default can be brought back in by a Used Equipment Yard item, which only ADS
---    can see; the method is the only place that composition happens.
---  * A missing method means an ADS older than the one above, whose fields we would be reading by
---    their old names anyway. Silence is the honest answer to a version we have not read.
---@param object table a vehicle or implement
---@return table|nil
function VDT.AdvancedDamageSystem.spec(object)
  local spec = object ~= nil and object.spec_AdvancedDamageSystem or nil
  if spec == nil or type(object.getIsADSExcluded) ~= "function" then
    return nil
  end
  -- Third-party code, so contained like every other ADS call (see [call]); a throw is not a "no".
  local ok, excluded = pcall(object.getIsADSExcluded, object)
  if not ok or excluded ~= false then
    return nil
  end
  return spec
end

---Whether ADS is installed and up.
---@return boolean
function VDT.AdvancedDamageSystem.isAvailable()
  return env() ~= nil
end

-- ADS's four indicator colours, as the table it compares against by identity. nil when unreachable,
-- which turns every lit lamp into a plain "WARN" rather than losing the lamp.
local function colours()
  local e = env()
  local performance = e ~= nil and e.ADS_VehiclePerformance or nil
  return type(performance) == "table" and performance.COLORS or nil
end

-- Resolved once from ADS's HUD and then held: the indicator table is built at mission start and never
-- changes after. nil until a live read succeeds, so we keep retrying until one does (a savegame
-- reload rebuilds ADS's HUD, and this file's state outlives it).
local liveLampYears = nil

---The per-lamp year gate, straight out of the table ADS's own dashboard draws from
---(`ADS_Main.hud.indicators`, each entry carrying the id it uses and the year it needs).
---
---Read live rather than mirrored because it is the one part of ADS's lamp behaviour that IS a table
---we can reach: the thresholds around it are literals inside the mod's function bodies, and those we
---have no choice but to copy.
---
---nil when the HUD has not been built, and the lamps then go silent rather than falling back to a
---mirrored copy of the years: which lamps a machine has is ADS's answer to give, and a machine with a
---driver in it always has a HUD built.
---@return table<string, number>|nil lamp id -> year
local function lampYears()
  if liveLampYears ~= nil then
    return liveLampYears
  end
  local e = env()
  local hud = e ~= nil and type(e.ADS_Main) == "table" and e.ADS_Main.hud or nil
  local indicators = type(hud) == "table" and hud.indicators or nil
  if type(indicators) ~= "table" then
    return nil
  end
  local years = {}
  for _, data in pairs(indicators) do
    -- `name` is the id ADS itself indexes activeIndicators by, so taking it from here means a lamp
    -- ADS renames is followed rather than lost.
    if type(data) == "table" and type(data.name) == "string" and tonumber(data.year) ~= nil then
      years[data.name] = tonumber(data.year)
    end
  end
  if next(years) == nil then
    return nil
  end
  liveLampYears = years
  return years
end

-- One of ADS's factor configs (`ADS_Config.FACTORS.<name>`), or nil when out of reach.
local function factor(name)
  local e = env()
  local factors = e ~= nil and type(e.ADS_Config) == "table" and e.ADS_Config.FACTORS or nil
  local data = type(factors) == "table" and factors[name] or nil
  return type(data) == "table" and data or nil
end

-- ADS's cold-engine threshold, which is user-configurable, with its shipped default as the fallback.
local function coldEngineThreshold()
  local engine = factor("COLD_ENGINE")
  return tonumber(engine ~= nil and engine.TEMPERATURE_THRESHOLD or nil) or COLD_ENGINE_C
end

-- ADS's transmission-overheat threshold, also user-configurable; it is where the transmission lamp
-- goes orange.
local function transmissionWarnThreshold()
  local overheat = factor("TRANSMISSION_OVERHEAT")
  return tonumber(overheat ~= nil and overheat.TEMPERATURE_THRESHOLD or nil) or TRANSMISSION_WARN_C
end

-- ADS's engine-overload threshold, also user-configurable, with its shipped default as the fallback.
local function overloadThreshold()
  local load = factor("ENGINE_LOAD")
  return tonumber(load ~= nil and load.LOAD_THRESHOLD or nil) or MOTOR_OVERLOADED
end

-- One of ADS's colour tables -> our severity name. Compared by identity, which is how ADS's own
-- COLOR_PRIORITY keys them; an unrecognized colour is still a lamp that is on, so it reads as WARN.
local function severityOf(colour, palette)
  if palette == nil or colour == nil then
    return "WARN"
  end
  if colour == palette.CRITICAL then
    return "CRIT"
  elseif colour == palette.WARNING then
    return "WARN"
  elseif colour == palette.COOL then
    return "COLD"
  end
  return nil -- DEFAULT: the lamp is off
end

-- Call one of ADS's own methods on a vehicle, containing anything it throws. Its getters walk the
-- machine's maintenance log and do arithmetic over it, which is third-party code over third-party
-- state; this collector runs inside the LATENCY-CRITICAL telemetry write, so a throw here would cost
-- the whole dashboard its tick for as long as the machine stayed in that state.
---@return any|nil, any|nil the method's first two results, or nil when it is missing or threw
local function call(vehicle, name, ...)
  if type(vehicle[name]) ~= "function" then
    return nil
  end
  local ok, first, second = pcall(vehicle[name], vehicle, ...)
  if not ok then
    return nil
  end
  return first, second
end

---One of ADS's class-level capability queries (`AdvancedDamageSystem.<name>(vehicle)`), contained.
---False when it is missing or throws: every one of these answers a "does it have" question, and a
---machine we cannot ask is one we draw nothing extra for.
---@param name string
---@param vehicle table
---@return boolean
local function capability(name, vehicle)
  local e = env()
  local class = e ~= nil and e.AdvancedDamageSystem or nil
  local fn = type(class) == "table" and class[name] or nil
  if type(fn) ~= "function" then
    return false
  end
  local ok, result = pcall(fn, vehicle)
  return ok and result == true
end

---Whether ADS gives this machine's gearbox a transmission lamp and a transmission temperature on its
---dashboard: every gearbox it classifies except a plain manual. The classification is ADS's own
---(`getTransmissionType`, which it registers on the vehicle and reads off the store's transmission
---name), so a gearbox it calls something we have never heard of still gets the lamp, as in its HUD.
---A machine that cannot answer gets neither.
---@param vehicle table
---@return boolean
local function gearboxHasLamp(vehicle)
  local gearbox = call(vehicle, "getTransmissionType")
  if type(gearbox) ~= "string" then
    return false
  end
  local e = env()
  local class = e ~= nil and e.AdvancedDamageSystem or nil
  local types = type(class) == "table" and class.TRANSMISSION_TYPES or nil
  local manual = type(types) == "table" and types.MANUAL or GEARBOX_MANUAL
  return gearbox ~= manual
end

---Whether a machine has a lamp introduced in `lampYear`: built after it, as ADS's HUD gates every
---lamp and gauge (its `getIsIndicatorFitted`). A machine whose production year ADS does not know --
---no store or catalog year, so `spec.year` is a placeholder 2000 -- has them all: since 0.12 ADS
---treats the placeholder as no evidence either way. A lamp with no year at all is one ADS's HUD no
---longer has, and stays absent.
---@param spec table ADS's spec
---@param lampYear number|nil
---@return boolean
local function fitted(spec, lampYear)
  if lampYear == nil then
    return false
  end
  return spec.isYearKnown == false or lampYear < (tonumber(spec.year) or 0)
end

---Whether this machine has ADS's engine lamp, and with it the engine-load reading: since 0.12 that is
---a question of whether it has an engine control unit, which ADS answers off its catalog, the
---player's vehicle setup or (failing both) a 1995 year heuristic -- `ADS_VehicleProfile`'s
---`getHasElectronicEngineControl`. Only an ADS without that getter falls back to the year gate, which
---is ADS's own HUD fallback too. A getter that answers nil or throws is a machine without one, as on
---ADS's dashboard.
---@param vehicle table
---@param spec table ADS's spec
---@param years table<string, number>|nil the HUD's year table (see lampYears)
---@return boolean
local function engineLampFitted(vehicle, spec, years)
  local e = env()
  local profile = e ~= nil and e.ADS_VehicleProfile or nil
  local fn = type(profile) == "table" and profile.getHasElectronicEngineControl or nil
  if type(fn) ~= "function" then
    return years ~= nil and fitted(spec, years.engine)
  end
  local ok, result = pcall(fn, vehicle)
  return ok and result == true
end

-- Evaluate one of ADS's switchOn/switchOff conditions, which the mod aggregates into a function but
-- may leave as a plain boolean on an older stage definition. Contained for the same reason as [call].
local function condition(fn, vehicle)
  if type(fn) == "boolean" then
    return fn
  end
  if type(fn) ~= "function" then
    return false
  end
  local ok, result = pcall(fn, vehicle)
  return ok and result == true
end

-- The severity of the breakdown-driven part of one lamp, or nil when no active breakdown lights it.
-- Mirrors ADS's own HUD state machine: an indicator latches on when any of its switchOn conditions
-- holds and only lets go when a switchOff one does.
local function breakdownSeverity(vehicle, spec, latch, palette, id)
  local indicators = spec.activeIndicators
  local indicator = type(indicators) == "table" and indicators[id] or nil
  if indicator == nil then
    latch[id] = nil
    return nil
  end
  local on = latch[id]
  if on == nil then
    on = indicator.isActive == true -- seed from ADS's own latch the first time we see this lamp
  end
  if not on then
    on = condition(indicator.switchOn, vehicle)
  end
  if on and condition(indicator.switchOff, vehicle) then
    on = false
  end
  latch[id] = on
  if not on then
    return nil
  end
  return severityOf(indicator.color, palette)
end

-- The coolant lamp's own rules, on top of any breakdown lighting it, as ADS's HUD applies them since
-- 0.12: the engine temperature alone (a CVT's oil no longer counts towards it -- it has a lamp of its
-- own now, see transmissionSeverity). Boiling is red whatever a breakdown said; warm and cold only
-- show while no breakdown has the lamp lit, because a breakdown's own colour outranks them.
local function coolantSeverity(spec, severity)
  local engine = tonumber(spec.engineTemperature)
  if engine == nil then
    return severity
  end
  if engine >= COOLANT_CRIT_C then
    return "CRIT"
  elseif severity == nil and engine > COOLANT_WARN_C then
    return "WARN"
  elseif severity == nil and engine < coldEngineThreshold() then
    return "COLD"
  end
  return severity
end

-- The transmission lamp's own rules, the same shape as the coolant lamp's: red at its critical
-- temperature whatever a breakdown said, orange from ADS's overheat threshold while nothing else has
-- it lit. Only ever asked on a gearbox that has the lamp (never a plain manual), as in ADS's HUD.
--
-- No sentinel test needed here: ADS's non-reading (-99, drifting into the -80s, see
-- NO_TRANSMISSION_TEMP_C) is below both thresholds, so it can only ever leave the lamp alone.
local function transmissionSeverity(spec, severity)
  local transmission = tonumber(spec.transmissionTemperature)
  if transmission == nil then
    return severity
  end
  if transmission >= TRANSMISSION_CRIT_C then
    return "CRIT"
  elseif severity == nil and transmission >= transmissionWarnThreshold() then
    return "WARN"
  end
  return severity
end

-- One decimal, without MathUtil: the specs stand up ValueMapper but not the engine's math globals,
-- and both figures below want tenths rather than the mapper's default hundredths.
local function round1(value)
  return math.floor(value * 10 + 0.5) / 10
end

---ADS's dashboard multiplier for this machine's battery grade (`ADS_Electrical.getDisplayVoltageMultiplier`):
---2 on a 24 V system, 1 otherwise. 1 when it is out of reach or answers nonsense, which is the 12 V
---every machine is simulated as.
---@param vehicle table
---@return number
local function voltageScale(vehicle)
  local e = env()
  local electrical = e ~= nil and e.ADS_Electrical or nil
  local fn = type(electrical) == "table" and electrical.getDisplayVoltageMultiplier or nil
  if type(fn) ~= "function" then
    return 1
  end
  local ok, scale = pcall(fn, vehicle)
  scale = ok and tonumber(scale) or nil
  return (scale ~= nil and scale > 0) and scale or 1
end

---ADS's service hours as its dashboard and fleet menu print them (`ADS_Utils.getServiceIntervalDisplayHours`),
---or nil when that is out of reach or answers nonsense. The two can differ from the getters' own: with
---FS25_ingameTimeOperatingHours installed, ADS multiplies both by the game's time scale for display.
---Asked of ADS rather than redone here, so the mod check and the arithmetic stay ADS's own.
---@param vehicle table
---@return number|nil, number|nil hours since, hours recommended
local function displayHours(vehicle)
  local e = env()
  local utils = e ~= nil and e.ADS_Utils or nil
  local fn = type(utils) == "table" and utils.getServiceIntervalDisplayHours or nil
  if type(fn) ~= "function" then
    return nil
  end
  local ok, hours, interval = pcall(fn, vehicle)
  hours, interval = ok and tonumber(hours) or nil, ok and tonumber(interval) or nil
  if hours == nil or interval == nil or interval <= 0 then
    return nil
  end
  return hours, interval
end

---How far into its service interval this machine is, as hours-since and hours-recommended. Both
---come from the getters ADS's own HUD draws its service fraction from, which fold in the maintenance
---it has actually had and the interval the player picked. (The older `getHoursSinceLastMaintenance` /
---`getMaintenanceInterval` still exist, but ADS keeps them only as compatibility wrappers.)
---
---Reported on ADS's display scale (see displayHours) when it can give one, so the figures match what
---the player reads in game; the raw getters are the fallback. The getters are still asked first: a
---machine that cannot answer them has no interval, and ADS's display helper would quietly substitute
---its configured default for one.
---
---Whether the machine is overdue is decided on the raw, unrounded getters, as ADS decides it. The
---scale cancels out of the ratio, but the rounding to one decimal does not: 5.06 h of 5.04 is overdue
---at scale 1 (5.1 / 5.0) and not at scale 2 (10.1 / 10.1).
---@param vehicle table
---@return AdsServiceModel|nil service nil when either getter is missing or the interval is degenerate
---@return boolean overdue past the interval the manufacturer recommends, i.e. the service lamp is due
local function collectService(vehicle)
  -- Parenthesised: `call` returns two values, and tonumber's second argument is a *base*.
  local hours = tonumber((call(vehicle, "getServiceIntervalElapsedHours")))
  local interval = tonumber((call(vehicle, "getServiceInterval")))
  if hours == nil or interval == nil or interval <= 0 then
    return nil, false
  end
  local overdue = (hours / interval) > SERVICE_OVERDUE_RATIO
  local shownHours, shownInterval = displayHours(vehicle)
  if shownHours ~= nil then
    hours, interval = shownHours, shownInterval
  end
  return { hours = round1(hours), interval = round1(interval) }, overdue
end

---The dashboard lamps, exactly as ADS drives its own: dark with the key out, every lamp but the
---service one lit while the starter turns (a real bulb check), and otherwise whatever the machine's
---breakdowns, temperatures and service interval say. Only the lamps this machine actually has are
---reported: its production year, its gearbox, its fuel and its engine control unit all decide that,
---as in ADS's HUD.
---@param vehicle table
---@param spec table ADS's spec
---@param serviceOverdue boolean whether the service interval has run out (see collectService)
---@param gearboxLamp boolean whether the gearbox has a transmission lamp at all (see gearboxHasLamp)
---@param engineLamp boolean whether the machine has the engine lamp (see engineLampFitted)
---@return AdsLampsModel|nil
local function collectLamps(vehicle, spec, serviceOverdue, gearboxLamp, engineLamp)
  local motorState = call(vehicle, "getMotorState")
  local years = lampYears()
  if motorState == nil or years == nil then
    return nil
  end
  local latch = latches[vehicle]
  if latch == nil then
    latch = {}
    latches[vehicle] = latch
  end

  local palette = colours()
  -- With the key out ADS's dashboard is dark and its latches are released; ours follow, so a lamp
  -- does not come back lit from before the machine was shut down.
  local off = motorState == MOTOR_OFF
  -- Ignition and cranking light everything the machine has, which is what a real cluster does while
  -- the starter turns and the one moment a driver can see that the lamps still work.
  local bulbCheck = motorState == MOTOR_IGNITION or motorState == MOTOR_STARTING
  local electric = capability("getIsElectricVehicle", vehicle)

  local lamps = {}
  local any = false
  for _, id in ipairs(LAMPS) do
    local has
    if id == "engine" then
      has = engineLamp
    elseif id == "transmission" then
      has = gearboxLamp and fitted(spec, years.transmission)
    elseif id == "coolant" then
      has = fitted(spec, years.coolant) and not electric
    else
      has = fitted(spec, years[id])
    end
    if has then
      local severity
      if off then
        latch[id] = nil
      else
        -- Worked out even under the bulb check, which only paints over it: ADS keeps driving its
        -- latches while the starter turns, so a lamp latched on cranking is still lit once it catches.
        severity = breakdownSeverity(vehicle, spec, latch, palette, id)
        if id == "coolant" then
          severity = coolantSeverity(spec, severity)
        elseif id == "transmission" then
          severity = transmissionSeverity(spec, severity)
        elseif id == "service" and severity == nil and serviceOverdue then
          severity = "WARN"
        end
        -- Since 0.12 the service lamp sits the check out: it reports maintenance that is actually
        -- due, so lighting it on every start would cry wolf.
        if bulbCheck and id ~= "service" then
          severity = "WARN"
        end
      end
      lamps[id] = severity or "OFF"
      any = true
    end
  end
  if not any then
    return nil
  end
  return lamps
end

---The load ADS wears the engine on, and where it starts charging for it.
---
---This is `dynamicMotorLoad`, which is the plain engine load everywhere except on a field with an
---implement down and working -- there ADS adds what the driveline is doing under the draft, and the
---sum is allowed past 100%. It is the figure ADS puts on its own dashboard and the one its overload
---wear keys off, so under ADS it is the load that means something; `motor.load` stays exported
---beside it, unchanged, because the plain engine load is still true and is not what this replaces.
---
---Reported uncapped. ADS's HUD clips its own readout at 100%, but the amount by which a machine is
---over is exactly what a driver would change their driving for, and it is not a number ADS hides --
---it colours the same readout to say so.
---@param spec table
---@return AdsLoadModel|nil
local function collectLoad(spec)
  local load = tonumber(spec.dynamicMotorLoad)
  if load == nil then
    return nil
  end
  return {
    value = tonumber(ValueMapper.mapPercentage(math.max(load, 0), 0)),
    overloadAt = tonumber(ValueMapper.mapPercentage(overloadThreshold(), 0)),
    unit = "%",
  }
end

-- Pump ratings per vehicle, re-resolved only when ADS hands over a new instrument sample (its readings
-- table is replaced whenever a value changes), exactly as its own HUD caches them: resolving walks the
-- machine's catalog data and is not something to redo on every telemetry write.
local pumps = setmetatable({}, { __mode = "k" })

---The pump's maximum flow and relief pressure, from ADS's own resolver; nil, nil when out of reach.
---@param hydraulic table ADS_Hydraulic
---@param vehicle table
---@param sample table ADS's current readings table
---@return number|nil, number|nil
local function pumpRatings(hydraulic, vehicle, sample)
  local cached = pumps[vehicle]
  if cached == nil or cached.sample ~= sample then
    local pump
    if type(hydraulic.resolvePump) == "function" then
      local ok, result = pcall(hydraulic.resolvePump, vehicle)
      pump = ok and type(result) == "table" and result or nil
    end
    cached = { sample = sample, pump = pump }
    pumps[vehicle] = cached
  end
  local pump = cached.pump
  if pump == nil then
    return nil, nil
  end
  local maxFlow, relief = tonumber(pump.maxFlow), tonumber(pump.relief)
  return (maxFlow ~= nil and maxFlow > 0) and maxFlow or nil, (relief ~= nil and relief > 0) and relief or nil
end

---Where ADS's dashboard turns the hydraulic oil temperature orange and red, for this circuit. A
---circuit of its own has a lower warning point than one shared with the transmission; the red point
---is one figure for both. Mirrors `ADS_Hydraulic.getReadings`, which works the state out but does not
---hand the thresholds back.
---@param hydraulic table ADS_Hydraulic
---@param vehicle table
---@param spec table ADS's spec
---@return number|nil, number|nil warning, critical
local function hydraulicThresholds(hydraulic, vehicle, spec)
  local overheat = factor("HYDRAULIC_OVERHEAT")
  if overheat == nil then
    return nil, nil
  end
  local separate = false
  if type(hydraulic.hasSeparateCircuit) == "function" then
    local ok, result = pcall(hydraulic.hasSeparateCircuit, vehicle)
    separate = ok and result == true and spec.hydraulicOilTemperature ~= nil
  end
  local limits = separate and overheat.SEPARATE or overheat.SHARED
  local warn = type(limits) == "table" and tonumber(limits.TEMPERATURE_THRESHOLD) or nil
  return warn, tonumber(overheat.INDICATOR_CRITICAL_TEMPERATURE)
end

---The work hydraulics as ADS's dashboard shows them (0.12): oil temperature, flow and pressure. Nil on
---a machine ADS simulates no work hydraulics for -- its readings table is then absent, on the server
---and on a client alike, since ADS syncs it -- and on an ADS that has no hydraulics module.
---
---Read through ADS's own accessors rather than its readings table, so the instrument precision (tenths
---of l/min, whole bar) and the shared-or-separate choice of oil temperature stay ADS's.
---@param vehicle table
---@param spec table ADS's spec
---@return AdsHydraulicsModel|nil
local function collectHydraulics(vehicle, spec)
  local e = env()
  local hydraulic = e ~= nil and e.ADS_Hydraulic or nil
  if type(hydraulic) ~= "table" or type(hydraulic.getReadings) ~= "function" then
    return nil
  end
  local sample = spec.hydraulicReadings
  if sample == nil then
    return nil
  end
  local ok, temperature, flow, pressure, _, flowWarning, pressureWarning = pcall(hydraulic.getReadings, vehicle)
  if not ok or flow == nil then
    return nil
  end

  local maxFlow, relief = pumpRatings(hydraulic, vehicle, sample)
  ---@type AdsHydraulicsModel
  local model = {}

  temperature = tonumber(temperature)
  -- The same drifting "no reading" floor as the transmission's (see NO_TRANSMISSION_TEMP_C): on a
  -- shared circuit this IS the transmission oil, and ADS's own getReadings tests `> -90` too.
  if temperature ~= nil and temperature > NO_TRANSMISSION_TEMP_C then
    local warn, crit = hydraulicThresholds(hydraulic, vehicle, spec)
    model.oil = {
      temperatur = { value = math.floor(temperature), min = TEMP_GAUGE_MIN_C, max = TEMP_GAUGE_MAX_C, unit = "°C" },
      warnAt = warn,
      critAt = crit,
    }
  end

  flow = tonumber(flow)
  if flow ~= nil then
    local demand = nil
    if type(hydraulic.getDemandReading) == "function" then
      local okDemand, value = pcall(hydraulic.getDemandReading, vehicle)
      demand = okDemand and tonumber(value) or nil
    end
    model.flow = {
      value = round1(flow),
      demand = demand ~= nil and round1(demand) or nil,
      max = maxFlow ~= nil and round1(maxFlow) or nil,
      warning = flowWarning == true,
      unit = "l/min",
    }
  end

  pressure = tonumber(pressure)
  if pressure ~= nil then
    model.pressure = {
      value = math.floor(pressure + 0.5),
      max = relief ~= nil and math.floor(relief + 0.5) or nil,
      warning = pressureWarning == true,
      unit = "bar",
    }
  end

  if next(model) == nil then
    return nil
  end
  return model
end

---ADS's fuel readout (0.12): litres an hour now, the same averaged over ADS's window, and litres a
---hectare while the machine works a field. ADS keeps it on every peer that draws a HUD, so a
---multiplayer client has its own. Nil when ADS has no figure at all -- an electric machine, or one
---ADS has not sampled yet.
---
---Litres always: ADS offers mpg and km/l as a HUD setting, which is a display preference rather than a
---fact about the machine.
---@param spec table ADS's spec
---@return AdsFuelModel|nil
local function collectFuel(spec)
  local readings = spec.fuelReadings
  if type(readings) ~= "table" then
    return nil
  end
  local function reading(field)
    local value = tonumber(readings[field])
    return value ~= nil and round1(math.max(value, 0)) or nil
  end
  local current, average, perHectare = reading("current"), reading("average"), reading("perHectare")
  if current == nil and average == nil and perHectare == nil then
    return nil
  end
  return { current = current, average = average, perHectare = perHectare, unit = "l/h", areaUnit = "l/ha" }
end

---ADS's reversing-fan lamp: nil on a machine without a reversible fan (or with ADS's lamp for it
---switched off), otherwise whether a blow-out cycle is running right now. ADS keeps that window on
---the client that draws the lamp, so it is read there, and lights the lamp for exactly its length.
---@param vehicle table
---@return boolean|nil
local function collectFanReversal(vehicle)
  local e = env()
  local consumables = e ~= nil and e.ADS_Consumables or nil
  if type(consumables) ~= "table" or type(consumables.hasReversibleFan) ~= "function" then
    return nil
  end
  local config = e.ADS_Config
  local consumablesConfig = type(config) == "table" and config.CONSUMABLES or nil
  local reversal = type(consumablesConfig) == "table" and consumablesConfig.RADIATOR_FAN_REVERSAL or nil
  local indicator = type(reversal) == "table" and reversal.INDICATOR or nil
  if type(indicator) ~= "table" or indicator.ENABLED ~= true then
    return nil
  end
  local ok, fitted = pcall(consumables.hasReversibleFan, vehicle)
  if not ok or fitted ~= true then
    return nil
  end
  if type(consumables.getRadiatorFanIndicatorElapsed) ~= "function" then
    return false
  end
  local okElapsed, elapsed = pcall(consumables.getRadiatorFanIndicatorElapsed, vehicle)
  return okElapsed and elapsed ~= nil
end

---Object stage: runs per vehicle/implement during the walk (see registry.lua).
---
---Everything here is additive except the engine temperature, which is a *correction*: the vanilla
---figure the core collector read is stale under ADS (see the header), so it is overwritten in place
---rather than added alongside, and every existing consumer of `motor.temperatur` is fixed for free.
---@param object table a vehicle or implement (only motorized vehicles carry ADS's spec)
---@param model table the object's already core-collected model
function VDT.AdvancedDamageSystem.contributeObject(object, model)
  local spec = VDT.AdvancedDamageSystem.spec(object)
  if spec == nil then
    return
  end

  local engineTemp = tonumber(spec.engineTemperature)
  if engineTemp ~= nil and model.motor ~= nil and model.motor.temperatur ~= nil then
    model.motor.temperatur.value = math.floor(engineTemp)
  end

  ---@type AdsModel
  local ads = {}

  -- Asked once and handed down. `gearboxLamp` must not fall back to reading the answer out of the
  -- temperature (see NO_TRANSMISSION_TEMP_C): it is whether the gearbox has a lamp and a temperature
  -- of its own at all. `engineLamp` is whether the machine has an engine control unit.
  local years = lampYears()
  local gearboxLamp = gearboxHasLamp(object)
  local engineLamp = engineLampFitted(object, spec, years)

  local service, serviceOverdue = collectService(object)
  ads.service = service
  ads.lamps = collectLamps(object, spec, serviceOverdue, gearboxLamp, engineLamp)
  -- Where ADS's HUD prints it: beside the engine lamp, so only on a machine with an engine control
  -- unit. (ADS also lets a player hide the readout on their own HUD; that is a display preference,
  -- not a fact about the machine, so it does not reach the wire.)
  if engineLamp then
    ads.load = collectLoad(spec)
  end

  -- Exactly where ADS's HUD prints it: under the transmission lamp, so on every gearbox but a plain
  -- manual, and only on a machine new enough to have that lamp. The terminal draws a second
  -- temperature bar off the field's presence, and a bar for oil the dashboard does not show is worse
  -- than no bar at all. A HUD that has not been built yet (no year table) means no lamp, so no field.
  local transmissionShown = gearboxLamp and years ~= nil and fitted(spec, years.transmission)
  local transmissionTemp = tonumber(spec.transmissionTemperature)
  if transmissionShown and transmissionTemp ~= nil and transmissionTemp > NO_TRANSMISSION_TEMP_C then
    ---@type TemperaturModel
    ads.transmissionTemperatur = {
      value = math.floor(transmissionTemp),
      min = TEMP_GAUGE_MIN_C,
      max = TEMP_GAUGE_MAX_C,
      unit = "°C",
    }
  end

  -- System voltage rather than the battery's own terminal voltage: it is what the machine's
  -- electrics actually see, and what ADS's own low-voltage warning tests. On the dashboard's scale:
  -- ADS simulates every machine as a 12 V system and prints the figure multiplied up by battery grade
  -- (its largest grade is a 24 V system, on heavy machinery), so a raw 13.8 is 27.6 on a combine's
  -- HUD and must be here too. The warning moves with it -- ADS tests the raw figure against 12 V --
  -- so `lowBelow` travels with the value rather than being a number the terminal knows.
  local voltage = tonumber(spec.systemVoltageV)
  if voltage ~= nil then
    local scale = voltageScale(object)
    ads.electrical = { systemVoltage = round1(voltage * scale), lowBelow = LOW_VOLTAGE_V * scale, unit = "V" }
  end

  ads.hydraulics = collectHydraulics(object, spec)
  ads.fuel = collectFuel(spec)
  ads.fanReversal = collectFanReversal(object)

  if next(ads) ~= nil then
    model.ads = ads
  end
end

---ADS's own STATUS values are i18n keys ("ads_spec_state_ready"), which is not a token to put on the
---wire. Resolved against ADS's table so a status it renames is followed rather than mistranslated,
---with the key's own shape as the fallback for when that table is out of reach.
---
---A string neither of those resolves is reported as UNKNOWN rather than dropped: whatever a future
---ADS calls it, the one thing known about it is that it is not the state that maps to READY, and the
---terminal must not print "ready to work" over a state nobody has read (see AdsState).
---@param currentState any
---@return string|nil the state token, or nil when the machine has no ADS state at all
local function stateToken(currentState)
  if type(currentState) ~= "string" then
    return nil
  end
  local e = env()
  local class = e ~= nil and e.AdvancedDamageSystem or nil
  local statuses = type(class) == "table" and class.STATUS or nil
  if type(statuses) == "table" then
    for name, value in pairs(statuses) do
      if value == currentState and type(name) == "string" then
        return name
      end
    end
  end
  local suffix = string.match(currentState, "^ads_spec_state_(%a+)$")
  return suffix ~= nil and string.upper(suffix) or "UNKNOWN"
end

---Fleet stage: runs per machine of the fleet channel (see registry.lua and collect/FleetExporter).
---
---A different block from [contributeObject]'s, deliberately: that one is the dashboard of the machine
---you are IN -- lamps, load, temperatures, all of which are live readings that mean nothing for a
---machine parked in a shed. This one answers whether the machine can go out at all: is it in the
---workshop, and is it due for service.
---
---It reads the per-vehicle spec rather than ADS's `ADS_Main.vehicles` table, which is keyed by
---`uniqueId` and therefore empty of anything useful on a multiplayer client. The spec itself is
---synced (onReadStream/onReadUpdateStream), so a client sees the same fleet the server does.
---@param vehicle table
---@param row table the machine's already core-collected fleet row
function VDT.AdvancedDamageSystem.contributeFleetVehicle(vehicle, row)
  local spec = VDT.AdvancedDamageSystem.spec(vehicle)
  if spec == nil then
    return
  end

  local state = stateToken(spec.currentState)
  if state == nil then
    return -- no state at all means no ADS record worth reporting
  end

  ---@type FleetAdsModel
  row.ads = {
    state = state,
    service = (collectService(vehicle)),
  }
end

-- Test seam: drop the per-vehicle lamp latches and the resolved year table between spec cases.
function VDT.AdvancedDamageSystem.reset()
  latches = setmetatable({}, { __mode = "k" })
  pumps = setmetatable({}, { __mode = "k" })
  liveLampYears = nil
end
