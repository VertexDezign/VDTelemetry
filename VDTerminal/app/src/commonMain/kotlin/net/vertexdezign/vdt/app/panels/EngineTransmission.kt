package net.vertexdezign.vdt.app.panels

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.byValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyOff
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.vertexdezign.vdt.ClientMessage
import net.vertexdezign.vdt.CruiseAction
import net.vertexdezign.vdt.app.components.FillUnitsDisplay
import net.vertexdezign.vdt.app.components.Panel
import net.vertexdezign.vdt.app.components.SimpleGauge
import net.vertexdezign.vdt.app.components.ToolButton
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.i18n.Numbers
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.model.CruiseControl
import net.vertexdezign.vdt.model.Motor
import net.vertexdezign.vdt.model.MotorState
import net.vertexdezign.vdt.model.Vehicle
import kotlin.math.roundToInt

/** Engine / transmission panel: speed gauge, RPM, temps, cruise, and vehicle fill units. */
@Composable
fun EngineTransmission(
  vehicle: Vehicle,
  sampleIntervalMs: Int,
  modifier: Modifier = Modifier,
  onCommand: (ClientMessage) -> Unit = {},
) {
  val numbers = LocalStrings.current.numbers
  val s = LocalStrings.current.vehicle
  val motor = vehicle.motor
  Panel(
    title = s.engineTitle,
    icon = Icons.Filled.Agriculture,
    modifier = modifier,
    headerActions = {
      // Engine start/stop lives here (not in the control row below): it's a panel-level toggle for the
      // whole engine. Tap sends the absolute target, green when running.
      //
      // Running is [MotorState.isRunning] and nothing looser: a key turned (IGNITION) or a starter
      // cranking (STARTING) is an engine that is not going yet, and lighting the key for either would
      // claim it was. Those two keep the key *glyph* — the machine is awake and about to be, which is
      // a different thing from off — and the crossed-out key is the fully-off state, so the three
      // readings differ in shape as well as in colour.
      //
      // The tap targets ON from anywhere else, which makes an impatient second tap during the crank a
      // repeat of the start rather than a cancellation of it. The channel is lossy and the state we
      // hold is a sample old; "stop the engine you just started" is not a thing a stale reading should
      // ever be able to say.
      if (motor != null) {
        val running = motor.state.isRunning
        ToolButton(
          if (motor.state == MotorState.OFF) Icons.Filled.KeyOff else Icons.Filled.Key,
          s.engineRunning,
          active = running,
          onClick = { onCommand(ClientMessage.SetMotorState(on = !running)) },
        )
      }
      // Vehicle Speed Sync, the mod's key on the terminal (issue #145): tie this machine's speed to the
      // nearest one moving within 25 m. Beside the engine key because it is the same kind of thing, a
      // switch you flip while driving — and only with the mod installed. Greyed out where the key would
      // refuse (nothing in range, a helper driving), rather than hidden, so the button is there to find
      // when you pull up beside the combine. Filled while synced; a sync still waiting for the other
      // machine to move is synced all the same, and the cluster blinks it.
      vehicle.speedSync?.let { sync ->
        ToolButton(
          ClusterIcons.SpeedSync,
          s.speedSync,
          active = sync.active,
          enabled = sync.available,
          onClick = { onCommand(ClientMessage.SetSpeedSync(active = !sync.active)) },
        )
      }
    },
  ) {
    if (motor == null) {
      Text(s.noEngine, color = VdtColors.DarkGray)
      return@Panel
    }
    val cruise = vehicle.cruiseControl
    val maxSpeed =
      (motor.maxSpeed?.let { maxOf(it.forward ?: 0, it.backward ?: 0) } ?: 0).let { if (it <= 0) 50 else it }

    // Tween the fast-changing readouts over one sample interval so they read as continuous
    // rather than snapping at the telemetry rate.
    val spec = tween<Float>(durationMillis = sampleIntervalMs, easing = LinearEasing)
    val animSpeed by animateFloatAsState(vehicle.speed?.value ?: 0f, spec, label = "speed")
    val animRpm by animateFloatAsState((motor.rpm?.value ?: 0).toFloat(), spec, label = "rpm")

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Left: RPM + fuel/hr
        Column(
          Modifier.width(64.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Metric("${animRpm.roundToInt()}", s.rpm)
          // Engine load, which the mod has exported all along and nothing has ever drawn. Advanced
          // Damage System's figure where there is one: it is what the mod shows in the cab, and the
          // one it charges engine wear against — and it reads past 100% under draft, which is the
          // part worth seeing. Amber once it is over, since that is the moment it starts costing.
          val load = vehicle.ads?.load
          if (load != null) {
            Metric(
              "${load.value.roundToInt()}${load.unit}",
              s.load,
              if (load.overloaded) VdtColors.Amber else VdtColors.DarkGray,
            )
          } else {
            motor.load?.let { Metric("${it.value.roundToInt()}${it.unit}", s.load) }
          }
          Metric(numbers.usage(motor.fuel()?.usage, motor.fuel()?.unit), s.fuelPerHour)
        }
        // Center: speed gauge (tap toggles cruise) + cruise speed adjuster
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          SimpleGauge(
            value = animSpeed,
            min = 0f,
            max = maxSpeed.toFloat(),
            unit = vehicle.speed?.unit ?: "",
            size = 140.dp,
            isActive = cruise?.active ?: false,
            // The working-speed limit the rig's tools set, as a mark on the scale — the speed the
            // needle will stop at however far the cruise is turned up. Absent while nothing works.
            marker = vehicle.speed?.limit,
            markerDescription = vehicle.speed?.limit?.let { s.speedLimit(numbers.fixed(it, 2)) },
            onClick =
            cruise?.let {
              {
                onCommand(
                  ClientMessage.SetCruiseControl(
                    if (it.active == true) CruiseAction.DISABLE else CruiseAction.ENABLE,
                  ),
                )
              }
            },
          )
          if (cruise != null) {
            CruiseAdjuster(cruise, onCommand)
          }
        }
        // Right: water temp + def/hr
        Column(
          Modifier.width(64.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Metric("${motor.temperatur?.value ?: 0}${motor.temperatur?.unit ?: ""}", s.water)
          // The transmission's oil, which Advanced Damage System models separately and which on slow
          // heavy work cooks before the coolant does. Only where ADS's own dashboard shows it — nothing
          // else here is a reading that only some machines can take.
          vehicle.ads?.transmissionTemperatur?.let { Metric("${it.value}${it.unit}", s.trans) }
          Metric(numbers.usage(motor.def()?.usage, null), s.defPerHour)
        }
      }

      // Engine tanks only. The motor's units are a fixed fuel/def/air trio rather than the repeated
      // form, so they're flattened into the same display. Fuel *level* used to live only in the
      // bottom bar's little tube gauge; it moved here when that bar became a shell surface, next to
      // the fuel/hr rate it belongs with.
      //
      // The vehicle's cargo, and its fold/power/raise controls, are the VEHICLE slot's — this panel
      // is the engine and the transmission, and was only carrying them because there was nowhere else
      // for the vehicle's own state to live.
      FillUnitsDisplay(
        listOfNotNull(motor.fuel(), motor.def(), motor.fillUnits?.air),
        Modifier.fillMaxWidth(),
        spacing = 4,
      )

      // The steering mode in the game's own words. The pillar cluster draws its *shape* instead,
      // because a glyph is what fits beside the gear there — but this panel has the width for the
      // name, and the name is the one thing about a mode that is never derived.
      // An unnamed mode still gets the row, showing where it sits in the list — the machine has modes
      // either way, and dropping the row entirely would say it hasn't.
      vehicle.steering?.mode?.takeIf { it.count > 1 }?.let { mode ->
        Metric(mode.name.ifBlank { "${mode.index} / ${mode.count}" }, s.steering)
      }
    }
  }
}

/**
 * Cruise target-speed control: `−  <speed>  +`, with the speed tappable to type an exact value. The
 * ± buttons and the input all send an absolute `setSpeed` (km/h); the mod clamps to the vehicle's own
 * min/max, so we only guard against going below 0.
 */
@Composable
private fun CruiseAdjuster(cruise: CruiseControl, onCommand: (ClientMessage) -> Unit) {
  val numbers = LocalStrings.current.numbers
  var editing by remember { mutableStateOf(false) }
  val current = cruise.targetSpeed ?: 0f
  val valueColor = if (cruise.active == true) VdtColors.Green else VdtColors.DarkGray

  // km/h as a float — mods allow sub-1 cruise steps. The ± buttons move by 1; the input takes any value.
  fun setSpeed(v: Float) =
    onCommand(ClientMessage.SetCruiseControl(CruiseAction.SET_SPEED, speed = v.coerceAtLeast(0f)))

  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      AdjustButton(Icons.Filled.Remove) { setSpeed(current - 1f) }
      if (editing) {
        CruiseInput(
          initial = current,
          color = valueColor,
          onCommit = {
            setSpeed(it)
            editing = false
          },
          onCancel = { editing = false },
        )
      } else {
        Text(
          numbers.fixed(cruise.targetSpeed ?: 0f, 2),
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          color = valueColor,
          modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { editing = true }.padding(horizontal = 4.dp),
        )
      }
      AdjustButton(Icons.Filled.Add) { setSpeed(current + 1f) }
    }
    Text(LocalStrings.current.vehicle.cruise, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = VdtColors.DarkGray)
  }
}

/** Small round ± icon button for the cruise adjuster. */
@Composable
private fun AdjustButton(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
  val s = LocalStrings.current.vehicle
  ToolButton(icon, if (icon == Icons.Filled.Add) s.cruiseFaster else s.cruiseSlower, onClick = onClick)
}

/**
 * Inline numeric editor for the cruise speed. Auto-focuses; commits on Enter or on losing focus
 * (once it has actually been focused, so the initial unfocused state doesn't cancel immediately).
 */
@Composable
private fun CruiseInput(
  initial: Float,
  color: androidx.compose.ui.graphics.Color,
  onCommit: (Float) -> Unit,
  onCancel: () -> Unit,
) {
  val numbers = LocalStrings.current.numbers
  // Prefill without a trailing ".0" so a whole speed reads as "15", not "15.0".
  val text = remember { TextFieldState(numbers.trimmed(initial, 1)) }
  var hadFocus by remember { mutableStateOf(false) }
  val focusRequester = remember { FocusRequester() }

  // A long digit string parses to Infinity rather than null, so screen for finiteness before
  // committing — an out-of-range entry cancels the edit instead of building an invalid command.
  fun commit() = numbers.parse(text.text.toString())?.toFloat()?.takeIf { it.isFinite() }?.let(onCommit) ?: onCancel()

  BasicTextField(
    state = text,
    inputTransformation = remember(numbers) {
      InputTransformation.byValue { _, typed -> numbers.decimalInput(typed.toString()).take(5) }
    },
    lineLimits = TextFieldLineLimits.SingleLine,
    textStyle =
    TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color, textAlign = TextAlign.Center),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
    onKeyboardAction = { commit() },
    modifier =
    Modifier
      .width(44.dp)
      .focusRequester(focusRequester)
      .onFocusChanged { state ->
        if (state.isFocused) {
          hadFocus = true
        } else if (hadFocus) {
          commit()
        }
      },
  )

  LaunchedEffect(Unit) { focusRequester.requestFocus() }
}

private fun Motor.fuel() = fillUnits?.fuel

private fun Motor.def() = fillUnits?.def

private fun Numbers.usage(value: Float?, unit: String?): String = if (value ==
  null
) {
  "--"
} else {
  "${trimmed(value, 2)}${unit ?: ""}"
}

/** [colour] is the value's only; the caption stays neutral, so the eye lands on the figure. */
@Composable
private fun Metric(value: String, label: String, colour: Color = VdtColors.DarkGray) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colour)
    Text(label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = VdtColors.DarkGray)
  }
}
