package net.vertexdezign.vdt.app.net

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import net.vertexdezign.vdt.ChannelStatsData
import net.vertexdezign.vdt.ClientMessage
import net.vertexdezign.vdt.ServerMessage
import net.vertexdezign.vdt.model.AutoDriveData
import net.vertexdezign.vdt.model.CourseProgress
import net.vertexdezign.vdt.model.CropCalendarData
import net.vertexdezign.vdt.model.CropRotationData
import net.vertexdezign.vdt.model.FieldInfoData
import net.vertexdezign.vdt.model.FieldStatuses
import net.vertexdezign.vdt.model.FinanceData
import net.vertexdezign.vdt.model.FleetData
import net.vertexdezign.vdt.model.GpsCourseData
import net.vertexdezign.vdt.model.HusbandriesData
import net.vertexdezign.vdt.model.InvoicesData
import net.vertexdezign.vdt.model.MapData
import net.vertexdezign.vdt.model.MapLayersInfo
import net.vertexdezign.vdt.model.MapVehiclesData
import net.vertexdezign.vdt.model.MissionsData
import net.vertexdezign.vdt.model.PricesData
import net.vertexdezign.vdt.model.ProductionData
import net.vertexdezign.vdt.model.RealisticCropRotationData
import net.vertexdezign.vdt.model.StorageData
import net.vertexdezign.vdt.model.TaskListData
import net.vertexdezign.vdt.model.VdtData
import net.vertexdezign.vdt.model.WeatherForecastData
import kotlin.math.roundToInt
import kotlin.time.DurationUnit
import kotlin.time.TimeSource
import io.ktor.client.plugins.websocket.WebSockets as ClientWebSockets

enum class ConnectionState { Connecting, Connected, Disconnected }

/**
 * Connects to the server WebSocket, decodes [ServerMessage]s, and exposes the latest telemetry
 * plus the connection state as [StateFlow]s. Reconnects with a fixed 2 s backoff (same behavior as
 * the old `socket.ts`).
 */
class TelemetryRepository(private val scope: CoroutineScope, private val wsUrl: String) {
  private val json = Json { ignoreUnknownKeys = true }
  private val client = HttpClient { install(ClientWebSockets) }

  // Outbound app -> server commands. A command that could not be sent within a few seconds is
  // dropped rather than replayed on reconnect -- see CommandQueue for why.
  private val commandQueue =
    CommandQueue(
      onDropped = { message, reason ->
        when (reason) {
          CommandQueue.DropReason.Expired -> println("VDT: dropped command queued too long ago: $message")
          CommandQueue.DropReason.Lost -> println("VDT: lost command before it could be sent: $message")
        }
      },
    )

  private val decoder = FrameDecoder(json)

  // The ground-layer subscription is the one piece of SESSION state the server holds for us: it
  // unions what each connected dashboard is showing and tells the mod to sweep only that, so a
  // reconnect leaves the server thinking this dashboard shows nothing (and the mod not sweeping the
  // overlay on screen). Remembered here and re-sent at the top of every session, where the queue
  // can't help -- a command already delivered is no longer in it.
  private var layerSubscription: ClientMessage.SetMapLayers? = null

  /** Enqueue a command for delivery to the server (non-blocking; safe to call from the UI). */
  fun send(message: ClientMessage) {
    if (message is ClientMessage.SetMapLayers) layerSubscription = message
    commandQueue.offer(message)
  }

  private val _telemetry = MutableStateFlow<VdtData?>(null)
  val telemetry: StateFlow<VdtData?> = _telemetry.asStateFlow()

  // Optional FS25_TaskList channel; null while the mod isn't installed. The server sends that null
  // explicitly (message with `data: null`) when the file goes away, so uninstalling the mod clears the
  // panel instead of freezing the last data. Separate flow (not folded into telemetry) because it
  // arrives on its own cadence.
  private val _taskList = MutableStateFlow<TaskListData?>(null)
  val taskList: StateFlow<TaskListData?> = _taskList.asStateFlow()

  // Optional FS25_CropRotation channel; same "null means not installed, and the null is sent" contract
  // as taskList, on its own event-driven cadence.
  private val _cropRotation = MutableStateFlow<CropRotationData?>(null)
  val cropRotation: StateFlow<CropRotationData?> = _cropRotation.asStateFlow()

  // Optional FS25_RealisticCropRotation channel; the same contract again.
  private val _realisticCropRotation = MutableStateFlow<RealisticCropRotationData?>(null)
  val realisticCropRotation: StateFlow<RealisticCropRotationData?> = _realisticCropRotation.asStateFlow()

  // Map overlay channel (POIs + fields); null while map.json is absent (no data yet / export off) —
  // the server broadcasts that null so the overlays clear instead of freezing at the last state.
  private val _mapData = MutableStateFlow<MapData?>(null)
  val mapData: StateFlow<MapData?> = _mapData.asStateFlow()

  // Vehicle markers, on the mod's own ~1 s interval; same null-when-absent contract as mapData.
  private val _mapVehicles = MutableStateFlow<MapVehiclesData?>(null)
  val mapVehicles: StateFlow<MapVehiclesData?> = _mapVehicles.asStateFlow()

  // The steering assist's guidance lines for the field being driven, rewritten by the mod only when
  // the course changes; same null-when-absent contract as mapVehicles. An empty course (no segments)
  // is the mod saying the driver has left the field, which clears the overlay just as null does.
  private val _gpsCourse = MutableStateFlow<GpsCourseData?>(null)
  val gpsCourse: StateFlow<GpsCourseData?> = _gpsCourse.asStateFlow()

  // How much of each course line is actually worked, scored by the server against its coverage mask;
  // null while there is no course to score.
  private val _courseProgress = MutableStateFlow<CourseProgress?>(null)
  val courseProgress: StateFlow<CourseProgress?> = _courseProgress.asStateFlow()

  // Per-field agronomy for the field-info popup, on its own interval cadence; null while
  // fieldInfo.json is absent (export off / no data yet), broadcast so the popup drops the agronomy
  // rows back to the map geometry alone.
  private val _fieldInfo = MutableStateFlow<FieldInfoData?>(null)
  val fieldInfo: StateFlow<FieldInfoData?> = _fieldInfo.asStateFlow()

  // What each field is actually in and what condition it is in, counted off the growth and soil
  // rasters rather than sampled at the field centre the way fieldInfo does. Derived by the server, so
  // null means "no raster yet" — no map, the layer channel off, or nobody subscribed to those planes
  // so the mod has never swept them — and never "mod not installed". A screen that reads this holds
  // the subscriptions itself.
  private val _fieldStatus = MutableStateFlow<FieldStatuses?>(null)
  val fieldStatus: StateFlow<FieldStatuses?> = _fieldStatus.asStateFlow()

  // Production overview (own-farm production points + factories), on the mod's own ~2 s interval;
  // same null-when-absent contract as mapData (export off / no data yet clears the app view).
  private val _production = MutableStateFlow<ProductionData?>(null)
  val production: StateFlow<ProductionData?> = _production.asStateFlow()

  // Storage overview (own-farm standalone silos + object storages), on its own ~2 s interval; same
  // null-when-absent contract as production.
  private val _storage = MutableStateFlow<StorageData?>(null)
  val storage: StateFlow<StorageData?> = _storage.asStateFlow()

  // Owned animal pens, on the mod's own interval; same null-when-absent contract as production.
  private val _husbandry = MutableStateFlow<HusbandriesData?>(null)
  val husbandry: StateFlow<HusbandriesData?> = _husbandry.asStateFlow()

  // The farm's machines and their condition, on the mod's own interval; same null-when-absent
  // contract as production -- a fleet that has stopped being reported must not keep listing machines.
  private val _fleet = MutableStateFlow<FleetData?>(null)
  val fleet: StateFlow<FleetData?> = _fleet.asStateFlow()

  // The map's price board, on the mod's own 30 s interval. Not farm-scoped, and carries no stock:
  // valuing what the farm owns is a join against [storage] and its siblings. Same null-when-absent
  // contract as production -- a board that has stopped being reported must not keep pricing stock.
  private val _prices = MutableStateFlow<PricesData?>(null)
  val prices: StateFlow<PricesData?> = _prices.asStateFlow()

  // AutoDrive's destinations, event-driven off its own listener. Null = AutoDrive not installed; an
  // installed AutoDrive on a map with no network sends an empty list.
  private val _autoDrive = MutableStateFlow<AutoDriveData?>(null)
  val autoDrive: StateFlow<AutoDriveData?> = _autoDrive.asStateFlow()

  // The farm's contracts, event-driven plus the mod's slow countdown interval; same
  // null-when-absent contract as production.
  private val _missions = MutableStateFlow<MissionsData?>(null)
  val missions: StateFlow<MissionsData?> = _missions.asStateFlow()

  // The farm's books (balance, loan, the month-by-month table, the money log), on the mod's slow
  // interval plus its event kicks; same null-when-absent contract as production.
  private val _finance = MutableStateFlow<FinanceData?>(null)
  val finance: StateFlow<FinanceData?> = _finance.asStateFlow()

  // Billing between farms (FS25_Invoices), purely event-driven. Null here means the MOD IS NOT
  // INSTALLED, not merely "no data": the file only ever exists when it is.
  private val _invoices = MutableStateFlow<InvoicesData?>(null)
  val invoices: StateFlow<InvoicesData?> = _invoices.asStateFlow()

  // Which periods each crop may be sown and harvested in, rewritten once per in-game day; same
  // null-when-absent contract as production.
  private val _cropCalendar = MutableStateFlow<CropCalendarData?>(null)
  val cropCalendar: StateFlow<CropCalendarData?> = _cropCalendar.asStateFlow()

  // The forecast (now, twelve two-hourly steps, six days), on the in-game hour; same
  // null-when-absent contract as production.
  private val _weather = MutableStateFlow<WeatherForecastData?>(null)
  val weather: StateFlow<WeatherForecastData?> = _weather.asStateFlow()

  // Server-measured observed cadence of every channel file (diagnostics), refreshed on the server's
  // own slow timer. Null until the first stats frame arrives.
  private val _channelStats = MutableStateFlow<ChannelStatsData?>(null)
  val channelStats: StateFlow<ChannelStatsData?> = _channelStats.asStateFlow()

  // Ground-layer legends (crops/growth/soil), on the mod's sweep cadence; same null-when-absent
  // contract as mapData/mapVehicles. Raster rows never cross the WebSocket -- only legends.
  private val _mapLayers = MutableStateFlow<MapLayersInfo?>(null)
  val mapLayers: StateFlow<MapLayersInfo?> = _mapLayers.asStateFlow()

  // Channel -> the format version its file was last written in, for ModFormat's mod/terminal check.
  // Only channels currently present: one that goes away leaves, so an uninstalled mod's old file
  // cannot keep asking for an update.
  private val _formatVersions = MutableStateFlow<Map<String, String>>(emptyMap())
  val formatVersions: StateFlow<Map<String, String>> = _formatVersions.asStateFlow()

  private fun noteFormatVersion(msg: ServerMessage) {
    val (channel, version) = formatVersionOf(msg) ?: return
    val current = _formatVersions.value
    // Compared first, because telemetry arrives ten times a second and nearly always matches.
    if (current[channel] == version) return
    _formatVersions.value = if (version.isNullOrBlank()) current - channel else current + (channel to version)
  }

  // The saved layouts, and the desktop app's request to change to one, for ProfileSync. Events rather
  // than a state: the list sent on every connect is also the cue to save what an outage held up, and an
  // unchanged list would never leave a StateFlow. A channel, so nothing is lost before it is collected.
  private val _profileMessages = Channel<ServerMessage>(Channel.UNLIMITED)
  val profileMessages: Flow<ServerMessage> = _profileMessages.receiveAsFlow()

  private val _connection = MutableStateFlow(ConnectionState.Connecting)
  val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

  // Smoothed wall-clock interval between telemetry samples (ms). The UI uses it as the animation
  // duration so interpolation tracks the mod's *actual* write rate (configurable 100–1000 ms)
  // instead of a hardcoded guess. EMA-smoothed to ride out network/debounce jitter.
  private val _sampleIntervalMs = MutableStateFlow(DEFAULT_SAMPLE_INTERVAL_MS)
  val sampleIntervalMs: StateFlow<Int> = _sampleIntervalMs.asStateFlow()

  private var lastSampleMark: TimeSource.Monotonic.ValueTimeMark? = null

  private fun recordSampleInterval() {
    val mark = TimeSource.Monotonic.markNow()
    val prev = lastSampleMark
    lastSampleMark = mark
    if (prev != null) {
      val dt = (mark - prev).toDouble(DurationUnit.MILLISECONDS)
      // Ignore outliers (first sample after a stall/reconnect, or absurdly fast bursts).
      if (dt in MIN_SAMPLE_INTERVAL_MS.toDouble()..MAX_SAMPLE_INTERVAL_MS.toDouble()) {
        val ema = _sampleIntervalMs.value * (1 - EMA_ALPHA) + dt * EMA_ALPHA
        _sampleIntervalMs.value = ema.roundToInt().coerceIn(MIN_SAMPLE_INTERVAL_MS, MAX_SAMPLE_INTERVAL_MS)
      }
    }
  }

  private var outageLogged = false

  fun start() {
    scope.launch {
      while (isActive) {
        try {
          _connection.value = ConnectionState.Connecting
          client.webSocket(wsUrl) {
            _connection.value = ConnectionState.Connected
            outageLogged = false
            decoder.newSession()
            // Drain queued outbound commands for the life of this session, after restating the
            // session-scoped subscription this new server session knows nothing about.
            val sendJob =
              launch {
                layerSubscription?.let {
                  send(Frame.Text(json.encodeToString(ClientMessage.serializer(), it)))
                }
                while (true) {
                  val message = commandQueue.receive()
                  // A subscription since replaced is skipped: sent after the restate above, it would
                  // put the server back on an older set of layers until the newer one came through.
                  if (message is ClientMessage.SetMapLayers && message !== layerSubscription) continue
                  send(Frame.Text(json.encodeToString(ClientMessage.serializer(), message)))
                }
              }
            try {
              for (frame in incoming) {
                if (frame is Frame.Text) {
                  // A frame that does not decode is skipped, not fatal: letting it end the session
                  // meant a reconnect, the server restating every channel's current value -- the bad
                  // one included -- and the same failure again, every 2 s, for good.
                  val msg = decoder.decode(frame.readText())
                  if (msg != null) noteFormatVersion(msg)
                  when (msg) {
                    null -> {}

                    is ServerMessage.Telemetry -> {
                      recordSampleInterval()
                      _telemetry.value = msg.data
                    }

                    is ServerMessage.TaskList -> {
                      _taskList.value = msg.data
                    }

                    is ServerMessage.CropRotation -> {
                      _cropRotation.value = msg.data
                    }

                    is ServerMessage.RealisticCropRotation -> {
                      _realisticCropRotation.value = msg.data
                    }

                    is ServerMessage.MapUpdate -> {
                      _mapData.value = msg.data
                    }

                    is ServerMessage.MapVehicles -> {
                      _mapVehicles.value = msg.data
                    }

                    is ServerMessage.GpsCourse -> {
                      _gpsCourse.value = msg.data
                    }

                    is ServerMessage.GpsCourseProgress -> {
                      _courseProgress.value = msg.data
                    }

                    is ServerMessage.FieldInfo -> {
                      _fieldInfo.value = msg.data
                    }

                    is ServerMessage.FieldStatus -> {
                      _fieldStatus.value = msg.data
                    }

                    is ServerMessage.Production -> {
                      _production.value = msg.data
                    }

                    is ServerMessage.Storage -> {
                      _storage.value = msg.data
                    }

                    is ServerMessage.Husbandry -> {
                      _husbandry.value = msg.data
                    }

                    is ServerMessage.Fleet -> {
                      _fleet.value = msg.data
                    }

                    is ServerMessage.Prices -> {
                      _prices.value = msg.data
                    }

                    is ServerMessage.AutoDrive -> {
                      _autoDrive.value = msg.data
                    }

                    is ServerMessage.Missions -> {
                      _missions.value = msg.data
                    }

                    is ServerMessage.Finance -> {
                      _finance.value = msg.data
                    }

                    is ServerMessage.Invoices -> {
                      _invoices.value = msg.data
                    }

                    is ServerMessage.CropCalendar -> {
                      _cropCalendar.value = msg.data
                    }

                    is ServerMessage.Weather -> {
                      _weather.value = msg.data
                    }

                    is ServerMessage.ChannelStats -> {
                      _channelStats.value = msg.data
                    }

                    is ServerMessage.MapLayers -> {
                      _mapLayers.value = msg.data
                    }

                    is ServerMessage.Profiles, is ServerMessage.UseProfile -> {
                      _profileMessages.trySend(msg)
                    }

                    is ServerMessage.Error -> {
                      /* surfaced later; ignore for now */
                    }
                  }
                }
              }
            } finally {
              sendJob.cancel()
            }
          }
        } catch (e: Throwable) {
          // Fall through to reconnect -- but say why, since the scrim is all the user sees. Once per
          // outage: with the server down this runs every 2 s, and the first one is the one that says why.
          if (!outageLogged) println("VDT: connection to $wsUrl ended: $e")
          outageLogged = true
        }
        _connection.value = ConnectionState.Disconnected
        lastSampleMark = null // don't measure across the reconnect gap
        delay(RECONNECT_DELAY_MS)
      }
    }
  }

  private companion object {
    const val RECONNECT_DELAY_MS = 2000L
    const val DEFAULT_SAMPLE_INTERVAL_MS = 100
    const val MIN_SAMPLE_INTERVAL_MS = 50
    const val MAX_SAMPLE_INTERVAL_MS = 1200 // above the largest mod interval preset (1000)
    const val EMA_ALPHA = 0.3
  }
}
