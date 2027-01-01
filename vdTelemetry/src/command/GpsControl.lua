-- Executes the steering-assist commands from the app -> mod back-channel: following the line, and
-- showing the lines. The inverse of the `active` and `linesVisible` fields
-- VDT.SupportSystems.collectGps reports.
--
-- Unlike every other control, showing the lines does not touch the vehicle: whether
-- AIAutomaticSteering draws them is a global client setting,
-- GameSettings.SETTING.STEERING_ASSIST_LINES. So its `execute` ignores the vehicle argument. Like the game's own keybind handler
-- (AIAutomaticSteering.actionEventSteeringLines) we pass doSave=true, persisting the choice to
-- gameSettings.xml just as a keypress would.
--
-- Absolute (not toggle), like LightControl/MotorControl -- the file channel is lossy/async, so an
-- idempotent set-to-state is self-correcting. But setValue is NOT itself idempotent: it assigns,
-- publishes a SETTING_CHANGED message, and (with doSave) rewrites gameSettings.xml every call. So we
-- compare against the current value first and skip the write when it already matches, keeping a
-- repeated command off the disk.
--
-- Namespaced under VDT.* (see aspects/TurnOn.lua).

VDT = VDT or {}
VDT.GpsControl = {}

---Show (on=true) or hide the steering-assist lines. No-op when already in the target state.
---@param on boolean
---@param debugger GrisuDebug
function VDT.GpsControl.setLinesVisible(on, debugger)
  local setting = GameSettings.SETTING.STEERING_ASSIST_LINES
  if (g_gameSettings:getValue(setting) == true) == on then
    debugger:debug("setGpsLinesVisible=%s: already set, ignoring", tostring(on))
    return
  end
  g_gameSettings:setValue(setting, on, true)
  debugger:debug("setGpsLinesVisible=%s", tostring(on))
end

---Let the steering assist follow its line (on=true) or hand the wheel back. No-op when already in the
---target state.
---
---setAIAutomaticSteeringEnabled is what the game's own key calls, and it owns the multiplayer event.
---It checks nothing itself: the key is switched off while there is no line to follow, and has no
---action event while an AI drives, so both are checked here. Without a line the vehicle would be
---"steered" with nothing to steer to. Letting go is never refused.
---@param vehicle Vehicle
---@param on boolean
---@param debugger GrisuDebug
function VDT.GpsControl.setSteering(vehicle, on, debugger)
  local spec = vehicle.spec_aiAutomaticSteering
  if spec == nil or vehicle.setAIAutomaticSteeringEnabled == nil then
    debugger:debug("setGpsSteering: vehicle has no steering assist, ignoring")
    return
  end
  if (spec.steeringEnabled == true) == on then
    debugger:debug("setGpsSteering=%s: already set, ignoring", tostring(on))
    return
  end
  if on then
    if vehicle.getIsAIActive ~= nil and vehicle:getIsAIActive() then
      debugger:debug("setGpsSteering: an AI is driving, ignoring")
      return
    end
    if spec.steeringFieldCourse == nil or spec.steeringFieldCourse.currentSegment == nil then
      debugger:debug("setGpsSteering: no line to follow, ignoring")
      return
    end
  end
  vehicle:setAIAutomaticSteeringEnabled(on)
  debugger:debug("setGpsSteering=%s", tostring(on))
end

-- Command handler (see CommandRegistry).
VDT.CommandRegistry.register("setGpsSteering", {
  parse = function(xml, key)
    return { on = xml:getBool(key .. "#on", false) }
  end,
  execute = function(vehicle, params, debugger)
    VDT.GpsControl.setSteering(vehicle, params.on, debugger)
  end,
})

-- Command handler (see CommandRegistry). requiresVehicle = false: the steering-assist lines are a
-- global client setting, not vehicle state, so this must run even when the player is on foot (the
-- dispatcher otherwise drops commands with no current vehicle).
VDT.CommandRegistry.register("setGpsLinesVisible", {
  requiresVehicle = false,
  parse = function(xml, key)
    return { on = xml:getBool(key .. "#on", false) }
  end,
  execute = function(_, params, debugger)
    VDT.GpsControl.setLinesVisible(params.on, debugger)
  end,
})
