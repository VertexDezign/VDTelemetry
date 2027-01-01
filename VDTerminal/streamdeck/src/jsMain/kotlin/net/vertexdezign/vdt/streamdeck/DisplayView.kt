package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.control.MachineSlot
import net.vertexdezign.vdt.control.fillUnitsAt
import net.vertexdezign.vdt.model.VdtData

/** What a display can show. [id] is saved with the placed key and listed in `ui/display.html`. */
sealed class DisplayView(val id: String) {
  object Speed : DisplayView("speed")

  object Fuel : DisplayView("fuel")

  /** One of the things the selected machine holds, such as a seeder's seed or its fertiliser; [index] from 0. */
  class Fill(val index: Int) : DisplayView("fill.$index")

  /**
   * The view after this one, going round through what there is to show right now: a fill level only for a machine that
   * holds something.
   */
  fun next(data: VdtData?): DisplayView {
    val fills = data?.vehicle?.fillUnitsAt(MachineSlot.SELECTED).orEmpty().indices.map(::Fill)
    val views = listOf(Speed, Fuel) + fills
    // A fill level the machine selected now does not have is past the end, so it goes round to the start.
    return views.getOrElse(views.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.plus(1) ?: 0) { Speed }
  }

  companion object {
    fun byId(id: String): DisplayView? = when (id) {
      Speed.id -> Speed

      Fuel.id -> Fuel

      else -> id.takeIf {
        it.startsWith("fill.")
      }?.removePrefix("fill.")?.toIntOrNull()?.takeIf { it >= 0 }?.let(::Fill)
    }
  }
}

/** A tank: [title] is the game's name for what is in it. [percent] is null where there is no such tank. */
data class LevelReading(val title: String, val percent: Int?)

/** The level [view] shows; [DisplayView.Speed] has none. */
fun levelReading(data: VdtData, view: DisplayView, words: DeckWords): LevelReading {
  val vehicle = data.vehicle
  val (unit, unnamed) =
    if (view is DisplayView.Fill) {
      vehicle?.fillUnitsAt(MachineSlot.SELECTED)?.getOrNull(view.index) to words.fillLevel
    } else {
      vehicle?.motor?.fillUnits?.fuel to words.fuel
    }
  return LevelReading(unit?.title.orEmpty().ifBlank { unnamed }, unit?.fillLevelPercentage)
}
