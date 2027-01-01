package net.vertexdezign.vdt.control

/**
 * A lamp symbol as SVG paths on a 24x24 viewport, all fills. Here, not in the app, because the dashboard and the Stream
 * Deck plugin draw the same lamps with different tools; why they look the way they do is on the app's `ClusterIcons`.
 */
class Glyph(val layers: List<Layer>) {
  /** One filled [path], scaled first and then moved by [dx] and [dy]. */
  class Layer(
    val path: String,
    val evenOdd: Boolean = false,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val dx: Float = 0f,
    val dy: Float = 0f,
  )

  constructor(path: String, evenOdd: Boolean = false) : this(listOf(Layer(path, evenOdd)))

  companion object {
    val TurnLeft = Glyph("M13.5 3.5 L2.5 12 L13.5 20.5 L13.5 15.6 L21 15.6 L21 8.4 L13.5 8.4 Z")
    val TurnRight = Glyph("M10.5 3.5 L21.5 12 L10.5 20.5 L10.5 15.6 L3 15.6 L3 8.4 L10.5 8.4 Z")
    val Hazard = Glyph("M12 2.6 L22.6 21 L1.4 21 Z M12 7.6 L19 19 L5 19 Z", evenOdd = true)
    val HighBeam = Glyph("$LAMP $HIGH_BEAM_RAYS")
    val LowBeam = Glyph("$LAMP $LOW_BEAM_RAYS")
    val WorkFront = Glyph(listOf(tractor(dx = 25f), facingLeft("M11.5 7.5 L23 3 L23 8.8 Z")))
    val WorkRear = Glyph(listOf(tractor(dx = 18f), facingLeft("M12.5 7.5 L1 3 L1 8.8 Z")))
    val Beacon =
      Glyph(
        "M7 17 C7 11.5 9 9 12 9 C15 9 17 11.5 17 17 Z M5.2 17 H18.8 V20 H5.2 Z " +
          "M2.8 7.2 L5.2 9.6 L6.4 8.4 L4 6 Z M20 6 L17.6 8.4 L18.8 9.6 L21.2 7.2 Z M11.15 4 L11.15 6.6 L12.85 6.6 L12.85 4 Z",
      )
    val SpeedSync =
      Glyph(
        "M9.5 12 A2.5 2.5 0 1 1 14.5 12 A2.5 2.5 0 1 1 9.5 12 Z " +
          "M16.88 6.58 A7.3 7.3 0 0 1 16.88 17.42 L15.48 15.86 A5.2 5.2 0 0 0 15.48 8.14 Z " +
          "M7.12 17.42 A7.3 7.3 0 0 1 7.12 6.58 L8.52 8.14 A5.2 5.2 0 0 0 8.52 15.86 Z " +
          "M19.23 3.97 A10.8 10.8 0 0 1 19.23 20.03 L17.82 18.47 A8.7 8.7 0 0 0 17.82 5.53 Z " +
          "M4.77 20.03 A10.8 10.8 0 0 1 4.77 3.97 L6.18 5.53 A8.7 8.7 0 0 0 6.18 18.47 Z",
      )
  }
}

/** Drawn facing right, so turned about the middle of the viewport to face left like every side view here. */
private fun facingLeft(path: String) = Glyph.Layer(path, scaleX = -1f, dx = 24f)

/** The tractor at three quarters of its size, facing left, moved to leave its beam the room. */
private fun tractor(dx: Float) = Glyph.Layer(TRACTOR, evenOdd = true, scaleX = -0.75f, scaleY = 0.75f, dx = dx, dy = 5f)

/** The tractor, facing right: cab with the window knocked out, hood, and two wheels with their hubs. */
private const val TRACTOR =
  "M4.5 4 H13 V11 H21.5 V15 H4.5 Z M6.2 5.6 H11.3 V9.4 H6.2 Z " +
    "M3.2 16.5 A4.3 4.3 0 1 1 11.8 16.5 A4.3 4.3 0 1 1 3.2 16.5 Z " +
    "M5.9 16.5 A1.6 1.6 0 1 1 9.1 16.5 A1.6 1.6 0 1 1 5.9 16.5 Z " +
    "M16 17.5 A3 3 0 1 1 22 17.5 A3 3 0 1 1 16 17.5 Z " +
    "M17.9 17.5 A1.1 1.1 0 1 1 20.1 17.5 A1.1 1.1 0 1 1 17.9 17.5 Z"

/** The headlamp lens both beam lamps are built on, and the two ways light leaves it. */
private const val LAMP = "M13.5 4.8 C19.4 4.8 22 8 22 12 C22 16 19.4 19.2 13.5 19.2 Z"

private const val HIGH_BEAM_RAYS =
  "M2.2 6.6 L10.8 6.6 L10.8 5 L2.2 5 Z M2.2 9.8 L10.8 9.8 L10.8 8.2 L2.2 8.2 Z " +
    "M2.2 13 L10.8 13 L10.8 11.4 L2.2 11.4 Z M2.2 16.2 L10.8 16.2 L10.8 14.6 L2.2 14.6 Z " +
    "M2.2 19.4 L10.8 19.4 L10.8 17.8 L2.2 17.8 Z"

private const val LOW_BEAM_RAYS =
  "M10.56 4.84 L2.36 7.44 L2.84 8.96 L11.04 6.36 Z M10.56 8.44 L2.36 11.04 L2.84 12.56 L11.04 9.96 Z " +
    "M10.56 12.04 L2.36 14.64 L2.84 16.16 L11.04 13.56 Z M10.56 15.64 L2.36 18.24 L2.84 19.76 L11.04 17.16 Z"
