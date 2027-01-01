package net.vertexdezign.vdt.app.i18n.en

import net.vertexdezign.vdt.app.i18n.LauncherStrings

internal object EnLauncher : LauncherStrings {
  override val apps = "APPS"
  override val pages = "PAGES"
  override val newPage = "New page"
  override val restoreDefaultPages = "RESTORE DEFAULT PAGES"
  override val copyVehiclePages = "COPY PAGES FROM ANOTHER VEHICLE"
  override fun copyPagesTo(vehicle: String): String = "Copy pages to $vehicle"
  override fun pageCount(count: Int): String = if (count == 1) "1 page" else "$count pages"
  override val pin = "pin to bar"
  override val unpin = "unpin from bar"
}
