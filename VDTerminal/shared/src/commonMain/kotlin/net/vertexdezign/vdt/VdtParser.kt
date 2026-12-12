package net.vertexdezign.vdt

import kotlinx.serialization.json.Json
import net.vertexdezign.vdt.model.AutoDriveData
import net.vertexdezign.vdt.model.CropCalendarData
import net.vertexdezign.vdt.model.CropRotationData
import net.vertexdezign.vdt.model.FieldInfoData
import net.vertexdezign.vdt.model.FinanceData
import net.vertexdezign.vdt.model.FleetData
import net.vertexdezign.vdt.model.GpsCourseData
import net.vertexdezign.vdt.model.HusbandriesData
import net.vertexdezign.vdt.model.InvoicesData
import net.vertexdezign.vdt.model.MapData
import net.vertexdezign.vdt.model.MapLayerData
import net.vertexdezign.vdt.model.MapLayersCatalog
import net.vertexdezign.vdt.model.MapVehiclesData
import net.vertexdezign.vdt.model.MissionsData
import net.vertexdezign.vdt.model.PricesData
import net.vertexdezign.vdt.model.ProductionData
import net.vertexdezign.vdt.model.RealisticCropRotationData
import net.vertexdezign.vdt.model.StorageData
import net.vertexdezign.vdt.model.TaskListData
import net.vertexdezign.vdt.model.VdtData
import net.vertexdezign.vdt.model.WeatherForecastData

/**
 * Parses the mod's `vdTelemetry.json` into the typed [VdtData] model.
 *
 * Configured to tolerate the mod running ahead of the client: unknown keys are ignored and omitted
 * fields fall back to the model's data-class defaults (the mod writes only what's present).
 *
 * `coerceInputValues` extends that tolerance to explicit `null`s on non-nullable fields: they fall
 * back to the default instead of failing the whole parse. A `null` slips in when the mod emits a
 * value JSON can't represent — e.g. a pass-through fill unit whose capacity is +inf encodes as
 * `null` — and one such field must not freeze the entire telemetry feed at last-good-state.
 */
object VdtParser {
  private val json =
    Json {
      ignoreUnknownKeys = true
      coerceInputValues = true
    }

  fun parseJson(text: String): VdtData = json.decodeFromString(VdtData.serializer(), text)

  /** Parse the optional `taskList.json` channel (FS25_TaskList) into [TaskListData]. */
  fun parseTaskList(text: String): TaskListData = json.decodeFromString(TaskListData.serializer(), text)

  /** Parse the optional `cropRotation.json` channel (FS25_CropRotation) into [CropRotationData]. */
  fun parseCropRotation(text: String): CropRotationData = json.decodeFromString(CropRotationData.serializer(), text)

  /** Parse the optional `realisticCropRotation.json` channel (FS25_RealisticCropRotation). */
  fun parseRealisticCropRotation(text: String): RealisticCropRotationData =
    json.decodeFromString(RealisticCropRotationData.serializer(), text)

  /** Parse the `map.json` channel (map overlay: POIs + fields) into [MapData]. */
  fun parseMap(text: String): MapData = json.decodeFromString(MapData.serializer(), text)

  /** Parse the `fieldInfo.json` channel (per-field agronomy state) into [FieldInfoData]. */
  fun parseFieldInfo(text: String): FieldInfoData = json.decodeFromString(FieldInfoData.serializer(), text)

  /** Parse the `mapVehicles.json` channel (vehicle markers) into [MapVehiclesData]. */
  fun parseMapVehicles(text: String): MapVehiclesData = json.decodeFromString(MapVehiclesData.serializer(), text)

  /** Parse the `gpsCourse.json` channel (the steering assist's guidance lines) into [GpsCourseData]. */
  fun parseGpsCourse(text: String): GpsCourseData = json.decodeFromString(GpsCourseData.serializer(), text)

  /** Parse the `production.json` channel (own-farm production points + factories) into [ProductionData]. */
  fun parseProduction(text: String): ProductionData = json.decodeFromString(ProductionData.serializer(), text)

  /** Parse the `storage.json` channel (own-farm storages, bunkers and loose stock) into [StorageData]. */
  fun parseStorage(text: String): StorageData = json.decodeFromString(StorageData.serializer(), text)

  /** Parse the `husbandry.json` channel (owned animal pens) into [HusbandriesData]. */
  fun parseHusbandry(text: String): HusbandriesData = json.decodeFromString(HusbandriesData.serializer(), text)

  /** Parse the `missions.json` channel (the farm's contracts) into [MissionsData]. */
  fun parseMissions(text: String): MissionsData = json.decodeFromString(MissionsData.serializer(), text)

  /** Parse the `finance.json` channel (the farm's books) into [FinanceData]. */
  fun parseFinance(text: String): FinanceData = json.decodeFromString(FinanceData.serializer(), text)

  /** Parse the optional `invoices.json` channel (FS25_Invoices) into [InvoicesData]. */
  fun parseInvoices(text: String): InvoicesData = json.decodeFromString(InvoicesData.serializer(), text)

  /** Parse the `cropCalendar.json` channel (sow/harvest periods per crop) into [CropCalendarData]. */
  fun parseCropCalendar(text: String): CropCalendarData = json.decodeFromString(CropCalendarData.serializer(), text)

  /** Parse the `weather.json` channel (the forecast) into [WeatherForecastData]. */
  fun parseWeather(text: String): WeatherForecastData = json.decodeFromString(WeatherForecastData.serializer(), text)

  /** Parse the `fleet.json` channel (the farm's machines and their condition) into [FleetData]. */
  fun parseFleet(text: String): FleetData = json.decodeFromString(FleetData.serializer(), text)

  /** Parse the `autoDrive.json` channel (AutoDrive's destinations) into [AutoDriveData]. */
  fun parseAutoDrive(text: String): AutoDriveData = json.decodeFromString(AutoDriveData.serializer(), text)

  /** Parse the `prices.json` channel (the map's price board) into [PricesData]. */
  fun parsePrices(text: String): PricesData = json.decodeFromString(PricesData.serializer(), text)

  /** Parse one `mapLayers/<id>.json` raster plane into [MapLayerData]. */
  fun parseMapLayer(text: String): MapLayerData = json.decodeFromString(MapLayerData.serializer(), text)

  /** Parse `mapLayers/index.json` (which planes this map offers) into [MapLayersCatalog]. */
  fun parseMapLayerCatalog(text: String): MapLayersCatalog = json.decodeFromString(MapLayersCatalog.serializer(), text)
}
