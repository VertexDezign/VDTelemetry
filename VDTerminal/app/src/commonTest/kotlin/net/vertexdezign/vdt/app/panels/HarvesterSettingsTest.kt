package net.vertexdezign.vdt.app.panels

import net.vertexdezign.vdt.ControlTarget
import net.vertexdezign.vdt.app.i18n.en.English
import net.vertexdezign.vdt.model.Harvest
import net.vertexdezign.vdt.model.HarvesterCalibration
import net.vertexdezign.vdt.model.HarvesterParameter
import net.vertexdezign.vdt.model.HarvesterPower
import net.vertexdezign.vdt.model.Implement
import net.vertexdezign.vdt.model.RealisticHarvesting
import net.vertexdezign.vdt.model.Vehicle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Realistic Harvesting's settings screen: the numbers it prints and steps through, and whom it addresses. */
class HarvesterSettingsTest {
  // The mod's own ranges for a grain combine (RH_UnitConverter.PHYSICAL_RANGES).
  private val rotor =
    HarvesterParameter("rotor", min = 200.0, max = 1100.0, step = 10.0, unit = "RPM", base = 65.0)
  private val sieve = HarvesterParameter("lowerSieve", min = 0.0, max = 25.0, step = 1.0, unit = "mm")

  @Test
  fun aSettingReadsAsTheModsWindowPrintsIt() {
    assertEquals("650 RPM", settingLabel(English.numbers, rotor, 50))
    // 659 on a step of 10.
    assertEquals("660 RPM", settingLabel(English.numbers, rotor, 51))
    assertEquals("7 mm", settingLabel(English.numbers, sieve, 28))
    assertEquals("40%", settingLabel(English.numbers, HarvesterParameter("fan"), 40))
  }

  @Test
  fun aPressMovesOnePhysicalStep() {
    assertEquals(51, stepped(rotor, 50, 1))
    assertEquals(49, stepped(rotor, 50, -1))
    // One millimetre is four percent of the sieve.
    assertEquals(32, stepped(sieve, 28, 1))
    // Off a step, to the next one rather than past it.
    assertEquals(28, stepped(sieve, 30, -1))
    assertEquals(41, stepped(HarvesterParameter("fan"), 40, 1))
  }

  @Test
  fun everyPressMovesAndStopsAtTheEnds() {
    for (part in listOf(rotor, sieve)) {
      for (value in 0..99) assertEquals(true, stepped(part, value, 1) > value, "${part.id} up from $value")
      for (value in 1..100) assertEquals(true, stepped(part, value, -1) < value, "${part.id} down from $value")
      assertEquals(100, stepped(part, 100, 1))
      assertEquals(0, stepped(part, 0, -1))
    }
  }

  @Test
  fun theFactorySettingIsNamedOnlyWhereAPartReadsOtherwise() {
    assertEquals("790 RPM", factoryLabel(English.numbers, rotor, 50))
    assertNull(factoryLabel(English.numbers, rotor, 65))
    // A percent apart, and the same millimetres.
    assertNull(factoryLabel(English.numbers, sieve.copy(base = 28.0), 29))
    // No crop yet, no factory setting.
    assertNull(factoryLabel(English.numbers, sieve, 50))
  }

  @Test
  fun lossesAreJudgedAsTheModsWindowColoursThem() {
    assertEquals(listOf(LossLevel.FINE, LossLevel.HIGH, LossLevel.BAD), listOf(0.44, 0.45, 1.5).map(::lossLevel))
    assertEquals(listOf(LossLevel.FINE, LossLevel.HIGH, LossLevel.BAD), listOf(27.0, 28.0, 58.0).map(::tailingsLevel))
  }

  @Test
  fun theHarvestPageGradesAsTheModsWindowDoes() {
    assertEquals(listOf("A", "B", "C", "D"), listOf(0.6, 1.5, 3.0, 3.1).map(::lossGrade))
    assertEquals(listOf(LossLevel.FINE, LossLevel.HIGH, LossLevel.BAD), listOf(89, 90, 98).map(::loadLevel))
    assertEquals(listOf(LossLevel.FINE, LossLevel.HIGH, LossLevel.BAD), listOf(34.0, 35.0, 65.0).map(::clogLevel))
  }

  @Test
  fun onlyACombinesPartsAreSorted() {
    val order = { ids: List<String> ->
      HarvesterCalibration(parameters = ids.map { HarvesterParameter(it) }).partsInOrder.map { it.id }
    }
    assertEquals(
      listOf("feeder", "rotor", "fan", "upperSieve", "lowerSieve"),
      order(listOf("fan", "rotor", "upperSieve", "lowerSieve", "feeder")),
    )
    // A beet harvester's, as its window has them.
    assertEquals(listOf("fan", "rotor", "feeder"), order(listOf("fan", "rotor", "feeder")))
  }

  @Test
  fun theMoistureScaleLeavesRoomAroundWhatIsFitToHarvest() {
    val wheat = RealisticHarvesting(moistureMode = "GRAIN", moistureMin = 10.5, moistureLimit = 14.5)
    assertEquals(6.5..22.5, moistureScale(wheat))
    assertEquals(10.0..38.0, moistureScale(wheat.copy(moistureMode = "SOIL")))
  }

  @Test
  fun aRootHarvesterLiftsWhereAGrainCombineChops() {
    val power = HarvesterPower(41.0, 55.0, 284.0, "Threshing")
    val last = { of: HarvesterPower, mode: String -> powerShares(English, of, mode).last() }
    assertEquals(PowerShare("Chopper", 67.0), last(power.copy(chopper = 67.0), "GRAIN"))
    assertEquals(PowerShare("Chopper", 0.0), last(power, "GRAIN"))
    assertEquals(PowerShare("Soil", 90.0), last(power.copy(soil = 90.0), "SOIL"))
    assertEquals(PowerShare("Soil", 0.0), last(power, "SOIL"))
  }

  @Test
  fun theHarvesterIsAddressedAndNotItsHeader() {
    val harvest = Harvest(realisticHarvesting = RealisticHarvesting(tier = 4, calibration = HarvesterCalibration()))
    val header = Implement(name = "Header", position = "FRONT")
    assertEquals(
      ControlTarget.VEHICLE,
      harvesterOn(Vehicle(name = "T670", harvest = harvest, implement = listOf(header)))?.second,
    )
    // Combine XP's harvester, and a mod too old to export its settings, have no such screen.
    assertNull(harvesterOn(Vehicle(name = "T670", harvest = Harvest())))
    assertNull(
      harvesterOn(Vehicle(name = "T670", harvest = Harvest(realisticHarvesting = RealisticHarvesting(tier = 4)))),
    )
  }
}
