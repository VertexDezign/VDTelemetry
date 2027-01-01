package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.model.CruiseControl
import net.vertexdezign.vdt.model.Lights
import net.vertexdezign.vdt.model.Speed
import net.vertexdezign.vdt.model.VdtData
import net.vertexdezign.vdt.model.Vehicle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReadingsTest {
  private fun beacon(on: Boolean?) = VdtData(vehicle = Vehicle(lights = Lights(beaconLight = on)))

  @Test
  fun beaconTellsOffFromMissingFromOffline() {
    assertEquals(BeaconState.ON, beaconState(beacon(true)))
    assertEquals(BeaconState.OFF, beaconState(beacon(false)))
    assertEquals(BeaconState.NONE, beaconState(beacon(null)))
    assertEquals(BeaconState.NONE, beaconState(VdtData()))
    assertEquals(BeaconState.OFFLINE, beaconState(null))
  }

  @Test
  fun everyBeaconStateLooksDifferent() {
    assertEquals(BeaconState.entries.size, BeaconState.entries.map(KeyArt::beacon).toSet().size)
  }

  @Test
  fun speedIsRoundedAndDashedOnFoot() {
    val driving = Vehicle(speed = Speed(12.6f, "km/h"), cruiseControl = CruiseControl(15f, true))
    assertEquals(SpeedReading("13", "km/h", 15, true), speedReading(VdtData(vehicle = driving)))
    assertEquals(SpeedReading("--", "", null, false), speedReading(VdtData()))
    assertNull(speedReading(null))
  }
}
