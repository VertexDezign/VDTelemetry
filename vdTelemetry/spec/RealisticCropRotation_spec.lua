-- Unit tests for the FS25_RealisticCropRotation channel (src/integrations/RealisticCropRotation.lua) and
-- its plan-edit commands (src/command/RealisticCropRotationControl.lua).
--
-- Run with `busted` from the vdTelemetry/ directory. The mod is stubbed the way it is reached at
-- runtime: the manager on g_currentMission, everything else on the FS25_RealisticCropRotation env table.
-- The menu-page stub (`frame`) stands in for the mod's score / conflict / residue rules, which the
-- collector calls rather than copies — so these tests pin what we do with the answers, not the rules.

if VDT == nil or VDT.Farm == nil then
  dofile("src/utils/Farm.lua")
end
if VDT.CommandRegistry == nil then
  dofile("src/command/CommandRegistry.lua")
end
if VDT.ExportChannels == nil then
  dofile("src/export/ExportChannels.lua")
end
dofile("src/integrations/RealisticCropRotation.lua")
dofile("src/command/RealisticCropRotationControl.lua")

local FAMILIES = {
  WHEAT = "CEREAL",
  BARLEY = "CEREAL",
  CANOLA = "OILSEED",
  SOYBEAN = "LEGUME",
  SUGARBEET = "ROOT",
  OILSEEDRADISH = "COVER",
  __FALLOW = "FALLOW",
}

local debugger = { warn = function() end, debug = function() end, info = function() end }

-- Install the mod. `opts` sets the fields and their state; returns the pieces a test inspects.
local function installMod(opts)
  opts = opts or {}
  local sent, broadcasts, notified = {}, {}, {}
  local repository = {
    history = opts.history or {},
    plans = opts.plans or {},
    coverPlans = opts.coverPlans or {},
    lastKnownActiveCrop = opts.active or {},
  }
  function repository:getLastKnownActiveCrop(id)
    return self.lastKnownActiveCrop[id]
  end

  local mgr = {
    repository = repository,
    service = {
      getResidueEntry = function(_, crop)
        if crop == "SOYBEAN" then
          return { n1 = 4, n2 = 1 }
        end
        return nil
      end,
      getNitrogenKgPerHaFromStateChange = function(_, n)
        return n * 10
      end,
    },
    setCalls = {},
  }
  function mgr:getOwnedFarmlands()
    return opts.rows or { { farmlandId = 3, name = "Field 3", areaHa = 4.567 } }
  end
  function mgr:getHistory(id)
    return repository.history[id] or {}
  end
  function mgr:getRotationPlan(id)
    return repository.plans[id] or { "", "", "", "" }
  end
  function mgr:getRotationCoverPlan(id)
    return repository.coverPlans[id] or { "", "", "", "" }
  end
  function mgr:isCurrentGapFallow(id)
    return opts.fallowGap == id
  end
  function mgr:getFieldRegion(id)
    return { id = id }
  end
  function mgr:setRotationPlanYear(id, year, crop)
    self.setCalls[#self.setCalls + 1] = { "plan", id, year, crop }
    if crop == "BOGUS" then
      return false, false
    end
    return true, true
  end
  function mgr:setRotationCoverPlanYear(id, year, crop)
    self.setCalls[#self.setCalls + 1] = { "cover", id, year, crop }
    return true, true
  end
  function mgr:clearRotationPlan(id)
    self.setCalls[#self.setCalls + 1] = { "clear", id }
    return true
  end

  local frame = {
    planCropList = { "", "__FALLOW", "WHEAT", "CANOLA" },
    coverCropList = { "", "OILSEEDRADISH" },
  }
  function frame:getCropDisplayName(name)
    if name == "__FALLOW" then
      return "Fallow"
    end
    return name:sub(1, 1) .. name:sub(2):lower()
  end
  function frame:getCropFamily(name)
    return FAMILIES[name] or "UNKNOWN"
  end
  function frame:getCropDiseases(name)
    if name == "WHEAT" then
      return { SEPTORIA = true }
    end
    return {}
  end
  function frame:calcRotationScore()
    return opts.score or 72
  end
  function frame:getScoreTextKey(_, plan)
    if plan[1] == "" then
      return "rcr_plan_none"
    end
    return opts.scoreKey or "rcr_score_good"
  end
  function frame:getWorstPlannedNextStep(plan, crop)
    if crop == "WHEAT" and plan[2] == "WHEAT" then
      return {
        nextSlotIndex = 2,
        nextCrop = "WHEAT",
        conflict = { kind = "family", label = "Cereals", yearsRemaining = 1, minInterval = 2 },
      }
    end
    if crop == "WHEAT" then
      return { nextSlotIndex = 2, nextCrop = plan[2] }
    end
    return nil
  end
  function frame:evaluateRotationStep(a, b)
    if a == b then
      return { kind = "disease", label = "Take-all", yearsRemaining = 2, minInterval = 3 }
    end
    return nil
  end
  function frame:getPlanNitrogenResidueKgHa(plan)
    for i = 1, 4 do
      if plan[i] == "SOYBEAN" then
        return 49.6
      end
    end
    return nil
  end
  function frame:onPlanUpdateReceived(id)
    notified[#notified + 1] = id
  end

  local disease = {}
  function disease:getState(id)
    return (opts.disease or {})[id]
  end
  function disease:isOutbreakVisible(_, s)
    return (s.severity or 0) > 0.25
  end
  function disease:getDisplayName(group)
    return group:sub(1, 1) .. group:sub(2):lower()
  end
  function disease:getTreatment(group)
    return group == "TAKEALL" and "NONE" or "FUNGICIDE"
  end
  function disease:getPressure(id)
    return (opts.pressure or {})[id] or {}
  end

  local grid = {}
  function grid:getProtectionCoverage(_, family)
    return (opts.cover or {})[family] or 0
  end

  local event = {}
  function event.new(id, year, crop, cover)
    return { kind = "set", id = id, year = year, crop = crop, cover = cover }
  end
  function event.newClear(id)
    return { kind = "clear", id = id }
  end

  rawset(_G, "FS25_RealisticCropRotation", {
    RealisticCropRotation = { frame = frame, disease = disease, grid = grid },
    RealisticCropRotationPlannerModel = {
      resolveNextStepFromHistory = function(plan, history)
        if plan[1] == "" then
          return { status = "NO_PLAN" }
        end
        if #history == 0 then
          return { status = "NO_HISTORY" }
        end
        return { status = "OK", previousCrop = history[1].crop, nextCrop = plan[2], nextSlotIndex = 2 }
      end,
    },
    RealisticCropRotationDisease = {
      RISK_BAND_LOW_THRESHOLD = 0.05,
      RISK_BAND_MODERATE_THRESHOLD = 0.25,
      RISK_BAND_HIGH_THRESHOLD = 0.5,
      getOrderedGroups = function()
        return { { group = "SEPTORIA", state = 4 }, { group = "TAKEALL", state = 3 } }
      end,
    },
    RealisticCropRotationTreatmentLifecycle = {
      getNematicidePeriodsRemaining = function(id)
        return (opts.nematicidePeriods or {})[id]
      end,
    },
    RCRPlanUpdateEvent = event,
  })
  rawset(_G, "g_currentMission", {
    realisticCropRotationManager = mgr,
    getIsServer = function()
      return opts.server ~= false
    end,
  })
  rawset(_G, "g_client", {
    getServerConnection = function()
      return {
        sendEvent = function(_, e)
          sent[#sent + 1] = e
        end,
      }
    end,
  })
  rawset(_G, "g_server", {
    broadcastEvent = function(_, e)
      broadcasts[#broadcasts + 1] = e
    end,
  })
  rawset(_G, "g_farmlandManager", {
    getFarmlandOwner = function(_, id)
      return (opts.owners or { [3] = 1 })[id]
    end,
  })
  return { mgr = mgr, sent = sent, broadcasts = broadcasts, notified = notified, repository = repository }
end

before_each(function()
  rawset(_G, "FS25_RealisticCropRotation", nil)
  rawset(_G, "g_currentMission", nil)
  rawset(_G, "g_localPlayer", { farmId = 1 })
  VDT.RealisticCropRotation.reset()
end)

local function field(model, id)
  for _, f in ipairs(model.fields or {}) do
    if f.id == id then
      return f
    end
  end
  return nil
end

-- The treatment cover is read from the tick, one field a frame, for the fields the last collect said
-- need it: collect, run one round over `fields` fields (and the frame that closes it), collect again.
local function afterCoverRound(fields)
  VDT.RealisticCropRotation.collect()
  for _ = 1, (fields or 1) + 1 do
    VDT.RealisticCropRotation.tick(debugger, 16)
  end
  return VDT.RealisticCropRotation.collect()
end

-- Count the mod's cover reads (each is a full pass over a field in game).
local function countCoverReads()
  local grid = rawget(_G, "FS25_RealisticCropRotation").RealisticCropRotation.grid
  local read = grid.getProtectionCoverage
  local counter = { n = 0 }
  grid.getProtectionCoverage = function(...)
    counter.n = counter.n + 1
    return read(...)
  end
  return counter
end

describe("RealisticCropRotation availability", function()
  it("registers realisticCropRotation.json and stays unavailable without the mod", function()
    local found = false
    for _, name in ipairs(VDT.ExportChannels.fileNames()) do
      found = found or name == "realisticCropRotation.json"
    end
    assert.is_true(found)
    assert.is_false(VDT.RealisticCropRotation.isAvailable())
    assert.is_nil(VDT.RealisticCropRotation.collect())
  end)

  it("is unavailable when the env is there but the mission has no manager yet", function()
    installMod()
    rawset(_G, "g_currentMission", {})
    assert.is_false(VDT.RealisticCropRotation.isAvailable())
  end)
end)

describe("RealisticCropRotation.collect", function()
  it("exports a field's plan, history, crop and the mod's score", function()
    installMod({
      plans = { [3] = { "WHEAT", "CANOLA", "__FALLOW", "" } },
      history = { [3] = { { crop = "BARLEY" }, { crop = "CANOLA" } } },
      active = { [3] = "WHEAT" },
    })
    local f = field(VDT.RealisticCropRotation.collect(), 3)
    assert.are.equal("Field 3", f.name)
    assert.are.equal(4.57, f.areaHa)
    assert.are.same({ name = "WHEAT", title = "Wheat", family = "CEREAL" }, f.crop)
    assert.are.equal("BARLEY", f.history[1].name)
    assert.are.equal(2, #f.history)
    -- Four slots, the empty one kept as a position.
    assert.are.equal(4, #f.plan)
    assert.are.equal("FALLOW", f.plan[3].family)
    assert.are.equal("", f.plan[4].name)
    assert.is_nil(f.coverPlan)
    assert.are.equal("GOOD", f.scoreStatus)
    assert.are.equal(72, f.score)
  end)

  it("leaves the score out of an unplanned field but says why", function()
    installMod({ active = { [3] = "WHEAT" } })
    local f = field(VDT.RealisticCropRotation.collect(), 3)
    assert.is_nil(f.plan)
    assert.are.equal("NONE", f.scoreStatus)
    assert.is_nil(f.score)
  end)

  it("takes the next step from the standing main crop, with its conflict", function()
    installMod({
      plans = { [3] = { "WHEAT", "WHEAT", "", "" } },
      active = { [3] = "WHEAT" },
    })
    local step = field(VDT.RealisticCropRotation.collect(), 3).nextStep
    assert.are.equal("OK", step.status)
    assert.are.equal("WHEAT", step.crop.name)
    assert.are.equal(2, step.year)
    assert.are.same({ kind = "FAMILY", label = "Cereals", yearsRemaining = 1, minInterval = 2 }, step.conflict)
    assert.is_nil(step.fromHistory)
  end)

  it("says when the standing crop has no slot in the plan", function()
    installMod({
      plans = { [3] = { "CANOLA", "WHEAT", "", "" } },
      active = { [3] = "BARLEY" },
    })
    local step = field(VDT.RealisticCropRotation.collect(), 3).nextStep
    assert.are.equal("CROP_NOT_IN_PLAN", step.status)
    assert.are.equal("BARLEY", step.after.name)
    assert.is_nil(step.crop)
    assert.is_nil(step.fromHistory)
  end)

  -- The planner walks only an unbroken run of filled slots from year 1, two or more long; a crop the plan
  -- holds outside such a run gets no step from it, and is in the plan all the same.
  it("calls a plan too short for the planner incomplete, not missing the crop it holds", function()
    installMod({ plans = { [3] = { "BARLEY", "", "", "" } }, active = { [3] = "BARLEY" } })
    local step = field(VDT.RealisticCropRotation.collect(), 3).nextStep
    assert.are.equal("INCOMPLETE_SHORT", step.status)
    assert.are.equal("BARLEY", step.after.name)
  end)

  it("calls a plan with a gap incomplete, wherever the crop sits in it", function()
    installMod({ plans = { [3] = { "CANOLA", "", "BARLEY", "" } }, active = { [3] = "BARLEY" } })
    assert.are.equal("INCOMPLETE_GAP", field(VDT.RealisticCropRotation.collect(), 3).nextStep.status)
  end)

  it("gives no advice when the planner cannot answer for a sound plan holding the crop", function()
    -- The stub planner answers for wheat only, as a missing or throwing frame would for everything.
    installMod({ plans = { [3] = { "BARLEY", "CANOLA", "", "" } }, active = { [3] = "BARLEY" } })
    assert.is_nil(field(VDT.RealisticCropRotation.collect(), 3).nextStep)
  end)

  it("says NO_PLAN for a standing crop on an unplanned field", function()
    installMod({ active = { [3] = "BARLEY" } })
    local step = field(VDT.RealisticCropRotation.collect(), 3).nextStep
    assert.are.equal("NO_PLAN", step.status)
    assert.are.equal("BARLEY", step.after.name)
  end)

  it("takes the next step from the history on a bare field", function()
    installMod({
      plans = { [3] = { "CANOLA", "CANOLA", "", "" } },
      history = { [3] = { { crop = "CANOLA" } } },
    })
    local step = field(VDT.RealisticCropRotation.collect(), 3).nextStep
    assert.is_true(step.fromHistory)
    assert.are.equal("CANOLA", step.after.name)
    assert.are.equal("CANOLA", step.crop.name)
    assert.are.equal("DISEASE", step.conflict.kind)
  end)

  it("passes the planner's reason through when there is no next step", function()
    installMod({ plans = { [3] = { "CANOLA", "WHEAT", "", "" } } })
    local step = field(VDT.RealisticCropRotation.collect(), 3).nextStep
    assert.are.equal("NO_HISTORY", step.status)
    assert.is_nil(step.crop)
  end)

  it("marks a planned fallow year on a bare field", function()
    installMod({ fallowGap = 3 })
    assert.is_true(field(VDT.RealisticCropRotation.collect(), 3).fallowYear)
  end)

  it("lists only visible outbreaks, in the mod's order, as percent", function()
    installMod({
      active = { [3] = "WHEAT" },
      disease = { [3] = { TAKEALL = { severity = 0.4 }, SEPTORIA = { severity = 0.62 }, RUST = { severity = 0.1 } } },
    })
    local outbreaks = field(VDT.RealisticCropRotation.collect(), 3).outbreaks
    assert.are.equal(2, #outbreaks)
    assert.are.same({ group = "SEPTORIA", title = "Septoria", severity = 62, treatment = "FUNGICIDE" }, outbreaks[1])
    assert.are.equal("NONE", outbreaks[2].treatment)
  end)

  it("bands the worst pressure on the standing crop", function()
    installMod({ active = { [3] = "WHEAT" }, pressure = { [3] = { SEPTORIA = 0.3, FUSARIUM = 0.1 } } })
    assert.are.same(
      { band = 2, group = "SEPTORIA", title = "Septoria" },
      field(VDT.RealisticCropRotation.collect(), 3).risk
    )
  end)

  it("reads the treatment cover only where a disease can matter", function()
    installMod({
      rows = {
        { farmlandId = 3, name = "Field 3", areaHa = 2 },
        { farmlandId = 4, name = "Field 4", areaHa = 2 },
      },
      active = { [3] = "WHEAT", [4] = "CANOLA" },
      cover = { FUNGICIDE = 0.954, NEMATICIDE = 0 },
    })
    local reads = countCoverReads()
    local model = afterCoverRound(1)
    assert.are.same({ fungicide = 95, nematicide = 0 }, field(model, 3).treatment)
    -- Canola hosts nothing here and has no outbreak: no density read, no block.
    assert.is_nil(field(model, 4).treatment)
    assert.are.equal(2, reads.n) -- field 3's two products, nothing for field 4
  end)

  it("carries the nematicide periods only while nematicide is on the field", function()
    installMod({
      active = { [3] = "WHEAT" },
      cover = { NEMATICIDE = 0.5 },
      nematicidePeriods = { [3] = 2 },
    })
    assert.are.same({ fungicide = 0, nematicide = 50, nematicidePeriods = 2 }, field(afterCoverRound(1), 3).treatment)
  end)

  it("reports a legume's residue and the plan's planned nitrogen", function()
    installMod({ plans = { [3] = { "SOYBEAN", "WHEAT", "", "" } }, active = { [3] = "SOYBEAN" } })
    local f = field(VDT.RealisticCropRotation.collect(), 3)
    assert.are.same({ next = 40, after = 10 }, f.residue)
    assert.are.equal(50, f.plannedResidue)
  end)

  it("exports the editor's catalogues without the leading no-crop entry", function()
    installMod()
    local model = VDT.RealisticCropRotation.collect()
    assert.are.equal(3, #model.crops)
    assert.are.equal("__FALLOW", model.crops[1].name)
    assert.are.equal("FALLOW", model.crops[1].family)
    assert.are.same({ { name = "OILSEEDRADISH", title = "Oilseedradish", family = "COVER" } }, model.coverCrops)
  end)

  it("survives a mod whose frame is missing: keys stay, the frame's answers go", function()
    installMod({ plans = { [3] = { "WHEAT", "CANOLA", "", "" } }, active = { [3] = "WHEAT" } })
    rawget(_G, "FS25_RealisticCropRotation").RealisticCropRotation.frame = nil
    local f = field(VDT.RealisticCropRotation.collect(), 3)
    assert.are.equal("WHEAT", f.crop.title)
    assert.is_nil(f.scoreStatus)
    assert.is_nil(VDT.RealisticCropRotation.collect().crops)
  end)

  it("drops a field that throws instead of the whole channel", function()
    local mod = installMod({ rows = { { farmlandId = 3, name = "Field 3" }, { farmlandId = 5, name = "Field 5" } } })
    local getHistory = mod.mgr.getHistory
    mod.mgr.getHistory = function(self, id)
      if id == 5 then
        error("boom")
      end
      return getHistory(self, id)
    end
    -- getHistory is pcalled per call too, so even this field survives, without its history.
    local model = VDT.RealisticCropRotation.collect()
    assert.are.equal(2, #model.fields)
  end)
end)

describe("RealisticCropRotation.tick", function()
  local realMarkDirty
  local dirty

  before_each(function()
    dirty = 0
    realMarkDirty = VDT.ExportChannels.markDirty
    VDT.ExportChannels.markDirty = function(name)
      if name == "realisticCropRotation" then
        dirty = dirty + 1
      end
    end
  end)

  after_each(function()
    VDT.ExportChannels.markDirty = realMarkDirty
  end)

  it("writes once at start, then on a plan edit, throttled to the signature interval", function()
    local mod = installMod({ plans = { [3] = { "WHEAT", "", "", "" } } })
    VDT.RealisticCropRotation.tick(debugger, 16)
    assert.are.equal(1, dirty)
    VDT.RealisticCropRotation.tick(debugger, 1000)
    assert.are.equal(1, dirty)

    mod.repository.plans[3][2] = "CANOLA"
    VDT.RealisticCropRotation.tick(debugger, 16) -- inside the throttle: not looked at yet
    assert.are.equal(1, dirty)
    VDT.RealisticCropRotation.tick(debugger, 1000)
    assert.are.equal(2, dirty)
  end)

  it("notices an edit to a cover plan on a field with no main plan", function()
    local mod = installMod({ coverPlans = { [3] = { "OILSEEDRADISH", "", "", "" } } })
    VDT.RealisticCropRotation.tick(debugger, 16)
    mod.repository.coverPlans[3][1] = ""
    VDT.RealisticCropRotation.tick(debugger, 1000)
    assert.are.equal(2, dirty)
  end)

  it("notices a harvest: a new history entry and a changed active crop", function()
    local mod = installMod({ active = { [3] = "WHEAT" } })
    VDT.RealisticCropRotation.tick(debugger, 16)
    mod.repository.history[3] = { { crop = "WHEAT" } }
    mod.repository.lastKnownActiveCrop[3] = nil
    VDT.RealisticCropRotation.tick(debugger, 1000)
    assert.are.equal(2, dirty)
  end)
end)

describe("RealisticCropRotation treatment cover", function()
  local realMarkDirty
  local dirty

  local function threeWheatFields(cover)
    return installMod({
      rows = {
        { farmlandId = 3, name = "Field 3", areaHa = 2 },
        { farmlandId = 4, name = "Field 4", areaHa = 2 },
        { farmlandId = 5, name = "Field 5", areaHa = 2 },
      },
      active = { [3] = "WHEAT", [4] = "WHEAT", [5] = "WHEAT" },
      cover = cover or { FUNGICIDE = 0.5 },
    })
  end

  before_each(function()
    dirty = 0
    realMarkDirty = VDT.ExportChannels.markDirty
    VDT.ExportChannels.markDirty = function(name)
      if name == "realisticCropRotation" then
        dirty = dirty + 1
      end
    end
  end)

  after_each(function()
    VDT.ExportChannels.markDirty = realMarkDirty
  end)

  it("is never read in the collect, so the collect's cost no longer grows with the farm", function()
    threeWheatFields()
    local reads = countCoverReads()
    local model = VDT.RealisticCropRotation.collect()
    assert.are.equal(0, reads.n)
    -- Before its first round a field carries no cover rather than a guess.
    assert.is_nil(field(model, 3).treatment)
  end)

  it("reads one field a frame", function()
    threeWheatFields()
    local reads = countCoverReads()
    VDT.RealisticCropRotation.collect()
    for frame = 1, 3 do
      VDT.RealisticCropRotation.tick(debugger, 16)
      assert.are.equal(2 * frame, reads.n) -- one field, both products
    end
    VDT.RealisticCropRotation.tick(debugger, 16)
    assert.are.equal(6, reads.n) -- the round is over
  end)

  it("queues one write per round, and only when the round read something new", function()
    threeWheatFields()
    VDT.RealisticCropRotation.tick(debugger, 16) -- the signature's first write; nothing to read yet
    assert.are.equal(1, dirty)
    VDT.RealisticCropRotation.collect()

    for _ = 1, 4 do
      VDT.RealisticCropRotation.tick(debugger, 16)
    end
    assert.are.equal(2, dirty) -- three fields read, one write

    -- The next round, a channel interval later, reads the same cover: no write.
    VDT.RealisticCropRotation.tick(debugger, VDT.RealisticCropRotation.INTERVAL_MS)
    for _ = 1, 3 do
      VDT.RealisticCropRotation.tick(debugger, 16)
    end
    assert.are.equal(2, dirty)

    -- A sprayer went over the fields: the round after that writes again.
    local grid = rawget(_G, "FS25_RealisticCropRotation").RealisticCropRotation.grid
    grid.getProtectionCoverage = function(_, _, family)
      return family == "FUNGICIDE" and 1 or 0
    end
    VDT.RealisticCropRotation.tick(debugger, VDT.RealisticCropRotation.INTERVAL_MS)
    for _ = 1, 3 do
      VDT.RealisticCropRotation.tick(debugger, 16)
    end
    assert.are.equal(3, dirty)
    assert.are.equal(100, field(VDT.RealisticCropRotation.collect(), 4).treatment.fungicide)
  end)

  it("waits a channel interval between rounds", function()
    threeWheatFields()
    afterCoverRound(3)
    local reads = countCoverReads()
    for _ = 1, 50 do
      VDT.RealisticCropRotation.tick(debugger, 16)
    end
    assert.are.equal(0, reads.n)
    VDT.RealisticCropRotation.tick(debugger, VDT.RealisticCropRotation.INTERVAL_MS)
    assert.are.equal(2, reads.n)
  end)

  it("never exports a cover read before a field left the work list and came back", function()
    local mod = installMod({ active = { [3] = "WHEAT" }, cover = { FUNGICIDE = 0.5 } })
    assert.are.equal(50, field(afterCoverRound(1), 3).treatment.fungicide)

    -- The only eligible field goes to canola: the list is empty, so no round runs to prune it...
    mod.repository.lastKnownActiveCrop[3] = "CANOLA"
    VDT.RealisticCropRotation.collect()
    -- ...and back to wheat, sprayed bare meanwhile. Until a round reads it, it has no cover at all.
    mod.repository.lastKnownActiveCrop[3] = "WHEAT"
    assert.is_nil(field(VDT.RealisticCropRotation.collect(), 3).treatment)
  end)

  it("drops the read of a field that left the list while its round was running", function()
    local mod = threeWheatFields()
    VDT.RealisticCropRotation.collect()
    VDT.RealisticCropRotation.tick(debugger, 16) -- the round has read field 3, fields 4 and 5 to go
    mod.repository.lastKnownActiveCrop[5] = "CANOLA"
    VDT.RealisticCropRotation.collect()
    for _ = 1, 3 do
      VDT.RealisticCropRotation.tick(debugger, 16)
    end
    assert.is_not_nil(VDT.RealisticCropRotation.cover[4])
    assert.is_nil(VDT.RealisticCropRotation.cover[5])
  end)

  it("forgets a field's cover once a disease no longer matters there", function()
    local mod = threeWheatFields()
    local model = afterCoverRound(3)
    assert.is_not_nil(field(model, 4).treatment)

    -- Harvested and sown with canola, which hosts nothing here: off the work list at the next collect,
    -- and its old cover gone with the next round.
    mod.repository.lastKnownActiveCrop[4] = "CANOLA"
    VDT.RealisticCropRotation.collect()
    VDT.RealisticCropRotation.tick(debugger, VDT.RealisticCropRotation.INTERVAL_MS)
    for _ = 1, 2 do
      VDT.RealisticCropRotation.tick(debugger, 16)
    end
    assert.is_nil(VDT.RealisticCropRotation.cover[4])
    assert.is_nil(field(VDT.RealisticCropRotation.collect(), 4).treatment)
  end)
end)

describe("RealisticCropRotationControl", function()
  local function run(cmdType, params)
    VDT.CommandRegistry.get(cmdType).execute(nil, params, debugger)
  end

  it("registers both commands with requiresVehicle = false", function()
    for _, cmdType in ipairs({ "setRealisticRotationSlot", "clearRealisticRotation" }) do
      assert.are.equal(false, VDT.CommandRegistry.get(cmdType).requiresVehicle)
    end
  end)

  it("on the host, sets through the manager, broadcasts the mod's event and tells its menu", function()
    local mod = installMod()
    run("setRealisticRotationSlot", { farmlandId = 3, year = 2, crop = "canola", cover = false })
    run("setRealisticRotationSlot", { farmlandId = 3, year = 1, crop = "OILSEEDRADISH", cover = true })
    assert.are.same({ "plan", 3, 2, "CANOLA" }, mod.mgr.setCalls[1])
    assert.are.same({ "cover", 3, 1, "OILSEEDRADISH" }, mod.mgr.setCalls[2])
    assert.are.same({ kind = "set", id = 3, year = 2, crop = "CANOLA", cover = false }, mod.broadcasts[1])
    assert.are.same({ 3, 3 }, mod.notified)
    assert.are.equal(0, #mod.sent)
  end)

  it("on the host, broadcasts nothing when the mod refuses the crop", function()
    local mod = installMod()
    run("setRealisticRotationSlot", { farmlandId = 3, year = 2, crop = "BOGUS" })
    assert.are.equal(0, #mod.broadcasts)
  end)

  it("on a client, sends the mod's event and leaves the manager alone", function()
    local mod = installMod({ server = false })
    run("setRealisticRotationSlot", { farmlandId = 3, year = 4, crop = "", cover = false })
    run("clearRealisticRotation", { farmlandId = 3 })
    assert.are.same({ kind = "set", id = 3, year = 4, crop = "", cover = false }, mod.sent[1])
    assert.are.same({ kind = "clear", id = 3 }, mod.sent[2])
    assert.are.equal(0, #mod.mgr.setCalls)
  end)

  it("clears on the host and broadcasts", function()
    local mod = installMod()
    run("clearRealisticRotation", { farmlandId = 3 })
    assert.are.same({ "clear", 3 }, mod.mgr.setCalls[1])
    assert.are.same({ kind = "clear", id = 3 }, mod.broadcasts[1])
  end)

  it("refuses another farm's field, an out-of-range year and an unknown farm", function()
    local mod = installMod({ owners = { [3] = 1, [8] = 2 } })
    run("setRealisticRotationSlot", { farmlandId = 8, year = 1, crop = "WHEAT" })
    run("setRealisticRotationSlot", { farmlandId = 3, year = 5, crop = "WHEAT" })
    rawset(_G, "g_localPlayer", nil)
    run("clearRealisticRotation", { farmlandId = 3 })
    assert.are.equal(0, #mod.mgr.setCalls)
    assert.are.equal(0, #mod.broadcasts)
  end)

  it("does nothing without the mod", function()
    run("setRealisticRotationSlot", { farmlandId = 3, year = 1, crop = "WHEAT" })
    run("clearRealisticRotation", { farmlandId = 3 })
  end)
end)
