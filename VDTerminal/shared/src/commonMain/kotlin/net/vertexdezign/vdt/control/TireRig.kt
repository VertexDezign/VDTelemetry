package net.vertexdezign.vdt.control

import net.vertexdezign.vdt.model.Implement
import net.vertexdezign.vdt.model.TireMode
import net.vertexdezign.vdt.model.TirePressure
import net.vertexdezign.vdt.model.Vehicle

/** One machine on the rig whose tyres have the inflation system. */
data class TireMachine(val name: String, val pressure: TirePressure)

/**
 * The rig as the tyre widget groups it: the vehicle's own tyres, and every implement that has the system,
 * depth-first — the order the mod's implements key walks them in. Null when nothing on the rig has it.
 */
data class TireRig(val vehicle: TireMachine?, val implements: List<TireMachine>) {
  /** The whole rig in one mode, or null while its parts disagree (a [TireMode.MIXED] tractor counts as disagreeing). */
  val mode: TireMode? get() = groupMode(listOfNotNull(vehicle) + implements)

  val implementsMode: TireMode? get() = groupMode(implements)

  /**
   * Which way one tap on the whole rig goes, where there is no room for a pair: down to field from a rig
   * all at road, and up to road from anything else — a rig whose parts disagree comes up together,
   * since road is the pressure nothing is harmed by.
   */
  val switchesToRoad: Boolean get() = mode != TireMode.ROAD

  companion object {
    fun of(vehicle: Vehicle): TireRig? {
      val implements = mutableListOf<TireMachine>()
      fun walk(list: List<Implement>) {
        for (implement in list) {
          implement.tirePressure?.let { implements += TireMachine(implement.name, it) }
          walk(implement.implement)
        }
      }
      walk(vehicle.implement)
      val own = vehicle.tirePressure?.let { TireMachine(vehicle.name, it) }
      return if (own == null && implements.isEmpty()) null else TireRig(own, implements)
    }

    private fun groupMode(machines: List<TireMachine>): TireMode? =
      machines.map { it.pressure.mode }.distinct().singleOrNull()?.takeIf { it != TireMode.MIXED }
  }
}
