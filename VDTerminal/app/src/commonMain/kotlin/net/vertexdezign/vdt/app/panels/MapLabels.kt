package net.vertexdezign.vdt.app.panels

import androidx.compose.ui.geometry.Rect

/** Which text on the map wins the room when two want the same spot, most important first. */
internal enum class MapLabelPriority {
  /** What the driver just searched for, which the map was moved to show. */
  Highlighted,

  /** Where the driver's own AutoDrive is going. */
  OwnDestination,
  FieldNumber,

  /** Vehicles, and the players in and beside them. */
  Vehicle,
  Contract,

  /** POIs and the rest of the AutoDrive network. */
  Place,
  FieldArea,
}

/**
 * One text that wants to be on the map, covering [rect] in screen px. [content] is whatever draws it.
 *
 * [weight] decides within one priority, heavier first. [under] is the label this one is a second line
 * of: it is shown only together with that line — an area without its field number belongs to nothing —
 * and may touch it, since the two are set closer than their line boxes are tall.
 */
internal class MapLabel<T>(
  val content: T,
  val rect: Rect,
  val priority: MapLabelPriority,
  val weight: Float = 0f,
  val under: MapLabel<T>? = null,
)

/**
 * The labels that fit without covering each other (issue #214): placed by priority, then weight, then
 * the order given, each dropped when it would overlap one already placed. Only text is dropped, never
 * the marker it names, and zooming in spreads the markers apart until it fits again.
 *
 * Only what shows in [panel] competes: a text wholly outside it is clipped away, so it must not cost
 * one on screen its place. It still counts as placed, since its second line may reach into the panel.
 *
 * A second line must not come before the line it is [MapLabel.under] in that order.
 */
internal fun <T> placeLabels(labels: List<MapLabel<T>>, panel: Rect): List<MapLabel<T>> {
  val placed = ArrayList<MapLabel<T>>(labels.size)
  val onScreen = ArrayList<MapLabel<T>>(labels.size)
  for (label in labels.sortedWith(compareBy<MapLabel<T>> { it.priority }.thenByDescending { it.weight })) {
    if (label.under != null && placed.none { it === label.under }) continue
    if (label.rect.overlaps(panel)) {
      if (onScreen.any { it !== label.under && it.rect.overlaps(label.rect) }) continue
      onScreen += label
    }
    placed += label
  }
  return placed
}
