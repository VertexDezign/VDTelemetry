package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.model.VdtData
import kotlin.math.roundToInt

data class SpeedReading(val value: String, val unit: String, val cruiseTarget: Int?, val cruiseActive: Boolean)

/** Null without telemetry. On foot there is telemetry but no speed, which reads as dashes. */
fun speedReading(data: VdtData?): SpeedReading? {
  if (data == null) return null
  val speed = data.vehicle?.speed
  val cruise = data.vehicle?.cruiseControl
  return SpeedReading(
    value = speed?.value?.roundToInt()?.toString() ?: "--",
    unit = speed?.unit.orEmpty(),
    cruiseTarget = cruise?.targetSpeed?.roundToInt(),
    cruiseActive = cruise?.active == true,
  )
}
