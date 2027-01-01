package net.vertexdezign.vdt.app.i18n

/** The app launcher: the app and page grids. */
interface LauncherStrings {
  val apps: String
  val pages: String
  val newPage: String
  val restoreDefaultPages: String
  val copyVehiclePages: String
  fun copyPagesTo(vehicle: String): String
  fun pageCount(count: Int): String
  val pin: String
  val unpin: String
}
