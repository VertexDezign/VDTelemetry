-- Unit tests for the harvester settings: the calibration block of
-- src/integrations/RealisticHarvesting.lua and the commands writing to it, src/command/HarvesterControl.lua.
--
-- Run with `busted` from the vdTelemetry/ directory. The fakes are shaped like FS25_RealisticHarvesting
-- 1.6.6.0: its settings memory, its database, its unit table and its window. What is worth testing is
-- what the mod's own methods do NOT check -- the tiers, the parameter names -- and that each command
-- reaches the method the window's button calls.

if VDT == nil or VDT.CommandRegistry == nil then
  dofile("src/command/CommandRegistry.lua")
end
if ValueMapper == nil then
  dofile("src/mapper/ValueMapper.lua")
end
if VDT.TargetResolver == nil then
  dofile("src/command/TargetResolver.lua")
end
dofile("src/integrations/registry.lua")
dofile("src/integrations/RealisticHarvesting.lua")
dofile("src/command/HarvesterControl.lua")

local MOD = "FS25_RealisticHarvesting"
local debugger = { debug = function() end, warn = function() end }

local profiles, calls

---A harvester with the mod's memory on it, recording what is asked of it.
local function harvester(tier, over)
  local memory = {
    currentCrop = "WHEAT",
    currentSettings = { rotor = 60, fan = 40, targetEngineLoad = 90 },
  }
  for _, name in ipairs({
    "updateSetting",
    "requestAutoSettings",
    "requestResetSettings",
    "applySettingsProfile",
    "saveCurrentProfileNamed",
    "requestSetHarvestStrategy",
    "requestSetPlayerAutoTrim",
    "requestSetAntiSlug",
  }) do
    memory[name] = function(_, ...)
      calls[#calls + 1] = { name, ... }
    end
  end
  function memory:computeAdvisorHints()
    return { dirs = { fan = 1 }, msgKey = "rh_adv_fan_up", msgFallback = "Chaff high: raise fan", topCount = 1 }
  end
  function memory:isAutoTrimAdjusting()
    return true
  end
  for k, v in pairs(over or {}) do
    memory[k] = v
  end
  return {
    spec_rh_Combine = {
      isRhCombine = true,
      packageLevel = tier,
      machineType = "grain",
      combineMemory = memory,
      data = {
        load = 80,
        moistureLimit = 14.5,
        moistureMinDry = 10.5,
        tailingsRatio = 15,
        hasQualitySupport = true,
        grainGrade = 2,
        impurityPct = 1.3,
        crackedPct = 0.8,
        moisture = 15.5,
        clogLevel = 24,
        clogState = 1,
        effectiveHp = 507,
        powerBaseHp = 41,
        powerHeaderHp = 55,
        powerProcessHp = 284,
        chopperPowerHp = 0,
        powerSoilHp = 0,
        bodyRollDeg = 0.1,
        bodyPitchDeg = 0,
        strawWetnessRatio = 0.08,
        soilMoisturePct = 18,
        soilFrost = 0,
        drynessIndex = 0,
      },
      trip = { fieldId = 2, harvestedAreaHa = 0.24 },
      loadCalculator = {
        vanillaWorkingSpeed = 10,
        lastPowerChopper = 67,
        smoothedBodyPitchDeg = 0.2,
        getAntiSlugRelief = function()
          return true, 0.1, 0.9, 10
        end,
        calculateWearLoss = function(self)
          self.cutterWearLoss, self.combineWearLoss = 0.5, 0
        end,
      },
    },
  }
end

local function collect(object)
  local model = { harvest = {} }
  VDT.RealisticHarvesting.contributeObject(object, model)
  return model.harvest.realisticHarvesting
end

local function calibration(object)
  return collect(object).calibration
end

local standing

describe("Harvester settings", function()
  before_each(function()
    calls = {}
    standing = true
    profiles = {
      { id = "7", name = "Dry wheat", cropName = "WHEAT", settings = { rotor = 60, fan = 41 } },
      { id = "8", name = "Wet wheat", cropName = "WHEAT", settings = { rotor = 80, fan = 41 } },
    }
    rawset(_G, "MathUtil", {
      round = function(v, decimals)
        local mult = 10 ^ (decimals or 0)
        return math.floor(v * mult + 0.5) / mult
      end,
    })
    rawset(_G, "NetworkUtil", {
      getObjectId = function()
        return 4711
      end,
    })
    rawset(_G, MOD, {
      g_i18n = {
        hasText = function(_, key)
          return key == "rh_ui_rotor"
        end,
        getText = function()
          return "Rotordrehzahl"
        end,
      },
      g_realisticHarvestManager = {
        settings = {},
        profileManager = {
          getNamedProfiles = function()
            return profiles
          end,
          getFactoryProfiles = function()
            return {
              {
                id = "FACTORY_WHEAT",
                name = "Weizen",
                cropName = "WHEAT",
                isFactory = true,
                settings = { rotor = 56, fan = 66 },
              },
            }
          end,
          deleteNamedProfile = function(_, id)
            calls[#calls + 1] = { "deleteNamedProfile", id }
          end,
        },
      },
      RH_CombineSettingsDatabase = {
        getParamsForMachineType = function()
          return { "rotor", "fan" }
        end,
        getParamLabel = function(_, _, id)
          return "rh_ui_" .. id
        end,
        getCropDisplayName = function()
          return "Weizen"
        end,
        getFactoryPresetForCrop = function()
          return { rotor = 56, fan = 66 }
        end,
      },
      RH_CombineTerminalView = {
        computeLossSummary = function(window, _, memory)
          assert(window.activeVehicle ~= nil)
          memory.sepLossPct, memory.clnLossPct = 0.2, 0.1
          memory.instantImpurityPct, memory.instantCrackedPct, memory.instantGrainGrade = 5, 1, 3
          return false, 100, 0, 1, 0, 2, "C", {}, 1, 1
        end,
        getMachineWearAndFuel = function()
          return 3, 30, 26
        end,
        getSmoothedFuelLh = function(_, _, raw)
          return raw - 0.8
        end,
        getProcessLabel = function()
          return "Dreschen"
        end,
        getMoistureDisplay = function(spec)
          return true, spec.data.moisture, 14.5, 10.5, "grain", "optimal", "FEUCHT"
        end,
        getCachedForecast = function(window)
          return { window = window }
        end,
        formatForecastText = function(forecast)
          return forecast.window.activeVehicle ~= nil and "Optimal um ~13:42 (1.5 h)" or "?"
        end,
      },
      RH_ClogActionEvent = {
        ACTION_SET_REVERSING = 3,
        new = function(object, action, on)
          return {
            run = function(_, connection)
              assert(connection == nil and object ~= nil)
              calls[#calls + 1] = { "run", action, on }
            end,
            name = "clog",
            on = on,
          }
        end,
      },
      RH_Combine = {
        hasBunkerCrop = function()
          return true
        end,
        canReverseFeederMotion = function()
          return standing
        end,
      },
      RH_CombineMemory = {
        computeCropQualityGrade = function(impurity)
          return impurity > 3.8 and 3 or 1
        end,
      },
      RH_MoistureAdapter = {
        hasExternalPricingProvider = function()
          return false
        end,
      },
      RH_GrainQualityManager = {
        getQualityLabels = function()
          return "Trash", "Cracked"
        end,
      },
      RH_UnitConverter = {
        getPhysicalRange = function(id)
          return id == "rotor" and { min = 200, max = 1100, step = 10, unit = "RPM" } or nil
        end,
      },
      RH_CombineTerminalController = {
        getCutterWorkingWidth = function()
          return 10.8
        end,
        getHarvestContext = function(self)
          assert(self.activeVehicle ~= nil)
          return {}
        end,
        cycleCrop = function(self, direction)
          calls[#calls + 1] = { "cycleCrop", self.activeVehicle ~= nil, direction }
        end,
      },
    })
    VDT.RealisticHarvesting.modName = MOD
    VDT.RealisticHarvesting.calibrationFailed = nil
  end)

  after_each(function()
    rawset(_G, MOD, nil)
    rawset(_G, "NetworkUtil", nil)
    rawset(_G, "g_vdTelemetry", nil)
    rawset(_G, "g_server", nil)
    rawset(_G, "g_client", nil)
    VDT.RealisticHarvesting.modName = nil
  end)

  describe("export", function()
    it("says what each part is set to, what that stands for and where it belongs", function()
      local result = calibration(harvester(4))
      assert.are.equal("Weizen", result.crop)
      assert.are.same({
        {
          id = "rotor",
          name = "Rotordrehzahl",
          section = "SEPARATION",
          value = 60,
          min = 200,
          max = 1100,
          step = 10,
          unit = "RPM",
          base = 56,
        },
        { id = "fan", name = "fan", section = "CLEANING", value = 40, base = 66, advice = "RAISE" },
      }, result.parameters)
    end)

    it("advises from tier 3, and names the factory setting on every tier", function()
      local result = calibration(harvester(2))
      assert.are.equal(56, result.parameters[1].base)
      assert.is_nil(result.parameters[2].advice)
      assert.is_nil(result.advice)
      result = calibration(harvester(3))
      assert.is_nil(result.parameters[1].advice)
      assert.are.equal("RAISE", result.parameters[2].advice)
      assert.are.equal("Chaff high: raise fan", result.advice)
    end)

    it("splits the losses as the window does, from tier 2", function()
      assert.is_nil(calibration(harvester(1)).losses)
      -- 0.2 and 0.1 by the settings, with 1 % from overload and 1 % from slope spread over the two.
      assert.are.same({ separation = 1.15, cleaning = 1.15, tailings = 15 }, calibration(harvester(2)).losses)
      _G[MOD].RH_CombineTerminalView.computeLossSummary = function()
        return true
      end
      assert.is_nil(calibration(harvester(2)).losses)
    end)

    it("grades what is in the tank, and what is threshed while that is empty", function()
      assert.is_nil(calibration(harvester(1)).quality)
      local object = harvester(2)
      assert.are.same({
        grade = 2,
        impurity = 1.3,
        impurityName = "Trash",
        damage = 0.8,
        damageName = "Cracked",
        damp = true,
        priceChange = 0,
      }, calibration(object).quality)
      _G[MOD].RH_Combine.hasBunkerCrop = function()
        return false
      end
      assert.are.equal(3, calibration(object).quality.grade)
      assert.are.equal(-8, calibration(object).quality.priceChange)
    end)

    it("leaves the quality out where the server does not track it, and its price where it does not pay", function()
      local settings = _G[MOD].g_realisticHarvestManager.settings
      settings.grainQualityMode = 2
      assert.is_nil(calibration(harvester(2)).quality.priceChange)
      settings.grainQualityMode = 1
      assert.is_nil(calibration(harvester(2)).quality)
    end)

    it("has the assists on the top package alone, whatever the server shows", function()
      _G[MOD].g_realisticHarvestManager.settings.tierProgressionMode = 2
      local result = calibration(harvester(3, { playerAutoTrim = true }))
      assert.is_nil(result.strategy)
      assert.is_nil(result.autoTrim)
      result = calibration(harvester(4, { playerAutoTrim = true, harvestStrategy = 2 }))
      assert.are.equal("QUALITY", result.strategy)
      assert.is_true(result.autoTrim)
      assert.is_true(result.trimming)
      assert.is_false(result.antiSlug)
      _G[MOD].g_realisticHarvestManager.settings.cloggingMode = 1
      assert.is_nil(calibration(harvester(4)).antiSlug)
    end)

    it("lists the factory's profiles after the player's", function()
      local result = calibration(harvester(1))
      assert.is_false(result.canSave)
      assert.are.equal(3, #result.profiles)
      assert.are.same(
        { id = "FACTORY_WHEAT", name = "Weizen", crop = "Weizen", active = false, factory = true },
        result.profiles[3]
      )
      assert.is_nil(result.profiles[1].factory)
    end)

    it("has what the window's harvest page shows on every tier", function()
      local result = calibration(harvester(1))
      assert.are.same(
        { 2, 0.24, 10.8, 507, 10 },
        { result.field, result.area, result.width, result.engine, result.maxSpeed }
      )
      assert.are.same({ level = 24, canReverse = true, relief = 10 }, result.clogging)
      standing = false
      assert.is_false(calibration(harvester(1)).clogging.canReverse)
      _G[MOD].g_realisticHarvestManager.settings.cloggingMode = 1
      assert.is_nil(calibration(harvester(1)).clogging)
    end)

    it("cannot reverse a clean feeder, or a jam that has to be cleared on foot", function()
      local object = harvester(1)
      object.spec_rh_Combine.data.clogLevel = 0.4
      assert.is_false(calibration(object).clogging.canReverse)
      object.spec_rh_Combine.data.clogLevel, object.spec_rh_Combine.data.clogState = 100, 3
      assert.is_true(calibration(object).clogging.canReverse)
      _G[MOD].g_realisticHarvestManager.settings.cloggingMode = 3
      assert.is_false(calibration(object).clogging.canReverse)
    end)

    it("has the systems page from tier 3", function()
      assert.is_nil(collect(harvester(2)).systems)
      local result = collect(harvester(3)).systems
      -- The chopper and the pitch are not in the live values, and come from the calculator.
      assert.are.same({
        base = 41,
        header = 55,
        process = 284,
        processName = "Dreschen",
        chopper = 67,
        soil = 0,
        available = 507,
      }, result.power)
      assert.are.same({ 25.2, 0.1, 0.2 }, { result.fuel, result.roll, result.pitch })
      assert.are.same(
        { 30, 0.5, 3, 0 },
        { result.headerWear, result.headerWearLoss, result.machineWear, result.machineWearLoss }
      )
      assert.are.same({ "DAMP", "FEUCHT" }, { result.condition, result.conditionName })
      assert.are.equal("Optimal um ~13:42 (1.5 h)", result.forecast)
      assert.are.same({ 8, 18, 0, 0 }, { result.dew, result.soil, result.frost, result.dryness })
      assert.is_false(result.autoLevel)
    end)

    it("judges the moisture on the window's thresholds", function()
      local function condition(moisture)
        local object = harvester(3)
        object.spec_rh_Combine.data.moisture = moisture
        return collect(object).systems.condition
      end
      assert.are.same(
        { "DRY", "OPTIMAL", "DAMP", "WET" },
        { condition(10), condition(14.5), condition(18.5), condition(18.6) }
      )
      assert.is_nil(condition(0))
    end)

    it("keeps the power and loses the weather where the server switches moisture off", function()
      _G[MOD].g_realisticHarvestManager.settings.enableMoisture = false
      local result = collect(harvester(3)).systems
      assert.is_nil(result.condition)
      assert.is_nil(result.forecast)
      assert.is_nil(result.dew)
      assert.are.equal(41, result.power.base)
    end)

    it("still has the parts of a machine that has not met a crop", function()
      local object = harvester(4)
      object.spec_rh_Combine.combineMemory.currentCrop = nil
      local result = calibration(object)
      assert.is_nil(result.crop)
      assert.is_nil(result.losses)
      assert.is_nil(result.advice)
      assert.is_nil(result.parameters[1].base)
      assert.are.equal(60, result.parameters[1].value)
    end)

    it("marks the profile the machine is set to, within a percent", function()
      local result = calibration(harvester(4))
      assert.is_true(result.profiles[1].active)
      assert.is_false(result.profiles[2].active)
    end)

    it("names the machine, and does without where the game cannot", function()
      assert.are.equal(4711, calibration(harvester(4)).machine)
      rawset(_G, "NetworkUtil", {
        getObjectId = function()
          error("not registered")
        end,
      })
      assert.is_nil(calibration(harvester(4)).machine)
    end)

    it("loses the settings and not the readouts when the mod has changed, and says so once", function()
      local warnings = 0
      rawset(_G, "g_vdTelemetry", {
        debugger = {
          warn = function()
            warnings = warnings + 1
          end,
        },
      })
      _G[MOD].RH_CombineSettingsDatabase.getParamLabel = nil
      local model = { harvest = {} }
      VDT.RealisticHarvesting.contributeObject(harvester(4), model)
      assert.is_nil(model.harvest.realisticHarvesting.calibration)
      assert.are.equal(0.8, model.harvest.realisticHarvesting.load)
      VDT.RealisticHarvesting.contributeObject(harvester(4), model)
      assert.are.equal(1, warnings)
    end)
  end)

  describe("commands", function()
    local control = VDT.HarvesterControl

    it("sets a part, inside its limits", function()
      control.setParameter(harvester(1), "vehicle", "rotor", 65, debugger)
      control.setParameter(harvester(1), "vehicle", "rotor", 140, debugger)
      control.setParameter(harvester(1), "vehicle", "targetEngineLoad", 20, debugger)
      assert.are.same({
        { "updateSetting", "rotor", 65 },
        { "updateSetting", "rotor", 100 },
        { "updateSetting", "targetEngineLoad", 70 },
      }, calls)
    end)

    it("drops a part this machine does not have, and a machine the mod does not manage", function()
      control.setParameter(harvester(4), "vehicle", "upperSieve", 50, debugger)
      control.setParameter(harvester(4), "vehicle", "rotor", nil, debugger)
      control.setParameter({}, "vehicle", "rotor", 50, debugger)
      assert.are.same({}, calls)
    end)

    it("tunes itself only with the package that can", function()
      control.tune(harvester(3), "vehicle", "auto", debugger)
      assert.are.same({}, calls)
      control.tune(harvester(4), "vehicle", "auto", debugger)
      control.tune(harvester(1), "vehicle", "reset", debugger)
      assert.are.same({ { "requestAutoSettings" }, { "requestResetSettings" } }, calls)
    end)

    it("sets the strategy and the assists, and drops ones there are not", function()
      control.setStrategy(harvester(4), "vehicle", "throughput", debugger)
      control.setStrategy(harvester(4), "vehicle", "reckless", debugger)
      control.setAssist(harvester(4), "vehicle", "autoTrim", true, debugger)
      control.setAssist(harvester(4), "vehicle", "antiSlug", false, debugger)
      control.setAssist(harvester(4), "vehicle", "autopilot", true, debugger)
      assert.are.same({
        { "requestSetHarvestStrategy", 3 },
        { "requestSetPlayerAutoTrim", true },
        { "requestSetAntiSlug", false },
      }, calls)
    end)

    it("reverses the feeder where the window's button would, and always stops it", function()
      rawset(_G, "g_server", {})
      control.setReversing(harvester(1), "vehicle", true, debugger)
      standing = false
      control.setReversing(harvester(1), "vehicle", true, debugger)
      control.setReversing(harvester(1), "vehicle", false, debugger)
      assert.are.same({ { "run", 3, true }, { "run", 3, false } }, calls)
    end)

    it("asks the server to reverse from a client", function()
      local sent = {}
      rawset(_G, "g_client", {
        getServerConnection = function()
          return {
            sendEvent = function(_, event)
              sent[#sent + 1] = event
            end,
          }
        end,
      })
      control.setReversing(harvester(1), "vehicle", true, debugger)
      assert.are.same({}, calls)
      assert.are.equal(1, #sent)
      assert.is_true(sent[1].on)
    end)

    it("steps the crop through the window's own list", function()
      control.tune(harvester(1), "vehicle", "nextCrop", debugger)
      control.tune(harvester(1), "vehicle", "previousCrop", debugger)
      assert.are.same({ { "cycleCrop", true, 1 }, { "cycleCrop", true, -1 } }, calls)
    end)

    it("loads a profile on every package, the factory's too, and saves one from tier 2", function()
      control.saveProfile(harvester(1), "vehicle", "Mine", debugger)
      control.loadProfile(harvester(2), "vehicle", "gone", debugger)
      control.saveProfile(harvester(2), "vehicle", "", debugger)
      assert.are.same({}, calls)
      control.loadProfile(harvester(1), "vehicle", "7", debugger)
      control.loadProfile(harvester(1), "vehicle", "FACTORY_WHEAT", debugger)
      control.saveProfile(harvester(2), "vehicle", "Mine", debugger)
      assert.are.same({
        { "applySettingsProfile", profiles[1].settings, "WHEAT" },
        { "applySettingsProfile", { rotor = 56, fan = 66 }, "WHEAT" },
        { "saveCurrentProfileNamed", "Mine", "WHEAT" },
      }, calls)
    end)

    it("saves on every package where the server shows every readout, but no auto-tune", function()
      _G[MOD].g_realisticHarvestManager.settings.tierProgressionMode = 2
      control.saveProfile(harvester(1), "vehicle", "Mine", debugger)
      control.tune(harvester(1), "vehicle", "auto", debugger)
      assert.are.same({ { "saveCurrentProfileNamed", "Mine", "WHEAT" } }, calls)
    end)

    it("deletes a profile that is still there", function()
      control.deleteProfile("gone", debugger)
      control.deleteProfile("FACTORY_WHEAT", debugger)
      control.deleteProfile("8", debugger)
      assert.are.same({ { "deleteNamedProfile", "8" } }, calls)
    end)
  end)
end)
