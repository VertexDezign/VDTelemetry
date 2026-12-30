package net.vertexdezign.vdt.app.i18n

import net.vertexdezign.vdt.model.HarvesterStrategy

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
  val harvest: String
  val targetLoad: String
  val raiseIt: String
  val lowerIt: String

  /** The factory setting of a part, where it is set otherwise. */
  fun factory(setting: String): String
  fun lossOf(percent: String): String
  val tailings: String
  val quality: String
  fun grade(grade: Int): String
  fun price(percent: String): String
  val dampCrop: String
  fun strategy(strategy: HarvesterStrategy): String
  fun autoTrim(on: Boolean, trimming: Boolean): String
  fun antiSlug(on: Boolean): String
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
  val factoryProfiles: String
  val noProfiles: String
  val needsSensors: String
  fun delete(profile: String): String
  val deleteTitle: String
  fun deleteMessage(profile: String): String
  val deleteConfirm: String
}
