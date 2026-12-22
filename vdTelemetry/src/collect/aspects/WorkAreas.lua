-- Aspect collector: the tool's work areas — the rectangles it actually processes ground with.
-- Applies to any object (vehicle or implement). Namespaced under VDT.* (see TurnOn.lua).
--
-- This is the generic answer to "what is working right now", for the machines that have no sections
-- at all (a tedder, a plough, a mower). Two engine predicates carry it, and both are the game's own:
--
--   * getIsWorkAreaActive     -- ground contact, driving direction and lowered state, plus the
--                                VariableWorkWidth override of it that switches an area off with its
--                                section. So `active` already accounts for the shutoff bar.
--   * getIsWorkAreaProcessing -- true within 200 ms of the area last having processed ground.
--                                "Active" is a capability, this is the evidence.
--
-- `shape` is the area's footprint in the shared normalized [0,1] map frame (MapExporter's, the same
-- one map.json / mapVehicles.json / the course use), so the app can draw the swath under the vehicle
-- marker without knowing anything about world coordinates. The engine describes an area by three
-- corners of a parallelogram — start, width, height — and so do we; the fourth corner is
-- width + height - start, which the consumer can derive.
--
-- `unavailable` says why an area that is off could not work even if the tool were lowered and switched
-- on right now (issue #202): folded away, meant for another material, or nothing left to spread. The
-- predicates above answer false for all of those and for a merely raised tool alike, and only the
-- raised one is worth showing where it would work.
--
-- Every engine call here is pcall'd: the nodes belong to an i3d that a mod may have built oddly, and
-- the cost of being wrong has to be a missing overlay rather than a broken telemetry write.

VDT = VDT or {}
VDT.WorkAreas = {}

-- Helper volumes, not work: the engine skips the whole processing setup for them
-- (loadWorkAreaFromXML skips everything behind the AUXILIARY check), so they have no functionName and
-- never touch ground.
VDT.WorkAreas.SKIPPED_TYPE = "AUXILIARY"

---Wire token for a work-area type index ("SPRAYER", "CULTIVATOR", "COMBINE", ...). The manager holds
---the names uppercased already (WorkAreaTypeManager:addWorkAreaType), so they pass through as-is;
---nil when the enum can't be reached or the index is unknown.
---@param areaType number|nil
---@return string|nil
function VDT.WorkAreas.typeToken(areaType)
  if areaType == nil or g_workAreaTypeManager == nil then
    return nil
  end
  local ok, name = pcall(g_workAreaTypeManager.getWorkAreaTypeNameByIndex, g_workAreaTypeManager, areaType)
  if not ok or type(name) ~= "string" or name == "" then
    return nil
  end
  return name
end

---The object's own lateral axis in world XZ — its local +X, which is what "across the tool" means for
---every measurement below. Taken from the first component, the frame the engine itself measures a work
---area's width in (WorkArea:updateWorkAreaWidth). nil when it can't be read.
---@param object table
---@return number|nil x, number|nil z unit vector
local function lateralAxis(object)
  local node = object.components ~= nil and object.components[1] ~= nil and object.components[1].node or object.rootNode
  if node == nil then
    return nil, nil
  end
  local ok, x, _, z = pcall(localDirectionToWorld, node, 1, 0, 0)
  if not ok or type(x) ~= "number" or type(z) ~= "number" then
    return nil, nil
  end
  local length = math.sqrt(x * x + z * z)
  if length < 0.0001 then
    return nil, nil
  end
  return x / length, z / length
end

---World position of a work-area node, or nil when it can't be read.
---@param node any
---@return number|nil x, number|nil z
local function worldPos(node)
  if node == nil then
    return nil, nil
  end
  local ok, x, _, z = pcall(getWorldTranslation, node)
  if not ok or type(x) ~= "number" or type(z) ~= "number" then
    return nil, nil
  end
  return x, z
end

---Whether a fold position in [low, high] satisfies the area's own fold limits -- the test
---Foldable:getIsWorkAreaActive makes for a single position.
---@param area table
---@param low number
---@param high number
---@return boolean
local function foldLimitsAllow(area, low, high)
  local min, max = area.foldMinLimit, area.foldMaxLimit
  if min == nil or max == nil then
    return true
  end
  if area.foldLimitedOuterRange then
    return low <= min or high > max
  end
  return low <= max and high >= min
end

---Whether the area is folded away.
---
---An unfolded tool is judged over its whole working range rather than at its current position: with a
---fold-middle configured, raising it on the headland IS a fold movement, and an area whose limits only
---admit the lowered end would otherwise vanish on every turn.
---
---Most tools put no limits on their areas at all, so a tool that is not unfolded hides those -- but an
---area that does declare limits, and is inside them, is meant to work in that position (a boom's
---half-folded width).
---@param object table
---@param area table
---@return boolean
local function isFoldedAway(object, area)
  local spec = object.spec_foldable
  if spec == nil or spec.foldAnimTime == nil then
    return false
  end
  local now = spec.foldAnimTime
  if not spec.hasFoldingParts then
    return not foldLimitsAllow(area, now, now)
  end

  if object:getIsUnfolded() then
    local workingEnd = spec.turnOnFoldDirection == 1 and 1 or 0
    local raised = spec.foldMiddleAnimTime or workingEnd
    return not foldLimitsAllow(area, math.min(workingEnd, raised), math.max(workingEnd, raised))
  end

  local hasLimits = area.foldLimitedOuterRange == true or (area.foldMinLimit or 0) > 0 or (area.foldMaxLimit or 1) < 1
  return not (hasLimits and foldLimitsAllow(area, now, now))
end

---Whether the sprayer has nothing to put down, by the test Sprayer:getCanBeTurnedOn makes: its own tank
---is empty and so is everything feeding it. A dribble bar has no tank and lives off the second half.
---@param object table
---@param spec table spec_sprayer
---@return boolean
local function isOutOfMaterial(object, spec)
  -- A hired worker may be topped up by the game, tank or no tank.
  if not spec.needsToBeFilledToTurnOn or object:getIsAIActive() then
    return false
  end
  if (object:getFillUnitFillLevel(object:getSprayerFillUnitIndex()) or 0) > 0 then
    return false
  end
  for _, fillType in ipairs(spec.supportedSprayTypes or {}) do
    for _, source in ipairs((spec.fillTypeSources or {})[fillType] or {}) do
      local vehicle, unit = source.vehicle, source.fillUnitIndex
      if vehicle:getFillUnitFillType(unit) == fillType and (vehicle:getFillUnitFillLevel(unit) or 0) > 0 then
        return false
      end
    end
  end
  return true
end

---Why an area that is off could not work even if the tool were lowered and switched on, or nil when it
---could.
---@param object table
---@param area table
---@param token string|nil the area's type token
---@return string|nil "FOLDED" | "EMPTY" | "FILL_TYPE"
local function unavailableReason(object, area, token)
  if isFoldedAway(object, area) then
    return "FOLDED"
  end
  local sprayer = object.spec_sprayer
  if sprayer == nil then
    return nil
  end
  -- Only the spreading areas: a fertilizing seeder still sows on an empty fertilizer tank.
  if token == "SPRAYER" and isOutOfMaterial(object, sprayer) then
    return "EMPTY"
  end
  -- A spreader has one area per material, because lime does not fly as far as fertilizer. `sprayType` is
  -- an index into the vehicle's own spray types, see the first trap in Spraying.lua.
  local sprayType = area.sprayType ~= nil and (sprayer.sprayTypes or {})[area.sprayType] or nil
  if sprayType ~= nil and not object:getIsSprayTypeActive(sprayType) then
    return "FILL_TYPE"
  end
  return nil
end

---Build one work area's model, or nil when it is a helper volume or its nodes can't be read.
---@param object table
---@param area table an entry of spec_workArea.workAreas
---@param frame table the object's shared frame: `sizeX`/`sizeZ` world size for normalization (nil
---             skips the footprint) and `axisX`/`axisZ` the lateral axis widths are measured across
---@return WorkAreaModel|nil
local function collectArea(object, area, frame)
  local token = VDT.WorkAreas.typeToken(area.type)
  if token == VDT.WorkAreas.SKIPPED_TYPE then
    return nil
  end

  ---@type WorkAreaModel
  local model = { index = area.index }
  if token ~= nil then
    model.type = token
  end

  -- Both predicates are the object's own registered functions, present whenever spec_workArea is.
  local okActive, isActive = pcall(object.getIsWorkAreaActive, object, area)
  model.active = okActive and isActive == true
  local okProcessing, isProcessing = pcall(object.getIsWorkAreaProcessing, object, area)
  model.processing = okProcessing and isProcessing == true
  -- An area the engine lets work is available, whatever the fold state suggests.
  if not model.active and not model.processing then
    local okReason, reason = pcall(unavailableReason, object, area, token)
    model.unavailable = okReason and reason or nil
  end

  local startX, startZ = worldPos(area.start)
  local widthX, widthZ = worldPos(area.width)
  local heightX, heightZ = worldPos(area.height)
  if startX == nil or widthX == nil or heightX == nil then
    return model
  end

  -- How far the area reaches across the tool -- the number a terminal calls working width, and the
  -- one the game's own HUD prints (VariableWorkWidthHUDExtension:draw -> getWorkAreaWidth). Measured
  -- here rather than read from workArea.workWidth because the engine only recomputes that when a
  -- section node moves (WorkArea:updateWorkAreaWidth), so folding or a moving part leaves it stale.
  --
  -- NOT the start->width edge, which is what this used to measure. The two agree for a rectangle and
  -- part company for a rhombus: a spreader anchors `start` on the centre line and puts `width` and
  -- `height` at the two ends of the fan, so that edge is half the swath (issue #62).
  local axisX, axisZ = frame.axisX, frame.axisZ
  if axisX ~= nil then
    -- All four corners: the derived one can be the outermost, even though the engine's own version of
    -- this only looks at the three it was given.
    local lo, hi = 0, 0
    for _, corner in ipairs({
      { widthX, widthZ },
      { heightX, heightZ },
      { widthX + heightX - startX, widthZ + heightZ - startZ },
    }) do
      local offset = (corner[1] - startX) * axisX + (corner[2] - startZ) * axisZ
      lo, hi = math.min(lo, offset), math.max(hi, offset)
    end
    model.width = tonumber(ValueMapper.mapFloat(hi - lo))
  else
    -- No frame to measure across: the edge length is the honest fallback, and it is the right answer
    -- for every rectangular area anyway.
    local dx, dz = widthX - startX, widthZ - startZ
    model.width = tonumber(ValueMapper.mapFloat(math.sqrt(dx * dx + dz * dz)))
  end
  model.unit = "m"

  local sizeX, sizeZ = frame.sizeX, frame.sizeZ
  if sizeX ~= nil then
    model.shape = {
      VDT.MapExporter.normalizeCoord(startX, sizeX),
      VDT.MapExporter.normalizeCoord(startZ, sizeZ),
      VDT.MapExporter.normalizeCoord(widthX, sizeX),
      VDT.MapExporter.normalizeCoord(widthZ, sizeZ),
      VDT.MapExporter.normalizeCoord(heightX, sizeX),
      VDT.MapExporter.normalizeCoord(heightZ, sizeZ),
    }
  end

  return model
end

---@param object table a vehicle or implement
---@return WorkAreaModel[]|nil nil when the object works no ground
function VDT.WorkAreas.collect(object)
  local spec = object.spec_workArea
  if spec == nil or spec.workAreas == nil then
    return nil
  end

  -- Both resolved once per object rather than per area, and neither is fatal when it can't be: no
  -- world size (no HUD map, no terrain yet) costs the footprint, no axis costs the exact width, and
  -- the areas still report what they are doing either way.
  local frame = {}
  if VDT.MapExporter ~= nil and g_currentMission ~= nil then
    frame.sizeX, frame.sizeZ = VDT.MapExporter.resolveWorldSize()
  end
  frame.axisX, frame.axisZ = lateralAxis(object)

  local areas = {}
  for _, area in ipairs(spec.workAreas) do
    areas[#areas + 1] = collectArea(object, area, frame)
  end

  -- Never an empty Lua table: the encoder would write `{}` where the consumer expects `[]`.
  if #areas == 0 then
    return nil
  end
  return areas
end
