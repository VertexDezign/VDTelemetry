package net.vertexdezign.vdt.app.i18n

/** Layout profiles: the picker behind the header's settings menu, and the notices about the one in use. */
interface ProfilesStrings {
  /** The settings menu's row, and the picker's heading. */
  val title: String
  val intro: String

  /** No profile: a layout only this device has. */
  val thisDeviceOnly: String
  val saveAsNew: String
  val namePlaceholder: String
  val save: String
  val close: String

  /** What this device's layout is called when it is saved to make room for another. */
  val ownLayoutName: String

  fun changed(name: String): String

  val changedHint: String
  val load: String

  fun conflict(name: String): String

  val conflictHint: String
  val keepMine: String
  val takeTheirs: String
  val notSaved: String
  val notSavedHint: String
  val retry: String
  val notLoaded: String
  val notLoadedHint: String
  val outdated: String
  val outdatedHint: String
  val reload: String
  val dismiss: String
}
