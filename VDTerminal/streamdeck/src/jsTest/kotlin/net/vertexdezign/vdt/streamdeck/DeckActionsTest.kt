package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.control.MachineSlot
import net.vertexdezign.vdt.control.Switches
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeckActionsTest {
  @Test
  fun uuidsAreUniqueAndOnesElgatoAccepts() {
    val uuids = DeckActions.all.map { it.uuid }
    assertEquals(uuids.size, uuids.toSet().size)
    for (uuid in uuids) assertTrue(Regex("[a-z0-9.-]+").matches(uuid), uuid)
  }

  @Test
  fun everySwitchCanBePlaced() {
    val reachable =
      DeckActions.all.flatMap { action ->
        when (action) {
          is SwitchAction -> listOf(action.switch)
          is MachineAction -> MachineSlot.entries.map { action.switchFor(it.token) }
          DisplayAction, NextViewAction -> emptyList()
        }
      }
    assertEquals(Switches.all.map { it.id }.toSet(), reachable.map { it.id }.toSet())
  }

  @Test
  fun aMachineKeyWithoutASettingIsTheSelectedOne() {
    val lower = DeckActions.byUuid("net.vertexdezign.vdterminal.lower") as MachineAction
    assertEquals("lower.selected", lower.switchFor(null).id)
    assertEquals("lower.rear", lower.switchFor("rear").id)
  }

  @Test
  fun aFunctionOfTwoWordsKeepsItsId() {
    val tipSide = DeckActions.byUuid("net.vertexdezign.vdterminal.tipside") as MachineAction
    assertEquals("tipSide.front", tipSide.switchFor("front").id)
  }

  @Test
  fun onlyAKeyThatIsOnOrOffHasTwoStates() {
    fun states(id: String) = DeckActions.byUuid("net.vertexdezign.vdterminal.$id")!!.states
    assertEquals("Off", states("light.beacon")?.off)
    assertEquals("Lowered", states("lower")?.on)
    for (id in listOf("nextmachine", "balesize", "display", "nextview")) assertNull(states(id), id)
  }

  @Test
  fun frontAndRearIsOfferedOnlyWhereItExists() {
    for (action in DeckActions.all.filterIsInstance<MachineAction>()) {
      val works = action.switchFor("both").slot == MachineSlot.BOTH
      assertEquals(works, action.inspector == "ui/machines.html", action.title)
    }
  }
}
