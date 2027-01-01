package net.vertexdezign.vdt.app.i18n.de

import net.vertexdezign.vdt.app.i18n.LauncherStrings

internal object DeLauncher : LauncherStrings {
  override val apps = "APPS"
  override val pages = "SEITEN"
  override val newPage = "Neue Seite"
  override val restoreDefaultPages = "STANDARDSEITEN WIEDERHERSTELLEN"
  override val copyVehiclePages = "SEITEN EINES ANDEREN FAHRZEUGS KOPIEREN"
  override fun copyPagesTo(vehicle: String): String = "Seiten kopieren für $vehicle"
  override fun pageCount(count: Int): String = if (count == 1) "1 Seite" else "$count Seiten"
  override val pin = "an Leiste anheften"
  override val unpin = "von Leiste lösen"
}
