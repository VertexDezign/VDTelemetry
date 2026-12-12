-- Executes the FS25_RealisticCropRotation write-back commands (app -> mod): edit one year of a field's
-- rotation plan or cover-crop plan, or clear both. The inverse of the realisticCropRotation channel
-- (src/integrations/RealisticCropRotation.lua).
--
--   setRealisticRotationSlot   farmlandId, year (1-4), crop ("" clears the slot), cover (bool)
--   clearRealisticRotation     farmlandId
--
-- Each takes the exact path the mod's own menu takes (RealisticCropRotationFrame:handleCalendarPlanChange
-- / clearPlanForFarmland), so the mod stays the one that validates and syncs:
--   * an MP client sends the mod's RCRPlanUpdateEvent; the server checks the requester's farm owns the
--     farmland and the crop is valid, applies it, and broadcasts it back;
--   * the host (and singleplayer) calls the manager's setter, which validates the crop the same way, and
--     broadcasts the same event on a change.
-- Either way the mod's menu is told (frame:onPlanUpdateReceived), so an open planner page follows.
--
-- Ownership is checked here too, before anything is sent: the host path has no requester for the mod to
-- check, and the app only ever offers the local farm's fields, so anything else is a stale or forged
-- command. Fail soft like the read side: a missing piece of the mod logs and does nothing.
--
-- Namespaced under VDT.* (see aspects/TurnOn.lua).

VDT = VDT or {}
VDT.RealisticCropRotationControl = {}

local manager = VDT.RealisticCropRotation.manager
local ownFarmId = VDT.Farm.ownFarmId

local MAX_YEAR = 4

local function env()
  return type(FS25_RealisticCropRotation) == "table" and FS25_RealisticCropRotation or nil
end

-- The manager, once the farmland is confirmed as the local farm's; nil (with the reason logged) otherwise.
local function resolve(farmlandId, debugger, label)
  local mgr = manager()
  if mgr == nil then
    debugger:warn("%s: RealisticCropRotation not available", label)
    return nil
  end
  if farmlandId == nil or farmlandId <= 0 then
    debugger:warn("%s: no farmland id", label)
    return nil
  end
  local farmId = ownFarmId()
  if farmId == nil then
    debugger:warn("%s: no local farm resolved, refusing to edit farmland %s", label, tostring(farmlandId))
    return nil
  end
  local owner = nil
  if g_farmlandManager ~= nil and type(g_farmlandManager.getFarmlandOwner) == "function" then
    owner = g_farmlandManager:getFarmlandOwner(farmlandId)
  end
  if owner ~= farmId then
    debugger:warn(
      "%s: farmland %s belongs to farm %s, not the local farm %s -- ignoring",
      label,
      tostring(farmlandId),
      tostring(owner),
      tostring(farmId)
    )
    return nil
  end
  return mgr
end

-- Tell the mod's menu page, as its own event does on receipt; an open planner then redraws.
local function notifyFrame(farmlandId)
  local e = env()
  local rcr = e ~= nil and e.RealisticCropRotation or nil
  local frame = type(rcr) == "table" and rcr.frame or nil
  if frame ~= nil and type(frame.onPlanUpdateReceived) == "function" then
    pcall(frame.onPlanUpdateReceived, frame, farmlandId)
  end
end

-- The event class and how to send it: to the server from a client, to everyone from the host.
local function eventClass(debugger, label)
  local e = env()
  local cls = e ~= nil and e.RCRPlanUpdateEvent or nil
  if type(cls) ~= "table" or type(cls.new) ~= "function" then
    debugger:warn("%s: RCRPlanUpdateEvent not found", label)
    return nil
  end
  return cls
end

local function isServer()
  return g_currentMission ~= nil and type(g_currentMission.getIsServer) == "function" and g_currentMission:getIsServer()
end

local function sendToServer(event, debugger, label)
  local connection = g_client ~= nil
      and type(g_client.getServerConnection) == "function"
      and g_client:getServerConnection()
    or nil
  if connection == nil then
    debugger:warn("%s: no server connection", label)
    return
  end
  connection:sendEvent(event)
end

local function broadcast(event)
  if g_server ~= nil and type(g_server.broadcastEvent) == "function" then
    g_server:broadcastEvent(event, false)
  end
end

---Set one year of a field's plan. `crop` is the mod's crop key (as the channel exports it), "" clears.
function VDT.RealisticCropRotationControl.setSlot(params, debugger)
  local label = "setRealisticRotationSlot"
  local farmlandId, year = params.farmlandId, params.year
  local mgr = resolve(farmlandId, debugger, label)
  if mgr == nil then
    return
  end
  if year == nil or year < 1 or year > MAX_YEAR then
    debugger:warn("%s: year %s out of range", label, tostring(year))
    return
  end
  local cropName = string.upper(tostring(params.crop or ""))
  local cover = params.cover == true
  local cls = eventClass(debugger, label)
  if cls == nil then
    return
  end

  if not isServer() then
    sendToServer(cls.new(farmlandId, year, cropName, cover), debugger, label)
    debugger:debug("%s %s[%s] = %s (cover %s), sent", label, farmlandId, year, cropName, tostring(cover))
    return
  end

  local setter = cover and "setRotationCoverPlanYear" or "setRotationPlanYear"
  if type(mgr[setter]) ~= "function" then
    debugger:warn("%s: manager has no %s", label, setter)
    return
  end
  local ok, changed, valid = pcall(mgr[setter], mgr, farmlandId, year, cropName)
  if not ok then
    debugger:warn("%s: %s failed: %s", label, setter, tostring(changed))
    return
  end
  if valid == false then
    debugger:warn("%s: the mod refused %s for farmland %s", label, cropName, tostring(farmlandId))
    return
  end
  if changed then
    broadcast(cls.new(farmlandId, year, cropName, cover))
    notifyFrame(farmlandId)
  end
  debugger:debug("%s %s[%s] = %s (cover %s)", label, farmlandId, year, cropName, tostring(cover))
end

---Clear a field's plan and cover plan.
function VDT.RealisticCropRotationControl.clear(params, debugger)
  local label = "clearRealisticRotation"
  local farmlandId = params.farmlandId
  local mgr = resolve(farmlandId, debugger, label)
  if mgr == nil then
    return
  end
  local cls = eventClass(debugger, label)
  if cls == nil or type(cls.newClear) ~= "function" then
    return
  end

  if not isServer() then
    sendToServer(cls.newClear(farmlandId), debugger, label)
    return
  end
  if type(mgr.clearRotationPlan) ~= "function" then
    debugger:warn("%s: manager has no clearRotationPlan", label)
    return
  end
  local ok, changed = pcall(mgr.clearRotationPlan, mgr, farmlandId)
  if ok and changed then
    broadcast(cls.newClear(farmlandId))
    notifyFrame(farmlandId)
  end
end

VDT.CommandRegistry.register("setRealisticRotationSlot", {
  requiresVehicle = false,
  parse = function(xml, key)
    return {
      farmlandId = xml:getInt(key .. "#farmlandId"),
      year = xml:getInt(key .. "#year"),
      crop = xml:getString(key .. "#crop") or "",
      cover = xml:getBool(key .. "#cover") == true,
    }
  end,
  execute = function(_, params, debugger)
    VDT.RealisticCropRotationControl.setSlot(params, debugger)
  end,
})

VDT.CommandRegistry.register("clearRealisticRotation", {
  requiresVehicle = false,
  parse = function(xml, key)
    return { farmlandId = xml:getInt(key .. "#farmlandId") }
  end,
  execute = function(_, params, debugger)
    VDT.RealisticCropRotationControl.clear(params, debugger)
  end,
})
