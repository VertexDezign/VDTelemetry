package net.vertexdezign.vdt.app.i18n.de

import net.vertexdezign.vdt.app.i18n.ProfilesStrings

internal object DeProfiles : ProfilesStrings {
  override val title = "LAYOUT-PROFIL"
  override val intro =
    "Ein Profil bewahrt deine Seiten auf dem PC auf. Jedes Gerät, das es verwendet, zeigt dasselbe Layout. Umbenennen, löschen und teilen kannst du Profile in VDTerminal auf dem PC."
  override val thisDeviceOnly = "Nur dieses Gerät"
  override val saveAsNew = "DIESES LAYOUT ALS NEUES PROFIL SPEICHERN"
  override val namePlaceholder = "Name, z. B. Tablet"
  override val save = "SPEICHERN"
  override val close = "schliessen"
  override val ownLayoutName = "Gesichertes Layout"

  override fun changed(name: String) = "„$name“ wurde auf einem anderen Gerät geändert."

  override val changedHint = "Lade es, wenn es dir passt."
  override val load = "LADEN"

  override fun conflict(name: String) = "„$name“ wurde hier und auf einem anderen Gerät geändert."

  override val conflictHint = "Nur eines der beiden Layouts kann bleiben."
  override val keepMine = "DIESES BEHALTEN"
  override val takeTheirs = "DAS ANDERE NEHMEN"
  override val notSaved = "Das Layout konnte nicht auf dem PC gespeichert werden."
  override val notSavedHint = "Auf diesem Gerät ist es noch da."
  override val retry = "NOCHMAL"
  override val notLoaded = "Das Profil konnte nicht geladen werden."
  override val notLoadedHint = "Dieses Gerät behält sein bisheriges Layout."
  override val outdated = "VDTerminal wurde aktualisiert."
  override val outdatedHint = "Lade die Seite neu, damit Layout-Änderungen wieder gespeichert werden."
  override val reload = "NEU LADEN"
  override val dismiss = "ausblenden"
}
