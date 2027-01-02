package net.vertexdezign.vdt.control

import net.vertexdezign.vdt.ClientMessage
import net.vertexdezign.vdt.ControlTarget
import net.vertexdezign.vdt.CruiseAction
import net.vertexdezign.vdt.LightTarget
import net.vertexdezign.vdt.TirePressureScope
import net.vertexdezign.vdt.TurnLightState
import net.vertexdezign.vdt.model.Ai
import net.vertexdezign.vdt.model.AutoDrive
import net.vertexdezign.vdt.model.AutoDriveData
import net.vertexdezign.vdt.model.AutoDriveDestination
import net.vertexdezign.vdt.model.AutoDriveTarget
import net.vertexdezign.vdt.model.CruiseControl
import net.vertexdezign.vdt.model.FoldableState
import net.vertexdezign.vdt.model.Gps
import net.vertexdezign.vdt.model.GpsCourseState
import net.vertexdezign.vdt.model.Implement
import net.vertexdezign.vdt.model.Indicator
import net.vertexdezign.vdt.model.Lights
import net.vertexdezign.vdt.model.Motor
import net.vertexdezign.vdt.model.MotorState
import net.vertexdezign.vdt.model.Selection
import net.vertexdezign.vdt.model.SpeedSync
import net.vertexdezign.vdt.model.TireMode
import net.vertexdezign.vdt.model.TirePressure
import net.vertexdezign.vdt.model.Vehicle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The switches' catalog: which state each action reads, and the absolute command a press sends
 * from it. These tests are the place to look first if a button or a key shows the wrong state, because the
 * catalog is the only part that knows the model.
 */
class SwitchesTest {
  private fun action(id: String) = Switches.byId(id) ?: error("no action $id")

  @Test
  fun idsAreUniqueAndThePersistedOnesStayPut() {
    val ids = Switches.all.map { it.id }
    assertEquals(ids.size, ids.toSet().size)
    // Page layouts store these. Renaming one breaks every button placed with it.
    for (id in listOf("engine", "speedSync", "light.beacon", "hazard", "fold.rear", "power.selected", "lower.front")) {
      assertTrue(id in ids, id)
    }
  }

  @Test
  fun offTheVehicleNothingIsAvailable() {
    for (action in Switches.all) assertNull(action.stateOf(null), action.id)
  }

  @Test
  fun aLightSendsTheOppositeOfWhatItShows() {
    val off = action("light.beacon").stateOf(Vehicle(lights = Lights(beaconLight = false)))!!
    assertFalse(off.on)
    assertEquals(StateWord.OFF, off.word)
    assertEquals(ClientMessage.SetLight(LightTarget.BEACON, true), off.command)

    val on = action("light.beacon").stateOf(Vehicle(lights = Lights(beaconLight = true)))!!
    assertEquals(ClientMessage.SetLight(LightTarget.BEACON, false), on.command)
  }

  @Test
  fun aVehicleWithoutTheLampHasNoButton() {
    // Lights reported, but no beacon on this machine: unavailable, not "off".
    assertNull(action("light.beacon").stateOf(Vehicle(lights = Lights())))
    assertNull(action("light.lowBeam").stateOf(Vehicle()))
  }

  @Test
  fun hazardClearsTheIndicatorsWhenOn() {
    val on = action("hazard").stateOf(Vehicle(lights = Lights(indicator = Indicator(hazard = true))))!!
    assertEquals(ClientMessage.SetTurnLight(TurnLightState.OFF), on.command)
    val off = action("hazard").stateOf(Vehicle(lights = Lights(indicator = Indicator())))!!
    assertEquals(ClientMessage.SetTurnLight(TurnLightState.HAZARD), off.command)
  }

  @Test
  fun aSignalIsNotOnWhileTheHazardsAre() {
    // The mod reports hazards as both sides lit. Pressing left then asks for left, not for off.
    val hazards = Vehicle(lights = Lights(indicator = Indicator(left = true, right = true, hazard = true)))
    val left = action("turn.left").stateOf(hazards)!!
    assertFalse(left.on)
    assertEquals(ClientMessage.SetTurnLight(TurnLightState.LEFT), left.command)

    val signalling = Vehicle(lights = Lights(indicator = Indicator(right = true)))
    assertEquals(ClientMessage.SetTurnLight(TurnLightState.OFF), action("turn.right").stateOf(signalling)!!.command)
  }

  @Test
  fun aCrankingEngineAsksForOnAgain() {
    // Cranking is not running. A second tap during the crank must not stop the engine just started.
    val state = action("engine").stateOf(Vehicle(motor = Motor(state = MotorState.STARTING)))!!
    assertFalse(state.on)
    assertEquals(ClientMessage.SetMotorState(on = true), state.command)
  }

  @Test
  fun speedSyncIsInertWhereTheModWouldRefuse() {
    val state = action("speedSync").stateOf(Vehicle(speedSync = SpeedSync(active = false, available = false)))!!
    assertNull(state.command)
    val ready = action("speedSync").stateOf(Vehicle(speedSync = SpeedSync(active = false, available = true)))!!
    assertEquals(ClientMessage.SetSpeedSync(active = true), ready.command)
  }

  @Test
  fun cruiseTogglesByEnableAndDisable() {
    val state = action("cruise").stateOf(Vehicle(cruiseControl = CruiseControl(active = true)))!!
    assertEquals(ClientMessage.SetCruiseControl(CruiseAction.DISABLE), state.command)
  }

  @Test
  fun autoDriveStartsOnlyWithADestinationAndANetwork() {
    val network = AutoDriveData(destinations = listOf(AutoDriveDestination(id = 1, name = "Farm")))
    val noTarget = Vehicle(autoDrive = AutoDrive(active = false))
    assertNull(action("autoDrive").stateOf(noTarget, network)!!.command)

    val withTarget = Vehicle(autoDrive = AutoDrive(active = false, target = AutoDriveTarget(1, "Farm")))
    assertNull(action("autoDrive").stateOf(withTarget, null)!!.command)
    assertEquals(ClientMessage.SetAutoDriveActive(true), action("autoDrive").stateOf(withTarget, network)!!.command)

    // Stopping is never refused.
    val running = Vehicle(autoDrive = AutoDrive(active = true))
    assertEquals(ClientMessage.SetAutoDriveActive(false), action("autoDrive").stateOf(running, null)!!.command)
  }

  @Test
  fun theSteeringAssistEngagesOnlyWithALineToFollow() {
    fun state(gps: Gps?, ai: Ai? = null) = action("steeringAssist").stateOf(Vehicle(gps = gps, ai = ai))
    val onLine = GpsCourseState(segmentIndex = 3)

    val ready = state(Gps(enabled = true, course = onLine))!!
    assertEquals(ClientMessage.SetGpsSteering(true), ready.command)
    assertEquals(StateWord.OFF, ready.word)

    // Worker mode, off the field, and between the lines.
    for (gps in listOf(Gps(), Gps(enabled = true), Gps(enabled = true, course = GpsCourseState()))) {
      assertNull(state(gps)!!.command)
      assertEquals(StateWord.NOT_READY, state(gps)!!.word)
    }
    assertNull(state(Gps(enabled = true, course = onLine), Ai(active = true))!!.command)
    assertNull(state(null))

    // Letting go is never refused, whatever became of the line.
    val steering = state(Gps(enabled = true, active = true))!!
    assertTrue(steering.on)
    assertEquals(ClientMessage.SetGpsSteering(false), steering.command)
  }

  @Test
  fun aMixedRigGoesToRoad() {
    val vehicle =
      Vehicle(
        tirePressure = TirePressure(mode = TireMode.FIELD),
        implement = listOf(Implement(position = "BACK", tirePressure = TirePressure(mode = TireMode.ROAD))),
      )
    val state = action("tirePressure").stateOf(vehicle)!!
    assertEquals(StateWord.MIXED, state.word)
    assertEquals(ClientMessage.SetTirePressure(TirePressureScope.ALL, road = true), state.command)
    for (field in listOf(true, false)) {
      assertEquals(
        listOf<ClientMessage>(ClientMessage.SetTirePressure(TirePressureScope.ALL, road = !field)),
        state.commandsTo(field),
      )
    }
  }

  @Test
  fun foldSendsFoldedTrueFromUnfolded() {
    // `on` is *folded* on the wire, which is easy to get backwards.
    val vehicle = Vehicle(implement = listOf(Implement(position = "BACK", foldable = FoldableState.EXTENDED)))
    val state = action("fold.rear").stateOf(vehicle)!!
    assertTrue(state.on)
    assertEquals(StateWord.UNFOLDED, state.word)
    assertEquals(ClientMessage.SetFolded(ControlTarget.BACK, on = true), state.command)
  }

  @Test
  fun aPositionWithNothingHitchedIsUnavailable() {
    val vehicle = Vehicle(implement = listOf(Implement(position = "BACK", lowered = true)))
    assertNull(action("lower.front").stateOf(vehicle))
    assertEquals(ClientMessage.SetLowered(ControlTarget.BACK, false), action("lower.rear").stateOf(vehicle)!!.command)
  }

  @Test
  fun theSelectionIsFoundDownTheChain() {
    val vehicle =
      Vehicle(
        isTurnedOn = false,
        implement =
        listOf(
          Implement(
            position = "BACK",
            isTurnedOn = false,
            implement = listOf(Implement(isTurnedOn = true, selection = Selection(selected = true))),
          ),
        ),
      )
    val state = action("power.selected").stateOf(vehicle)!!
    assertTrue(state.on)
    assertEquals(ClientMessage.SetActivated(ControlTarget.SELECTED, false), state.command)
  }

  @Test
  fun theSelectionCanBeTheVehicleItself() {
    val vehicle = Vehicle(isTurnedOn = true, selection = Selection(selected = true))
    assertTrue(action("power.selected").stateOf(vehicle)!!.on)
    // Nothing selected anywhere: nothing to show.
    assertNull(action("power.selected").stateOf(Vehicle(isTurnedOn = true)))
  }

  private fun frontAndRear(front: Boolean?, rear: Boolean?) =
    Vehicle(implement = listOf(Implement(position = "FRONT", lowered = front), Implement("BACK", lowered = rear)))

  @Test
  fun frontAndRearGoDownAndUpTogether() {
    val lower = action("lower.both")
    val up = lower.stateOf(frontAndRear(front = false, rear = false))!!
    assertFalse(up.on)
    assertEquals(
      listOf(ClientMessage.SetLowered(ControlTarget.FRONT, true), ClientMessage.SetLowered(ControlTarget.BACK, true)),
      up.commands,
    )

    val down = lower.stateOf(frontAndRear(front = true, rear = true))!!
    assertTrue(down.on)
    assertEquals(
      listOf(ClientMessage.SetLowered(ControlTarget.FRONT, false), ClientMessage.SetLowered(ControlTarget.BACK, false)),
      down.commands,
    )
  }

  @Test
  fun oneOfTheTwoDownBringsTheOtherDown() {
    for ((front, target) in listOf(true to ControlTarget.BACK, false to ControlTarget.FRONT)) {
      val state = action("lower.both").stateOf(frontAndRear(front, rear = !front))!!
      assertFalse(state.on)
      assertEquals(StateWord.MIXED, state.word)
      assertEquals(listOf<ClientMessage>(ClientMessage.SetLowered(target, true)), state.commands)
    }
  }

  @Test
  fun withOneMachineFrontAndRearIsThatOne() {
    val rearOnly = frontAndRear(front = null, rear = true)
    assertEquals(action("lower.rear").stateOf(rearOnly), action("lower.both").stateOf(rearOnly))
    assertNull(action("lower.both").stateOf(Vehicle()))
  }

  private fun machine(name: String, selected: Boolean = false, selectable: Boolean? = true, behind: Implement? = null) =
    Implement(name = name, selection = Selection(selected, selectable), implement = listOfNotNull(behind))

  @Test
  fun theNextMachineGoesDownTheChainAndRound() {
    fun next(selected: String): SwitchState {
      val cart = machine("Cart", selected == "Cart")
      val rig = listOf(machine("Seeder", selected == "Seeder", behind = cart), machine("Tank", selected == "Tank"))
      return action("nextMachine").stateOf(Vehicle(name = "Tractor", selection = Selection(), implement = rig))!!
    }
    assertEquals(StateText("Seeder"), next("Seeder").word)
    assertEquals(ClientMessage.SetSelected("0/0/0"), next("Seeder").command)
    assertEquals(ClientMessage.SetSelected("0/1"), next("Cart").command)
    // The tractor does not say it can be selected, so it is passed over.
    assertEquals(ClientMessage.SetSelected("0/0"), next("Tank").command)
  }

  @Test
  fun theNextMachineNeedsAnotherOne() {
    val next = action("nextMachine")
    assertNull(next.stateOf(Vehicle(selection = Selection(selected = true))))
    val alone = next.stateOf(Vehicle(implement = listOf(machine("Plough", selected = true))))!!
    assertEquals(StateText("Plough"), alone.word)
    assertNull(alone.command)
  }

  @Test
  fun eitherEndCanBeAskedForWhicheverItIsAt() {
    for (on in listOf(true, false)) {
      val state = action("light.beacon").stateOf(Vehicle(lights = Lights(beaconLight = on)))!!
      assertTrue(state.isAt(on))
      for (wanted in listOf(true, false)) {
        assertEquals(
          listOf<ClientMessage>(ClientMessage.SetLight(LightTarget.BEACON, wanted)),
          state.commandsTo(wanted),
        )
      }
    }
  }

  @Test
  fun aPressAsksForTheOtherEnd() {
    val vehicle =
      Vehicle(
        isTurnedOn = true,
        foldable = FoldableState.EXTENDED,
        lowered = false,
        motor = Motor(state = MotorState.ON),
        cruiseControl = CruiseControl(active = false),
        gps = Gps(linesVisible = true),
      )
    for (id in listOf("power.vehicle", "fold.vehicle", "lower.vehicle", "engine", "cruise", "guideLines")) {
      val state = action(id).stateOf(vehicle)!!
      assertEquals(state.commands, state.commandsTo(!state.on), id)
    }
  }

  @Test
  fun anEndTheGameWouldRefuseHasNoCommand() {
    val state = action("steeringAssist").stateOf(Vehicle(gps = Gps(enabled = true)))!!
    assertEquals(emptyList(), state.commandsTo(true))
    assertEquals(listOf<ClientMessage>(ClientMessage.SetGpsSteering(false)), state.commandsTo(false))
  }

  @Test
  fun aMixedPairCanBeSentEitherWay() {
    val mixed = action("lower.both").stateOf(frontAndRear(front = true, rear = false))!!
    for (wanted in listOf(true, false)) {
      assertFalse(mixed.isAt(wanted))
      // To both, as a machine that shows the wanted state may still be under way to the other.
      assertEquals(
        listOf(ControlTarget.FRONT, ControlTarget.BACK).map { ClientMessage.SetLowered(it, wanted) },
        mixed.commandsTo(wanted),
      )
    }
  }
}
