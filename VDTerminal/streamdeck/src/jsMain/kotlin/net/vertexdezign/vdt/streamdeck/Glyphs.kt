package net.vertexdezign.vdt.streamdeck

import net.vertexdezign.vdt.control.Glyph
import net.vertexdezign.vdt.control.SwitchIcon

/** The glyph for a switch: the cluster's own lamps from `shared`, and the Material icons the dashboard uses. */
val SwitchIcon.glyph: Glyph
  get() = when (this) {
    SwitchIcon.ENGINE -> MaterialGlyphs.Engine
    SwitchIcon.ENGINE_OFF -> MaterialGlyphs.EngineOff
    SwitchIcon.SPEED_SYNC -> Glyph.SpeedSync
    SwitchIcon.CRUISE -> MaterialGlyphs.Cruise
    SwitchIcon.AUTO_DRIVE -> MaterialGlyphs.AutoDrive
    SwitchIcon.STEERING_ASSIST -> MaterialGlyphs.SteeringAssist
    SwitchIcon.GUIDE_LINES -> MaterialGlyphs.GuideLines
    SwitchIcon.TIRE_PRESSURE -> MaterialGlyphs.TirePressure
    SwitchIcon.BEACON -> Glyph.Beacon
    SwitchIcon.LOW_BEAM -> Glyph.LowBeam
    SwitchIcon.HIGH_BEAM -> Glyph.HighBeam
    SwitchIcon.WORK_FRONT -> Glyph.WorkFront
    SwitchIcon.WORK_REAR -> Glyph.WorkRear
    SwitchIcon.TURN_LEFT -> Glyph.TurnLeft
    SwitchIcon.TURN_RIGHT -> Glyph.TurnRight
    SwitchIcon.HAZARD -> Glyph.Hazard
    SwitchIcon.NEXT_MACHINE -> MaterialGlyphs.NextMachine
    SwitchIcon.UNFOLDED -> MaterialGlyphs.Unfolded
    SwitchIcon.FOLDED -> MaterialGlyphs.Folded
    SwitchIcon.POWER -> MaterialGlyphs.Power
    SwitchIcon.POWER_OFF -> MaterialGlyphs.PowerOff
    SwitchIcon.LOWERED -> MaterialGlyphs.Lowered
    SwitchIcon.RAISED -> MaterialGlyphs.Raised
    SwitchIcon.UNLOAD -> MaterialGlyphs.Unload
    SwitchIcon.COVER_OPEN -> MaterialGlyphs.CoverOpen
    SwitchIcon.COVER_CLOSED -> MaterialGlyphs.CoverClosed
    SwitchIcon.TIP_SIDE -> MaterialGlyphs.TipSide
    SwitchIcon.SWATH -> MaterialGlyphs.Swath
    SwitchIcon.CHOP -> MaterialGlyphs.Chop
    SwitchIcon.WORK_MODE -> MaterialGlyphs.WorkMode
    SwitchIcon.AUTO_DROP_ON -> MaterialGlyphs.AutoDropOn
    SwitchIcon.AUTO_DROP_OFF -> MaterialGlyphs.AutoDropOff
    SwitchIcon.BALE_SIZE -> MaterialGlyphs.BaleSize
  }

/** Google's Material icons (Apache 2.0, licence packed with the plugin), as the app's `Icons.Filled` draws them. */
object MaterialGlyphs {
  /** `key` */
  val Engine =
    Glyph(
      "M21 10h-8.35A5.99 5.99 0 0 0 7 6c-3.31 0-6 2.69-6 6s2.69 6 6 6a5.99 5.99 0 0 0 5.65-4H13" +
        "l2 2 2-2 2 2 4-4.04L21 10zM7 15c-1.65 0-3-1.35-3-3s1.35-3 3-3 3 1.35 3 3-1.35 3-3 3z",
    )

  /** `key_off` */
  val EngineOff =
    Glyph(
      "M16.91 14.09 17 14l2 2 4-4.04L21 10h-8.17l4.08 4.09zM3.98 6.81A6.012 6.012 0 0 0 1 12" +
        "c0 3.31 2.69 6 6 6 2.21 0 4.15-1.2 5.18-2.99l7.59 7.59 1.41-1.41L2.81 2.81 1.39 4.22l2.59 2.59z" +
        "m5.93 5.93A3.015 3.015 0 0 1 7 15c-1.65 0-3-1.35-3-3 0-1.4.97-2.58 2.26-2.91l3.65 3.65z",
    )

  /** `speed` */
  val Cruise =
    Glyph(
      "m20.38 8.57-1.23 1.85a8 8 0 0 1-.22 7.58H5.07A8 8 0 0 1 15.58 6.85l1.85-1.23A10 10 0 0 0 3.35 19" +
        "a2 2 0 0 0 1.72 1h13.85a2 2 0 0 0 1.74-1 10 10 0 0 0-.27-10.44zm-9.79 6.84a2 2 0 0 0 2.83 0" +
        "l5.66-8.49-8.49 5.66a2 2 0 0 0 0 2.83z",
    )

  /** `route` */
  val AutoDrive =
    Glyph(
      "M19 15.18V7c0-2.21-1.79-4-4-4s-4 1.79-4 4v10c0 1.1-.9 2-2 2s-2-.9-2-2V8.82C8.16 8.4 9 7.3 9 6" +
        "c0-1.66-1.34-3-3-3S3 4.34 3 6c0 1.3.84 2.4 2 2.82V17c0 2.21 1.79 4 4 4s4-1.79 4-4V7c0-1.1.9-2 2-2" +
        "s2 .9 2 2v8.18A2.996 2.996 0 0 0 18 21c1.66 0 3-1.34 3-3 0-1.3-.84-2.4-2-2.82z",
    )

  /** `satellite_alt` */
  val SteeringAssist =
    Glyph(
      "m15.44.59-3.18 3.18c-.78.78-.78 2.05 0 2.83l1.24 1.24-.71.71-1.24-1.25c-.78-.78-2.05-.78-2.83 0" +
        "L7.3 8.72c-.78.78-.78 2.05 0 2.83l1.24 1.24-.71.71L6.6 12.25c-.78-.78-2.05-.78-2.83 0" +
        "L.59 15.43c-.78.78-.78 2.05 0 2.83l3.54 3.54c.78.78 2.05.78 2.83 0l3.18-3.18c.78-.78.78-2.05 0-2.83" +
        "L8.9 14.55l.71-.71 1.24 1.24c.78.78 2.05.78 2.83 0l1.41-1.41c.78-.78.78-2.05 0-2.83L13.84 9.6" +
        "l.71-.71 1.24 1.24c.78.78 2.05.78 2.83 0l3.18-3.18c.78-.78.78-2.05 0-2.83L18.26.58" +
        "c-.78-.78-2.04-.78-2.82.01zM6.6 19.32l-1.06 1.06L2 16.85l1.06-1.06 3.54 3.53zm2.12-2.12-1.06 1.06" +
        "-3.54-3.54 1.06-1.06 3.54 3.54zm9.54-9.54L17.2 8.72l-3.54-3.54 1.06-1.06 3.54 3.54zm2.12-2.12" +
        "L19.32 6.6l-3.54-3.54L16.85 2l3.53 3.54zM14 21v2c4.97 0 9-4.03 9-9h-2c0 3.87-3.13 7-7 7z" +
        "m0-4v2c2.76 0 5-2.24 5-5h-2c0 1.66-1.34 3-3 3z",
    )

  /** `timeline` */
  val GuideLines =
    Glyph(
      "M23 8c0 1.1-.9 2-2 2a1.7 1.7 0 0 1-.51-.07l-3.56 3.55c.05.16.07.34.07.52 0 1.1-.9 2-2 2s-2-.9-2-2" +
        "c0-.18.02-.36.07-.52l-2.55-2.55c-.16.05-.34.07-.52.07s-.36-.02-.52-.07l-4.55 4.56" +
        "c.05.16.07.33.07.51 0 1.1-.9 2-2 2s-2-.9-2-2 .9-2 2-2c.18 0 .35.02.51.07l4.56-4.55" +
        "C8.02 9.36 8 9.18 8 9c0-1.1.9-2 2-2s2 .9 2 2c0 .18-.02.36-.07.52l2.55 2.55c.16-.05.34-.07.52-.07" +
        "s.36.02.52.07l3.55-3.56A1.7 1.7 0 0 1 19 8c0-1.1.9-2 2-2s2 .9 2 2z",
    )

  /** `tire_repair` */
  val TirePressure =
    Glyph(
      "M18 7a1.003 1.003 0 0 0 1.71.71c.4-.4 1.04-2.46 1.04-2.46s-2.06.64-2.46 1.04c-.18.18-.29.43-.29.71z" +
        "M19 2c-2.76 0-5 2.24-5 5 0 2.05 1.23 3.81 3 4.58V13h1v5c0 .55-.45 1-1 1s-1-.45-1-1v-2" +
        "a3.009 3.009 0 0 0-4-2.83V5c0-1.1-.9-2-2-2H4c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h6c1.1 0 2-.9 2-2v-3" +
        "c0-.55.45-1 1-1s1 .45 1 1v2c0 1.65 1.35 3 3 3s3-1.35 3-3v-5h1v-1.42" +
        "c1.77-.77 3-2.53 3-4.58 0-2.76-2.24-5-5-5zM6 19.5l-2-2v-2.83l2 2v2.83zm0-5-2-2V9.67l2 2v2.83z" +
        "m0-5-2-2V4.67l2 2V9.5zm4 8-2 2v-2.83l2-2v2.83zm0-5-2 2v-2.83l2-2v2.83zm0-5-2 2V6.67l2-2V7.5zm9 2.5" +
        "c-1.66 0-3-1.34-3-3s1.34-3 3-3 3 1.34 3 3-1.34 3-3 3z",
    )

  /** `cached` */
  val NextMachine =
    Glyph(
      "m19 8-4 4h3c0 3.31-2.69 6-6 6-1.01 0-1.97-.25-2.8-.7l-1.46 1.46C8.97 19.54 10.43 20 12 20" +
        "c4.42 0 8-3.58 8-8h3l-4-4zM6 12c0-3.31 2.69-6 6-6 1.01 0 1.97.25 2.8.7l1.46-1.46" +
        "C15.03 4.46 13.57 4 12 4c-4.42 0-8 3.58-8 8H1l4 4 4-4H6z",
    )

  /** `unfold_more` */
  val Unfolded =
    Glyph(
      "M12 5.83 15.17 9l1.41-1.41L12 3 7.41 7.59 8.83 9 12 5.83zm0 12.34L8.83 15l-1.41 1.41L12 21l4.59-4.59" +
        "L15.17 15 12 18.17z",
    )

  /** `unfold_less` */
  val Folded =
    Glyph(
      "M7.41 18.59 8.83 20 12 16.83 15.17 20l1.41-1.41L12 14l-4.59 4.59zm9.18-13.18" +
        "L15.17 4 12 7.17 8.83 4 7.41 5.41 12 10l4.59-4.59z",
    )

  /** `power_settings_new` */
  val Power =
    Glyph(
      "M13 3h-2v10h2V3zm4.83 2.17-1.42 1.42A6.92 6.92 0 0 1 19 12c0 3.87-3.13 7-7 7" +
        "A6.995 6.995 0 0 1 7.58 6.58L6.17 5.17A8.932 8.932 0 0 0 3 12a9 9 0 0 0 18 0" +
        "c0-2.74-1.23-5.18-3.17-6.83z",
    )

  /** `power_off` */
  val PowerOff =
    Glyph(
      "M18 14.49V9c0-1-1.01-2.01-2-2V3h-2v4h-4V3H8v2.48l9.51 9.5.49-.49zm-1.76 1.77L7.2 7.2l-.01.01" +
        "L3.98 4 2.71 5.25l3.36 3.36C6.04 8.74 6 8.87 6 9v5.48L9.5 18v3h5v-3l.48-.48L19.45 22" +
        "l1.26-1.28-4.47-4.46z",
    )

  /** `arrow_downward` */
  val Lowered =
    Glyph(
      "m20 12-1.41-1.41L13 16.17V4h-2v12.17l-5.58-5.59L4 12l8 8 8-8z",
    )

  /** `arrow_upward` */
  val Raised =
    Glyph(
      "m4 12 1.41 1.41L11 7.83V20h2V7.83l5.58 5.59L20 12l-8-8-8 8z",
    )

  /** `double_arrow` */
  val DoubleArrow = Glyph("M15.5 5H11l5 7-5 7h4.5l5-7zM8.5 5H4l5 7-5 7h4.5l5-7z")

  /** `download` */
  val Unload =
    Glyph(
      "M5 20h14v-2H5v2zM19 9h-4V3H9v6H5l7 7 7-7z",
    )

  /** `lock_open` */
  val CoverOpen =
    Glyph(
      "M12 17c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm6-9h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6h1.9" +
        "c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12" +
        "c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm0 12H6V10h12v10z",
    )

  /** `lock` */
  val CoverClosed =
    Glyph(
      "M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12" +
        "c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2z" +
        "m3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z",
    )

  /** `call_split` */
  val TipSide =
    Glyph(
      "m14 4 2.29 2.29-2.88 2.88 1.42 1.42 2.88-2.88L20 10V4zm-4 0H4v6l2.29-2.29 4.71 4.7V20h2v-8.41" +
        "l-5.29-5.3z",
    )

  /** `grass` */
  val Swath =
    Glyph(
      "M12 20H2v-2h5.75A8.032 8.032 0 0 0 2 12.26c.64-.16 1.31-.26 2-.26 4.42 0 8 3.58 8 8zm10-7.74" +
        "c-.64-.16-1.31-.26-2-.26-2.93 0-5.48 1.58-6.88 3.93a9.82 9.82 0 0 1 .87 4.07h8v-2" +
        "h-5.75A8.061 8.061 0 0 1 22 12.26zm-6.36-1.24" +
        "a10.03 10.03 0 0 1 4.09-5C15.44 6.16 12 9.67 12 14v.02c.95-1.27 2.2-2.3 3.64-3z" +
        "m-4.22-2.17A8.527 8.527 0 0 0 6.7 4C8.14 5.86 9 8.18 9 10.71" +
        "c0 .21-.03.41-.04.61.43.24.83.52 1.22.82a9.91 9.91 0 0 1 1.24-3.29z",
    )

  /** `content_cut` */
  val Chop =
    Glyph(
      "M9.64 7.64c.23-.5.36-1.05.36-1.64 0-2.21-1.79-4-4-4S2 3.79 2 6s1.79 4 4 4" +
        "c.59 0 1.14-.13 1.64-.36L10 12l-2.36 2.36C7.14 14.13 6.59 14 6 14c-2.21 0-4 1.79-4 4" +
        "s1.79 4 4 4 4-1.79 4-4c0-.59-.13-1.14-.36-1.64L12 14l7 7h3v-1L9.64 7.64zM6 8c-1.1 0-2-.89-2-2" +
        "s.9-2 2-2 2 .89 2 2-.9 2-2 2zm0 12c-1.1 0-2-.89-2-2s.9-2 2-2 2 .89 2 2-.9 2-2 2zm6-7.5" +
        "c-.28 0-.5-.22-.5-.5s.22-.5.5-.5.5.22.5.5-.22.5-.5.5zM19 3l-6 6 2 2 7-7V3z",
    )

  /** `swap_horiz` */
  val WorkMode =
    Glyph(
      "M6.99 11 3 15l3.99 4v-3H14v-2H6.99v-3zM21 9l-3.99-4v3H10v2h7.01v3L21 9z",
    )

  /** `check_box` */
  val AutoDropOn =
    Glyph(
      "M19 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V5a2 2 0 0 0-2-2zm-9 14-5-5 1.41-1.41" +
        "L10 14.17l7.59-7.59L19 8l-9 9z",
    )

  /** `check_box_outline_blank` */
  val AutoDropOff =
    Glyph(
      "M19 5v14H5V5h14m0-2H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2z",
    )

  /** `straighten` */
  val BaleSize =
    Glyph(
      "M21 6H3c-1.1 0-2 .9-2 2v8c0 1.1.9 2 2 2h18c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2zm0 10H3V8h2v4h2V8h2" +
        "v4h2V8h2v4h2V8h2v4h2V8h2v8z",
    )
}
