package net.vertexdezign.vdt.app.i18n.en

import net.vertexdezign.vdt.app.i18n.HarvesterStrings
import net.vertexdezign.vdt.model.HarvesterStrategy

internal object EnHarvester : HarvesterStrings {
  override val title = "Harvester settings"
  override val close = "Close"
  override val settings = "Settings"
  override val profiles = "Profiles"
  override val notInVehicle = "Not in a vehicle"
  override val noHarvester = "No harvester with Realistic Harvesting on the rig"
  override val separation = "Separation"
  override val cleaning = "Cleaning"
  override val harvest = "Harvest"
  override val targetLoad = "Target engine load"
  override val raiseIt = "Raise"
  override val lowerIt = "Lower"
  override fun factory(setting: String): String = "Factory $setting"
  override fun lossOf(percent: String): String = "Loss $percent%"
  override val tailings = "Tailings"
  override val quality = "Quality"
  override fun grade(grade: Int): String = "Class $grade"
  override fun price(percent: String): String = "Price $percent%"
  override val dampCrop = "Too damp"
  override fun strategy(strategy: HarvesterStrategy): String = when (strategy) {
    HarvesterStrategy.BALANCED -> "Balanced"
    HarvesterStrategy.QUALITY -> "Quality"
    HarvesterStrategy.THROUGHPUT -> "Max output"
  }

  override fun autoTrim(on: Boolean, trimming: Boolean): String = when {
    !on -> "Auto-Trim: off"
    trimming -> "Auto-Trim: adjusting"
    else -> "Auto-Trim: on"
  }

  override fun antiSlug(on: Boolean): String = if (on) "Anti-Slug: on" else "Anti-Slug: off"
  override fun lower(part: String): String = "Lower $part"
  override fun raise(part: String): String = "Raise $part"
  override val previousCrop = "Previous crop"
  override val nextCrop = "Next crop"
  override val noCrop = "No crop yet"
  override val auto = "Auto-tune"
  override val reset = "Factory"
  override val resetTitle = "Reset to factory settings?"
  override val resetMessage = "Every part goes back to the factory setting for this crop and the target load to 90%."
  override val selectHarvester = "Select the harvester in the game to change its settings"
  override val profileName = "Profile name"
  override val save = "Save"
  override val overwrite = "Overwrite"
  override val load = "Load"
  override val active = "Active"
  override val factoryProfiles = "Factory profiles"
  override val noProfiles = "No saved profiles"
  override val needsSensors = "Saving profiles needs electronics tier 2"
  override fun delete(profile: String): String = "Delete $profile"
  override val deleteTitle = "Delete the profile?"
  override fun deleteMessage(profile: String): String = "$profile is removed for every machine."
  override val deleteConfirm = "Delete"
}
