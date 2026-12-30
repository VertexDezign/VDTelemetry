-- Unit tests for the Realistic Harvesting integration (src/integrations/RealisticHarvesting.lua) and
-- for how a session settles on it rather than on Combine XP.
--
-- Run with `busted` from the vdTelemetry/ directory. The objects are shaped like the mod's own spec
-- table (1.6.6.0): the integration is a read of it, so what is worth testing is what is NOT a copy --
-- the electronics tiers, the server settings, the units and the "nothing to say" values.

if ValueMapper == nil then
  dofile("src/mapper/ValueMapper.lua")
end
dofile("src/integrations/registry.lua")
dofile("src/integrations/CombineXP.lua")
dofile("src/integrations/RealisticHarvesting.lua")

local MOD = "FS25_RealisticHarvesting"

---A harvester mid-pass; `data` replaces live values, `spec` the spec's own fields.
local function harvester(data, spec)
  local live = {
    load = 85.4,
    cropLoss = 1.26,
    tonPerHour = 43.8,
    yield = 8.2,
    recommendedSpeed = 6.4,
    moisture = 13.1,
    moistureLimit = 14.5,
    moistureMode = "grain",
    weedRatio = 0.12,
    clogLevel = 0,
    clogState = 0,
    clogCause = 0,
    isClogReversing = false,
  }
  for k, v in pairs(data or {}) do
    live[k] = v
  end
  local result = {
    isRhCombine = true,
    packageLevel = 4,
    machineType = "grain",
    combineMemory = { currentSettings = { targetEngineLoad = 90 } },
    data = live,
  }
  for k, v in pairs(spec or {}) do
    result[k] = v
  end
  return { spec_rh_Combine = result }
end

local function collect(object)
  local model = { harvest = { filling = true } }
  VDT.RealisticHarvesting.contributeObject(object, model)
  return model.harvest.realisticHarvesting
end

---The registry of the game with these specialization names in it.
local function install(...)
  local specializations = { combine = {} }
  for _, name in ipairs({ ... }) do
    specializations[name] = {}
  end
  rawset(_G, "g_specializationManager", {
    getSpecializations = function()
      return specializations
    end,
  })
end

local function settings(values)
  rawset(_G, MOD, { g_realisticHarvestManager = { settings = values } })
  VDT.RealisticHarvesting.modName = MOD
end

describe("RealisticHarvesting", function()
  before_each(function()
    rawset(_G, "MathUtil", {
      round = function(v, decimals)
        local mult = 10 ^ (decimals or 0)
        return math.floor(v * mult + 0.5) / mult
      end,
    })
  end)

  after_each(function()
    rawset(_G, "g_specializationManager", nil)
    rawset(_G, MOD, nil)
    VDT.RealisticHarvesting.modName = nil
    VDT.Integrations.active = nil
  end)

  describe("contributeObject", function()
    it("exports what the HUD shows, with the load as a fraction", function()
      assert.are.same({
        tier = 4,
        load = 0.85,
        targetLoad = 0.9,
        throughput = 43.8,
        yield = 8.2,
        speedLimit = 6.4,
        loss = 1.26,
        moisture = 13.1,
        moistureLimit = 14.5,
        moistureMode = "GRAIN",
        highMoisture = false,
        weeds = 12,
      }, collect(harvester()))
    end)

    it("does nothing without the mod, without a harvest aspect, or where the mod stands down", function()
      assert.is_nil(collect({}))
      assert.is_nil(collect(harvester(nil, { isRhCombine = false })))
      local model = {}
      VDT.RealisticHarvesting.contributeObject(harvester(), model)
      assert.are.same({}, model)
    end)

    it("says the crop is damp once it is over its limit", function()
      assert.is_true(collect(harvester({ moisture = 16 })).highMoisture)
    end)

    it("leaves out a limit and a moisture the mod has not got", function()
      local result = collect(harvester({ recommendedSpeed = 0, moisture = 0 }))
      assert.is_nil(result.speedLimit)
      assert.is_nil(result.moisture)
      assert.is_nil(result.moistureLimit)
      assert.is_nil(result.highMoisture)
      assert.is_nil(collect(harvester({ recommendedSpeed = math.huge })).speedLimit)
    end)
  end)

  describe("the electronics tier", function()
    it("withholds the grain loss below tier 2", function()
      local result = collect(harvester(nil, { packageLevel = 1 }))
      assert.is_nil(result.loss)
      assert.are.equal(1, result.tier)
      assert.are.equal(0.85, result.load)
      assert.are.equal(1.26, collect(harvester(nil, { packageLevel = 2 })).loss)
    end)

    it("withholds moisture, weeds, yield and throughput below tier 3", function()
      local result = collect(harvester(nil, { packageLevel = 2 }))
      for _, field in ipairs({
        "moisture",
        "moistureLimit",
        "moistureMode",
        "highMoisture",
        "weeds",
        "yield",
        "throughput",
      }) do
        assert.is_nil(result[field], field)
      end
      assert.are.equal(6.4, result.speedLimit)
      result = collect(harvester(nil, { packageLevel = 3 }))
      assert.are.equal(13.1, result.moisture)
      assert.are.equal(12, result.weeds)
      assert.are.equal(8.2, result.yield)
      assert.are.equal(43.8, result.throughput)
    end)

    it("withholds nothing where the server shows every readout, and still names the package", function()
      settings({ tierProgressionMode = 2 })
      local result = collect(harvester({ clogLevel = 40, clogState = 1 }, { packageLevel = 1 }))
      assert.are.equal(1, result.tier)
      assert.are.equal(1.26, result.loss)
      assert.are.equal(13.1, result.moisture)
      assert.are.equal("BUILDING", result.clog.state)
      assert.is_nil(collect(harvester(nil, { packageLevel = 1, machineType = "forage" })).loss)
    end)

    it("reads a machine without a package as tier 1", function()
      local object = harvester()
      object.spec_rh_Combine.packageLevel = nil
      assert.is_nil(collect(object).loss)
    end)

    it("has no loss sensor on forage and cotton harvesters", function()
      assert.is_nil(collect(harvester(nil, { machineType = "forage" })).loss)
      assert.is_nil(collect(harvester(nil, { machineType = "cotton" })).loss)
    end)

    it("withholds a clog building up below tier 2", function()
      local building = { clogState = 1, clogLevel = 40, clogCause = 2 }
      assert.is_nil(collect(harvester(building, { packageLevel = 1 })).clog)
      assert.are.same(
        { state = "BUILDING", level = 40, cause = "MOISTURE", reversing = false },
        collect(harvester(building, { packageLevel = 2 })).clog
      )
    end)

    it("shows a slip, a jam and the feeder reversing on every tier", function()
      local function clog(data)
        return collect(harvester(data, { packageLevel = 1 })).clog
      end
      assert.are.equal("SLIPPING", clog({ clogState = 2, clogLevel = 70, clogCause = 1 }).state)
      assert.are.equal("JAMMED", clog({ clogState = 3, clogLevel = 100, clogCause = 1 }).state)
      assert.are.same(
        { state = "BUILDING", level = 20, reversing = true },
        clog({ clogState = 0, clogLevel = 20, isClogReversing = true })
      )
    end)
  end)

  -- Before 1.6.6.0 the names were others, and the HUD showed all but the loss and the clog on every tier.
  it("reads 1.6.5.5 as that version's HUD did", function()
    local spec = harvester(nil, { packageLevel = 1 }).spec_rh_Combine
    spec.isRhCombine, spec.isRhmCombine = nil, true
    local result = collect({ spec_rhm_Combine = spec })
    assert.are.equal(13.1, result.moisture)
    assert.are.equal(12, result.weeds)
    assert.are.equal(8.2, result.yield)
    assert.is_nil(result.loss)
  end)

  it("shows a clog from the HUD's own threshold, before the warning state", function()
    assert.is_nil(collect(harvester({ clogLevel = 14 })).clog)
    assert.are.equal("BUILDING", collect(harvester({ clogLevel = 15 })).clog.state)
  end)

  it("leaves out what the server's settings switch off", function()
    settings({ enableCropLoss = false, enableMoisture = false, enableWeedLoad = false })
    local result = collect(harvester())
    assert.is_nil(result.loss)
    assert.is_nil(result.moisture)
    assert.is_nil(result.weeds)
    assert.are.equal(0.85, result.load)
  end)

  describe("which mod a session runs", function()
    local function active()
      local found = {}
      for _, name in ipairs(VDT.Integrations.resolve()) do
        found[name] = true
      end
      return found
    end

    it("runs neither without either mod", function()
      install()
      assert.is_nil(active().CombineXP)
      assert.is_nil(active().RealisticHarvesting)
    end)

    it("runs Combine XP alone when that is the one installed", function()
      install("FS25_CombineXP.xpCombine")
      assert.is_true(active().CombineXP)
      assert.is_nil(active().RealisticHarvesting)
    end)

    it("finds the mod under a renamed zip, and its settings with it", function()
      install("FS25_RHM_test.rh_Combine")
      assert.is_true(active().RealisticHarvesting)
      assert.are.equal("FS25_RHM_test", VDT.RealisticHarvesting.modName)
    end)

    -- Realistic Harvesting puts an imitation of Combine XP's spec on the machine, with the load on
    -- another scale: read as the real thing it came out as 8500 %.
    it("does not read Realistic Harvesting's imitation of Combine XP", function()
      install(MOD .. ".rh_Combine")
      VDT.Integrations.resolve()
      local object = harvester()
      object.spec_xpCombine = {
        mrCombineLimiter = { engineLoad = 0.85, loadMultiplier = 100, tonPerHour = 43.8, yield = 8.2 },
      }
      local model = { harvest = {} }
      VDT.Integrations.run("contributeObject", object, model)
      assert.is_nil(model.harvest.combineXp)
      assert.are.equal(0.85, model.harvest.realisticHarvesting.load)
    end)

    it("leaves the machine to Realistic Harvesting where both are installed", function()
      install("FS25_CombineXP.xpCombine", MOD .. ".rh_Combine")
      assert.is_nil(active().CombineXP)
      assert.is_true(active().RealisticHarvesting)
    end)

    it("knows the mod by its name before 1.6.6.0 as well", function()
      install("FS25_CombineXP.xpCombine", MOD .. ".rhm_Combine")
      assert.is_nil(active().CombineXP)
      assert.is_true(active().RealisticHarvesting)
      assert.are.equal(MOD, VDT.RealisticHarvesting.modName)
    end)
  end)
end)
