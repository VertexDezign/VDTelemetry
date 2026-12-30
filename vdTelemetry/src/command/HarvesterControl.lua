-- Executes the harvester-settings commands from the app -> mod back-channel: the write side of
-- `harvest.realisticHarvesting.calibration` (src/integrations/RealisticHarvesting.lua, issue #219).
--
-- What FS25_RealisticHarvesting's settings window (Shift+K) does, through the very methods its buttons
-- and sliders call. They own the multiplayer side -- on a client each sends the mod's own event and the
-- server applies it and tells everyone -- and they mark the machine as set by hand, which is what keeps
-- an AI helper from tuning over the driver's settings.
--
-- The electronics tiers are asked again here, as the window asks them: saving a profile needs tier 2, and
-- auto-tune, the strategy, auto-trim and anti-slug tier 4. The mod's save method does not check; its button
-- does.
--
-- Every command but the crop step is absolute, so a resent one settles. The crop is a step because the
-- mod's window has only arrows for it: the list it steps through depends on the map and the header.
--
-- Profiles are the player's own file, not the machine's or the server's, so saving and deleting one
-- stays on this computer. The factory's are built by the mod: they are loaded, and nothing else.
--
-- Namespaced under VDT.* (see aspects/TurnOn.lua).

VDT = VDT or {}
VDT.HarvesterControl = {}

local TARGET_LOAD = "targetEngineLoad"
local TARGET_LOAD_MIN = 70

---The harvester a command names and its settings memory; nil, with the reason logged, on anything else.
---@param vehicle Vehicle the controlled vehicle
---@param target string vehicle|front|back|selected
---@param label string the command, for the log
---@param debugger GrisuDebug
---@return table|nil memory
---@return table|nil spec the mod's spec on it
---@return table|nil object
local function resolve(vehicle, target, label, debugger)
  local object = VDT.TargetResolver.resolve(vehicle, target, debugger)
  local memory, spec = VDT.RealisticHarvesting.memoryOf(object)
  if memory == nil then
    debugger:debug("%s: %s is not a harvester Realistic Harvesting manages, ignoring", label, tostring(target))
  end
  return memory, spec, object
end

---The profile with this id among these.
---@param profiles table[]
---@param id string|nil
---@return table|nil
local function profileOf(profiles, id)
  for _, profile in ipairs(profiles) do
    if tostring(profile.id) == id then
      return profile
    end
  end
  return nil
end

---Set one part, on the mod's 0..100 scale (the target engine load: 70..100).
---@param vehicle Vehicle
---@param target string
---@param parameter string|nil
---@param value number|nil
---@param debugger GrisuDebug
function VDT.HarvesterControl.setParameter(vehicle, target, parameter, value, debugger)
  local memory, spec = resolve(vehicle, target, "setHarvesterParameter", debugger)
  if memory == nil then
    return
  end
  -- Only what the window has a slider for: the mod would take any field of its settings table.
  local known = parameter == TARGET_LOAD
  for _, id in ipairs(VDT.RealisticHarvesting.parametersOf(spec.machineType or "grain")) do
    known = known or id == parameter
  end
  if not known or value == nil then
    debugger:warn("setHarvesterParameter: no parameter '%s' on this machine, or no value", tostring(parameter))
    return
  end
  local lowest = parameter == TARGET_LOAD and TARGET_LOAD_MIN or 0
  memory:updateSetting(parameter, math.max(lowest, math.min(100, value)))
  debugger:debug("setHarvesterParameter(%s, %s, %s)", target, parameter, tostring(value))
end

---@param vehicle Vehicle
---@param target string
---@param action string|nil auto | reset | nextCrop | previousCrop
---@param debugger GrisuDebug
function VDT.HarvesterControl.tune(vehicle, target, action, debugger)
  local memory, spec, object = resolve(vehicle, target, "tuneHarvester", debugger)
  if memory == nil then
    return
  end
  if action == "auto" then
    if (spec.packageLevel or 1) < VDT.RealisticHarvesting.TIER_AUTO then
      debugger:debug("tuneHarvester: auto-tune needs electronics tier 4, ignoring")
      return
    end
    memory:requestAutoSettings()
  elseif action == "reset" then
    memory:requestResetSettings()
  elseif action == "nextCrop" or action == "previousCrop" then
    local window = VDT.RealisticHarvesting.window()
    if window == nil or type(window.cycleCrop) ~= "function" then
      debugger:warn("tuneHarvester: Realistic Harvesting has no crop step any more, ignoring")
      return
    end
    -- On a stand-in, as the integration does: the window has a machine only while it is open.
    window.cycleCrop({ activeVehicle = object }, action == "nextCrop" and 1 or -1)
  else
    debugger:warn("tuneHarvester: unknown action '%s'", tostring(action))
    return
  end
  debugger:debug("tuneHarvester(%s, %s)", target, action)
end

---Say what the machine tunes itself for.
---@param vehicle Vehicle
---@param target string
---@param strategy string|nil balanced | quality | throughput
---@param debugger GrisuDebug
function VDT.HarvesterControl.setStrategy(vehicle, target, strategy, debugger)
  local memory = resolve(vehicle, target, "setHarvesterStrategy", debugger)
  if memory == nil then
    return
  end
  for i, name in ipairs(VDT.RealisticHarvesting.STRATEGIES) do
    if strategy ~= nil and name == string.upper(strategy) then
      -- Asks the tier itself, as the assists below do.
      memory:requestSetHarvestStrategy(i)
      debugger:debug("setHarvesterStrategy(%s, %s)", target, strategy)
      return
    end
  end
  debugger:warn("setHarvesterStrategy: unknown strategy '%s'", tostring(strategy))
end

---Switch one of the two things the machine does by itself.
---@param vehicle Vehicle
---@param target string
---@param assist string|nil autoTrim | antiSlug
---@param on boolean
---@param debugger GrisuDebug
function VDT.HarvesterControl.setAssist(vehicle, target, assist, on, debugger)
  local memory = resolve(vehicle, target, "setHarvesterAssist", debugger)
  if memory == nil then
    return
  end
  if assist == "autoTrim" then
    memory:requestSetPlayerAutoTrim(on)
  elseif assist == "antiSlug" then
    memory:requestSetAntiSlug(on)
  else
    debugger:warn("setHarvesterAssist: unknown assist '%s'", tostring(assist))
    return
  end
  debugger:debug("setHarvesterAssist(%s, %s, %s)", target, assist, tostring(on))
end

---Run the feeder backwards to clear it, or stop that. The mod stops by itself once it is clear, the machine
---moves or the driver leaves.
---@param vehicle Vehicle
---@param target string
---@param on boolean
---@param debugger GrisuDebug
function VDT.HarvesterControl.setReversing(vehicle, target, on, debugger)
  local memory, _, object = resolve(vehicle, target, "setHarvesterReversing", debugger)
  if memory == nil then
    return
  end
  local events = VDT.RealisticHarvesting.env().RH_ClogActionEvent
  if events == nil then
    debugger:warn("setHarvesterReversing: Realistic Harvesting has no such event any more, ignoring")
    return
  end
  -- The mod's event does not ask; its button does.
  if on and not VDT.RealisticHarvesting.canReverse(object) then
    debugger:debug("setHarvesterReversing: feeder clean, blocked for good or machine moving, ignoring")
    return
  end
  local event = events.new(object, events.ACTION_SET_REVERSING, on)
  if g_server ~= nil then
    event:run(nil)
  elseif g_client ~= nil then
    g_client:getServerConnection():sendEvent(event)
  end
  debugger:debug("setHarvesterReversing(%s, %s)", target, tostring(on))
end

---Set the machine as a saved profile has it, its crop included.
---@param vehicle Vehicle
---@param target string
---@param id string|nil
---@param debugger GrisuDebug
function VDT.HarvesterControl.loadProfile(vehicle, target, id, debugger)
  local memory, spec, object = resolve(vehicle, target, "loadHarvesterProfile", debugger)
  if memory == nil then
    return
  end
  local profile = profileOf(VDT.RealisticHarvesting.profilesFor(object, spec), id)
  if profile == nil then
    debugger:debug("loadHarvesterProfile: no profile '%s', ignoring", tostring(id))
    return
  end
  memory:applySettingsProfile(profile.settings, profile.cropName)
  debugger:debug("loadHarvesterProfile(%s, %s)", target, tostring(profile.name))
end

---Save the machine's settings for its crop. A profile of the same name and crop is overwritten.
---@param vehicle Vehicle
---@param target string
---@param name string|nil
---@param debugger GrisuDebug
function VDT.HarvesterControl.saveProfile(vehicle, target, name, debugger)
  local memory, spec = resolve(vehicle, target, "saveHarvesterProfile", debugger)
  if memory == nil then
    return
  end
  local allowed = VDT.RealisticHarvesting.hasSensors(spec, VDT.RealisticHarvesting.TIER_SENSORS)
  if not allowed or memory.currentCrop == nil or name == nil or name == "" then
    debugger:debug("saveHarvesterProfile: not with this electronics package, no crop or no name, ignoring")
    return
  end
  memory:saveCurrentProfileNamed(name, memory.currentCrop)
  debugger:debug("saveHarvesterProfile(%s, %s)", target, name)
end

---@param id string|nil
---@param debugger GrisuDebug
function VDT.HarvesterControl.deleteProfile(id, debugger)
  local manager = VDT.RealisticHarvesting.profileManager()
  if manager == nil or profileOf(manager:getNamedProfiles(), id) == nil then
    debugger:debug("deleteHarvesterProfile: no profile '%s', ignoring", tostring(id))
    return
  end
  manager:deleteNamedProfile(id)
  debugger:debug("deleteHarvesterProfile(%s)", id)
end

VDT.CommandRegistry.register("setHarvesterParameter", {
  parse = function(xml, key)
    return {
      target = xml:getString(key .. "#target"),
      parameter = xml:getString(key .. "#parameter"),
      value = xml:getInt(key .. "#value"),
    }
  end,
  execute = function(vehicle, params, debugger)
    VDT.HarvesterControl.setParameter(vehicle, params.target, params.parameter, params.value, debugger)
  end,
})

VDT.CommandRegistry.register("tuneHarvester", {
  parse = function(xml, key)
    return { target = xml:getString(key .. "#target"), action = xml:getString(key .. "#action") }
  end,
  execute = function(vehicle, params, debugger)
    VDT.HarvesterControl.tune(vehicle, params.target, params.action, debugger)
  end,
})

VDT.CommandRegistry.register("setHarvesterStrategy", {
  parse = function(xml, key)
    return { target = xml:getString(key .. "#target"), strategy = xml:getString(key .. "#strategy") }
  end,
  execute = function(vehicle, params, debugger)
    VDT.HarvesterControl.setStrategy(vehicle, params.target, params.strategy, debugger)
  end,
})

VDT.CommandRegistry.register("setHarvesterAssist", {
  parse = function(xml, key)
    return {
      target = xml:getString(key .. "#target"),
      assist = xml:getString(key .. "#assist"),
      on = xml:getBool(key .. "#on", false),
    }
  end,
  execute = function(vehicle, params, debugger)
    VDT.HarvesterControl.setAssist(vehicle, params.target, params.assist, params.on, debugger)
  end,
})

VDT.CommandRegistry.register("setHarvesterReversing", {
  parse = function(xml, key)
    return { target = xml:getString(key .. "#target"), on = xml:getBool(key .. "#on", false) }
  end,
  execute = function(vehicle, params, debugger)
    VDT.HarvesterControl.setReversing(vehicle, params.target, params.on, debugger)
  end,
})

VDT.CommandRegistry.register("loadHarvesterProfile", {
  parse = function(xml, key)
    return { target = xml:getString(key .. "#target"), profileId = xml:getString(key .. "#profileId") }
  end,
  execute = function(vehicle, params, debugger)
    VDT.HarvesterControl.loadProfile(vehicle, params.target, params.profileId, debugger)
  end,
})

VDT.CommandRegistry.register("saveHarvesterProfile", {
  parse = function(xml, key)
    return { target = xml:getString(key .. "#target"), name = xml:getString(key .. "#name") }
  end,
  execute = function(vehicle, params, debugger)
    VDT.HarvesterControl.saveProfile(vehicle, params.target, params.name, debugger)
  end,
})

VDT.CommandRegistry.register("deleteHarvesterProfile", {
  requiresVehicle = false,
  parse = function(xml, key)
    return { profileId = xml:getString(key .. "#profileId") }
  end,
  execute = function(_, params, debugger)
    VDT.HarvesterControl.deleteProfile(params.profileId, debugger)
  end,
})
