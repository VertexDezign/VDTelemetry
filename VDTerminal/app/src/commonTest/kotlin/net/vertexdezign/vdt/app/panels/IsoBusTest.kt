package net.vertexdezign.vdt.app.panels

import net.vertexdezign.vdt.app.i18n.Numbers
import net.vertexdezign.vdt.app.i18n.en.English
import net.vertexdezign.vdt.model.ClogState
import net.vertexdezign.vdt.model.CombineXp
import net.vertexdezign.vdt.model.ControlGroup
import net.vertexdezign.vdt.model.Cutter
import net.vertexdezign.vdt.model.DischargeReason
import net.vertexdezign.vdt.model.FillUnit
import net.vertexdezign.vdt.model.FillUnits
import net.vertexdezign.vdt.model.Harvest
import net.vertexdezign.vdt.model.HarvesterClog
import net.vertexdezign.vdt.model.Hitch
import net.vertexdezign.vdt.model.Implement
import net.vertexdezign.vdt.model.Mixer
import net.vertexdezign.vdt.model.MixerIngredient
import net.vertexdezign.vdt.model.RealisticHarvesting
import net.vertexdezign.vdt.model.TensionBelts
import net.vertexdezign.vdt.model.Vehicle
import net.vertexdezign.vdt.model.WorkArea
import net.vertexdezign.vdt.model.WorkMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val en = Numbers.English

private fun ingredient(name: String, min: Int, max: Int, value: Double) =
  MixerIngredient(name = name, title = name, minPercentage = min, maxPercentage = max, value = value)

private fun mixer(vararg ingredients: MixerIngredient, capacity: Int = 12000) = Mixer(
  value = ingredients.sumOf { it.value },
  capacity = capacity,
  ingredients = ingredients.toList(),
)

/**
 * The two pieces of ISOBUS-panel logic that produce a *number* rather than a layout: which machine
 * the panel is looking at, and how much of an ingredient is still missing. Both fail quietly — a
 * wrong machine still draws a panel, a wrong shortfall still reads as a plausible litre count — so
 * they are tested away from Compose.
 */
class IsoBusTest {
  // -------------------------------------------------------------------------
  // Which machine the panel follows
  // -------------------------------------------------------------------------

  @Test
  fun autoFollowsTheFirstMachineWithASection() {
    val rig =
      Vehicle(
        name = "Tractor",
        implement =
        listOf(
          Implement(position = "FRONT", name = "Weight"),
          Implement(position = "BACK", name = "Mixer", mixer = mixer()),
        ),
      )
    assertEquals("Mixer", isoBusMachine(rig, null)?.name)
  }

  @Test
  fun autoReachesDownTheHitchChain() {
    // The mixer is behind a dolly, so it is not the rig's own BACK implement — a search that only
    // looked one level down would report nothing on the bus.
    val rig =
      Vehicle(
        name = "Tractor",
        implement =
        listOf(
          Implement(
            position = "BACK",
            name = "Dolly",
            implement = listOf(Implement(position = "BACK", name = "Mixer", mixer = mixer())),
          ),
        ),
      )
    assertEquals("Mixer", isoBusMachine(rig, null)?.name)
  }

  @Test
  fun autoFindsASelfPropelledMachineOnTheVehicleItself() {
    // A self-propelled mixer *is* the vehicle; there is no implement to look at.
    val rig = Vehicle(name = "SelfLine", mixer = mixer())
    assertEquals("SelfLine", isoBusMachine(rig, null)?.name)
  }

  @Test
  fun autoReportsNothingWhenNoMachineHasASection() {
    val rig = Vehicle(name = "Tractor", implement = listOf(Implement(position = "BACK", name = "Plough")))
    assertNull(isoBusMachine(rig, null))
  }

  @Test
  fun aNamedSlotPinsTheTileToThatPositionEvenWhenItIsEmpty() {
    // Not a fallback to whatever else is on the rig: a tile placed on FRONT says "nothing attached to
    // front" rather than silently swapping in the mixer hanging off the back.
    val rig =
      Vehicle(name = "Tractor", implement = listOf(Implement(position = "BACK", name = "Mixer", mixer = mixer())))
    assertNull(isoBusMachine(rig, RigSlot.FRONT))
    assertEquals("Mixer", isoBusMachine(rig, RigSlot.REAR)?.name)
    assertEquals("Tractor", isoBusMachine(rig, RigSlot.VEHICLE)?.name)
  }

  // -------------------------------------------------------------------------
  // How much is still missing
  // -------------------------------------------------------------------------

  @Test
  fun theShortfallAccountsForItsOwnEffectOnTheLoad() {
    // 1000 l of hay in a 4000 l load is 25%, against a 40% minimum. The naive `0.40*4000 - 1000` says
    // 600 l — but adding 600 l makes the load 4600 and the hay 1600, which is 34.8%, still short. The
    // real answer is 1000 l: 2000 of 5000 is exactly 40%.
    val hay = ingredient("Hay", min = 40, max = 60, value = 1000.0)
    val silage = ingredient("Silage", min = 20, max = 60, value = 3000.0)
    assertEquals(1000, shortfall(mixer(hay, silage), hay))
  }

  @Test
  fun theShortfallActuallyLandsInsideTheWindow() {
    val hay = ingredient("Hay", min = 40, max = 60, value = 1000.0)
    val silage = ingredient("Silage", min = 20, max = 60, value = 3000.0)
    val m = mixer(hay, silage)

    val added = shortfall(m, hay)!!.toDouble()
    val topped =
      mixer(hay.copy(value = hay.value + added), silage)
    assertEquals(0.40, topped.shareOf(topped.ingredients.first()), 0.0001)
  }

  @Test
  fun anIngredientAlreadyInsideItsWindowIsNotShort() {
    val hay = ingredient("Hay", min = 20, max = 60, value = 1000.0)
    val silage = ingredient("Silage", min = 20, max = 60, value = 3000.0)
    assertNull(shortfall(mixer(hay, silage), hay))
  }

  @Test
  fun anIngredientOverItsWindowIsNotShortEither() {
    // Over-max is fixed by adding *something else*, so this ingredient has nothing to say about it.
    val hay = ingredient("Hay", min = 20, max = 40, value = 3000.0)
    val silage = ingredient("Silage", min = 20, max = 60, value = 1000.0)
    assertNull(shortfall(mixer(hay, silage), hay))
  }

  @Test
  fun anEmptyWagonIsNotShortOfAnything() {
    // Every ingredient reads 0% in an empty tub, and none of that is a problem to solve.
    val hay = ingredient("Hay", min = 40, max = 60, value = 0.0)
    val silage = ingredient("Silage", min = 40, max = 60, value = 0.0)
    assertNull(shortfall(mixer(hay, silage), hay))
  }

  @Test
  fun anIngredientThatMustBeTheWholeLoadCannotBeToppedUp() {
    // A 100% minimum has no solution — `1 - min` is zero, and the naive arithmetic would divide by it.
    val only = ingredient("Silage", min = 100, max = 100, value = 100.0)
    val other = ingredient("Hay", min = 0, max = 0, value = 900.0)
    assertNull(shortfall(mixer(only, other), only))
  }

  // -------------------------------------------------------------------------
  // The engine's refusals
  // -------------------------------------------------------------------------

  @Test
  fun everyDischargeRefusalHasWordsOfItsOwn() {
    // A `when` over the enum, so a reason added to the model breaks the build rather than falling
    // through to a default that would show the driver a blank chip at the trough.
    val phrases = DischargeReason.entries.map { refusalOf(English, it) }
    assertEquals(DischargeReason.entries.size, phrases.toSet().size, "each reason gets its own words")
    assertTrue(phrases.none { it.isBlank() })
  }

  // -------------------------------------------------------------------------
  // The control group a tap steps to
  // -------------------------------------------------------------------------

  @Test
  fun theGroupCycleWrapsThroughWhatTheMachineCanActuallyReach() {
    // `available` is not `names`: a group whose moving tools are inactive has no sub-selection, so
    // stepping onto it would send a command the mod can only drop. Cycling `names` instead would put
    // a dead step in the middle of the loop.
    val group =
      ControlGroup(current = 1, names = listOf("Boom", "Grab", "Legs"), available = listOf(1, 3))
    assertEquals(3, nextControlGroup(group))
    assertEquals(1, nextControlGroup(group.copy(current = 3)), "and wraps back to the first")
  }

  @Test
  fun declaredGroupsWithNoAvailabilityAreNotAStep() {
    // No availability is a pre-20 export AND a machine whose every group is currently unreachable —
    // the wire does not tell them apart. Cycling `names` would give the second a tap the mod can only
    // drop, and the first never had one; both keep the label.
    val group = ControlGroup(current = 1, names = listOf("Boom", "Grab"))
    assertNull(nextControlGroup(group))
    assertNull(nextControlGroup(group.copy(current = 2)))
  }

  @Test
  fun aMachineWithOneReachableGroupHasNothingToStepTo() {
    assertNull(nextControlGroup(ControlGroup(current = 1, names = listOf("Boom"), available = listOf(1))))
    // Three declared but only one reachable is still nothing to step to.
    assertNull(nextControlGroup(ControlGroup(current = 2, names = listOf("A", "B", "C"), available = listOf(2))))
    assertNull(nextControlGroup(ControlGroup()))
  }

  @Test
  fun withNoGroupActiveTheFirstTapNamesTheFirstOne() {
    // `current` is 0 while the machine is not the selected one, and the command selects the machine
    // and the group together — so stepping from nowhere has to land somewhere real.
    val group = ControlGroup(current = 0, names = listOf("Boom", "Grab"), available = listOf(1, 2))
    assertEquals(1, nextControlGroup(group))
  }

  @Test
  fun aWorkModeTapStepsToTheNextModeAndWraps() {
    val mode = WorkMode(current = 1, count = 4, canChange = true)
    assertEquals(2, nextWorkMode(mode))
    assertEquals(1, nextWorkMode(mode.copy(current = 4)), "and wraps back to the first, as the game's key does")
  }

  @Test
  fun aWorkModeTheEngineWouldNotChangeHasNoTap() {
    // Refused (folded, lowered on a raised-only tool) and unknown (an export from before 25) alike.
    assertNull(nextWorkMode(WorkMode(current = 1, count = 4, canChange = false)))
    assertNull(nextWorkMode(WorkMode(current = 1, count = 4)))
    assertNull(nextWorkMode(WorkMode(current = 1, count = 1, canChange = true)), "one mode is nothing to step to")
  }

  // -------------------------------------------------------------------------
  // Which two machines make up a harvesting rig
  // -------------------------------------------------------------------------

  @Test
  fun theCombineScreenIsResolvedFromTheWholeRigNotFromTheSelection() {
    // The forage-harvester capture's shape: the game has the HEADER selected mid-pass, not the
    // machine pulling it. Resolving off the selected node alone would leave the screen blank on
    // exactly the rig it exists for.
    val header = Implement(position = "FRONT", name = "JD 390 Plus", cutter = Cutter(working = true))
    val rig = Vehicle(name = "JD 9900", harvest = Harvest(filling = true), implement = listOf(header))

    val resolved = assertNotNull(combineRigOf(rigMachines(rig)))
    assertEquals("JD 9900", resolved.combine?.name)
    assertEquals("JD 390 Plus", resolved.header?.name)
    // And both nodes carry a section, so tapping between them keeps the same screen up.
    assertTrue(rigMachines(rig).all { it.hasSection })
  }

  @Test
  fun aHeaderWithNoCombineBehindItStillOpensTheScreen() {
    // A header parked on its own, or a rig whose combine the walk has not reached: half a pair is
    // still worth a screen, and every readout on it is independently nullable.
    val rig = Vehicle(name = "Tractor", implement = listOf(Implement(name = "Header", cutter = Cutter())))
    val resolved = assertNotNull(combineRigOf(rigMachines(rig)))
    assertNull(resolved.combine)
    assertNull(resolved.harvest)
    assertNull(resolved.tank)
    assertEquals("Header", resolved.header?.name)
  }

  @Test
  fun aRigWithNothingHarvestingHasNoCombineScreen() {
    assertNull(combineRigOf(rigMachines(Vehicle(name = "Tractor"))))
  }

  @Test
  fun theGrainTankIsFoundByWhatTheCombineSaysItIsTaking() {
    // A harvester carries more than one fill unit, and only one of them is the grain bin. Taking the
    // first would have drawn whichever the mod happened to list first as the load.
    val additive = FillUnit(type = "SILAGE_ADDITIVE", value = 13f, capacity = 20, fillLevelPercentage = 67)
    val grain = FillUnit(type = "SOYBEAN", value = 9525f, capacity = 11000, fillLevelPercentage = 87)
    val rig =
      Vehicle(
        name = "T670",
        harvest = Harvest(fillType = "SOYBEAN"),
        fillUnits = FillUnits(listOf(additive, grain)),
      )
    assertEquals("SOYBEAN", combineRigOf(rigMachines(rig))?.tank?.type)
  }

  @Test
  fun aBufferCombineHasNoTankAtAll() {
    // The 9900i's only fill unit is its silage-additive tank. Drawing that as the grain level would
    // be a picture of the wrong thing — and a full additive tank on an empty machine reads as a
    // machine that cannot unload.
    val rig =
      Vehicle(
        name = "JD 9900",
        harvest = Harvest(bufferCombine = true, fillType = "CHAFF"),
        fillUnits = FillUnits(listOf(FillUnit(type = "SILAGE_ADDITIVE", capacity = 20, fillLevelPercentage = 67))),
      )
    assertNull(combineRigOf(rigMachines(rig))?.tank)
  }

  @Test
  fun everythingTheMachineCarriesBesidesTheGrainIsStillShown() {
    // The panel's generic fill-unit block stands down on any machine with a section, so whatever the
    // section does not draw itself has to be drawn here or it leaves the screen. The forage harvester
    // is the sharp case: its silage-additive tank is its ONLY unit, and the section draws no bin.
    val additive = FillUnit(type = "SILAGE_ADDITIVE", value = 13f, capacity = 20, fillLevelPercentage = 67)
    val forage =
      Vehicle(
        name = "JD 9900",
        harvest = Harvest(bufferCombine = true, fillType = "CHAFF"),
        fillUnits = FillUnits(listOf(additive)),
      )
    assertEquals(listOf("SILAGE_ADDITIVE"), combineRigOf(rigMachines(forage))?.otherUnits?.map { it.type })

    // And on a combine it is everything except the bin the section already drew.
    val grain = FillUnit(type = "SOYBEAN", value = 9525f, capacity = 11000, fillLevelPercentage = 87)
    val combine =
      Vehicle(name = "T670", harvest = Harvest(fillType = "SOYBEAN"), fillUnits = FillUnits(listOf(additive, grain)))
    assertEquals(listOf("SILAGE_ADDITIVE"), combineRigOf(rigMachines(combine))?.otherUnits?.map { it.type })
  }

  @Test
  fun theCutWidthComesOffTheHeaderNotOffTheStrawBehindTheMachine() {
    // The combine's own areas are the swath and the chopper spread — one a fraction of the cut, the
    // other deliberately wider than it. Neither is the width of anything the machine cut.
    val header =
      Implement(
        name = "Cressoni CRX 7.20",
        cutter = Cutter(),
        workAreas = listOf(WorkArea(type = "CUTTER", width = 7.2f)),
      )
    val rig =
      Vehicle(
        name = "T670",
        harvest = Harvest(),
        workAreas = listOf(WorkArea(type = "COMBINESWATH", width = 1f), WorkArea(type = "COMBINECHOPPER", width = 7f)),
        implement = listOf(header),
      )
    assertEquals(7.2f, combineRigOf(rigMachines(rig))?.cutWidth)
  }

  // -------------------------------------------------------------------------
  // The capacity mods
  // -------------------------------------------------------------------------

  @Test
  fun theFiguresComeFromWhicheverCapacityModIsInstalled() {
    assertNull(Harvest().figures)

    val xp = assertNotNull(Harvest(combineXp = CombineXp(throughput = 43.8, load = 0.55)).figures)
    assertEquals(43.8, xp.throughput)
    assertFalse(xp.engineLoad)

    val rh =
      assertNotNull(Harvest(realisticHarvesting = RealisticHarvesting(load = 0.85, speedLimit = 6.4)).figures)
    assertEquals(0.85, rh.load)
    assertEquals(6.4, rh.speedLimit)
    // The bar has to say which of the two it is drawing.
    assertTrue(rh.engineLoad)
  }

  @Test
  fun everyStageOfAClogReadsDifferentlyWithoutItsColour() {
    assertEquals("Clogging 40%", clogLabel(English, HarvesterClog(ClogState.BUILDING, 40.0)))
    assertEquals("Slipping 70%", clogLabel(English, HarvesterClog(ClogState.SLIPPING, 70.0)))
    assertEquals("Jammed", clogLabel(English, HarvesterClog(ClogState.JAMMED, 100.0)))
    // Clearing a jam is watched by its percentage, so reversing says that instead of the stage.
    assertEquals("Reversing 80%", clogLabel(English, HarvesterClog(ClogState.JAMMED, 80.0, reversing = true)))
    // A stage from a newer mod is not guessed at.
    assertNull(clogLabel(English, HarvesterClog(state = null, level = 50.0)))
  }

  // -------------------------------------------------------------------------
  // Why the straw control is dead
  // -------------------------------------------------------------------------

  @Test
  fun theStrawRefusalIsOnlyGivenWhenTheEngineActuallyRefuses() {
    val both = Harvest(swathAvailable = true, chopperAvailable = true)

    // The one case with an explanation: the machine offers both and the engine still says no, which
    // can only be the crop.
    assertEquals("This crop leaves no straw", strawRefusal(English, both.copy(canToggleSwath = false)))
    assertNull(strawRefusal(English, both.copy(canToggleSwath = true)))

    // **Null is not false.** An export from before mod version 22 never answered the question, so the
    // control is inert for want of an answer rather than because the crop was refused — claiming a
    // reason there would be inventing one.
    assertNull(strawRefusal(English, both))

    // A machine that offers only one of the two never had a choice to explain.
    assertNull(strawRefusal(English, Harvest(swathAvailable = true, canToggleSwath = false)))
    assertNull(strawRefusal(English, Harvest(chopperAvailable = true, canToggleSwath = false)))
    assertNull(strawRefusal(English, null))
  }

  // -------------------------------------------------------------------------
  // Formatting
  // -------------------------------------------------------------------------

  @Test
  fun massDropsToKilogramsBelowATonne() {
    assertEquals("640 kg", en.formatTonnes(0.64))
    assertEquals("1.0 t", en.formatTonnes(1.0))
    assertEquals("12.8 t", en.formatTonnes(12.75))
  }

  @Test
  fun theMixCountdownLosesItsDecimalOnceItIsNotWorthWatching() {
    assertEquals("3.2s", en.formatSeconds(3200))
    assertEquals("0.0s", en.formatSeconds(0))
    assertEquals("45s", en.formatSeconds(45_000))
  }

  @Test
  fun anImplementCarriesItsHitchStrapsAndResetOntoTheScreen() {
    val trailer =
      Implement(
        position = "BACK",
        hitch = Hitch(position = 85, min = 10, max = 90),
        tensionBelts = TensionBelts(fastened = 1, count = 3),
        broken = true,
      ).isoBus()
    assertEquals(85, trailer.hitch?.position)
    assertEquals(3, trailer.tensionBelts?.count)
    assertTrue(trailer.broken)
    // The vehicle is what the hitching is done to: it hangs off nothing.
    assertNull(Vehicle(tensionBelts = TensionBelts(0, 2)).isoBus().hitch)
  }

  @Test
  fun theStrapsSayAWordWhereOneFitsAndACountOtherwise() {
    assertEquals("Strapped", strapsLabel(English, TensionBelts(fastened = 3, count = 3)))
    assertEquals("Unstrapped", strapsLabel(English, TensionBelts(fastened = 0, count = 3)))
    assertEquals("Straps 2/3", strapsLabel(English, TensionBelts(fastened = 2, count = 3)))
    assertEquals("Hitch 85%", hitchLabel(English, Hitch(position = 85)))
  }
}
