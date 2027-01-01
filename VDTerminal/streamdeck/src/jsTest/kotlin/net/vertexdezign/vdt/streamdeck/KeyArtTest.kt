package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.control.SwitchState
import net.vertexdezign.vdt.control.Switches
import net.vertexdezign.vdt.model.CruiseControl
import net.vertexdezign.vdt.model.Lights
import net.vertexdezign.vdt.model.Speed
import net.vertexdezign.vdt.model.VdtData
import net.vertexdezign.vdt.model.Vehicle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KeyArtTest {
  private val words = DeckWords.of("en")
  private val beacon = Switches.byId("light.beacon")!!

  private fun state(on: Boolean): SwitchState = beacon.stateOf(Vehicle(lights = Lights(beaconLight = on)))!!

  @Test
  fun everyStateOfASwitchLooksDifferent() {
    val images =
      listOf(
        KeyArt.switch(beacon.icon, state(true), null, words),
        KeyArt.switch(beacon.icon, state(false), null, words),
        KeyArt.switch(beacon.icon, state(false).copy(command = null), null, words),
        KeyArt.switch(beacon.icon, null, null, words),
        KeyArt.switchOffline(beacon.icon, null, words),
      )
    assertEquals(images.size, images.toSet().size)
  }

  @Test
  fun aKeyForAFixedMachineNamesIt() {
    val rear = Switches.byId("lower.rear")!!
    val selected = Switches.byId("lower.selected")!!
    val german = DeckWords.of("de")
    assertTrue("Hinten" in KeyArt.switch(rear.icon, null, rear.slot, german))
    assertTrue("Ausgewählt" !in KeyArt.switch(selected.icon, null, selected.slot, german))
  }

  @Test
  fun speedIsRoundedAndDashedOnFoot() {
    val driving = Vehicle(speed = Speed(12.6f, "km/h"), cruiseControl = CruiseControl(15f, true))
    assertEquals(SpeedReading("13", "km/h", 15, true), speedReading(VdtData(vehicle = driving)))
    assertEquals(SpeedReading("--", "", null, false), speedReading(VdtData()))
    assertNull(speedReading(null))
  }
}
