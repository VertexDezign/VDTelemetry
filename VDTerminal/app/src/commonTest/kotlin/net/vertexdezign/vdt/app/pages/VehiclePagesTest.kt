package net.vertexdezign.vdt.app.pages

import com.russhwolf.settings.MapSettings
import net.vertexdezign.vdt.app.layout.tiles
import net.vertexdezign.vdt.app.widgets.WidgetSettings
import net.vertexdezign.vdt.model.MachineModel
import net.vertexdezign.vdt.model.VdtData
import net.vertexdezign.vdt.model.Vehicle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pages per vehicle: which are there, which one opens, and copying them from one vehicle to another. */
class VehiclePagesTest {
  private val fendt = PageVehicle("data/fendt.xml", "Fendt 720 Vario")
  private val claas = PageVehicle("data/claas.xml", "CLAAS LEXION 6900")
  private val onFoot = Situation(inVehicle = false)
  private val inFendt = Situation(inVehicle = true, fendt)
  private val inClaas = Situation(inVehicle = true, claas)

  private val settings = MapSettings()
  private val store = PageStore(settings)
  private val pages get() = store.pages.value

  private fun visible(situation: Situation) = pages.visibleIn(situation).map { it.id }

  /** A copy of the seeded vehicle page for [vehicle], which it opens. */
  private fun ownPage(vehicle: PageVehicle): Page {
    val page = store.copyForVehicle("vehicle", vehicle)!!
    store.setDefault(page.id, vehicle, true)
    return pages.first { it.id == page.id }
  }

  @Test
  fun theSituationTakesTheModelAndSurvivesAnOlderMod() {
    val model = MachineModel(fendt.key, fendt.name)
    assertEquals(inFendt, Situation.of(VdtData(vehicle = Vehicle(name = "Fendt 720 Vario (Helper A)", model = model))))
    assertEquals(Situation(inVehicle = true), Situation.of(VdtData(vehicle = Vehicle(name = "Fendt 720 Vario"))))
    assertEquals(onFoot, Situation.of(VdtData()))
  }

  @Test
  fun aVehiclesPageIsOnlyThereInThatVehicle() {
    val own = ownPage(fendt)
    assertTrue(own.id in visible(inFendt))
    for (other in listOf(inClaas, onFoot, Situation(inVehicle = true))) {
      assertEquals(listOf("vehicle", "farm", "pillar"), visible(other), "$other")
    }
  }

  @Test
  fun theDefaultOpensBeforeThePageForEveryVehicle() {
    val own = ownPage(fendt)
    assertEquals(own.id, pages.autoPage(inFendt)?.id)
    assertEquals("vehicle", pages.autoPage(inClaas)?.id)
    assertEquals("farm", pages.autoPage(onFoot)?.id)
  }

  @Test
  fun aPageForEveryoneCanBeAVehiclesDefault() {
    store.setDefault("pillar", claas, true)
    assertEquals("pillar", pages.autoPage(inClaas)?.id)
    assertEquals("vehicle", pages.autoPage(inFendt)?.id)
  }

  @Test
  fun aVehiclesOwnPageThatIsNotItsDefaultDoesNotOpenByItself() {
    store.setVehicle("vehicle", fendt) // still set to auto-show in any vehicle
    assertNull(pages.autoPage(inFendt))
  }

  @Test
  fun aVehicleHasOneDefault() {
    store.setDefault("pillar", fendt, true)
    store.setDefault("farm", fendt, true)
    assertEquals(listOf("farm"), pages.filter { fendt.key in it.defaultFor }.map { it.id })
    store.setDefault("farm", fendt, false)
    assertTrue(pages.none { fendt.key in it.defaultFor })
  }

  @Test
  fun givingAPageToOneVehicleEndsItsBeingTheDefaultOfOthers() {
    store.setDefault("pillar", fendt, true)
    store.setDefault("pillar", claas, true)
    store.setVehicle("pillar", fendt)
    assertEquals(listOf(fendt.key), pages.first { it.id == "pillar" }.defaultFor)
  }

  @Test
  fun changingVehiclesSwitchesOnlyToAnotherPage() {
    val own = ownPage(fendt)
    assertEquals(own.id, pages.autoSwitch(inClaas, inFendt)?.id)
    assertEquals("vehicle", pages.autoSwitch(inFendt, inClaas)?.id)
    // Two vehicles with the same page: whatever is open stays.
    assertNull(pages.autoSwitch(inClaas, Situation(inVehicle = true)))
    // Getting in always switches, as does the first frame.
    assertEquals("vehicle", pages.autoSwitch(onFoot, inClaas)?.id)
    assertEquals("vehicle", pages.autoSwitch(null, inClaas)?.id)
  }

  @Test
  fun gettingInSwitchesEvenToThePageThatOpensOnFoot() {
    store.setDefault("farm", claas, true)
    assertEquals("farm", pages.autoSwitch(onFoot, inClaas)?.id)
  }

  @Test
  fun editingTheDefaultOpensNothingAndIsWhatAProfileIsHeldAgainst() {
    val opener = AutoOpener()
    assertEquals("vehicle", opener.next(pages, inClaas, 0)?.id)

    store.setDefault("pillar", claas, true)
    assertNull(opener.next(pages, inClaas, 0))
    // A profile that opens the same page: whatever is on screen stays.
    assertNull(opener.next(pages, inClaas, 1))

    // One that opens another.
    store.setDefault("farm", claas, true)
    assertEquals("farm", opener.next(pages, inClaas, 2)?.id)
  }

  @Test
  fun leavingADisplayCountsAsArriving() {
    val opener = AutoOpener()
    opener.next(pages, inClaas, 0)
    assertNull(opener.next(pages, null, 0))
    assertEquals("vehicle", opener.next(pages, inClaas, 0)?.id)
  }

  @Test
  fun aCopyIsApartFromTheOriginalButLooksTheSame() {
    val original = pages.first { it.id == "vehicle" }
    settings.putString("vdt.widget.veh-map.groundLayer", "soil")

    val copy = store.copyForVehicle("vehicle", fendt)!!

    assertEquals(fendt.name, copy.title)
    assertEquals(
      original.landscape.tiles.map { it.widgetId to it.config },
      copy.landscape.tiles.map {
        it.widgetId to
          it.config
      },
    )
    val originals = original.layouts.flatMap { it.tiles }.map { it.instanceId }.toSet()
    val copied = copy.layouts.flatMap { it.tiles }.map { it.instanceId }.toSet()
    assertTrue(originals.intersect(copied).isEmpty())
    // Still one tile in both arrangements.
    assertEquals(originals.size, copied.size)
    val map = copy.landscape.tiles.first { it.widgetId == "map" }
    assertEquals("soil", WidgetSettings(settings, map.instanceId).getString("groundLayer", "none"))
    store.remove(copy.id)
    assertEquals("soil", WidgetSettings(settings, "veh-map").getString("groundLayer", "none"))
  }

  @Test
  fun anotherVehiclesPagesAreCopiedWithItsDefault() {
    val first = ownPage(fendt)
    val second = store.copyForVehicle("farm", fendt)!!
    store.update(second.copy(title = "Work"))

    val copies = store.copyVehicle(fendt.key, claas)

    // The page named after the one vehicle is named after the other; a name of the player's stays.
    assertEquals(listOf(claas.name, "Work"), copies.map { it.title })
    assertEquals(copies.first().id, pages.autoPage(inClaas)?.id)
    assertEquals(first.id, pages.autoPage(inFendt)?.id)
    assertEquals(copies.map { it.id }, visible(inClaas) - setOf("vehicle", "farm", "pillar"))
  }

  @Test
  fun copyingLeavesADefaultTheVehicleHasAlone() {
    ownPage(fendt)
    store.setDefault("pillar", claas, true)
    store.copyVehicle(fendt.key, claas)
    assertEquals("pillar", pages.autoPage(inClaas)?.id)
  }

  @Test
  fun copyingTakesOverADefaultThatIsEveryonesPage() {
    store.copyForVehicle("vehicle", fendt)
    store.setDefault("pillar", fendt, true)
    store.copyVehicle(fendt.key, claas)
    assertEquals("pillar", pages.autoPage(inClaas)?.id)
    assertEquals("pillar", pages.autoPage(inFendt)?.id)
  }

  @Test
  fun sourcesAreTheOtherVehiclesWithPagesOfTheirOwn() {
    ownPage(fendt)
    ownPage(claas)
    assertEquals(listOf(claas), pages.pageSources(fendt).map { it.vehicle })
    assertEquals(listOf(claas, fendt), pages.pageSources(null).map { it.vehicle })
  }

  @Test
  fun aPagesVehicleSurvivesAReloadAndAProfile() {
    val own = ownPage(fendt)
    assertEquals(own, PageStore(settings).pages.value.first { it.id == own.id })
    assertEquals(own, assertNotNull(store.read(store.export())).first { it.id == own.id })
  }
}
