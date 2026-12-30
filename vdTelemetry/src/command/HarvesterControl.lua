-- Executes the harvester-settings commands from the app -> mod back-channel: the write side of
-- `harvest.realisticHarvesting.calibration` (src/integrations/RealisticHarvesting.lua, issue #219).
--
-- What FS25_RealisticHarvesting's settings window (Shift+K) does, through the very methods its buttons
-- and sliders call. They own the multiplayer side -- on a client each sends the mod's own event and the
-- server applies it and tells everyone -- and they mark the machine as set by hand, which is what keeps
-- an AI helper from tuning over the driver's settings.
--
-- The electronics tiers are asked again here, as the window asks them: profiles need tier 2, auto-tune
-- tier 4. The mod's load and save methods do not check; its buttons do.
--
-- Every command but the crop step is absolute, so a resent one settles. The crop is a step because the
-- mod's window has only arrows for it: the list it steps through depends on the map and the header.
--
-- Profiles are the player's own file, not the machine's or the server's, so saving and deleting one
-- stays on this computer.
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

---@param spec table
---@return boolean
local function hasProfiles(spec)
  return VDT.RealisticHarvesting.hasSensors(spec, VDT.RealisticHarvesting.TIER_SENSORS)
end

---The saved profile with this id.
---@param id string|nil
---@return table|nil
local function profileOf(id)
  local manager = VDT.RealisticHarvesting.profileManager()
  for _, profile in ipairs(manager ~= nil and manager:getNamedProfiles() or {}) do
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

---Set the machine as a saved profile has it, its crop included.
---@param vehicle Vehicle
---@param target string
---@param id string|nil
---@param debugger GrisuDebug
function VDT.HarvesterControl.loadProfile(vehicle, target, id, debugger)
  local memory, spec = resolve(vehicle, target, "loadHarvesterProfile", debugger)
  if memory == nil then
    return
  end
  local profile = profileOf(id)
  if not hasProfiles(spec) or profile == nil then
    debugger:debug(
      "loadHarvesterProfile: no profiles on this electronics package, or no profile '%s', ignoring",
      tostring(id)
    )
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
  if not hasProfiles(spec) or memory.currentCrop == nil or name == nil or name == "" then
    debugger:debug("saveHarvesterProfile: no profiles on this electronics package, no crop or no name, ignoring")
    return
  end
  memory:saveCurrentProfileNamed(name, memory.currentCrop)
  debugger:debug("saveHarvesterProfile(%s, %s)", target, name)
end

---@param id string|nil
---@param debugger GrisuDebug
function VDT.HarvesterControl.deleteProfile(id, debugger)
  if profileOf(id) == nil then
    debugger:debug("deleteHarvesterProfile: no profile '%s', ignoring", tostring(id))
    return
  end
  VDT.RealisticHarvesting.profileManager():deleteNamedProfile(id)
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
