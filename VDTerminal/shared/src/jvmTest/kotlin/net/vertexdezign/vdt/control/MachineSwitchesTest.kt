package net.vertexdezign.vdt.control

import net.vertexdezign.vdt.BalePart
import net.vertexdezign.vdt.ClientMessage
import net.vertexdezign.vdt.ControlTarget
import net.vertexdezign.vdt.model.AutoDrop
import net.vertexdezign.vdt.model.BaleDoor
import net.vertexdezign.vdt.model.BaleType
import net.vertexdezign.vdt.model.BaleUnloadAction
import net.vertexdezign.vdt.model.BaleWrapper
import net.vertexdezign.vdt.model.Baler
import net.vertexdezign.vdt.model.Cover
import net.vertexdezign.vdt.model.CoverType
import net.vertexdezign.vdt.model.Discharge
import net.vertexdezign.vdt.model.DischargeState
import net.vertexdezign.vdt.model.Harvest
import net.vertexdezign.vdt.model.Implement
import net.vertexdezign.vdt.model.Pipe
import net.vertexdezign.vdt.model.PipeState
import net.vertexdezign.vdt.model.TipState
import net.vertexdezign.vdt.model.Tipping
import net.vertexdezign.vdt.model.Vehicle
import net.vertexdezign.vdt.model.WorkMode
import net.vertexdezign.vdt.model.WrapperState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What each machine function shows and sends, read off a machine hitched at the back. */
class MachineSwitchesTest {
  private val back = ControlTarget.BACK

  private fun state(id: String, machine: Implement): SwitchState? =
    Switches.byId("$id.rear")!!.stateOf(Vehicle(implement = listOf(machine.copy(position = "BACK"))))

  private fun Baler.unloading() = state("unload", Implement(baler = this))!!

  @Test
  fun aMachineWithoutAFunctionHasNoState() {
    for (id in listOf("unload", "cover", "pipe", "tipSide", "straw", "workMode", "autoDrop", "baleSize")) {
      assertNull(state(id, Implement()), id)
    }
  }

  @Test
  fun unloadStartsAndStops() {
    val idle = state("unload", Implement(discharge = Discharge(canToggle = true)))!!
    assertFalse(idle.on)
    assertEquals(StateWord.UNLOAD, idle.word)
    assertEquals(ClientMessage.SetDischarging(back, on = true), idle.command)

    val running = state("unload", Implement(discharge = Discharge(DischargeState.GROUND, canToggle = true)))!!
    assertTrue(running.on)
    assertEquals(ClientMessage.SetDischarging(back, on = false), running.command)
  }

  @Test
  fun aSprayerHasNothingToUnload() {
    assertNull(state("unload", Implement(discharge = Discharge(canToggle = false))))
  }

  @Test
  fun unloadDoesWhatTheBalersOwnKeyWould() {
    val full = Baler(unload = BaleUnloadAction.UNLOAD).unloading()
    assertEquals(StateWord.DROP_BALE, full.word)
    assertEquals(ClientMessage.UnloadBale(back, BaleUnloadAction.UNLOAD), full.command)

    val open = Baler(unload = BaleUnloadAction.CLOSE, door = BaleDoor.OPEN).unloading()
    assertEquals(StateWord.CLOSE_TAILGATE, open.word)
    assertEquals(ClientMessage.UnloadBale(back, BaleUnloadAction.CLOSE), open.command)
  }

  @Test
  fun aBalerWithNothingToDropIgnoresThePress() {
    val filling = Baler(door = BaleDoor.CLOSED).unloading()
    assertEquals(StateWord.NOT_READY, filling.word)
    assertNull(filling.command)
    assertEquals(StateWord.MOVING, Baler(door = BaleDoor.OPENING).unloading().word)
  }

  @Test
  fun theWrappedBaleLeavesBeforeTheOneInTheBaler() {
    val wrapped = BaleWrapper(WrapperState.WRAPPED, canDrop = true)
    val both = Implement(baler = Baler(unload = BaleUnloadAction.UNLOAD), baleWrapper = wrapped)
    assertEquals(ClientMessage.DropWrappedBale(back), state("unload", both)!!.command)

    // Dropped by the machine itself, the wrapped one is no business of the key.
    val automatic = both.copy(baleWrapper = wrapped.copy(autoDrop = AutoDrop(on = true)))
    assertEquals(ClientMessage.UnloadBale(back, BaleUnloadAction.UNLOAD), state("unload", automatic)!!.command)
  }

  @Test
  fun aWrapperAtWorkSaysSo() {
    val wrapping = state("unload", Implement(baleWrapper = BaleWrapper(WrapperState.WRAPPING)))!!
    assertEquals(StateWord.WRAPPING, wrapping.word)
    assertNull(wrapping.command)
  }

  @Test
  fun severalCoversAreSteppedThroughAndThenShut() {
    fun cover(index: Int, count: Int) =
      state("cover", Implement(cover = Cover(if (index > 0) CoverType.OPEN else CoverType.CLOSED, index, count)))!!

    assertEquals(StateWord.CLOSED, cover(0, 1).word)
    assertEquals(ClientMessage.SetCoverState(back, 1), cover(0, 1).command)
    assertEquals(StateWord.OPEN, cover(1, 1).word)
    assertEquals(ClientMessage.SetCoverState(back, 0), cover(1, 1).command)
    assertEquals(StateText("1/2"), cover(1, 2).word)
    assertEquals(ClientMessage.SetCoverState(back, 2), cover(1, 2).command)
    assertEquals(ClientMessage.SetCoverState(back, 0), cover(2, 2).command)
    // Asked to shut outright, the first of two does not open the second.
    assertEquals(listOf<ClientMessage>(ClientMessage.SetCoverState(back, 0)), cover(1, 2).commandsTo(false))
    assertEquals(listOf<ClientMessage>(ClientMessage.SetCoverState(back, 1)), cover(0, 2).commandsTo(true))
  }

  @Test
  fun aPipeStepsThroughItsPositionsAndBackIn() {
    fun pipe(pipe: Pipe) = state("pipe", Implement(pipe = pipe))!!

    val folded = pipe(Pipe(PipeState.RETRACTED, current = 1, target = 1, numStates = 2))
    assertFalse(folded.on)
    assertEquals(StateWord.FOLDED, folded.word)
    assertEquals(ClientMessage.SetPipeState(back, 2), folded.command)

    val out = pipe(Pipe(PipeState.EXTENDED, current = 2, target = 2, numStates = 2))
    assertEquals(StateWord.UNFOLDED, out.word)
    assertEquals(ClientMessage.SetPipeState(back, 1), out.command)

    val halfway = pipe(Pipe(PipeState.EXTENDED, current = 2, target = 2, numStates = 3))
    assertEquals(StateText("2/3"), halfway.word)
    assertEquals(listOf<ClientMessage>(ClientMessage.SetPipeState(back, 1)), halfway.commandsTo(false))
    assertEquals(listOf<ClientMessage>(ClientMessage.SetPipeState(back, 2)), folded.commandsTo(true))
  }

  @Test
  fun aSecondPressOnATravellingPipeSendsItOn() {
    val moving = state("pipe", Implement(pipe = Pipe(PipeState.MOVING, current = 0, target = 2, numStates = 2)))!!
    assertTrue(moving.on)
    assertEquals(StateWord.MOVING, moving.word)
    assertEquals(ClientMessage.SetPipeState(back, 1), moving.command)
  }

  @Test
  fun theTipSideChangesOnlyWhileTheTroughIsShut() {
    val trailer = Tipping(TipState.CLOSED, preferredSide = 3, count = 3, sides = listOf("Hinten", "Links", "Rechts"))
    val shut = state("tipSide", Implement(tipping = trailer))!!
    assertEquals(StateText("Rechts"), shut.word)
    assertFalse(shut.on)
    assertEquals(ClientMessage.SetTipSide(back, 1), shut.command)

    val tipping = state("tipSide", Implement(tipping = trailer.copy(state = TipState.OPEN, side = 1)))!!
    assertEquals(StateText("Hinten"), tipping.word)
    assertNull(tipping.command)
    assertNull(state("tipSide", Implement(tipping = Tipping(count = 1))))
  }

  @Test
  fun strawIsLeftAsItIsWhereTheGameWouldRefuse() {
    val chopping = Harvest(swathActive = false, swathAvailable = true, chopperAvailable = true, canToggleSwath = true)
    val state = state("straw", Implement(harvest = chopping))!!
    assertEquals(StateWord.CHOP, state.word)
    assertEquals(ClientMessage.SetSwath(back, on = true), state.command)
    // Maize leaves no straw to lay down.
    assertNull(state("straw", Implement(harvest = chopping.copy(canToggleSwath = false)))!!.command)
    assertNull(state("straw", Implement(harvest = Harvest(swathAvailable = false))))
  }

  @Test
  fun aWorkModeStepsToTheNextAndWraps() {
    val mode = WorkMode(current = 1, count = 4, name = "Mitte", canChange = true)
    val first = state("workMode", Implement(workMode = mode))!!
    assertEquals(StateText("Mitte"), first.word)
    assertEquals(ClientMessage.SetWorkMode(back, 2), first.command)
    assertEquals(1, mode.copy(current = 4).next, "and wraps back to the first, as the game's key does")
    assertEquals(StateText("1/4"), state("workMode", Implement(workMode = mode.copy(name = null)))!!.word)
  }

  @Test
  fun aWorkModeTheEngineWouldNotChangeHasNoNext() {
    // Refused (folded, lowered on a raised-only tool) and unknown (an export from before 25) alike.
    assertNull(WorkMode(current = 1, count = 4, canChange = false).next)
    assertNull(WorkMode(current = 1, count = 4).next)
    assertNull(WorkMode(current = 1, count = 1, canChange = true).next, "one mode is nothing to step to")
  }

  @Test
  fun autoDropIsTheWrappingTablesWhereThereIsOne() {
    val baler = Baler(powered = true, autoDrop = AutoDrop(on = true, canToggle = true))
    assertEquals(
      ClientMessage.SetBaleAutoDrop(back, BalePart.BALER, on = false),
      state("autoDrop", Implement(baler = baler))!!.command,
    )
    val table = BaleWrapper(autoDrop = AutoDrop(on = false, canToggle = true))
    assertEquals(
      ClientMessage.SetBaleAutoDrop(back, BalePart.WRAPPER, on = true),
      state("autoDrop", Implement(baler = baler, baleWrapper = table))!!.command,
    )
    // The game's baler keys all want a running motor.
    assertNull(state("autoDrop", Implement(baler = baler.copy(powered = false)))!!.command)
  }

  @Test
  fun theBaleSizeShownIsTheOneChosen() {
    val sizes = listOf(BaleType(diameter = 1.25), BaleType(diameter = 1.5), BaleType(diameter = 1.8))
    val baler = Baler(powered = true, baleTypes = sizes, baleType = 1)
    val current = state("baleSize", Implement(baler = baler))!!
    assertEquals(StateText("125 cm"), current.word)
    assertEquals(ClientMessage.SetBaleType(back, 2), current.command)

    val chosen = state("baleSize", Implement(baler = baler.copy(nextBaleType = 3)))!!
    assertEquals(StateText("180 cm"), chosen.word)
    assertEquals(ClientMessage.SetBaleType(back, 1), chosen.command)
    assertNull(state("baleSize", Implement(baler = baler.copy(baleTypes = sizes.take(1)))))
  }
}
