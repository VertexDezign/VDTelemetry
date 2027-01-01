package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.control.SwitchState
import net.vertexdezign.vdt.control.Switches
import net.vertexdezign.vdt.model.CruiseControl
import net.vertexdezign.vdt.model.Lights
import net.vertexdezign.vdt.model.Speed
import net.vertexdezign.vdt.model.VdtData
import net.vertexdezign.vdt.model.Vehicle
import net.vertexdezign.vdt.model.WorkMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KeyArtTest {
  private val words = DeckWords.of("en")
  private val beacon = Switches.byId("light.beacon")!!

  private fun state(on: Boolean): SwitchState = beacon.stateOf(Vehicle(lights = Lights(beaconLight = on)))!!

  @Test
  fun everyStateOfASwitchLooksDifferent() {
    val images =
      listOf(
        KeyArt.switch(beacon, state(true), words),
        KeyArt.switch(beacon, state(false), words),
        KeyArt.switch(beacon, state(false).copy(command = null), words),
        KeyArt.switch(beacon, null, words),
        KeyArt.switchOffline(beacon, words),
      )
    assertEquals(images.size, images.toSet().size)
  }

  @Test
  fun aKeyForAFixedMachineNamesIt() {
    val rear = Switches.byId("lower.rear")!!
    val selected = Switches.byId("lower.selected")!!
    val german = DeckWords.of("de")
    assertTrue("Hinten" in KeyArt.switch(rear, null, german))
    assertTrue("Ausgewählt" !in KeyArt.switch(selected, null, german))
  }

  @Test
  fun aKeyWhoseGlyphDoesNotSayItNamesItsFunction() {
    val tipSide = Switches.byId("tipSide.rear")!!
    val key = KeyArt.switch(tipSide, null, words)
    assertTrue("Tip side" in key)
    assertTrue("Rear" in key)
  }

  @Test
  fun aNameFromTheGameIsShownAsItIs() {
    val mode = Switches.byId("workMode.vehicle")!!
    val merger = Vehicle(workMode = WorkMode(current = 4, count = 4, name = "Außen", canChange = true))
    assertTrue("Außen" in KeyArt.switch(mode, mode.stateOf(merger), words))
  }

  @Test
  fun speedIsRoundedAndDashedOnFoot() {
    val driving = Vehicle(speed = Speed(12.6f, "km/h"), cruiseControl = CruiseControl(15f, true))
    assertEquals(SpeedReading("13", "km/h", 15, true), speedReading(VdtData(vehicle = driving)))
    assertEquals(SpeedReading("--", "", null, false), speedReading(VdtData()))
  }
}
