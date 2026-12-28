package net.vertexdezign.vdt.app.panels

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.test.Test
import kotlin.test.assertEquals

class MapLabelsTest {
  private val panel = Rect(0f, -50f, 100f, 50f)

  private fun label(
    name: String,
    x: Float,
    priority: MapLabelPriority,
    weight: Float = 0f,
    y: Float = 0f,
    under: MapLabel<String>? = null,
  ) = MapLabel(name, Rect(Offset(x, y), Size(20f, 10f)), priority, weight, under)

  private fun placed(vararg labels: MapLabel<String>) = placeLabels(labels.toList(), panel).map { it.content }

  @Test
  fun theMoreImportantOfTwoOverlappingLabelsStays() {
    val poi = label("poi", 0f, MapLabelPriority.Place)
    val field = label("field", 10f, MapLabelPriority.FieldNumber)
    assertEquals(listOf("field"), placed(poi, field))
  }

  @Test
  fun labelsWithRoomAllStay() {
    val a = label("a", 0f, MapLabelPriority.Place)
    val b = label("b", 20f, MapLabelPriority.Place)
    assertEquals(listOf("a", "b"), placed(a, b), "sharing an edge is not overlapping")
  }

  @Test
  fun aDroppedLabelTakesNoRoom() {
    val field = label("field", 0f, MapLabelPriority.FieldNumber)
    val vehicle = label("vehicle", 15f, MapLabelPriority.Vehicle)
    val poi = label("poi", 30f, MapLabelPriority.Place)
    assertEquals(listOf("field", "poi"), placed(poi, vehicle, field))
  }

  @Test
  fun weightDecidesWithinAPriority() {
    val small = label("small", 0f, MapLabelPriority.FieldNumber, weight = 1f)
    val large = label("large", 10f, MapLabelPriority.FieldNumber, weight = 9f)
    assertEquals(listOf("large"), placed(small, large))
  }

  @Test
  fun aSecondLineMayTouchItsFirstButNotOutliveIt() {
    val number = label("number", 0f, MapLabelPriority.FieldNumber)
    val area = label("area", 0f, MapLabelPriority.FieldArea, y = 8f, under = number)
    assertEquals(listOf("number", "area"), placed(number, area))

    // Covers the number and not the area, which goes all the same.
    val target = label("target", 0f, MapLabelPriority.OwnDestination, y = -5f)
    assertEquals(listOf("target"), placed(number, area, target))
  }

  @Test
  fun aLabelOutsideThePanelTakesNoRoomInIt() {
    val outside = label("outside", -20f, MapLabelPriority.FieldNumber)
    val across = label("across", -10f, MapLabelPriority.Place)
    assertEquals(listOf("outside", "across"), placed(outside, across))
  }

  @Test
  fun aSecondLineInThePanelSurvivesAFirstLineOutsideIt() {
    val number = label("number", 0f, MapLabelPriority.FieldNumber, y = -60f)
    val area = label("area", 0f, MapLabelPriority.FieldArea, y = -52f, under = number)
    assertEquals(listOf("number", "area"), placed(number, area))
  }
}
