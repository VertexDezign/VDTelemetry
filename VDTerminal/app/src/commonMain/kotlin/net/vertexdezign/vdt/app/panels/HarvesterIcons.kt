package net.vertexdezign.vdt.app.panels

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import net.vertexdezign.vdt.model.HarvesterParameter

/**
 * The parts of a harvester that Realistic Harvesting adjusts, after the glyphs in its own window. Unlike the
 * filled sets beside them these are lines: slats and tines are thinner than a fill can say at 22dp.
 */
internal object HarvesterIcons {
  /** The drum over its concave: the gap between them is the setting. */
  private val Concave = part(
    "Concave",
    "M8,9.5 a4,4 0 1,0 8,0 a4,4 0 1,0 -8,0 M12,9.5 h0.01",
    "M4,11 a8,8 0 0,0 16,0 M6.6,17 l-1.4,1.6 M12,19 v2.2 M17.4,17 l1.4,1.6",
  )

  /** A belt round its two rollers: what feeds a machine that threshes nothing. */
  private val Belt = part(
    "Belt",
    "M7,7.5 h10 a4.5,4.5 0 0,1 0,9 h-10 a4.5,4.5 0 0,1 0,-9",
    "M7,12 h0.01 M17,12 h0.01 M9,4.5 v3 M15,4.5 v3 M9,16.5 v3 M15,16.5 v3",
  )

  /** A drum with its beaters. */
  private val Rotor = part(
    "Rotor",
    "M6.5,12 a5.5,5.5 0 1,0 11,0 a5.5,5.5 0 1,0 -11,0 M12,12 h0.01",
    "M12,6.5 l2.5,-3.5 M15.9,8.1 l4.2,-0.7 M17.5,12 l3.5,2.5 M15.9,15.9 l0.7,4.2 " +
      "M12,17.5 l-2.5,3.5 M8.1,15.9 l-4.2,0.7 M6.5,12 l-3.5,-2.5 M8.1,8.1 l-0.7,-4.2",
  )

  /** Three blades in a round housing. */
  private val Fan = part(
    "Fan",
    "M3,12 a9,9 0 1,0 18,0 a9,9 0 1,0 -18,0",
    "M12,12 c-3,-2 -3,-5 0,-6 c1.6,1.6 1.6,4 0,6 M12,12 c3.2,-1.6 5.8,0 5.2,3 c-2.2,0.6 -4.2,-0.8 -5.2,-3 " +
      "M12,12 c0.2,3.6 -2.6,5 -5.2,3 c0.6,-2.2 2.8,-3.2 5.2,-3",
  )

  /** Slanted slats in a frame. */
  private val UpperSieve = part("UpperSieve", "M3,6 h18", "M7,9.5 l-3,8 M12,9.5 l-3,8 M17,9.5 l-3,8 M21,9.5 l-2.5,8")

  /** The same finer, and what falls through. */
  private val LowerSieve = part(
    "LowerSieve",
    "M3,5 h18",
    "M5.5,8 l-2,5 M9.3,8 l-2,5 M13.1,8 l-2,5 M16.9,8 l-2,5 M20.7,8 l-2,5",
    "M7,17 v3.5 M12,17 v3.5 M17,17 v3.5",
  )

  /**
   * By the part's id, which the mod reuses: "feeder" is the concave's gap on a combine and the speed of a belt or
   * rollers on the others. A part of a later version of the mod gets a plain one.
   */
  fun of(part: HarvesterParameter): ImageVector = when (part.id) {
    "feeder" -> if (part.unit == "mm") Concave else Belt
    "rotor" -> Rotor
    "fan" -> Fan
    "upperSieve" -> UpperSieve
    "lowerSieve" -> LowerSieve
    else -> Icons.Filled.Tune
  }

  private fun part(name: String, vararg paths: String): ImageVector = ImageVector.Builder(
    name = "harvester.$name",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
  ).apply {
    for (path in paths) {
      addPath(
        addPathNodes(path),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
      )
    }
  }.build()
}
