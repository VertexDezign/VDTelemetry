package net.vertexdezign.vdt.app.i18n

/** Realistic Harvesting's settings on the combine screen. The parts themselves are named by the mod. */
interface HarvesterStrings {
  val title: String
  val close: String
  val settings: String
  val profiles: String
  val notInVehicle: String
  val noHarvester: String
  val separation: String
  val cleaning: String
  val performance: String
  val targetLoad: String
  val ideal: String
  val tooLow: String
  val tooHigh: String
  fun lower(part: String): String
  fun raise(part: String): String
  val previousCrop: String
  val nextCrop: String
  val noCrop: String
  val auto: String
  val reset: String
  val resetTitle: String
  val resetMessage: String
  val selectHarvester: String
  val profileName: String
  val save: String
  val overwrite: String
  val load: String
  val active: String
  val noProfiles: String
  val needsSensors: String
  fun delete(profile: String): String
  val deleteTitle: String
  fun deleteMessage(profile: String): String
  val deleteConfirm: String
}
