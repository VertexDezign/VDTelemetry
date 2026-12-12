-- Optional integration: FS25_RealisticCropRotation (by Squallqt). An export channel mirroring the mod's
-- per-field rotation state into realisticCropRotation.json: for every field the local farm owns, the
-- crop history, the 2-4 year plan and its cover-crop plan, the mod's rotation score, the next step and
-- whether it conflicts, the diseases on the field and how well it is treated. **Absence of that file is
-- the app's "not installed" signal**, as for the other optional mods (see CropRotation.lua).
--
-- Not to be confused with FS25_CropRotation (integrations/CropRotation.lua): that mod keeps a list of
-- named plans with a yield percentage per step and no link to a field; this one keeps everything per
-- farmland. Different enough that each has its own channel; the app shows whichever is installed.
--
-- **Written against FS25_RealisticCropRotation 1.1.0.1** — everything below reads that mod's internals,
-- which it is free to rename in any release. So fail soft, never throw: every call into the mod is a
-- pcall, and a missing piece is "no data" (an empty panel beats a Lua error in the collector, which
-- would take the whole telemetry write down with it). Same contract on the write side
-- (src/command/RealisticCropRotationControl.lua).
--
-- Where things live:
--   g_currentMission.realisticCropRotationManager   the manager (history, plans, areas) — a field on a
--                                                   shared engine global, so reachable directly
--   FS25_RealisticCropRotation.RealisticCropRotation .disease, .grid, .frame, .cropConfig
--   FS25_RealisticCropRotation.<Class>               PlannerModel, TreatmentLifecycle, Disease, the events
-- The bare class globals are nil from our environment (mod-environment isolation, see CropRotation.lua).
--
-- **The rules are the mod's, not a copy.** The score, the conflict check and the planned nitrogen live
-- on the mod's menu page (`RealisticCropRotation.frame`, built at mission load, there whether or not the
-- menu was ever opened). Those methods read only the crop config and the manager's service, so we call
-- them, as we call FS25_CropRotation's YieldCalculator: a copied score would drift with the first
-- release that retunes it, and the terminal would then disagree with the game about the same plan.
--
-- Everything read here is synced server -> client by the mod (RCRHistoryResponseEvent: history, plans,
-- cover plans, the last-known active crop, disease state, nematicide timers), so an MP client exports
-- the same as the host. The one density read is the treatment cover, which is why it is not read in the
-- collect but field by field from the tick (see stepCover).
--
-- Namespaced under VDT.* (see aspects/TurnOn.lua).

VDT = VDT or {}
VDT.RealisticCropRotation = {}

VDT.RealisticCropRotation.CHANNEL = "realisticCropRotation"
VDT.RealisticCropRotation.FILE_NAME = "realisticCropRotation.json"
-- Own version, independent of VDTelemetry.VERSION and of FS25_CropRotation's channel.
VDT.RealisticCropRotation.VERSION = 1
-- Disease attack levels and treatment cover drift with in-game time rather than with anything we can
-- poll cheaply, so the channel also rewrites on a timer. The mod's own menu refreshes its field card
-- every 5 s; twice that is plenty for a terminal. The treatment cover is re-read on the same cadence,
-- spread over frames (see stepCover).
VDT.RealisticCropRotation.INTERVAL_MS = 10000
-- How often the change signature is taken (a plan edit or a harvest shows within this, not a timer).
VDT.RealisticCropRotation.SIGNATURE_INTERVAL_MS = 1000
-- How many fields' treatment cover one frame reads. Each is four full-resolution passes over the field
-- in native code (protected and worked pixels, for each of the two products); a round over every field
-- that can use it in one collect is what made the cost grow with the farm, so a frame takes one field
-- and a round of N fields spreads over N frames.
VDT.RealisticCropRotation.COVER_FIELDS_PER_TICK = 1

-- Treatment cover state, on the table so the specs can reset it (see reset). `cover` holds the last read
-- per farmland: the treatment block, or false for "read, and nothing is on it". `coverWanted` is the
-- farmlands the last collect found a disease could matter on -- the work list for the next round -- and
-- `coverWantedSet` the same as a set. A farmland's read lives only while it is on that list: the collect
-- drops the rest, so a field that leaves and later rejoins is exported without cover until it is read
-- again, never with a reading from before.
VDT.RealisticCropRotation.cover = {}
VDT.RealisticCropRotation.coverWanted = {}
VDT.RealisticCropRotation.coverWantedSet = {}

-- The mod's own constants, used only where it has no getter for them.
local MAX_SLOTS = 4 -- RealisticCropRotationRepository.MAX_HISTORY and the plan width
local FALLOW = "__FALLOW" -- RealisticCropRotation.SPECIAL_CROP_FALLOW
-- RealisticCropRotationDisease.RISK_BAND_*_THRESHOLD, read from the class when it is there.
local RISK_LOW, RISK_MODERATE, RISK_HIGH = 0.05, 0.25, 0.50

local function env()
  return type(FS25_RealisticCropRotation) == "table" and FS25_RealisticCropRotation or nil
end

---The mod's runtime table (`RealisticCropRotation`), or nil when the mod isn't installed.
---@return table|nil
function VDT.RealisticCropRotation.mod()
  local e = env()
  local rcr = e ~= nil and e.RealisticCropRotation or nil
  return type(rcr) == "table" and rcr or nil
end

---The mod's manager, or nil. Public because the write side resolves it the same way.
---@return table|nil
function VDT.RealisticCropRotation.manager()
  if env() == nil then
    return nil
  end
  local mission = g_currentMission
  local manager = mission ~= nil and mission.realisticCropRotationManager or nil
  return type(manager) == "table" and manager or nil
end
local manager = VDT.RealisticCropRotation.manager

function VDT.RealisticCropRotation.isAvailable()
  return manager() ~= nil
end

-- pcall a method; the result only when the call succeeded.
local function call(obj, name, ...)
  if obj == nil or type(obj[name]) ~= "function" then
    return nil
  end
  local ok, a, b, c = pcall(obj[name], obj, ...)
  if ok then
    return a, b, c
  end
  return nil
end

local function isFallow(name)
  return name ~= nil and string.upper(tostring(name)) == FALLOW
end

local function upper(name)
  if name == nil or name == "" then
    return nil
  end
  return string.upper(tostring(name))
end

-- A crop as the app needs it: the mod's key, the game's title for it, and the mod's rotation family
-- (CEREAL, LEGUME, ..., COVER, FALLOW; UNKNOWN when the mod doesn't rate it). The frame resolves both;
-- without it we still have the key, which is better than dropping the crop.
local function cropRef(frame, name)
  local key = upper(name)
  if key == nil then
    return nil
  end
  local title = call(frame, "getCropDisplayName", key)
  local family = call(frame, "getCropFamily", key)
  return {
    name = key,
    title = type(title) == "string" and title ~= "" and title or key,
    family = type(family) == "string" and family or (isFallow(key) and "FALLOW" or "UNKNOWN"),
  }
end

-- A 4-slot plan copied to plain strings, "" for an empty slot (the mod's own representation).
local function planOf(plan)
  local out = {}
  for i = 1, MAX_SLOTS do
    local value = type(plan) == "table" and plan[i] or nil
    out[i] = value ~= nil and tostring(value) or ""
  end
  return out
end

local function hasAny(plan)
  for i = 1, MAX_SLOTS do
    if plan[i] ~= "" then
      return true
    end
  end
  return false
end

-- Why the planner found no step for a crop the plan does hold: the planner walks only an unbroken run of
-- filled slots from year 1, at least two long, and gives up on the whole plan when a filled slot follows
-- an empty one (PlannerModel.getCycleInfo). The same two outcomes the history path reports, by the
-- planner's own names: INCOMPLETE_GAP, INCOMPLETE_SHORT. Nil when the cycle is sound.
local function incompleteCycle(plan)
  local length, seenEmpty = 0, false
  for i = 1, MAX_SLOTS do
    if plan[i] == "" then
      seenEmpty = true
    elseif seenEmpty then
      return "INCOMPLETE_GAP"
    else
      length = length + 1
    end
  end
  return length < 2 and "INCOMPLETE_SHORT" or nil
end

local function planHolds(plan, crop)
  local wanted = upper(crop)
  for i = 1, MAX_SLOTS do
    if upper(plan[i]) == wanted then
      return true
    end
  end
  return false
end

-- The slots as crop refs, an empty slot as `{ name = "" }` so positions survive the JSON array.
local function slotsOf(frame, plan)
  local slots = {}
  for i = 1, MAX_SLOTS do
    slots[i] = cropRef(frame, plan[i]) or { name = "" }
  end
  return slots
end

-- The score key the frame would show (rcr_plan_none / rcr_score_incomplete / rcr_score_<grade>) as a
-- token, so the app words it itself: NONE, INCOMPLETE, EXCELLENT, GOOD, FAIR, POOR or BAD.
local function scoreOf(frame, plan, coverPlan)
  local score = call(frame, "calcRotationScore", plan, coverPlan)
  local key = call(frame, "getScoreTextKey", type(score) == "number" and score or 0, plan)
  if type(key) ~= "string" then
    return nil, nil
  end
  local status
  if key == "rcr_plan_none" then
    status = "NONE"
  elseif key == "rcr_score_incomplete" then
    status = "INCOMPLETE"
  else
    status = string.upper((key:gsub("^rcr_score_", "")))
  end
  -- A score is only meaningful for a rated plan: the frame computes 0 for the others.
  local rated = status ~= "NONE" and status ~= "INCOMPLETE"
  return status, rated and type(score) == "number" and math.floor(score + 0.5) or nil
end

-- A conflict from the frame's evaluateRotationStep: FAMILY or DISEASE, what returns too soon (the mod's
-- localized family or disease name), the years still missing and the interval it wants.
local function conflictOf(conflict)
  if type(conflict) ~= "table" then
    return nil
  end
  return {
    kind = conflict.kind == "disease" and "DISEASE" or "FAMILY",
    label = tostring(conflict.label or ""),
    yearsRemaining = tonumber(conflict.yearsRemaining),
    minInterval = tonumber(conflict.minInterval),
  }
end

-- The next step of the plan, as the mod's advice card works it out (updateAdviceStatusCard): from the
-- standing main crop when there is one, otherwise from the newest history entry (a bare field or a
-- cover crop). `status` is the PlannerModel's NEXT_STEP_STATUS for the history path, or OK.
--
-- A standing main crop the plan has no slot for (or a field with no plan at all) has no next step; the
-- mod's card falls back to its general tip for the crop's family there. That is `CROP_NOT_IN_PLAN` (or
-- `NO_PLAN`), with `after` the standing crop, so the terminal can say the same instead of guessing. The
-- card shows the same tip when the crop IS in the plan but the plan is too short or has a gap for the
-- planner to walk, and "not in the plan" next to a slot holding that crop would be wrong, so that case
-- reports why the plan is incomplete instead.
local function nextStepOf(frame, plannerModel, plan, history, currentCrop, currentFamily)
  local isMainCrop = currentCrop ~= nil
    and currentFamily ~= "COVER"
    and currentFamily ~= "FALLOW"
    and currentFamily ~= "UNKNOWN"
  if isMainCrop then
    local candidate = call(frame, "getWorstPlannedNextStep", plan, currentCrop)
    if type(candidate) ~= "table" or candidate.nextCrop == nil then
      local after = cropRef(frame, currentCrop)
      if not hasAny(plan) then
        return { status = "NO_PLAN", after = after }
      end
      if not planHolds(plan, currentCrop) then
        return { status = "CROP_NOT_IN_PLAN", after = after }
      end
      local incomplete = incompleteCycle(plan)
      if incomplete == nil then
        -- A sound cycle holding the crop always has a next step, so the planner could not answer (the
        -- frame missing, or a call that threw): no advice rather than a wrong one.
        return nil
      end
      return { status = incomplete, after = after }
    end
    return {
      status = "OK",
      crop = cropRef(frame, candidate.nextCrop),
      year = tonumber(candidate.nextSlotIndex),
      conflict = not isFallow(candidate.nextCrop) and conflictOf(candidate.conflict) or nil,
    }
  end

  if plannerModel == nil or type(plannerModel.resolveNextStepFromHistory) ~= "function" then
    return nil
  end
  local ok, memo = pcall(plannerModel.resolveNextStepFromHistory, plan, history, MAX_SLOTS)
  if not ok or type(memo) ~= "table" or memo.status == nil then
    return nil
  end
  local step = { status = tostring(memo.status), fromHistory = true }
  if memo.previousCrop ~= nil then
    step.after = cropRef(frame, memo.previousCrop)
  end
  if memo.status == "OK" and memo.nextCrop ~= nil then
    step.crop = cropRef(frame, memo.nextCrop)
    step.year = tonumber(memo.nextSlotIndex)
    if not isFallow(memo.nextCrop) then
      step.conflict = conflictOf(call(frame, "evaluateRotationStep", memo.previousCrop, memo.nextCrop))
    end
  end
  return step
end

-- Visible outbreaks (the ones damaging the crop — before that the mod keeps an infection hidden, and so
-- do we), in the mod's overlay order. `severity` is the attack level in percent, as its advice prints it.
local function outbreaksOf(disease, diseaseClass, farmlandId)
  local state = call(disease, "getState", farmlandId)
  if type(state) ~= "table" then
    return nil
  end
  local order = {}
  if diseaseClass ~= nil and type(diseaseClass.getOrderedGroups) == "function" then
    local ok, groups = pcall(diseaseClass.getOrderedGroups)
    if ok and type(groups) == "table" then
      for _, entry in ipairs(groups) do
        order[#order + 1] = entry.group
      end
    end
  end
  if #order == 0 then
    for group in pairs(state) do
      order[#order + 1] = group
    end
    table.sort(order)
  end
  local out = {}
  for _, group in ipairs(order) do
    local s = state[group]
    if s ~= nil and call(disease, "isOutbreakVisible", group, s) == true then
      local name = call(disease, "getDisplayName", group)
      local treatment = call(disease, "getTreatment", group)
      out[#out + 1] = {
        group = tostring(group),
        title = type(name) == "string" and name or tostring(group),
        severity = math.floor((tonumber(s.severity) or 0) * 100 + 0.5),
        treatment = type(treatment) == "string" and treatment or "NONE",
      }
    end
  end
  return #out > 0 and out or nil
end

-- The worst disease pressure on the standing crop (the mod's Disease Risk map, per field): band 0..3
-- and, from LOW up, the pathogen behind it. getPressure covers only the groups the crop hosts.
local function riskOf(disease, farmlandId)
  local pressure = call(disease, "getPressure", farmlandId)
  if type(pressure) ~= "table" then
    return nil
  end
  local worstGroup, worst = nil, 0
  for group, load in pairs(pressure) do
    local value = tonumber(load) or 0
    if value > worst or (value == worst and worstGroup ~= nil and tostring(group) < worstGroup) then
      worstGroup, worst = tostring(group), value
    end
  end
  local band = worst >= RISK_HIGH and 3 or worst >= RISK_MODERATE and 2 or worst >= RISK_LOW and 1 or 0
  if band == 0 then
    return { band = 0 }
  end
  local name = call(disease, "getDisplayName", worstGroup)
  return { band = band, group = worstGroup, title = type(name) == "string" and name or worstGroup }
end

-- The share of the field's worked ground each product covers, in percent, and the nematicide periods
-- left. The cover is a density read over the field, so it is taken only where it can matter -- a
-- standing crop that hosts a disease, or an outbreak already there -- and one field per frame, from the
-- tick (see stepCover). Nil when neither product is on the field.
local function treatmentOf(mgr, rcr, lifecycle, farmlandId, needed)
  local grid = rcr.grid
  if not needed or grid == nil then
    return nil
  end
  local region = call(mgr, "getFieldRegion", farmlandId)
  if region == nil then
    return nil
  end
  local function percent(family)
    local cover = call(grid, "getProtectionCoverage", region, family)
    return type(cover) == "number" and math.floor(math.max(0, math.min(1, cover)) * 100 + 0.5) or 0
  end
  local fungicide, nematicide = percent("FUNGICIDE"), percent("NEMATICIDE")
  local periods = nil
  if lifecycle ~= nil and type(lifecycle.getNematicidePeriodsRemaining) == "function" then
    local ok, remaining = pcall(lifecycle.getNematicidePeriodsRemaining, farmlandId)
    periods = ok and tonumber(remaining) or nil
  end
  if fungicide == 0 and nematicide == 0 and periods == nil then
    return nil
  end
  return {
    fungicide = fungicide,
    nematicide = nematicide,
    nematicidePeriods = nematicide > 0 and periods or nil,
  }
end

-- What a legume on the field now will hand on, kg N/ha to the next crop and the one after (the mod's
-- residue pill). Nil when the crop returns nothing.
local function residueOf(service, cropName)
  if cropName == nil or isFallow(cropName) then
    return nil
  end
  local entry = call(service, "getResidueEntry", cropName)
  if type(entry) ~= "table" then
    return nil
  end
  local n1, n2 = tonumber(entry.n1) or 0, tonumber(entry.n2) or 0
  if n1 + n2 <= 0 then
    return nil
  end
  local nextKg = call(service, "getNitrogenKgPerHaFromStateChange", n1)
  local after = call(service, "getNitrogenKgPerHaFromStateChange", n2)
  return {
    next = math.floor((tonumber(nextKg) or 0) + 0.5),
    after = math.floor((tonumber(after) or 0) + 0.5),
  }
end

-- The crop catalogues the plan editor offers, exactly the frame's own selector lists (main crops with a
-- rotation family plus fallow; the configured cover crops), minus their leading "no crop" entry.
local function catalogueOf(frame, list)
  local out = {}
  for _, name in ipairs(type(list) == "table" and list or {}) do
    local ref = cropRef(frame, name)
    if ref ~= nil then
      out[#out + 1] = ref
    end
  end
  return out
end

---One field's rotation record, or nil when it cannot be read. A field whose treatment cover matters is
---added to `wanted`, and carries the cover from the last round that read it (none before the first).
local function fieldOf(mgr, rcr, e, row, wanted)
  local farmlandId = tonumber(row.farmlandId)
  if farmlandId == nil then
    return nil
  end
  local frame = rcr.frame
  local disease = rcr.disease

  local plan = planOf(call(mgr, "getRotationPlan", farmlandId))
  local coverPlan = planOf(call(mgr, "getRotationCoverPlan", farmlandId))

  local historyEntries = call(mgr, "getHistory", farmlandId)
  local history = {}
  for _, entry in ipairs(type(historyEntries) == "table" and historyEntries or {}) do
    local ref = cropRef(frame, type(entry) == "table" and entry.crop or entry)
    if ref ~= nil then
      history[#history + 1] = ref
    end
    if #history >= MAX_SLOTS then
      break
    end
  end

  -- The crop the mod is tracking on the field: its last-known active crop, reconciled server-side and
  -- synced. Not getDisplayCropInfo, which is a density read per field (the menu does it for one field).
  local repository = mgr.repository
  local active = call(repository, "getLastKnownActiveCrop", farmlandId)
  local crop = cropRef(frame, active)
  local fallowYear = crop == nil and call(mgr, "isCurrentGapFallow", farmlandId) == true

  local outbreaks = outbreaksOf(disease, e.RealisticCropRotationDisease, farmlandId)
  local hostsDisease = false
  if crop ~= nil then
    local groups = call(frame, "getCropDiseases", crop.name)
    hostsDisease = type(groups) == "table" and next(groups) ~= nil
  end

  local status, score = scoreOf(frame, plan, coverPlan)
  local planned = call(frame, "getPlanNitrogenResidueKgHa", plan, coverPlan)

  local treatment = nil
  if hostsDisease or outbreaks ~= nil then
    wanted[#wanted + 1] = farmlandId
    treatment = VDT.RealisticCropRotation.cover[farmlandId] or nil
  end

  local area = tonumber(row.areaHa) or call(mgr, "getRotationAreaHa", farmlandId)
  local field = {
    id = farmlandId,
    name = tostring(row.name or farmlandId),
    areaHa = area ~= nil and math.floor(area * 100 + 0.5) / 100 or nil,
    crop = crop,
    fallowYear = fallowYear or nil,
    history = #history > 0 and history or nil,
    plan = hasAny(plan) and slotsOf(frame, plan) or nil,
    coverPlan = hasAny(coverPlan) and slotsOf(frame, coverPlan) or nil,
    scoreStatus = status,
    score = score,
    plannedResidue = type(planned) == "number" and planned > 0 and math.floor(planned + 0.5) or nil,
    residue = crop ~= nil and residueOf(mgr.service, crop.name) or nil,
    nextStep = nextStepOf(
      frame,
      e.RealisticCropRotationPlannerModel,
      plan,
      historyEntries,
      crop ~= nil and crop.name or nil,
      crop ~= nil and crop.family or nil
    ),
    outbreaks = outbreaks,
    risk = crop ~= nil and riskOf(disease, farmlandId) or nil,
    treatment = treatment,
  }
  return field
end

---Build the realisticCropRotation model, or nil when the mod isn't loaded (skips the write).
---@return table|nil
function VDT.RealisticCropRotation.collect()
  local mgr = manager()
  local rcr = VDT.RealisticCropRotation.mod()
  local e = env()
  if mgr == nil or rcr == nil or e == nil then
    return nil
  end
  local diseaseClass = e.RealisticCropRotationDisease
  if type(diseaseClass) == "table" then
    RISK_LOW = tonumber(diseaseClass.RISK_BAND_LOW_THRESHOLD) or RISK_LOW
    RISK_MODERATE = tonumber(diseaseClass.RISK_BAND_MODERATE_THRESHOLD) or RISK_MODERATE
    RISK_HIGH = tonumber(diseaseClass.RISK_BAND_HIGH_THRESHOLD) or RISK_HIGH
  end

  -- The local farm's fields with a rotation area, in the mod's own order (by field number) — the same
  -- list its menu sidebar shows.
  local rows = call(mgr, "getOwnedFarmlands")
  local fields = {}
  local wanted = {}
  for _, row in ipairs(type(rows) == "table" and rows or {}) do
    local ok, field = pcall(fieldOf, mgr, rcr, e, row, wanted)
    if ok and field ~= nil then
      fields[#fields + 1] = field
    end
  end
  local wantedSet, kept = {}, {}
  for _, id in ipairs(wanted) do
    wantedSet[id] = true
    kept[id] = VDT.RealisticCropRotation.cover[id]
  end
  VDT.RealisticCropRotation.coverWanted = wanted
  VDT.RealisticCropRotation.coverWantedSet = wantedSet
  VDT.RealisticCropRotation.cover = kept

  local frame = rcr.frame
  local crops = catalogueOf(frame, frame ~= nil and frame.planCropList or nil)
  local coverCrops = catalogueOf(frame, frame ~= nil and frame.coverCropList or nil)

  return {
    version = tostring(VDT.RealisticCropRotation.VERSION),
    fields = #fields > 0 and fields or nil,
    crops = #crops > 0 and crops or nil,
    coverCrops = #coverCrops > 0 and coverCrops or nil,
  }
end

-- Arithmetic rolling hash over what an edit or a harvest changes: the plans, the history and the active
-- crop per farmland (FS25's Lua has no bitwise operators; see CropRotation.lua's signature). The disease
-- and the cover drift with time and are left to the interval.
local function signature(mgr)
  local h = 0
  local function mixNumber(v)
    h = (h * 1000003 + (tonumber(v) or 0)) % 2147483647
  end
  local function mixString(s)
    s = tostring(s or "")
    mixNumber(#s)
    for i = 1, #s do
      mixNumber(s:byte(i))
    end
  end
  local repository = mgr.repository
  if type(repository) ~= "table" then
    return 0
  end
  local ids = {}
  for _, store in ipairs({ repository.history, repository.plans, repository.coverPlans }) do
    for id in pairs(type(store) == "table" and store or {}) do
      ids[#ids + 1] = tonumber(id) or 0
    end
  end
  for id in pairs(type(repository.lastKnownActiveCrop) == "table" and repository.lastKnownActiveCrop or {}) do
    ids[#ids + 1] = tonumber(id) or 0
  end
  table.sort(ids)
  local last = nil
  for _, id in ipairs(ids) do
    if id ~= last then
      last = id
      mixNumber(id)
      for _, entry in ipairs((repository.history or {})[id] or {}) do
        mixString(type(entry) == "table" and entry.crop or entry)
      end
      -- Each plan on its own: a field can have a cover plan and no main plan, and a list of the two
      -- would end at the missing main plan before ipairs ever reached the cover plan.
      for _, store in ipairs({ repository.plans or {}, repository.coverPlans or {} }) do
        local plan = store[id]
        for i = 1, MAX_SLOTS do
          mixString(type(plan) == "table" and plan[i] or "")
        end
      end
      mixString((repository.lastKnownActiveCrop or {})[id])
    end
  end
  return h
end

local sinceSignature = 0

-- The round in progress: the farmlands it walks and how far it got, nil between rounds. sinceCoverRound
-- counts from the last round's start; it starts full, so the first round begins as soon as a collect
-- has said which fields to read. coverChanged is whether this round read anything new.
local coverQueue, coverIndex, coverChanged = nil, 0, false
local sinceCoverRound = math.huge

local function sameTreatment(a, b)
  if not a or not b then
    return not a == not b
  end
  return a.fungicide == b.fungicide and a.nematicide == b.nematicide and a.nematicidePeriods == b.nematicidePeriods
end

---Advance the treatment-cover round: COVER_FIELDS_PER_TICK fields this frame, a new round once per
---channel interval (the effective one, so the profile and the user's tuning apply to the reads as they
---do to the writes). A round that read anything new queues a write when it ends -- one write per round,
---not per field. A field that newly needs its cover (an outbreak since the last collect) joins the next
---round; until then the export carries no cover for it rather than a guess.
---@param mgr table the mod's manager
---@param dt number frame delta in ms
local function stepCover(mgr, dt)
  sinceCoverRound = sinceCoverRound + dt
  if coverQueue == nil then
    local interval = VDT.ExportChannels.effectiveInterval(VDT.RealisticCropRotation.CHANNEL)
      or VDT.RealisticCropRotation.INTERVAL_MS
    local wanted = VDT.RealisticCropRotation.coverWanted
    if sinceCoverRound < interval or #wanted == 0 then
      return
    end
    coverQueue, coverIndex, coverChanged = wanted, 0, false
    sinceCoverRound = 0
  end

  local rcr = VDT.RealisticCropRotation.mod()
  local e = env()
  local lifecycle = e ~= nil and e.RealisticCropRotationTreatmentLifecycle or nil
  for _ = 1, VDT.RealisticCropRotation.COVER_FIELDS_PER_TICK do
    coverIndex = coverIndex + 1
    local id = coverQueue[coverIndex]
    if id == nil then
      coverQueue = nil
      if coverChanged then
        VDT.ExportChannels.markDirty(VDT.RealisticCropRotation.CHANNEL)
      end
      return
    end
    -- A collect since the round began may have taken this field off the list; its read would then
    -- outlive the invalidation (see `cover`), so it is skipped rather than stored.
    if VDT.RealisticCropRotation.coverWantedSet[id] then
      local ok, treatment = pcall(treatmentOf, mgr, rcr or {}, lifecycle, id, true)
      local value = ok and treatment or false
      if not sameTreatment(value, VDT.RealisticCropRotation.cover[id]) then
        coverChanged = true
      end
      VDT.RealisticCropRotation.cover[id] = value
    end
  end
end

---Per-tick change poll, throttled to SIGNATURE_INTERVAL_MS. The first poll has a nil baseline, so it
---always queues the initial write.
function VDT.RealisticCropRotation.tick(debugger, dt)
  local mgr = manager()
  if mgr == nil then
    return
  end
  stepCover(mgr, type(dt) == "number" and dt or 0)
  sinceSignature = sinceSignature + (type(dt) == "number" and dt or 0)
  if
    VDT.RealisticCropRotation.signature ~= nil and sinceSignature < VDT.RealisticCropRotation.SIGNATURE_INTERVAL_MS
  then
    return
  end
  sinceSignature = 0
  local ok, sig = pcall(signature, mgr)
  if not ok then
    return
  end
  if sig ~= VDT.RealisticCropRotation.signature then
    if VDT.RealisticCropRotation.signature == nil and debugger ~= nil then
      debugger:info("RealisticCropRotation integration active")
    end
    VDT.RealisticCropRotation.signature = sig
    VDT.ExportChannels.markDirty(VDT.RealisticCropRotation.CHANNEL)
  end
end

-- Test seam: forget the change baseline.
function VDT.RealisticCropRotation.reset()
  VDT.RealisticCropRotation.signature = nil
  sinceSignature = 0
  VDT.RealisticCropRotation.cover = {}
  VDT.RealisticCropRotation.coverWanted = {}
  VDT.RealisticCropRotation.coverWantedSet = {}
  coverQueue, coverIndex, coverChanged = nil, 0, false
  sinceCoverRound = math.huge
end

VDT.ExportChannels.register({
  name = VDT.RealisticCropRotation.CHANNEL,
  fileName = VDT.RealisticCropRotation.FILE_NAME,
  isAvailable = VDT.RealisticCropRotation.isAvailable,
  collect = VDT.RealisticCropRotation.collect,
  intervalMs = VDT.RealisticCropRotation.INTERVAL_MS,
  tick = VDT.RealisticCropRotation.tick,
  -- The fields are the local farm's (getOwnedFarmlands asks g_localPlayer.farmId), and a farm switch
  -- changes none of the repository tables the signature reads.
  farmScoped = true,
})
