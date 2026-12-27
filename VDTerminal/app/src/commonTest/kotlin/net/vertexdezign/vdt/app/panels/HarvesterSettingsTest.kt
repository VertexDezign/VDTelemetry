package net.vertexdezign.vdt.app.panels

import net.vertexdezign.vdt.ControlTarget
import net.vertexdezign.vdt.app.i18n.en.English
import net.vertexdezign.vdt.model.Harvest
import net.vertexdezign.vdt.model.HarvesterCalibration
import net.vertexdezign.vdt.model.HarvesterParameter
import net.vertexdezign.vdt.model.Implement
import net.vertexdezign.vdt.model.RealisticHarvesting
import net.vertexdezign.vdt.model.Vehicle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Realistic Harvesting's settings screen: the numbers it prints and steps through, and whom it addresses. */
class HarvesterSettingsTest {
  // The mod's own ranges for a grain combine (RHM_UnitConverter.PHYSICAL_RANGES).
  private val rotor =
    HarvesterParameter("rotor", min = 200.0, max = 1100.0, step = 10.0, unit = "RPM", optimal = 65.0, tolerance = 6.0)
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
  fun aPartIsIdealToTheEdgeOfItsTolerance() {
    assertEquals(Fit.IDEAL, fitOf(rotor, 59))
    assertEquals(Fit.LOW, fitOf(rotor, 58))
    assertEquals(Fit.HIGH, fitOf(rotor, 72))
    // No sensors, no verdict.
    assertNull(fitOf(sieve, 50))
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
