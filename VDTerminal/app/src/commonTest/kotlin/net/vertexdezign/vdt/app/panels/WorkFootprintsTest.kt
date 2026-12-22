package net.vertexdezign.vdt.app.panels

import net.vertexdezign.vdt.model.Implement
import net.vertexdezign.vdt.model.Vehicle
import net.vertexdezign.vdt.model.WorkArea
import kotlin.test.Test
import kotlin.test.assertEquals

/** Which work areas the map draws under the machine (issue #202). */
class WorkFootprintsTest {
  private val shape = listOf(0.4f, 0.4f, 0.5f, 0.4f, 0.4f, 0.5f)

  private fun drawn(vararg areas: WorkArea) =
    workFootprints(Vehicle(implement = listOf(Implement(workAreas = areas.toList())))).map { it.index }

  @Test
  fun aRaisedToolIsStillDrawn() {
    assertEquals(listOf(1), drawn(WorkArea(index = 1, shape = shape)))
  }

  @Test
  fun anAreaThatCouldNotWorkIsNot() {
    for (reason in listOf("FOLDED", "EMPTY", "FILL_TYPE")) {
      assertEquals(
        listOf(1),
        drawn(
          WorkArea(index = 1, active = true, shape = shape),
          WorkArea(index = 2, unavailable = reason, shape = shape),
        ),
        reason,
      )
    }
  }

  @Test
  fun neitherIsStrawNorAnAreaWithoutAPlace() {
    assertEquals(
      emptyList(),
      drawn(WorkArea(index = 1, type = "COMBINECHOPPER", active = true, shape = shape), WorkArea(index = 2)),
    )
  }
}
