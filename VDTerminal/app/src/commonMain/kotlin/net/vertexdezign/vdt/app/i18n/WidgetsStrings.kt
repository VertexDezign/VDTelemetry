package net.vertexdezign.vdt.app.i18n

/** Widget titles and settings, the layout editor, the seeded pages and the small shared components. */
interface WidgetsStrings {
  /** Widget titles the apps do not already name. */
  val shortcut: String
  val telltales: String
  val clusterReadout: String
  val service: String
  val levelStrip: String
  val hydraulics: String
  val consumption: String
  val rigPosition: String
  val actionButton: String

  /** Their settings. */
  val opens: String
  val lamps: String
  val navigationStrip: String
  val sectionBar: String
  val position: String
  val machine: String
  val auto: String
  val off: String
  val on: String
  val unavailable: String

  /** The action button's setting, and the actions it can be pointed at — short, for a thumb-sized tile. */
  val action: String
  val engine: String
  val speedSync: String
  val cruise: String
  val beacon: String
  val lowBeam: String
  val highBeam: String
  val workFront: String
  val workRear: String
  val hazard: String
  val nextMachine: String
  val fold: String
  val power: String
  val lower: String
  val cover: String
  val pipe: String
  val tipSide: String
  val straw: String
  val workMode: String
  val autoDrop: String
  val baleSize: String
  val slotBoth: String
  val slotSelected: String
  fun actionAt(action: String, slot: String): String

  /** States of an action button that no panel has a word for. */
  val moving: String
  val notReady: String

  /** The picker and the config dialog. */
  val addWidget: String
  val noWidgetFits: String
  val nothingToChoose: String
  val cancel: String
  fun addTitle(widget: String): String
  val add: String
  val save: String

  /** Editing a page. */
  val deletePageTitle: String
  fun deletePageMessage(page: String): String
  val delete: String
  fun icon(name: String): String
  val show: String
  val display: String
  val deletePage: String
  val showManual: String
  val showInVehicle: String
  val showOnFoot: String
  val vehicleLabel: String
  val allVehicles: String
  val onlyThisVehicle: String
  val defaultForVehicle: String
  val copyForVehicle: String
  val dragToSwap: String
  val configureWidget: String
  val removeWidget: String
  val splitRight: String
  val splitBelow: String
  val addWidgetAction: String
  val closeEmpty: String
  val dragDivider: String
  val makeEqual: String
  fun addBand(edge: String): String
  val edgeTop: String
  val edgeBottom: String
  val edgeStart: String
  val edgeEnd: String

  /** The seeded pages' names, until the player renames them. */
  val pageVehicle: String
  val pageFarm: String
  val pagePillar: String
  val pageNew: String

  /** Small components. */
  val fill: String
  fun backTo(label: String): String
  val moreAbove: String
  val moreBelow: String
  val switchOn: String
  val switchOff: String
}
