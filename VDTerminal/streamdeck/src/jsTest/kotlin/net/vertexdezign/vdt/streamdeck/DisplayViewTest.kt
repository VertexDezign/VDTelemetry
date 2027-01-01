package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.model.FillUnit
import net.vertexdezign.vdt.model.FillUnits
import net.vertexdezign.vdt.model.Implement
import net.vertexdezign.vdt.model.Selection
import net.vertexdezign.vdt.model.VdtData
import net.vertexdezign.vdt.model.Vehicle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DisplayViewTest {
  private val words = DeckWords.of("en")

  private fun rig(vararg units: FillUnit) = VdtData(
    vehicle =
    Vehicle(
      implement =
      listOf(
        Implement(position = "BACK", selection = Selection(selected = true), fillUnits = FillUnits(units.toList())),
      ),
    ),
  )

  private val seeder =
    rig(
      FillUnit(title = "Wheat", capacity = 1760, fillLevelPercentage = 80),
      FillUnit(title = "", capacity = 1240, fillLevelPercentage = 0),
    )

  private fun round(data: VdtData?): List<String> {
    val views = mutableListOf<DisplayView>(DisplayView.Speed)
    do views += views.last().next(data) while (views.last().id != "speed")
    return views.map { it.id }
  }

  @Test
  fun steppingGoesRoundWhatThereIsToShow() {
    assertEquals(listOf("speed", "fuel", "fill.0", "fill.1", "speed"), round(seeder))
    assertEquals(listOf("speed", "fuel", "speed"), round(VdtData()))
    assertEquals(listOf("speed", "fuel", "speed"), round(null))
  }

  @Test
  fun aFillLevelTheMachineLacksStepsToTheStart() {
    assertEquals("speed", DisplayView.Fill(4).next(seeder).id)
  }

  @Test
  fun aTankWithoutANameOrATankIsStillReadable() {
    assertEquals(LevelReading("Wheat", 80), levelReading(seeder, DisplayView.Fill(0), words))
    assertEquals(LevelReading("Fill level", 0), levelReading(seeder, DisplayView.Fill(1), words))
    assertEquals(LevelReading("Fill level", null), levelReading(seeder, DisplayView.Fill(2), words))
    assertEquals(LevelReading("Fuel", null), levelReading(seeder, DisplayView.Fuel, words))
  }

  @Test
  fun aUnitThatOnlyPassesMaterialThroughIsNotAView() {
    assertEquals(listOf("speed", "fuel", "speed"), round(rig(FillUnit(capacity = 0))))
  }

  @Test
  fun savedIdsReadBackAndTheSettingsPagesOwnWordIsNoView() {
    for (view in listOf(DisplayView.Speed, DisplayView.Fuel, DisplayView.Fill(2))) {
      assertEquals(view.id, DisplayView.byId(view.id)?.id)
    }
    assertNull(DisplayView.byId("step"))
  }
}
