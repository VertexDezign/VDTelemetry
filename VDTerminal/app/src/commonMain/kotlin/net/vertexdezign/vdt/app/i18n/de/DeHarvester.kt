package net.vertexdezign.vdt.app.i18n.de

import net.vertexdezign.vdt.app.i18n.HarvesterStrings
import net.vertexdezign.vdt.model.HarvesterStrategy

internal object DeHarvester : HarvesterStrings {
  override val title = "Drescher-Einstellungen"
  override val close = "Schliessen"
  override val settings = "Einstellungen"
  override val profiles = "Profile"
  override val notInVehicle = "Nicht in einem Fahrzeug"
  override val noHarvester = "Kein Drescher mit Realistic Harvesting am Gespann"
  override val separation = "Abscheidung"
  override val cleaning = "Reinigung"
  override val harvest = "Ernte"
  override val targetLoad = "Soll-Motorlast"
  override val raiseIt = "Erhöhen"
  override val lowerIt = "Verringern"
  override fun factory(setting: String): String = "Werk $setting"
  override fun lossOf(percent: String): String = "Verlust $percent%"
  override val tailings = "Überkehr"
  override val quality = "Qualität"
  override fun grade(grade: Int): String = "Klasse $grade"
  override fun price(percent: String): String = "Preis $percent%"
  override val dampCrop = "Zu feucht"
  override fun strategy(strategy: HarvesterStrategy): String = when (strategy) {
    HarvesterStrategy.BALANCED -> "Ausgewogen"
    HarvesterStrategy.QUALITY -> "Qualität"
    HarvesterStrategy.THROUGHPUT -> "Max. Tempo"
  }

  override fun autoTrim(on: Boolean, trimming: Boolean): String = when {
    !on -> "Auto-Trim: aus"
    trimming -> "Auto-Trim: regelt"
    else -> "Auto-Trim: ein"
  }

  override fun antiSlug(on: Boolean): String = if (on) "Anti-Slug: ein" else "Anti-Slug: aus"
  override fun lower(part: String): String = "$part verringern"
  override fun raise(part: String): String = "$part erhöhen"
  override val previousCrop = "Vorherige Frucht"
  override val nextCrop = "Nächste Frucht"
  override val noCrop = "Noch keine Frucht"
  override val auto = "Automatik"
  override val reset = "Werk"
  override val resetTitle = "Auf Werk zurücksetzen?"
  override val resetMessage = "Alles geht zurück auf Werk für diese Frucht, die Soll-Motorlast auf 90%."
  override val selectHarvester = "Den Drescher im Spiel anwählen, um ihn einzustellen"
  override val profileName = "Profilname"
  override val save = "Speichern"
  override val overwrite = "Überschreiben"
  override val load = "Laden"
  override val active = "Aktiv"
  override val factoryProfiles = "Werksprofile"
  override val noProfiles = "Keine gespeicherten Profile"
  override val needsSensors = "Profile speichern braucht Elektronik-Stufe 2"
  override fun delete(profile: String): String = "$profile löschen"
  override val deleteTitle = "Profil löschen?"
  override fun deleteMessage(profile: String): String = "$profile wird für alle Maschinen entfernt."
  override val deleteConfirm = "Löschen"
}
