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
  }) do
    memory[name] = function(_, ...)
      calls[#calls + 1] = { name, ... }
    end
  end
  function memory:getSubsystemDiagnostics()
    return { sepStatus = "OPTIMAL", sepSeverity = 0, clnStatus = "LOW AIRFLOW", clnSeverity = 2 }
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
      data = { load = 80 },
    },
  }
end

local function calibration(object)
  local model = { harvest = {} }
  VDT.RealisticHarvesting.contributeObject(object, model)
  return model.harvest.realisticHarvesting.calibration
end

describe("Harvester settings", function()
  before_each(function()
    calls = {}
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
        getSettingsForCrop = function()
          return { rotor = { optimal = 58, tolerance = 5 }, fan = { optimal = 70, tolerance = 6 } }
        end,
      },
      RH_UnitConverter = {
        getPhysicalRange = function(id)
          return id == "rotor" and { min = 200, max = 1100, step = 10, unit = "RPM" } or nil
        end,
      },
      RH_CombineTerminalController = {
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
          optimal = 58,
          tolerance = 5,
        },
        { id = "fan", name = "fan", section = "CLEANING", value = 40, optimal = 70, tolerance = 6 },
      }, result.parameters)
      assert.are.same({ text = "LOW AIRFLOW", severity = 2 }, result.cleaning)
    end)

    it("keeps the ideal range from a mechanical machine, and the diagnosis below tier 3", function()
      local result = calibration(harvester(1))
      assert.is_nil(result.parameters[1].optimal)
      assert.is_nil(result.parameters[1].tolerance)
      assert.is_nil(result.separation)
      result = calibration(harvester(2))
      assert.are.equal(58, result.parameters[1].optimal)
      assert.is_nil(result.cleaning)
      assert.are.equal(0, calibration(harvester(3)).separation.severity)
    end)

    it("still reads and drives 1.6.5.5, under its names", function()
      local env = _G[MOD]
      env.RHM_CombineSettingsDatabase, env.RH_CombineSettingsDatabase = env.RH_CombineSettingsDatabase, nil
      env.RHM_UnitConverter, env.RH_UnitConverter = env.RH_UnitConverter, nil
      env.RHMCombineCalibrationGUI, env.RH_CombineTerminalController = env.RH_CombineTerminalController, nil
      local spec = harvester(1).spec_rh_Combine
      spec.isRhCombine, spec.isRhmCombine = nil, true
      local object = { spec_rhm_Combine = spec }
      local result = calibration(object)
      assert.are.equal(1100, result.parameters[1].max)
      assert.are.equal(0, result.separation.severity)
      VDT.HarvesterControl.tune(object, "vehicle", "nextCrop", debugger)
      VDT.HarvesterControl.setParameter(object, "vehicle", "rotor", 65, debugger)
      assert.are.same({ { "cycleCrop", true, 1 }, { "updateSetting", "rotor", 65 } }, calls)
    end)

    it("still has the parts of a machine that has not met a crop", function()
      local object = harvester(4)
      object.spec_rh_Combine.combineMemory.currentCrop = nil
      local result = calibration(object)
      assert.is_nil(result.crop)
      assert.is_nil(result.separation)
      assert.is_nil(result.parameters[1].optimal)
      assert.are.equal(60, result.parameters[1].value)
    end)

    it("marks the profile the machine is set to, within a percent", function()
      local result = calibration(harvester(4))
      assert.is_true(result.profiles[1].active)
      assert.is_false(result.profiles[2].active)
      profiles = {}
      assert.is_nil(calibration(harvester(4)).profiles)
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

    it("steps the crop through the window's own list", function()
      control.tune(harvester(1), "vehicle", "nextCrop", debugger)
      control.tune(harvester(1), "vehicle", "previousCrop", debugger)
      assert.are.same({ { "cycleCrop", true, 1 }, { "cycleCrop", true, -1 } }, calls)
    end)

    it("loads and saves profiles from tier 2", function()
      control.loadProfile(harvester(1), "vehicle", "7", debugger)
      control.saveProfile(harvester(1), "vehicle", "Mine", debugger)
      control.loadProfile(harvester(2), "vehicle", "gone", debugger)
      control.saveProfile(harvester(2), "vehicle", "", debugger)
      assert.are.same({}, calls)
      control.loadProfile(harvester(2), "vehicle", "7", debugger)
      control.saveProfile(harvester(2), "vehicle", "Mine", debugger)
      assert.are.same({
        { "applySettingsProfile", profiles[1].settings, "WHEAT" },
        { "saveCurrentProfileNamed", "Mine", "WHEAT" },
      }, calls)
    end)

    it("has profiles on every package where the server shows every readout, but no auto-tune", function()
      _G[MOD].g_realisticHarvestManager.settings.tierProgressionMode = 2
      control.saveProfile(harvester(1), "vehicle", "Mine", debugger)
      control.tune(harvester(1), "vehicle", "auto", debugger)
      assert.are.same({ { "saveCurrentProfileNamed", "Mine", "WHEAT" } }, calls)
    end)

    it("deletes a profile that is still there", function()
      control.deleteProfile("gone", debugger)
      control.deleteProfile("8", debugger)
      assert.are.same({ { "deleteNamedProfile", "8" } }, calls)
    end)
  end)
end)
