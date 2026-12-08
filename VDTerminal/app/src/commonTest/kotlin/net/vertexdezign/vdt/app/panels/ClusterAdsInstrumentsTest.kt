package net.vertexdezign.vdt.app.panels

import net.vertexdezign.vdt.app.i18n.en.English
import net.vertexdezign.vdt.model.Ads
import net.vertexdezign.vdt.model.AdsFuel
import net.vertexdezign.vdt.model.AdsHydraulicFlow
import net.vertexdezign.vdt.model.AdsHydraulicOil
import net.vertexdezign.vdt.model.AdsHydraulicPressure
import net.vertexdezign.vdt.model.AdsHydraulics
import net.vertexdezign.vdt.model.Motor
import net.vertexdezign.vdt.model.MotorState
import net.vertexdezign.vdt.model.Temperatur
import net.vertexdezign.vdt.model.Vehicle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Advanced Damage System 0.12's dashboard instruments: hydraulic oil, flow, pressure, fuel, fan. */
class ClusterAdsInstrumentsTest {
  private val coolant = Motor(temperatur = Temperatur(value = 88, min = 20, max = 120))

  private fun oil(value: Int, warnAt: Float? = 80f, critAt: Float? = 100f) = Vehicle(
    motor = coolant,
    ads = Ads(hydraulics = AdsHydraulics(oil = AdsHydraulicOil(Temperatur(value, 20, 120, "°C"), warnAt, critAt))),
  )

  @Test
  fun theHydraulicOilBarComesAfterTheOtherTwoTemperatures() {
    val vehicle = oil(60).let {
      it.copy(ads = it.ads?.copy(transmissionTemperatur = Temperatur(value = 70, min = 20, max = 120)))
    }
    assertEquals(listOf("TEMP", "TRANS", "HYD"), levelsOf(English, vehicle).map { it.label })
    val icons = levelsOf(English, vehicle).map { it.icon }
    assertEquals(icons.toSet().size, icons.size, "three thermometers nobody could tell apart")
  }

  @Test
  fun theHydraulicOilBarTurnsWhereAdsSays() {
    // A separate circuit: ADS warns at 80 and goes critical at 100 — earlier than the strip's own
    // bands, which would have said nothing until 95.
    assertEquals(LevelState.Fine, levelsOf(English, oil(79)).last().state)
    assertEquals(LevelState.Watch, levelsOf(English, oil(80)).last().state)
    assertEquals(LevelState.Trouble, levelsOf(English, oil(100)).last().state)
    // The red zone on the frame moves with it: from 100 on a 20..120 gauge is the top fifth.
    assertEquals(0.8f, levelsOf(English, oil(60)).last().troubleAt)
  }

  @Test
  fun withoutAdsThresholdsTheHydraulicBarKeepsTheStripsBands() {
    val plain = levelsOf(English, oil(100, warnAt = null, critAt = null)).last()
    assertEquals(levelsOf(English, Vehicle(motor = coolant)).single().troubleAt, plain.troubleAt)
    assertEquals(LevelState.Watch, plain.state)
  }

  @Test
  fun theStripsRedBandDoesNotSwallowAWarningAdsGaveAboveIt() {
    // Warning at 115 and no critical point: the strip's own red band (from 110) would turn the bar
    // red before ADS's warning was ever reached.
    assertEquals(LevelState.Fine, levelsOf(English, oil(112, warnAt = 115f, critAt = null)).last().state)
    assertEquals(LevelState.Watch, levelsOf(English, oil(116, warnAt = 115f, critAt = null)).last().state)
    // A warning below the strip's red band keeps it.
    assertEquals(LevelState.Trouble, levelsOf(English, oil(112, warnAt = 80f, critAt = null)).last().state)
  }

  @Test
  fun onlyABarThatBringsItsOwnWarningPointMarksIt() {
    // Nothing else on the strip says where ADS's warning starts: the amber is a hue.
    assertTrue(levelsOf(English, oil(60)).last().watchMarked)
    assertFalse(levelsOf(English, oil(60, warnAt = null, critAt = null)).last().watchMarked)
    assertFalse(levelsOf(English, Vehicle(motor = coolant)).single().watchMarked)
  }

  @Test
  fun aGaugePastItsWarningSaysSoToTheScreenReader() {
    assertEquals("HYD, warning", English.spoken("HYD", levelsOf(English, oil(85)).last().state))
    val flagged = pressureGauge(English, AdsHydraulicPressure(190, 210, true))
    assertTrue(flagged.description.endsWith(", warning"), flagged.description)
    val fine = pressureGauge(English, AdsHydraulicPressure(25, 210, false, "bar"))
    assertEquals("Hydraulic pressure 25 of 210 bar", fine.description)
  }

  @Test
  fun aFlowFallingShortIsATickBeyondTheFill() {
    val gauge = flowGauge(English, AdsHydraulicFlow(value = 30f, demand = 60f, max = 120f, unit = "l/min"))
    assertEquals(0.25f, gauge.fraction)
    assertEquals(0.5f, gauge.tick)
    assertTrue(gauge.tick!! > gauge.fraction!!, "short must be a shape, not only a colour")
    assertEquals(LevelState.Watch, gauge.state)
    assertEquals("30.0", gauge.digits)
    assertEquals("/120 l/min", gauge.scale)
  }

  @Test
  fun aDemandBeyondThePumpIsPinnedAtTheEndAndDrawnLonger() {
    val gauge = flowGauge(English, AdsHydraulicFlow(value = 118f, demand = 150f, max = 120f))
    assertEquals(1f, gauge.tick)
    assertTrue(gauge.tickBeyond)
    assertEquals(LevelState.Trouble, gauge.state)
  }

  @Test
  fun aCoveredFlowIsFine() {
    val gauge = flowGauge(English, AdsHydraulicFlow(value = 60f, demand = 60f, max = 120f))
    assertEquals(LevelState.Fine, gauge.state)
    assertFalse(gauge.tickBeyond)
  }

  @Test
  fun aPumpAdsCouldNotRateShowsItsFigureButNoFill() {
    val gauge = flowGauge(English, AdsHydraulicFlow(value = 12.4f, demand = 15f, unit = "l/min"))
    assertNull(gauge.fraction)
    assertNull(gauge.tick)
    assertEquals("12.4", gauge.digits)
    assertEquals("l/min", gauge.scale)
  }

  @Test
  fun theRingsFollowTheReadingsWithAdsHalfSecondLag() {
    // One time constant covers ~63% of the way, as ADS's first-order lag does.
    assertEquals(63.2f, lagStep(0f, 100f, dtMs = READING_LAG_MS, step = 0.1f), 0.1f)
    // A loader starting to lift: 0 -> 80 l/min is not on the ring after one 60 fps frame.
    assertTrue(lagStep(0f, 80f, dtMs = 16f, step = 0.1f) < 3f)
    // No time passed, no movement.
    assertEquals(10f, lagStep(10f, 80f, dtMs = 0f, step = 0.1f))
  }

  @Test
  fun theLagSnapsOntoTheReadingWithinHalfADisplayStep() {
    // So a pressure ring still reaches full relief rather than creeping towards it for ever.
    assertEquals(210f, lagStep(209.6f, 210f, dtMs = 16f, step = 1f))
    assertTrue(lagStep(205f, 210f, dtMs = 16f, step = 1f) < 210f)
    // And it settles on a steady reading in finite time.
    var shown = 0f
    var frames = 0
    while (shown != 120f && frames < 1000) {
      shown = lagStep(shown, 120f, dtMs = 16f, step = 0.1f)
      frames++
    }
    assertEquals(120f, shown)
  }

  @Test
  fun pressureIsTroubleAtTheReliefAndWatchOnAdsFlag() {
    assertEquals(LevelState.Trouble, pressureGauge(English, AdsHydraulicPressure(210, 210, true)).state)
    assertEquals(1f, pressureGauge(English, AdsHydraulicPressure(210, 210, true)).fraction)
    assertEquals(LevelState.Watch, pressureGauge(English, AdsHydraulicPressure(190, 210, true)).state)
    assertEquals(LevelState.Fine, pressureGauge(English, AdsHydraulicPressure(25, 210, false)).state)
  }

  @Test
  fun theConsumptionTileKeepsItsThreeLinesAndDashesAMissingFigure() {
    val lines = consumptionLines(English, AdsFuel(current = 43.4f, average = 41f, unit = "l/h", areaUnit = "l/ha"))
    assertEquals(listOf("NOW", "AVG", "PER HA"), lines.map { it.label })
    assertEquals(listOf("43.4", "41.0", NO_FIGURE), lines.map { it.digits })
    assertEquals("l/ha", lines.last().unit)
  }

  @Test
  fun theFanReversalLampIsAbsentWithoutTheFanAndLitWhileItRuns() {
    assertNull(Telltale.FanReversal.stateIn(Vehicle(ads = Ads())))
    val idle = Vehicle(ads = Ads(fanReversal = false))
    assertEquals(false, Telltale.FanReversal.stateIn(idle))
    val running = Vehicle(ads = Ads(fanReversal = true))
    assertEquals(true, Telltale.FanReversal.stateIn(running))
    // Steady: a flash on this band is a signal or a critical fault (see ClusterTest).
    assertFalse(Telltale.FanReversal.blinksIn(running))
    // It reports a cycle, not a bulb: the starter does not light it.
    assertFalse(Telltale.FanReversal.bulbChecked)
    assertFalse(lampCheck(Vehicle(motor = Motor(state = MotorState.ON))))
  }
}
