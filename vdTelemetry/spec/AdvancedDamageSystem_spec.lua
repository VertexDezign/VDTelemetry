-- Unit tests for the FS25_AdvancedDamageSystem integration (src/integrations/AdvancedDamageSystem.lua).
--
-- Run with `busted` from the vdTelemetry/ directory. ADS's constants live in its own Lua environment,
-- so the stubs plant `FS25_AdvancedDamageSystem.*` rather than bare globals -- the isolation trap the
-- integration is written around.
--
-- What is worth pinning down: that the lamps follow ADS's own state machine rather than a snapshot
-- (a latched indicator stays lit after its switchOn stops holding), that the key-out and cranking
-- states are what ADS says they are, that a machine only gets the lamps its production year gives it,
-- that the engine temperature is a correction of the core-collected value rather than an addition,
-- and that nothing leaks out of what ADS hides -- neither the exact values behind its workshop
-- diagnostic nor the chores it makes you get out of the cab to look at.

if ValueMapper == nil then
  dofile("src/mapper/ValueMapper.lua")
end
if VDT == nil or VDT.AdvancedDamageSystem == nil then
  dofile("src/integrations/AdvancedDamageSystem.lua")
end
-- The fleet cases encode a row to check that nothing ADS hides is anywhere in it.
if Json == nil then
  dofile("src/utils/Json.lua")
end

-- ADS's four indicator colours are compared by table identity, so the stub must hand out the *same*
-- tables the integration will see -- which is exactly how ADS keys its own COLOR_PRIORITY.
local COLORS = {
  DEFAULT = { 1, 1, 1, 0.03 },
  COOL = { 0.0097, 0.4287, 0.6445, 1 },
  WARNING = { 1, 0.4287, 0.0006, 1 },
  CRITICAL = { 0.8069, 0.0097, 0.0097, 1 },
}

---One entry of ADS_Hud's indicator table: the id it drives the lamp by, and the production year a
---machine must beat to have that lamp at all.
local function hudIndicator(name, year)
  return { name = name, year = year, icon = {} }
end

local function stubMod(over)
  over = over or {}
  _G.FS25_AdvancedDamageSystem = {
    -- 0.9.9.3 folded ADS_Breakdowns into ADS_VehiclePerformance; the colours moved with it.
    ADS_VehiclePerformance = over.noColours and {} or { COLORS = COLORS },
    -- ADS's specialization class, which is where its STATUS values live.
    AdvancedDamageSystem = {
      TRANSMISSION_TYPES = { MANUAL = "manual", POWERSHIFT = "powershift", VARIABLE = "variable" },
      -- ADS's capability queries; the stub machine carries the answers it should give.
      getIsElectricVehicle = function(vehicle)
        return vehicle.electric == true
      end,
      STATUS = {
        READY = "ads_spec_state_ready",
        INSPECTION = "ads_spec_state_inspection",
        MAINTENANCE = "ads_spec_state_maintenance",
        REPAIR = "ads_spec_state_repair",
        BROKEN = "ads_spec_state_broken",
      },
    },
    ADS_Config = {
      FACTORS = {
        ENGINE_LOAD = { LOAD_THRESHOLD = 0.85 },
        COLD_ENGINE = { TEMPERATURE_THRESHOLD = 50 },
        TRANSMISSION_OVERHEAT = { TEMPERATURE_THRESHOLD = 95 },
        HYDRAULIC_OVERHEAT = {
          SHARED = { TEMPERATURE_THRESHOLD = 95 },
          SEPARATE = { TEMPERATURE_THRESHOLD = 80 },
          INDICATOR_CRITICAL_TEMPERATURE = 100,
        },
      },
      CONSUMABLES = {
        RADIATOR_FAN_REVERSAL = { INDICATOR = { ENABLED = over.fanLampOff ~= true } },
      },
    },
    -- 0.12's hydraulics module, over the readings table the stub machine carries -- the accessors are
    -- ADS's own, and only the shape they hand back matters here.
    ADS_Hydraulic = over.noHydraulics and {}
      or {
        getReadings = function(vehicle)
          local spec = vehicle.spec_AdvancedDamageSystem
          local readings = spec.hydraulicReadings
          if readings == nil then
            return nil
          end
          local temperature = spec.hydraulicOilTemperature or spec.transmissionTemperature
          return temperature,
            readings.flow / 10,
            readings.pressure,
            false,
            readings.flowWarning,
            readings.pressureWarning
        end,
        getDemandReading = function(vehicle)
          local readings = vehicle.spec_AdvancedDamageSystem.hydraulicReadings
          return readings ~= nil and readings.demand / 10 or nil
        end,
        hasSeparateCircuit = function(vehicle)
          return vehicle.separateCircuit == true
        end,
        resolvePump = function(vehicle)
          vehicle.pumpResolves = (vehicle.pumpResolves or 0) + 1
          return { maxFlow = 120, relief = 210 }
        end,
      },
    ADS_Consumables = {
      hasReversibleFan = function(vehicle)
        return vehicle.reversibleFan == true
      end,
      getRadiatorFanIndicatorElapsed = function(vehicle)
        return vehicle.fanCycle
      end,
    },
    -- 0.12's engine-control-unit question, which gates the engine lamp; the stub machine carries the
    -- answer (see makeVehicle's `ecu`).
    ADS_VehicleProfile = over.noEcuGetter and {} or {
      getHasElectronicEngineControl = function(vehicle)
        if vehicle.ecuThrows then
          error("ADS threw")
        end
        return vehicle.ecu
      end,
    },
    -- The HUD instance ADS_Main builds at mission start; its indicator table is where the year gate
    -- is read from at runtime rather than mirrored.
    ADS_Main = over.noHud and {} or {
      hud = {
        indicators = over.indicators or {
          engine = hudIndicator("engine", 1990),
          transmission = hudIndicator("transmission", 2000),
          brakes = hudIndicator("brakes", 1980),
          battery = hudIndicator("battery", 1950),
          coolant = hudIndicator("coolant", 1950),
          warning = hudIndicator("warning", 1990),
          service = hudIndicator("service", 1970),
          oil = hudIndicator("oil", 1950),
        },
      },
    },
  }
end

---One ADS indicator, as `recalculateAndApplyIndicators` leaves it: a colour, a latch, and the two
---predicates the HUD drives it with.
local function indicator(colour, on, off, isActive)
  return {
    color = colour,
    isActive = isActive or false,
    switchOn = function()
      return on == true
    end,
    switchOff = function()
      return off == true
    end,
  }
end

---A motorized vehicle carrying ADS's spec. `motorState` is the engine's own enum (OFF 1, IGNITION 2,
---STARTING 3, ON 4).
---
---`gearbox` is what ADS's `getTransmissionType` answers: "variable" on a CVT, a plain "manual"
---otherwise, unless the case says. `noGearbox` builds one that cannot answer.
---
---`ecu` is ADS's engine-control-unit answer, true unless the case says; `yearUnknown` is a machine
---ADS has no production year for, whose `year` is then only its placeholder.
---
---`excluded` is asked through `getIsADSExcluded`, which is how 0.9.9.3 answers it. `noExclusionMethod`
---builds a machine from an ADS too old to have that method, and `exclusionThrows` one whose method is
---there but blows up in third-party code.
local function makeVehicle(over)
  over = over or {}
  local spec = {
    -- 0.9.2.7's flag, planted on the old shape only. The integration must not read it even there: it
    -- is here to show that a spec carrying the old field and nothing else still reports nothing.
    isExcludedVehicle = over.noExclusionMethod and (over.excluded or false) or nil,
    year = over.year or 2020,
    isYearKnown = not over.yearUnknown,
    engineTemperature = over.engineTemperature or 88,
    transmissionTemperature = over.transmissionTemperature or -99,
    systemVoltageV = over.systemVoltageV,
    radiatorClogging = over.radiatorClogging,
    airIntakeClogging = over.airIntakeClogging,
    lubricationLevel = over.lubricationLevel,
    dynamicMotorLoad = over.dynamicMotorLoad,
    hydraulicReadings = over.hydraulicReadings,
    hydraulicOilTemperature = over.hydraulicOilTemperature,
    fuelReadings = over.fuelReadings,
    activeIndicators = over.activeIndicators or {},
  }
  local ecu = over.ecu
  if ecu == nil then
    ecu = true
  end
  local vehicle = {
    spec_AdvancedDamageSystem = spec,
    electric = over.electric,
    ecu = ecu,
    ecuThrows = over.ecuThrows,
    separateCircuit = over.separateCircuit,
    reversibleFan = over.reversibleFan,
    fanCycle = over.fanCycle,
  }
  if not over.noGearbox then
    function vehicle:getTransmissionType()
      return over.gearbox or (over.cvt and "variable" or "manual")
    end
  end
  if not over.noExclusionMethod then
    function vehicle:getIsADSExcluded()
      if over.exclusionThrows then
        error("ADS threw")
      end
      return over.excluded or false
    end
  end
  function vehicle:getMotorState()
    return over.motorState or 4
  end
  if over.serviceHours ~= nil then
    function vehicle:getServiceIntervalElapsedHours()
      return over.serviceHours
    end
    function vehicle:getServiceInterval()
      return over.serviceInterval or 5
    end
  end
  return vehicle, spec
end

---Run the object hook over a freshly core-collected model with a motor in it.
local function contribute(vehicle, model)
  model = model or { motor = { temperatur = { value = 20, min = 20, max = 120, unit = "°C" } } }
  VDT.AdvancedDamageSystem.contributeObject(vehicle, model)
  return model
end

describe("AdvancedDamageSystem integration", function()
  before_each(function()
    stubMod()
    VDT.AdvancedDamageSystem.reset()
  end)

  after_each(function()
    _G.FS25_AdvancedDamageSystem = nil
  end)

  describe("presence", function()
    it("is unavailable without the mod's env table", function()
      _G.FS25_AdvancedDamageSystem = nil
      assert.is_false(VDT.AdvancedDamageSystem.isAvailable())
    end)

    it("contributes nothing to an implement, which never carries the spec", function()
      local model = contribute({})
      assert.is_nil(model.ads)
      assert.equals(20, model.motor.temperatur.value)
    end)

    it("contributes nothing to a vehicle ADS excludes", function()
      local vehicle = makeVehicle({ excluded = true })
      assert.is_nil(contribute(vehicle).ads)
    end)

    it("asks ADS whether the machine is excluded rather than reading a flag off the spec", function()
      -- 0.9.2.8 dropped `spec.isExcludedVehicle` for `getIsADSExcluded()`. A reader still looking for
      -- the field sees nothing there and lets an electric machine through -- one whose spec ADS never
      -- populated, so `engineTemperature` is still the -99 its onLoad left, and that would land on the
      -- cluster's temperature gauge as a reading.
      local vehicle = makeVehicle({ excluded = true, engineTemperature = -99 })
      local model = contribute(vehicle)
      assert.is_nil(model.ads)
      assert.equals(20, model.motor.temperatur.value)
    end)

    it("reports nothing at all on an ADS too old to answer the exclusion question", function()
      -- Pre-0.9.2.8, which had the field and no method. One version is tracked, so the answer to an
      -- ADS we have not read is silence rather than a guess -- for the INCLUDED machine too, which is
      -- the half that costs something and the half that keeps the fiction out.
      assert.is_nil(contribute(makeVehicle({ excluded = true, noExclusionMethod = true })).ads)
      assert.is_nil(contribute(makeVehicle({ noExclusionMethod = true })).ads)
    end)

    it("reports nothing when ADS's own method throws", function()
      -- Third-party code inside a pcall, like every other ADS call here: a throw is not a "no".
      assert.is_nil(contribute(makeVehicle({ exclusionThrows = true })).ads)
    end)
  end)

  describe("engine temperature", function()
    it("overwrites the core-collected value, which is stale under ADS", function()
      local vehicle = makeVehicle({ engineTemperature = 93.7 })
      local model = contribute(vehicle)
      assert.equals(93, model.motor.temperatur.value)
      -- The gauge frame is the base game's and stays put: the bar has to read on one scale.
      assert.equals(20, model.motor.temperatur.min)
      assert.equals(120, model.motor.temperatur.max)
    end)

    it("reports a CVT's own temperature separately", function()
      local vehicle = makeVehicle({ cvt = true, transmissionTemperature = 71.2 })
      local trans = contribute(vehicle).ads.transmissionTemperatur
      assert.equals(71, trans.value)
      assert.equals("°C", trans.unit)
    end)

    it("reports it on a powershift too, as ADS's dashboard does since 0.9.9.3", function()
      local vehicle = makeVehicle({ gearbox = "powershift", transmissionTemperature = 64 })
      assert.equals(64, contribute(vehicle).ads.transmissionTemperatur.value)
    end)

    it("says nothing about the transmission of a plain manual, which ADS shows none for", function()
      -- ADS models a manual's oil too; its HUD just does not print it, and neither do we.
      local vehicle = makeVehicle({ gearbox = "manual", transmissionTemperature = 48 })
      assert.is_nil(contribute(vehicle).ads.transmissionTemperatur)
    end)

    it("says nothing on a machine too old for a transmission lamp", function()
      -- ADS prints the reading under the lamp, and the lamp starts in 2000.
      local vehicle = makeVehicle({ year = 1995, cvt = true, transmissionTemperature = 70 })
      assert.is_nil(contribute(vehicle).ads.transmissionTemperatur)
    end)

    it("says nothing when the machine cannot say what gearbox it has", function()
      local vehicle = makeVehicle({ noGearbox = true, transmissionTemperature = 70 })
      assert.is_nil(contribute(vehicle).ads.transmissionTemperatur)
    end)

    it("asks the machine, not the value -- ADS's non-reading drifts off its own sentinel", function()
      -- Seen in game at -80: once the thermal smoothing has touched the field it is no longer the
      -- -99 it was initialised to, so `> -99` let a bar onto machines with no transmission oil at
      -- all. ADS's own syncBlinkingWarning tests `> -90` for the same reason.
      local vehicle = makeVehicle({ transmissionTemperature = -80 })
      assert.is_nil(contribute(vehicle).ads.transmissionTemperatur)
    end)

    it("still says nothing when a machine has a CVT but no reading yet", function()
      local vehicle = makeVehicle({ cvt = true, transmissionTemperature = -99 })
      assert.is_nil(contribute(vehicle).ads.transmissionTemperatur)
    end)
  end)

  describe("lamps", function()
    it("reports every lamp a modern machine has, dark by default", function()
      local lamps = contribute(makeVehicle({ year = 2020, cvt = true })).ads.lamps
      assert.same({
        engine = "OFF",
        warning = "OFF",
        brakes = "OFF",
        battery = "OFF",
        coolant = "OFF",
        service = "OFF",
        transmission = "OFF",
        oil = "OFF",
      }, lamps)
    end)

    it("gives an old machine only the lamps of its age", function()
      -- 1975: past the battery, coolant and oil lamps (1950) and the service one (1970), short of
      -- brakes (1980), warning (1990) and transmission (2000) -- and with no engine control unit.
      local lamps = contribute(makeVehicle({ year = 1975, cvt = true, ecu = false })).ads.lamps
      assert.same({ battery = "OFF", coolant = "OFF", service = "OFF", oil = "OFF" }, lamps)
    end)

    it("gives a machine of unknown year every lamp, as ADS does since 0.12", function()
      -- Its `year` is a placeholder rather than evidence, so ADS stops gating on it: a lamp is only
      -- taken away by something actually known about the machine.
      local vehicle = makeVehicle({ year = 1900, yearUnknown = true, cvt = true })
      local ads = contribute(vehicle).ads
      assert.same({
        engine = "OFF",
        warning = "OFF",
        brakes = "OFF",
        battery = "OFF",
        coolant = "OFF",
        service = "OFF",
        transmission = "OFF",
        oil = "OFF",
      }, ads.lamps)
      assert.is_nil(ads.transmissionTemperatur, "nothing to show until it has a reading")
      vehicle.spec_AdvancedDamageSystem.transmissionTemperature = 60
      assert.equals(60, contribute(vehicle).ads.transmissionTemperatur.value)
    end)

    it("gives the engine lamp to a machine with an engine control unit, whatever its year", function()
      -- 0.12: the lamp and its load reading come with the ECU, which ADS answers off its catalog,
      -- the player's vehicle setup or a 1995 heuristic -- not off the 1990 the HUD table still says.
      local without = contribute(makeVehicle({ year = 2020, ecu = false, dynamicMotorLoad = 0.5 })).ads
      assert.is_nil(without.lamps.engine)
      assert.is_nil(without.load, "the load reading goes with the lamp, as on ADS's dashboard")
      assert.equals("OFF", without.lamps.warning)
      local with = contribute(makeVehicle({ year = 1985, ecu = true, dynamicMotorLoad = 0.5 })).ads
      assert.equals("OFF", with.lamps.engine)
      assert.equals(50, with.load.value)
    end)

    it("gives no engine lamp when ADS's ECU question throws or answers nothing", function()
      -- ADS's own HUD reads anything but true as no ECU.
      assert.is_nil(contribute(makeVehicle({ ecuThrows = true })).ads.lamps.engine)
      assert.is_nil(contribute(makeVehicle({ ecu = "maybe" })).ads.lamps.engine)
    end)

    it("falls back to the year gate on an ADS without the ECU question, as its HUD does", function()
      stubMod({ noEcuGetter = true })
      VDT.AdvancedDamageSystem.reset()
      assert.is_nil(contribute(makeVehicle({ year = 1985 })).ads.lamps.engine)
      assert.equals("OFF", contribute(makeVehicle({ year = 1995 })).ads.lamps.engine)
    end)

    it("gives a plain manual gearbox no transmission lamp", function()
      local lamps = contribute(makeVehicle({ year = 2020, gearbox = "manual" })).ads.lamps
      assert.is_nil(lamps.transmission)
      assert.equals("OFF", lamps.oil)
    end)

    it("gives any other gearbox one, including one ADS calls something we do not know", function()
      assert.equals("OFF", contribute(makeVehicle({ gearbox = "powershift" })).ads.lamps.transmission)
      assert.equals("OFF", contribute(makeVehicle({ gearbox = "hydrostatic" })).ads.lamps.transmission)
      assert.is_nil(contribute(makeVehicle({ noGearbox = true })).ads.lamps.transmission)
    end)

    it("gives an electric machine no coolant lamp", function()
      local lamps = contribute(makeVehicle({ electric = true })).ads.lamps
      assert.is_nil(lamps.coolant)
      assert.equals("OFF", lamps.battery)
    end)

    it("lights the transmission and oil lamps from their breakdowns", function()
      local vehicle = makeVehicle({
        cvt = true,
        activeIndicators = {
          transmission = indicator(COLORS.CRITICAL, true, false),
          oil = indicator(COLORS.WARNING, true, false),
        },
      })
      local lamps = contribute(vehicle).ads.lamps
      assert.equals("CRIT", lamps.transmission)
      assert.equals("WARN", lamps.oil)
    end)

    it("takes the year gate from ADS's own HUD table rather than a copy of it", function()
      -- The one part of the lamp behaviour that IS a reachable table, so a rebalance in ADS is
      -- followed rather than silently diverged from.
      stubMod({
        indicators = {
          battery = hudIndicator("battery", 1960),
          brakes = hudIndicator("brakes", 2030),
        },
      })
      VDT.AdvancedDamageSystem.reset()
      local lamps = contribute(makeVehicle({ year = 1975, ecu = false })).ads.lamps
      assert.same({ battery = "OFF" }, lamps)
    end)

    it("reports no lamps at all when ADS's HUD has not been built", function()
      -- Which lamps a machine has is ADS's answer to give. With its table out of reach there is no
      -- second-guessing it from a mirrored copy of the years: the band simply stays empty.
      stubMod({ noHud = true })
      VDT.AdvancedDamageSystem.reset()
      local ads = contribute(makeVehicle({ year = 1975, systemVoltageV = 13.8 })).ads
      assert.is_nil(ads.lamps)
      assert.is_not_nil(ads.electrical, "only the lamps go quiet, not the whole block")
    end)

    it("carries ADS's severity, not just on/off", function()
      local vehicle = makeVehicle({
        activeIndicators = {
          battery = indicator(COLORS.CRITICAL, true, false),
          brakes = indicator(COLORS.WARNING, true, false),
        },
      })
      local lamps = contribute(vehicle).ads.lamps
      assert.equals("CRIT", lamps.battery)
      assert.equals("WARN", lamps.brakes)
    end)

    it("latches a lamp on, so it stays lit after its switchOn stops holding", function()
      local switchOn = true
      local vehicle = makeVehicle({
        activeIndicators = {
          engine = {
            color = COLORS.WARNING,
            isActive = false,
            switchOn = function()
              return switchOn
            end,
            switchOff = function()
              return false
            end,
          },
        },
      })
      assert.equals("WARN", contribute(vehicle).ads.lamps.engine)
      switchOn = false
      assert.equals("WARN", contribute(vehicle).ads.lamps.engine)
    end)

    it("releases the latch when a switchOff condition holds", function()
      local switchOff = false
      local vehicle = makeVehicle({
        activeIndicators = {
          engine = {
            color = COLORS.WARNING,
            isActive = true,
            switchOn = function()
              return false
            end,
            switchOff = function()
              return switchOff
            end,
          },
        },
      })
      assert.equals("WARN", contribute(vehicle).ads.lamps.engine)
      switchOff = true
      assert.equals("OFF", contribute(vehicle).ads.lamps.engine)
    end)

    it("goes dark with the key out, and forgets what was latched", function()
      local vehicle, spec = makeVehicle({
        motorState = 1,
        activeIndicators = { engine = indicator(COLORS.CRITICAL, true, false, true) },
      })
      assert.equals("OFF", contribute(vehicle).ads.lamps.engine)
      -- ... and a lamp whose switchOn no longer holds does not come back lit on restart.
      spec.activeIndicators.engine = indicator(COLORS.CRITICAL, false, false, false)
      vehicle.getMotorState = function()
        return 4
      end
      assert.equals("OFF", contribute(vehicle).ads.lamps.engine)
    end)

    it("lights everything but the service lamp while the starter turns", function()
      for _, cranking in ipairs({ 2, 3 }) do
        local vehicle = makeVehicle({ motorState = cranking, cvt = true })
        local lamps = contribute(vehicle).ads.lamps
        assert.equals("WARN", lamps.engine)
        assert.equals("WARN", lamps.coolant)
        assert.equals("WARN", lamps.transmission)
        -- Since 0.12 it reports maintenance that is due, and nothing else.
        assert.equals("OFF", lamps.service)
      end
    end)

    it("still lights an overdue service lamp while the starter turns", function()
      local lamps = contribute(makeVehicle({ motorState = 3, serviceHours = 6, serviceInterval = 5 })).ads.lamps
      assert.equals("WARN", lamps.service)
    end)

    it("reads the coolant lamp blue while the engine is still cold", function()
      assert.equals("COLD", contribute(makeVehicle({ engineTemperature = 31 })).ads.lamps.coolant)
    end)

    it("leaves the transmission out of the coolant lamp, even a CVT's", function()
      -- Until 0.12 a cold or hot CVT put the coolant lamp up; now the transmission has its own.
      local cold = makeVehicle({ cvt = true, engineTemperature = 88, transmissionTemperature = 30 })
      assert.equals("OFF", contribute(cold).ads.lamps.coolant)
      local hot = makeVehicle({ cvt = true, engineTemperature = 88, transmissionTemperature = 112 })
      assert.equals("OFF", contribute(hot).ads.lamps.coolant)
    end)

    it("does not read a non-CVT's non-reading as a cold transmission", function()
      -- The same drifted -80: taken at face value it is below every cold threshold there is, so the
      -- lamp would have sat blue for the whole session on most of the fleet.
      local vehicle = makeVehicle({ engineTemperature = 88, transmissionTemperature = -80 })
      assert.equals("OFF", contribute(vehicle).ads.lamps.coolant)
    end)

    it("warns and then goes critical on temperature", function()
      assert.equals("OFF", contribute(makeVehicle({ engineTemperature = 95 })).ads.lamps.coolant)
      assert.equals("WARN", contribute(makeVehicle({ engineTemperature = 104 })).ads.lamps.coolant)
      assert.equals("CRIT", contribute(makeVehicle({ engineTemperature = 110 })).ads.lamps.coolant)
      assert.equals("CRIT", contribute(makeVehicle({ engineTemperature = 115 })).ads.lamps.coolant)
    end)

    it("goes critical on a boiling engine whatever colour a breakdown gave the lamp", function()
      local vehicle = makeVehicle({
        engineTemperature = 112,
        activeIndicators = { coolant = indicator(COLORS.WARNING, true, false) },
      })
      assert.equals("CRIT", contribute(vehicle).ads.lamps.coolant)
    end)

    it("lets a breakdown's own colour outrank the temperature reading", function()
      local vehicle = makeVehicle({
        engineTemperature = 20, -- cold enough to be blue on its own
        activeIndicators = { coolant = indicator(COLORS.CRITICAL, true, false) },
      })
      assert.equals("CRIT", contribute(vehicle).ads.lamps.coolant)
    end)

    it("lights the transmission lamp off its own oil temperature", function()
      local function lamp(temperature)
        return contribute(makeVehicle({ cvt = true, transmissionTemperature = temperature })).ads.lamps.transmission
      end
      assert.equals("OFF", lamp(94))
      assert.equals("WARN", lamp(95))
      assert.equals("CRIT", lamp(110))
      -- ADS's non-reading is below both thresholds, so it never lights the lamp.
      assert.equals("OFF", lamp(-80))
    end)

    it("takes the transmission's warning threshold from ADS's config", function()
      _G.FS25_AdvancedDamageSystem.ADS_Config.FACTORS.TRANSMISSION_OVERHEAT.TEMPERATURE_THRESHOLD = 90
      local vehicle = makeVehicle({ gearbox = "powershift", transmissionTemperature = 92 })
      assert.equals("WARN", contribute(vehicle).ads.lamps.transmission)
    end)

    it("ranks the transmission temperature against a breakdown as the coolant lamp does", function()
      -- Overheating outranks any breakdown colour; a warm reading does not dim a breakdown's red.
      local boiling = makeVehicle({
        cvt = true,
        transmissionTemperature = 111,
        activeIndicators = { transmission = indicator(COLORS.WARNING, true, false) },
      })
      assert.equals("CRIT", contribute(boiling).ads.lamps.transmission)
      local warm = makeVehicle({
        cvt = true,
        transmissionTemperature = 100,
        activeIndicators = { transmission = indicator(COLORS.CRITICAL, true, false) },
      })
      assert.equals("CRIT", contribute(warm).ads.lamps.transmission)
    end)

    it("lights the service lamp once the interval is past", function()
      assert.equals("OFF", contribute(makeVehicle({ serviceHours = 4, serviceInterval = 5 })).ads.lamps.service)
      assert.equals("WARN", contribute(makeVehicle({ serviceHours = 6, serviceInterval = 5 })).ads.lamps.service)
    end)

    it("survives an indicator whose condition throws", function()
      local vehicle = makeVehicle({
        activeIndicators = {
          engine = {
            color = COLORS.WARNING,
            isActive = false,
            switchOn = function()
              error("ADS renamed something")
            end,
            switchOff = function()
              return false
            end,
          },
        },
      })
      assert.equals("OFF", contribute(vehicle).ads.lamps.engine)
    end)
  end)

  describe("service interval", function()
    it("reports where the machine is in it, in hours", function()
      local service = contribute(makeVehicle({ serviceHours = 3.27, serviceInterval = 5.4 })).ads.service
      assert.equals(3.3, service.hours)
      assert.equals(5.4, service.interval)
    end)

    it("reads on ADS's display scale when it gives one", function()
      -- With FS25_ingameTimeOperatingHours installed ADS multiplies both by the time scale for
      -- display; asking its own helper keeps that check and the arithmetic on ADS's side.
      FS25_AdvancedDamageSystem.ADS_Utils = {
        getServiceIntervalDisplayHours = function(vehicle)
          return vehicle:getServiceIntervalElapsedHours() * 5, vehicle:getServiceInterval() * 5
        end,
      }
      local vehicle = makeVehicle({ serviceHours = 3, serviceInterval = 5 })
      local service = contribute(vehicle).ads.service
      assert.equals(15, service.hours)
      assert.equals(25, service.interval)
    end)

    it("decides overdue on the raw hours, whatever ADS's display scale rounds them to", function()
      -- 5.06 of 5.04 is overdue; on a ×2 scale both round to 10.1, which on its own would not be.
      FS25_AdvancedDamageSystem.ADS_Utils = {
        getServiceIntervalDisplayHours = function(vehicle)
          return vehicle:getServiceIntervalElapsedHours() * 2, vehicle:getServiceInterval() * 2
        end,
      }
      local ads = contribute(makeVehicle({ serviceHours = 5.06, serviceInterval = 5.04 })).ads
      assert.equals(ads.service.hours, ads.service.interval)
      assert.equals("WARN", ads.lamps.service)
    end)

    it("falls back to the raw getters when ADS's display helper throws or answers nonsense", function()
      FS25_AdvancedDamageSystem.ADS_Utils = {
        getServiceIntervalDisplayHours = function()
          error("boom")
        end,
      }
      assert.equals(3, contribute(makeVehicle({ serviceHours = 3 })).ads.service.hours)
      FS25_AdvancedDamageSystem.ADS_Utils.getServiceIntervalDisplayHours = function()
        return 3, 0
      end
      assert.equals(5, contribute(makeVehicle({ serviceHours = 3 })).ads.service.interval)
    end)

    it("does not let ADS's display helper invent an interval for a machine without one", function()
      -- The helper substitutes ADS's configured default when the getter is missing.
      FS25_AdvancedDamageSystem.ADS_Utils = {
        getServiceIntervalDisplayHours = function()
          return 0, 250
        end,
      }
      assert.is_nil(contribute(makeVehicle({})).ads.service)
    end)

    it("says nothing when ADS reports a degenerate interval", function()
      assert.is_nil(contribute(makeVehicle({ serviceHours = 3, serviceInterval = 0 })).ads.service)
    end)

    it("survives a getter that throws, and keeps the rest of the block", function()
      -- ADS's getters walk the machine's maintenance log; this collector runs inside the
      -- latency-critical telemetry write, so a throw must cost one field and not the tick.
      local vehicle = makeVehicle({ serviceHours = 3, systemVoltageV = 13.8 })
      vehicle.getServiceInterval = function()
        error("malformed maintenance log")
      end
      local ads = contribute(vehicle).ads
      assert.is_nil(ads.service)
      assert.equals(13.8, ads.electrical.systemVoltage)
    end)
  end)

  describe("pre-shift checks", function()
    it("says nothing about them, however filthy the machine is", function()
      -- Deliberate, and the bands ADS reports them in were not enough to save them: a driver learns
      -- these by getting out and walking round, so a dashboard that printed them would hand over the
      -- walk (see the file header). The values are right there on the spec, and stay there.
      local ads = contribute(makeVehicle({
        radiatorClogging = 0.9,
        airIntakeClogging = 0.9,
        lubricationLevel = 0.05,
      })).ads
      assert.is_nil(ads.checks)
      assert.is_nil(ads.radiator)
      assert.is_nil(ads.airIntake)
      assert.is_nil(ads.lubrication)
    end)
  end)

  describe("engine load", function()
    it("reports the load ADS wears the engine on, with the threshold that goes with it", function()
      local load = contribute(makeVehicle({ dynamicMotorLoad = 0.72 })).ads.load
      assert.equals(72, load.value)
      assert.equals(85, load.overloadAt)
      assert.equals("%", load.unit)
    end)

    it("does not clip it at 100, because how far over is the whole point", function()
      -- ADS adds a draft term on a field with an implement down, and lets the sum reach 1.15. Its own
      -- HUD clips the readout there; the amount over is what a driver would change their driving for.
      assert.equals(112, contribute(makeVehicle({ dynamicMotorLoad = 1.115 })).ads.load.value)
    end)

    it("takes the threshold from ADS's config, which a player can move", function()
      _G.FS25_AdvancedDamageSystem.ADS_Config.FACTORS.ENGINE_LOAD.LOAD_THRESHOLD = 0.7
      assert.equals(70, contribute(makeVehicle({ dynamicMotorLoad = 0.5 })).ads.load.overloadAt)
    end)

    it("leaves the plain engine load alone, which is a different number and still true", function()
      local model = contribute(makeVehicle({ dynamicMotorLoad = 1.05 }), {
        motor = { temperatur = { value = 20, min = 20, max = 120, unit = "°C" }, load = { value = 91 } },
      })
      assert.equals(91, model.motor.load.value)
      assert.equals(105, model.ads.load.value)
    end)

    it("says nothing when ADS has not computed one", function()
      assert.is_nil(contribute(makeVehicle({})).ads.load)
    end)
  end)

  describe("electrical", function()
    it("reports the voltage the machine's electrics see", function()
      local electrical = contribute(makeVehicle({ systemVoltageV = 13.84 })).ads.electrical
      assert.equals(13.8, electrical.systemVoltage)
      assert.equals(12, electrical.lowBelow)
      assert.equals("V", electrical.unit)
    end)

    it("reads on the dashboard's scale on a 24 V system", function()
      FS25_AdvancedDamageSystem.ADS_Electrical = {
        getDisplayVoltageMultiplier = function(vehicle)
          return vehicle.heavy and 2 or 1
        end,
      }
      local vehicle = makeVehicle({ systemVoltageV = 13.84 })
      vehicle.heavy = true
      local electrical = contribute(vehicle).ads.electrical
      assert.equals(27.7, electrical.systemVoltage)
      assert.equals(24, electrical.lowBelow)
    end)

    it("stays on the 12 V scale when ADS's multiplier throws", function()
      FS25_AdvancedDamageSystem.ADS_Electrical = {
        getDisplayVoltageMultiplier = function()
          error("boom")
        end,
      }
      local electrical = contribute(makeVehicle({ systemVoltageV = 13.84 })).ads.electrical
      assert.equals(13.8, electrical.systemVoltage)
      assert.equals(12, electrical.lowBelow)
    end)
  end)

  describe("hydraulics", function()
    -- ADS's readings table as it syncs it: tenths of l/min, whole bar.
    local function readings(over)
      over = over or {}
      return {
        flow = over.flow or 124,
        demand = over.demand or 150,
        pressure = over.pressure or 25,
        flowWarning = over.flowWarning or false,
        pressureWarning = over.pressureWarning or false,
      }
    end

    it("reports flow against demand and the pump's maximum, and pressure against relief", function()
      local hydraulics = contribute(makeVehicle({ hydraulicReadings = readings() })).ads.hydraulics
      assert.same({ value = 12.4, demand = 15, max = 120, warning = false, unit = "l/min" }, hydraulics.flow)
      assert.same({ value = 25, max = 210, warning = false, unit = "bar" }, hydraulics.pressure)
    end)

    it("carries ADS's own warning flags rather than working them out again", function()
      local hydraulics = contribute(makeVehicle({
        hydraulicReadings = readings({ flowWarning = true, pressureWarning = true }),
      })).ads.hydraulics
      assert.is_true(hydraulics.flow.warning)
      assert.is_true(hydraulics.pressure.warning)
    end)

    it("reports the oil temperature with the points ADS warns and goes critical at", function()
      -- Shared with the transmission: the same oil, and the shared circuit's warning point.
      local shared = contribute(makeVehicle({ hydraulicReadings = readings(), transmissionTemperature = 64.6 }))
      assert.same({
        temperatur = { value = 64, min = 20, max = 120, unit = "°C" },
        warnAt = 95,
        critAt = 100,
      }, shared.ads.hydraulics.oil)
      -- A circuit of its own runs cooler and warns earlier.
      local separate = contribute(makeVehicle({
        hydraulicReadings = readings(),
        separateCircuit = true,
        hydraulicOilTemperature = 52,
        transmissionTemperature = 70,
      }))
      assert.equals(52, separate.ads.hydraulics.oil.temperatur.value)
      assert.equals(80, separate.ads.hydraulics.oil.warnAt)
    end)

    it("leaves out an oil temperature ADS has no reading for", function()
      local hydraulics = contribute(makeVehicle({ hydraulicReadings = readings(), transmissionTemperature = -99 }))
      assert.is_nil(hydraulics.ads.hydraulics.oil)
      assert.is_not_nil(hydraulics.ads.hydraulics.flow)
    end)

    it("says nothing on a machine ADS simulates no work hydraulics for", function()
      assert.is_nil(contribute(makeVehicle({})).ads.hydraulics)
    end)

    it("says nothing on an ADS without a hydraulics module", function()
      stubMod({ noHydraulics = true })
      VDT.AdvancedDamageSystem.reset()
      assert.is_nil(contribute(makeVehicle({ hydraulicReadings = readings() })).ads.hydraulics)
    end)

    it("resolves the pump once per sample, not on every write", function()
      local vehicle = makeVehicle({ hydraulicReadings = readings() })
      contribute(vehicle)
      contribute(vehicle)
      assert.equals(1, vehicle.pumpResolves)
      vehicle.spec_AdvancedDamageSystem.hydraulicReadings = readings({ flow = 300 })
      contribute(vehicle)
      assert.equals(2, vehicle.pumpResolves)
    end)

    it("keeps the readings when ADS's pump resolver throws, without the ratings", function()
      _G.FS25_AdvancedDamageSystem.ADS_Hydraulic.resolvePump = function()
        error("boom")
      end
      local hydraulics = contribute(makeVehicle({ hydraulicReadings = readings() })).ads.hydraulics
      assert.equals(12.4, hydraulics.flow.value)
      assert.is_nil(hydraulics.flow.max)
      assert.is_nil(hydraulics.pressure.max)
    end)
  end)

  describe("fuel", function()
    it("reports the three readings in litres", function()
      local fuel = contribute(makeVehicle({
        fuelReadings = { current = 43.44, average = 41.02, perHectare = 12.37 },
      })).ads.fuel
      assert.same({ current = 43.4, average = 41, perHectare = 12.4, unit = "l/h", areaUnit = "l/ha" }, fuel)
    end)

    it("leaves out a reading ADS has no figure for yet", function()
      -- Off the field there is no per-hectare figure, and before the first sample no average.
      local fuel = contribute(makeVehicle({ fuelReadings = { current = 0 } })).ads.fuel
      assert.equals(0, fuel.current)
      assert.is_nil(fuel.average)
      assert.is_nil(fuel.perHectare)
    end)

    it("says nothing when ADS has no fuel figure at all", function()
      -- An electric machine: ADS clears all three.
      assert.is_nil(contribute(makeVehicle({ fuelReadings = {} })).ads.fuel)
      assert.is_nil(contribute(makeVehicle({})).ads.fuel)
    end)
  end)

  describe("fan reversal", function()
    it("is absent on a machine without a reversible fan", function()
      assert.is_nil(contribute(makeVehicle({})).ads.fanReversal)
    end)

    it("is off between cycles and lit while one runs", function()
      assert.is_false(contribute(makeVehicle({ reversibleFan = true })).ads.fanReversal)
      assert.is_true(contribute(makeVehicle({ reversibleFan = true, fanCycle = 1200 })).ads.fanReversal)
    end)

    it("is absent when the player has switched ADS's lamp for it off", function()
      stubMod({ fanLampOff = true })
      VDT.AdvancedDamageSystem.reset()
      assert.is_nil(contribute(makeVehicle({ reversibleFan = true, fanCycle = 1200 })).ads.fanReversal)
    end)
  end)

  describe("fleet stage", function()
    ---A machine as the fleet channel meets it: parked, with a maintenance history behind it.
    local function makeFleetVehicle(over)
      over = over or {}
      local vehicle, spec = makeVehicle(over)
      spec.currentState = over.currentState or "ads_spec_state_ready"
      spec.activeBreakdowns = over.breakdowns
      spec.maintenanceLog = over.log
      return vehicle, spec
    end

    local function fleetRow(vehicle)
      local row = {}
      VDT.AdvancedDamageSystem.contributeFleetVehicle(vehicle, row)
      return row
    end

    it("reports ADS's state as a token rather than its i18n key", function()
      local row = fleetRow(makeFleetVehicle({ currentState = "ads_spec_state_repair" }))
      assert.equals("REPAIR", row.ads.state)
    end)

    it("falls back to the key's own shape when ADS's status table is out of reach", function()
      _G.FS25_AdvancedDamageSystem.AdvancedDamageSystem = nil
      assert.equals("BROKEN", fleetRow(makeFleetVehicle({ currentState = "ads_spec_state_broken" })).ads.state)
    end)

    it("reports a state neither of those resolves as UNKNOWN rather than as ready", function()
      -- A state a later ADS adds. The service hours are read the same way, so the row keeps them;
      -- only the state itself is unnameable.
      local row = fleetRow(makeFleetVehicle({ currentState = "ads_spec_state_of_the_art_calibration" }))
      assert.equals("UNKNOWN", row.ads.state)
    end)

    it("contributes nothing to an implement or an excluded machine", function()
      assert.is_nil(fleetRow({}).ads)
      assert.is_nil(fleetRow(makeFleetVehicle({ excluded = true })).ads)
      -- The fleet row is the one that would look plausible if the gate missed: ADS's onLoad leaves
      -- `currentState` at READY, so an excluded machine would file a record saying it is ready for work.
      assert.is_nil(fleetRow(makeFleetVehicle({ excluded = true, noExclusionMethod = true })).ads)
    end)

    it("carries the service interval, the same block the cluster has", function()
      local row = fleetRow(makeFleetVehicle({ serviceHours = 41.25, serviceInterval = 60 }))
      assert.equals(41.3, row.ads.service.hours)
      assert.equals(60, row.ads.service.interval)
    end)

    it("carries the state and the service interval and nothing else", function()
      -- The 0.9.9.3 cut (see the integration's header): breakdowns, workshop, dates and cost all sat
      -- on structures that rewrite replaced, so a machine with all of them on its spec still reports
      -- only these two.
      local vehicle, spec = makeFleetVehicle({
        currentState = "ads_spec_state_maintenance",
        serviceHours = 3,
        breakdowns = { ALTERNATOR_FAILURE = { breakdownProgress = 0.4, isVisible = true } },
        log = { { price = 1200 } },
      })
      spec.pendingServicePrice = 900
      spec.workOrder = { totalPrice = 900 }
      local keys = {}
      for key in pairs(fleetRow(vehicle).ads) do
        keys[#keys + 1] = key
      end
      table.sort(keys)
      assert.same({ "service", "state" }, keys)
    end)

    it("leaks none of what ADS hides behind its workshop diagnostic", function()
      local vehicle, spec = makeFleetVehicle({})
      spec.conditionLevel = 0.31
      spec.serviceLevel = 0.22
      spec.radiatorClogging = 0.8
      spec.lubricationLevel = 0.2
      local encoded = Json.encode(fleetRow(vehicle))
      assert.is_nil(string.find(encoded, "conditionLevel", 1, true))
      assert.is_nil(string.find(encoded, "serviceLevel", 1, true))
      assert.is_nil(string.find(encoded, "clogging", 1, true))
      assert.is_nil(string.find(encoded, "lubrication", 1, true))
    end)
  end)

  describe("mod-environment isolation", function()
    it("still reports lit lamps when ADS's colour table is out of reach", function()
      stubMod({ noColours = true })
      VDT.AdvancedDamageSystem.reset()
      local vehicle = makeVehicle({ activeIndicators = { battery = indicator(COLORS.CRITICAL, true, false) } })
      -- The severity degrades to WARN, but the lamp is not lost -- which is the fail-soft contract.
      assert.equals("WARN", contribute(vehicle).ads.lamps.battery)
    end)
  end)
end)
