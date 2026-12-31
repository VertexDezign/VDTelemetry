package net.vertexdezign.vdt.app.i18n.en

import net.vertexdezign.vdt.app.i18n.ProfilesStrings

internal object EnProfiles : ProfilesStrings {
  override val title = "LAYOUT PROFILE"
  override val intro =
    "A profile keeps your pages on the PC. Every device that uses it shows the same layout. Rename, delete and share profiles in VDTerminal on the PC."
  override val thisDeviceOnly = "This device only"
  override val saveAsNew = "SAVE THIS LAYOUT AS A NEW PROFILE"
  override val namePlaceholder = "Name, e.g. Tablet"
  override val save = "SAVE"
  override val close = "close"
  override val ownLayoutName = "Saved layout"

  override fun changed(name: String) = "“$name” was changed on another device."

  override val changedHint = "Load it when it suits you."
  override val load = "LOAD"

  override fun conflict(name: String) = "“$name” was changed here and on another device."

  override val conflictHint = "Only one of the two layouts can stay."
  override val keepMine = "KEEP THIS ONE"
  override val takeTheirs = "TAKE THE OTHER"
  override val notSaved = "The layout could not be saved on the PC."
  override val notSavedHint = "It is still on this device."
  override val retry = "TRY AGAIN"
  override val notLoaded = "The profile could not be loaded."
  override val notLoadedHint = "This device keeps the layout it has."
  override val outdated = "VDTerminal was updated."
  override val outdatedHint = "Reload the page so that layout changes are saved again."
  override val reload = "RELOAD"
  override val dismiss = "dismiss"
}
