package net.vertexdezign.vdt.server

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.engine.sslConnector
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.plugins.origin
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import net.vertexdezign.vdt.ChannelStatsData
import net.vertexdezign.vdt.ClientMessage
import net.vertexdezign.vdt.ServerMessage
import net.vertexdezign.vdt.VdtParser
import net.vertexdezign.vdt.model.COVERAGE_LAYER_ID
import net.vertexdezign.vdt.model.CourseProgress
import net.vertexdezign.vdt.model.FieldStatuses
import net.vertexdezign.vdt.model.MapLayerData
import net.vertexdezign.vdt.model.MapLayerInfo
import net.vertexdezign.vdt.model.MapLayersCatalog
import net.vertexdezign.vdt.model.MapLayersInfo
import org.slf4j.LoggerFactory
import java.net.BindException
import java.net.Inet4Address
import java.net.ServerSocket
import java.nio.file.Path
import java.security.KeyStore
import java.util.concurrent.CountDownLatch
import kotlin.io.path.isDirectory

/**
 * What the app is offered in its ground-layer picker: the mod's planes for this map, plus the
 * server's own coverage layer.
 *
 * Coverage is listed **unconditionally**, even before anything has been worked and even when the mod's
 * layer channel is switched off entirely — it does not come from the mod, so its availability must not
 * depend on the mod's catalogue arriving. Until there is a mask its version is null, which the app
 * already understands as "offered, nothing to draw".
 */
private fun layersInfo(
  catalog: MapLayersCatalog?,
  rasters: Map<String, MapLayerData>,
  coverage: MapLayerData?,
): MapLayersInfo {
  val modPlanes = catalog?.let { MapLayersInfo.from(it, rasters).layers }.orEmpty()
  return MapLayersInfo(
    formatVersion = catalog?.version.orEmpty(),
    layers = modPlanes +
      MapLayerInfo(
        id = COVERAGE_LAYER_ID,
        label = "Coverage",
        version = coverage?.contentVersion,
        legend = coverage?.legend.orEmpty(),
      ),
  )
}

// How often the observed-cadence diagnostics snapshot is taken + broadcast. Slow on purpose: it's a
// diagnostics feed, and staleness only needs second-ish resolution.
private const val CHANNEL_STATS_INTERVAL_MS = 1000L

/**
 * How often the coverage mask is published as a new raster version.
 *
 * Deliberately far slower than the telemetry tick that feeds it. Every published version is a PNG the
 * app refetches, so publishing at 10 Hz would mean a fetch, a render and a decode ten times a second
 * for a picture that grows by one swath in that time. Coverage is a trail, not an instrument.
 */
private const val COVERAGE_PUBLISH_INTERVAL_MS = 2000L

/**
 * How often the driven stretches of the course are published. Short, unlike the coverage raster: the
 * line changes colour behind the machine, and at working speed it moves a metre or two in this time.
 */
private const val COURSE_PROGRESS_PUBLISH_INTERVAL_MS = 250L

/**
 * The HTTPS listener's certificate, or null to run without one: switched off, no certificate to be
 * had, or the port already taken. Any of those costs the tablet its wake lock and nothing else, so
 * none of them may stop the server — and a port clash would, since Netty binds every connector or
 * none. Hence the trial bind; it can still lose a race, but only to something started in the same
 * instant.
 */
private fun httpsKeyStore(port: Int?, plainPort: Int, dataDir: Path, addresses: List<Inet4Address>): KeyStore? {
  val log = LoggerFactory.getLogger("VDTerminal")
  if (port == null) return null
  // The trial bind below would pass — the plain listener isn't up yet — and then Netty would fail to
  // bind the same port twice and take the whole server down with it.
  if (port == plainPort) {
    log.warn("VDT_HTTPS_PORT is the same as VDT_PORT ({}), so there is no HTTPS address for tablets", port)
    return null
  }
  val free = runCatching { ServerSocket(port).close() }.isSuccess
  if (!free) {
    log.warn("Port {} is taken, so there is no HTTPS address for tablets this time (VDT_HTTPS_PORT moves it)", port)
    return null
  }
  return TlsCertificate.loadOrCreate(dataDir, addresses)
}

/** How long a stopping server lets open requests finish, and how long it waits for them at most. */
private const val STOP_GRACE_MS = 200L
private const val STOP_TIMEOUT_MS = 2000L

/**
 * How long [VdtServer.stop] waits for its own coroutines to wind down. The watchers notice within
 * their one-second poll; the bound is for what can't be interrupted — an update check mid-request
 * blocks in the JDK's HTTP client for up to its timeout, and a restart must not wait on GitHub.
 */
private const val STOP_JOIN_MS = 3000L

/**
 * The terminal's server: the channel watchers, what the server derives from them (coverage, course
 * progress, field status), the command writer, and the HTTP/HTTPS listeners with the WebSocket.
 *
 * Built from one [ServerSettings] and started **once**: [stop] releases both ports and every watcher,
 * so the next server can start on the same ports straight away — a restart is a new instance, never a
 * running one reconfigured. That also means a restart starts the server's own derived state over: the
 * coverage trail and the course progress live here.
 *
 * Run headless by [main]; the desktop app runs one in-process and reads its state flows ([addresses],
 * [dashboards], [profiles], [formatVersions], [channelStats], [update]).
 */
class VdtServer(private val settings: ServerSettings) {
  private val log = LoggerFactory.getLogger("VDTerminal")
  private val json = Json { encodeDefaults = true }
  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  // start() and stop() hold this throughout, so a stop can't slip in between a start's checks and its
  // bind: a stop that arrives mid-start waits for the listeners to come up and then takes them down, and
  // once a stop has run no start can bind. Reentrant, which a failed start's own stop() relies on.
  private val lifecycle = Any()
  private var started = false
  private var stopping = false
  private val stopped = CountDownLatch(1)

  @Volatile private var engine: EmbeddedServer<*, *>? = null

  @Volatile private var commandWriter: CommandWriter? = null

  private val channelStatsState = MutableStateFlow(ChannelStatsData(serverNowEpochMs = 0, channels = emptyList()))

  /** Every channel's observed write cadence, refreshed every second while the server runs. */
  val channelStats: StateFlow<ChannelStatsData> = channelStatsState.asStateFlow()

  private val updateState = MutableStateFlow<UpdateCheck?>(null)

  /** Whether GitHub has a newer release; null until a check has answered (see [launchUpdateChecks]). */
  val update: StateFlow<UpdateCheck?> = updateState.asStateFlow()

  private val addressesState = MutableStateFlow<ServerAddresses?>(null)

  /** Where the dashboard can be opened; null until [start] has bound the listeners, and again once stopped. */
  val addresses: StateFlow<ServerAddresses?> = addressesState.asStateFlow()

  private val dashboardSessions = DashboardSessions()

  /** The dashboards connected right now (open WebSocket sessions), with how each keeps its screen on. */
  val dashboards: StateFlow<List<DashboardSession>> = dashboardSessions.sessions

  /** The dashboards' saved layouts. The desktop app's Profiles page works on it directly. */
  val profiles = ProfileStore(settings.dataDir)

  // Which dashboard (its session's id) is asked to change to which profile. Collected by every session,
  // each taking its own; buffered so a click in the window never waits on a slow socket.
  private val profileRequests = MutableSharedFlow<Pair<Long, String?>>(extraBufferCapacity = 64)

  /**
   * Asks the dashboard with this session [id] to change to [profile], or to a layout of its own when
   * null. It shows in [dashboards] once the dashboard has done so.
   */
  fun requestProfile(id: Long, profile: String?) {
    profileRequests.tryEmit(id to profile)
  }

  private val formatVersionsState = MutableStateFlow<Map<String, String>>(emptyMap())

  /**
   * The format version each channel's file declares, keyed like [net.vertexdezign.vdt.ModFormat.expected];
   * a channel with no file right now has no entry.
   */
  val formatVersions: StateFlow<Map<String, String>> = formatVersionsState.asStateFlow()

  /**
   * Starts watching and binds the listeners, returning once they are up. Throws when a listener
   * can't bind (the port is taken), having released everything it had already started.
   */
  fun start() {
    synchronized(lifecycle) {
      check(!started && !stopping) { "A VdtServer starts once; build a new one to restart" }
      started = true
      try {
        startUnguarded()
      } catch (e: Throwable) {
        stop()
        throw e
      }
    }
  }

  /**
   * Releases both ports, stops the watchers and the timers. Safe to call more than once, and from any
   * thread; called while [start] is still binding, it waits for the start to finish and then stops it.
   */
  fun stop() {
    synchronized(lifecycle) {
      if (stopping) return
      stopping = true
      engine?.stop(STOP_GRACE_MS, STOP_TIMEOUT_MS)
      addressesState.value = null
      val job = appScope.coroutineContext.job
      job.cancel()
      // Not left to the bounded join below: a write already under way can't be cancelled, and a
      // replacement server must not seed its command ids while this one can still write the file. So
      // wait for that write, however long, and refuse every one after it.
      commandWriter?.close()
      // In a finally because an interrupted join throws out of runBlocking: everything is stopped by
      // then, and with `stopping` already set no later stop() would get here to release awaitStop().
      try {
        runBlocking { withTimeoutOrNull(STOP_JOIN_MS) { job.join() } }
      } finally {
        stopped.countDown()
      }
    }
  }

  /** Blocks until [stop] has finished. */
  fun awaitStop() {
    stopped.await()
  }

  private fun startUnguarded() {
    // Tried before anything starts, because Netty is slow to say no: a refused bind shuts its two event
    // loops down with their default two-second quiet period each, so "port taken" would arrive after
    // four seconds of nothing. The trial can still lose a race, but only to something started in the
    // same instant — and then Netty's own refusal is the slow, correct answer.
    try {
      ServerSocket(settings.port).close()
    } catch (e: BindException) {
      throw BindException("Port ${settings.port} is already in use (${e.message})")
    }
    val telemetryPath = settings.telemetryPath
    val gameDir = settings.gameDir
    log.info("Game directory: {}", gameDir)
    log.info("Telemetry file: {}", telemetryPath)
    log.info("Debounce: {} ms", settings.debounceMs)

    // Say so at startup rather than serving an empty dashboard. Everything downstream of this — the
    // watcher, the map image, the command channel — reads from a folder that isn't there, and the
    // symptom (a terminal that connects fine and shows nothing) points at the wrong half of the setup.
    if (!gameDir.isDirectory()) {
      log.warn("Game directory not found: {}", gameDir)
      settings.gameDirCandidates.forEach { log.warn("  looked in: {}", it) }
      log.warn(
        "Choose the folder holding your FS25 profile (the one with modSettings/ in it) in VDTerminal's " +
          "Settings, or set VDT_GAME_DIR to it.",
      )
    }

    // One watcher over the telemetry directory feeds a StateFlow per file. taskList.json and
    // cropRotation.json are optional: a file's absence is the "mod not installed" signal, so those
    // flows reset to null when the file is gone.
    val watcher = TelemetryWatcher(telemetryPath.parent, settings.debounceMs)
    val telemetryState =
      watcher.register(telemetryPath.fileName.toString(), nullOnAbsent = false) {
        VdtParser.parseJson(it)
      }
    val taskListState = watcher.register("taskList.json", nullOnAbsent = true) { VdtParser.parseTaskList(it) }
    val cropRotationState =
      watcher.register("cropRotation.json", nullOnAbsent = true) { VdtParser.parseCropRotation(it) }
    val realisticCropRotationState =
      watcher.register("realisticCropRotation.json", nullOnAbsent = true) { VdtParser.parseRealisticCropRotation(it) }
    // map.json is event-driven too, but its absence means "no data yet / export off" rather than
    // "mod not installed" — either way the app must drop its overlays, so null broadcasts as well.
    val mapState = watcher.register("map.json", nullOnAbsent = true) { VdtParser.parseMap(it) }
    // mapVehicles.json rewrites on the mod's own ~1 s vehicle interval; same absence rule.
    val mapVehiclesState = watcher.register("mapVehicles.json", nullOnAbsent = true) { VdtParser.parseMapVehicles(it) }
    // gpsCourse.json is rewritten only when the steering course changes — once per field, not on a
    // clock. Same absence rule; an empty course is published as a file rather than by deleting it.
    val gpsCourseState = watcher.register("gpsCourse.json", nullOnAbsent = true) { VdtParser.parseGpsCourse(it) }
    // fieldInfo.json is interval-driven (per-field agronomy, resampled as crops grow); same "absence
    // means no data / export off" rule as map.json — the app drops back to the geometry rows.
    val fieldInfoState = watcher.register("fieldInfo.json", nullOnAbsent = true) { VdtParser.parseFieldInfo(it) }
    // production.json / storage.json rewrite on the mod's own ~2 s interval; same absence rule as map.json.
    val productionState =
      watcher.register("production.json", nullOnAbsent = true) { VdtParser.parseProduction(it) }
    val storageState =
      watcher.register("storage.json", nullOnAbsent = true) { VdtParser.parseStorage(it) }
    // husbandry.json is interval-driven too (own animal pens); same absence rule.
    val husbandryState = watcher.register("husbandry.json", nullOnAbsent = true) { VdtParser.parseHusbandry(it) }
    // missions.json is event-driven (a contract generated/accepted/finished) plus a slow interval for
    // the countdown; same absence rule -- the app must clear contracts rather than offer stale ones.
    val missionsState = watcher.register("missions.json", nullOnAbsent = true) { VdtParser.parseMissions(it) }
    // finance.json is interval-driven plus kicked by a money notification / month rollover / loan
    // change; same absence rule -- a stale balance is the last thing this dashboard should show.
    val financeState = watcher.register("finance.json", nullOnAbsent = true) { VdtParser.parseFinance(it) }
    // invoices.json is purely event-driven (an invoice raised/paid/withdrawn/answered/penalised). Here
    // the absence rule carries an extra meaning: the file only ever exists when FS25_Invoices is
    // installed, so null is what tells the app the whole feature is unavailable.
    val invoicesState = watcher.register("invoices.json", nullOnAbsent = true) { VdtParser.parseInvoices(it) }
    // cropCalendar.json is event-driven and nearly static -- rewritten once per in-game day for the
    // today marker. Same absence rule: on a different map the crop list is a different set entirely, so
    // the app must clear rather than keep the last one.
    val cropCalendarState =
      watcher.register("cropCalendar.json", nullOnAbsent = true) { VdtParser.parseCropCalendar(it) }
    // weather.json is event-driven on the in-game hour; same absence rule -- a stale forecast is worse
    // than none, since it is read to decide whether to cut hay.
    val weatherState = watcher.register("weather.json", nullOnAbsent = true) { VdtParser.parseWeather(it) }
    // fleet.json is interval-driven (the farm's machines, their condition and ADS's maintenance
    // record); same absence rule -- a machine that has quietly stopped being reported is the one thing
    // a list of machines must not do.
    val fleetState = watcher.register("fleet.json", nullOnAbsent = true) { VdtParser.parseFleet(it) }
    // prices.json is interval-driven on the mod's 30 s cadence -- the interval the game itself
    // refreshes a multiplayer client's prices on. Same absence rule: a stale board would value today's
    // stock at last session's prices.
    val pricesState = watcher.register("prices.json", nullOnAbsent = true) { VdtParser.parsePrices(it) }
    // autoDrive.json is event-driven off AutoDrive's destination listener; absent = AutoDrive not
    // installed, which the app must hear as such rather than keep last session's network.
    val autoDriveState = watcher.register("autoDrive.json", nullOnAbsent = true) { VdtParser.parseAutoDrive(it) }
    watcher.launchIn(appScope)

    // The ground-layer rasters live in their own folder, one file per plane plus index.json naming the
    // planes this map offers. Which planes exist is the mod's to decide (base game today, Precision
    // Farming later), so the planes are taken as a keyed map rather than registered by name -- see
    // TelemetryWatcher.registerRest. Its own watcher because it is its own directory; the folder appears
    // when the mod loads a map, which the watcher's retry loop already handles.
    val layerWatcher = TelemetryWatcher(telemetryPath.parent.resolve("mapLayers"), settings.debounceMs)
    val mapLayerCatalogState =
      layerWatcher.register("index.json", nullOnAbsent = true) { VdtParser.parseMapLayerCatalog(it) }
    val mapLayerState = layerWatcher.registerRest { VdtParser.parseMapLayer(it) }
    layerWatcher.launchIn(appScope)

    // Every channel's declared version in one map, for the desktop app's Status page -- the same names and
    // the same versions the dashboard compares (app FormatVersions.kt), read here off the parsed files.
    val versionFeeds: List<Flow<Pair<String, String?>>> =
      listOf(
        // The dashboard keeps the last telemetry when the file goes (disabling the export deletes it); the
        // version doesn't stay with it — no file, no entry.
        combine(telemetryState, watcher.presence(telemetryPath.fileName.toString())) { telemetry, present ->
          "telemetry" to telemetry?.version?.takeIf { present }
        },
        taskListState.map { "taskList" to it?.version },
        cropRotationState.map { "cropRotation" to it?.version },
        realisticCropRotationState.map { "realisticCropRotation" to it?.version },
        autoDriveState.map { "autoDrive" to it?.version },
        mapState.map { "map" to it?.version },
        mapVehiclesState.map { "mapVehicles" to it?.version },
        mapLayerCatalogState.map { "mapLayers" to it?.version },
        gpsCourseState.map { "gpsCourse" to it?.version },
        fieldInfoState.map { "fieldInfo" to it?.version },
        productionState.map { "production" to it?.version },
        storageState.map { "storage" to it?.version },
        husbandryState.map { "husbandry" to it?.version },
        fleetState.map { "fleet" to it?.version },
        pricesState.map { "prices" to it?.version },
        missionsState.map { "missions" to it?.version },
        financeState.map { "finance" to it?.version },
        invoicesState.map { "invoices" to it?.version },
        cropCalendarState.map { "cropCalendar" to it?.version },
        weatherState.map { "weather" to it?.version },
      )
    appScope.launch {
      combine(versionFeeds) { feeds -> feeds.mapNotNull { (name, version) -> version?.let { name to it } }.toMap() }
        .collect { formatVersionsState.value = it }
    }

    // Every brand driven this session, so a logo asked for after the player moved on is still found.
    val brandImages = BrandImages()
    appScope.launch { telemetryState.collect { brandImages.note(it?.vehicle?.brand) } }

    // Coverage: the one ground layer the server owns. Fed from the telemetry the dashboards already
    // receive, so the game does no extra work for it — see CoverageRecorder for why this is not in the
    // mod, and COVERAGE_LAYER_ID for how it reaches the app as an ordinary plane.
    val coverage = CoverageRecorder()
    // Fed from the same collector; see the course progress block below.
    val courseTracker = CourseTracker()
    val coverageState = MutableStateFlow<MapLayerData?>(null)
    appScope.launch {
      telemetryState.collect { data ->
        if (data == null) return@collect
        // The coordinates are already normalized; the terrain edge only sizes the grid. Either channel
        // that carries it will do, so coverage does not go dark because one of them is switched off —
        // and each is checked for a usable value rather than merely for being present, since a parsed
        // file with the key missing defaults it to zero.
        val terrainSize =
          listOfNotNull(mapState.value?.terrainSize, mapLayerCatalogState.value?.terrainSize)
            .firstOrNull { it > 0f } ?: 0f
        val now = System.currentTimeMillis()
        coverage.record(data.vehicle, terrainSize, now)
        courseTracker.record(data.vehicle, data.environment?.pda?.player, terrainSize, now)
      }
    }
    appScope.launch {
      while (isActive) {
        delay(COVERAGE_PUBLISH_INTERVAL_MS)
        coverage.snapshotIfChanged()?.let { coverageState.value = it }
      }
    }

    // Course progress: which stretches of the course lines have been driven with the steering assist
    // engaged, sent in place of the game's own "worked" flags — see CourseProgress for why those
    // cannot be used. Taken off a timer rather than per sample: the stretch grows by a metre or two in
    // that time, and an unchanged snapshot is dropped by the StateFlow, so an idle course sends nothing.
    val courseProgressState = MutableStateFlow<CourseProgress?>(null)
    appScope.launch { gpsCourseState.collect { courseTracker.setCourse(it) } }
    appScope.launch {
      while (isActive) {
        delay(COURSE_PROGRESS_PUBLISH_INTERVAL_MS)
        courseProgressState.value = courseTracker.snapshot()
      }
    }

    // Per-field status: the other thing the server derives rather than reads. The mod sweeps these
    // planes for the map overlay anyway, and map.json carries the field polygons in the same normalized
    // frame, so counting one against the other costs the game nothing and — unlike every server-only
    // way to ask the game the same question — works on a multiplayer client. See FieldStatusPublisher.
    val fieldStatus = FieldStatusPublisher()
    val fieldStatusState = MutableStateFlow<FieldStatuses?>(null)
    appScope.launch {
      // Both inputs, because either can move first: the raster arrives after its sweep, and the map
      // after a farmland changes hands. The publisher's caches are what make a sweep of some OTHER plane
      // — which re-emits this same keyed map — cost a string compare.
      combine(mapState, mapLayerState) { map, rasters -> fieldStatus.update(map, rasters) }
        .collect { fieldStatusState.value = it }
    }

    // Diagnostics: sample every channel's observed write cadence on a slow timer (independent of the
    // channels' own updates, so an idle channel's staleness keeps advancing). One shared flow; each
    // session collects it, same as the data channels.
    // Both watchers' files, in one feed: the panel lists channels, not directories.
    fun cadenceSnapshot(): ChannelStatsData {
      val telemetry = watcher.snapshotCadence()
      return telemetry.copy(channels = telemetry.channels + layerWatcher.snapshotCadence().channels)
    }

    channelStatsState.value = cadenceSnapshot()
    appScope.launch {
      while (isActive) {
        delay(CHANNEL_STATS_INTERVAL_MS)
        channelStatsState.value = cadenceSnapshot()
      }
    }

    appScope.launchUpdateChecks(updateState, settings.updateCheck)

    val commandPath = settings.commandPath
    val commandWriter = CommandWriter(commandPath).also { this.commandWriter = it }
    log.info("Command file: {}", commandPath)

    // Which ground-layer planes the connected dashboards are showing; the mod sweeps only those.
    val mapLayerSubscriptions =
      MapLayerSubscriptions { ids ->
        log.info("Ground-layer subscription: {}", if (ids.isEmpty()) "(none)" else ids.joinToString(","))
        commandWriter.submit(ClientMessage.SetMapLayers(ids))
      }
    // The mod reports which planes it is actually sweeping in its catalogue, so every time it says so,
    // check that against what the dashboards want and restate the command when they disagree. That is
    // what makes the subscription survive a lossy channel: the mod deletes commands.xml at every map
    // load, so a subscription sent while the game was at a menu or loading never arrived -- and since
    // the desire itself never changed, nothing else would ever send it again. It covers the reverse
    // too (a server restart under a running game, where the mod is still sweeping for dashboards that
    // are gone), which is why there is no separate startup write.
    appScope.launch {
      mapLayerCatalogState.collect { catalog ->
        if (catalog == null) return@collect // channel off / no map loaded: nothing to reconcile against
        mapLayerSubscriptions.reconcile(
          modActive = catalog.layers.filter { it.active }.map { it.id },
          offered = catalog.layers.map { it.id },
        )
      }
    }
    val sessionIds =
      java.util.concurrent.atomic
        .AtomicLong()

    val lan = LanAddresses.find()
    val httpsKeys = httpsKeyStore(settings.httpsPort, settings.port, settings.dataDir, lan)
    // Null whenever there is no listener, which is what the app's /api/https-port is told.
    val httpsPort = settings.httpsPort.takeIf { httpsKeys != null }
    val addresses = ServerAddresses.of(settings.port, httpsPort, lan.mapNotNull { it.hostAddress })

    log.info("Server starting on port {}", settings.port)
    log.info("Dashboard: http://localhost:{}", settings.port)
    lan.forEach { log.info("  from another device: http://{}:{}", it.hostAddress, settings.port) }
    if (httpsPort != null) {
      // The address to give a tablet that dims: the browser warns about the certificate once, and from
      // then on the page may keep the screen on.
      lan.forEach { log.info("  ... keeping its screen on: https://{}:{}", it.hostAddress, httpsPort) }
    }
    // The same address as a code for the tablet's camera, which beats typing an IP on a touch keyboard.
    // The HTTPS one when there is one: that is the address a tablet wants, the one that can keep its
    // screen on. One log call per code, so no other thread's line can land in the middle of it.
    addresses.forTablets.forEach { url ->
      runCatching { consoleQr(url) }.onSuccess { log.info("Scan with the tablet's camera to open {}\n{}", url, it) }
    }
    val server = embeddedServer(
      Netty,
      configure = {
        connector { port = settings.port }
        if (httpsKeys != null && httpsPort != null) {
          sslConnector(
            keyStore = httpsKeys,
            keyAlias = TlsCertificate.ALIAS,
            keyStorePassword = { TlsCertificate.password },
            privateKeyPassword = { TlsCertificate.password },
          ) { port = httpsPort }
        }
      },
    ) {
      install(WebSockets)
      install(ContentNegotiation) { json(json) }
      install(CORS) {
        anyHost() // LAN tool, same as the Go server
        allowMethod(HttpMethod.Get)
        allowMethod(HttpMethod.Post)
        // Saving a layout profile. The dashboard's own requests count as cross-origin too behind a reverse
        // proxy: the browser says https://its.name, and this server only knows its plain-HTTP self.
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Options)
        allowHeader(HttpHeaders.ContentType)
      }

      routing {
        get("/health") { call.respondText("OK") }

        // Where the secure listener is, for a page loaded over plain HTTP that has no wake lock: the
        // app offers to move there (see the app's SecureOrigin.kt). 404 when there is none.
        get("/api/https-port") {
          if (httpsPort == null) {
            call.respondText("No HTTPS listener", status = HttpStatusCode.NotFound)
          } else {
            call.respondText(httpsPort.toString())
          }
        }

        webSocket("/ws") {
          // Identifies this session for as long as its socket lives -- see mapLayerSubscriptions, the one
          // piece of per-session state the server keeps.
          val sessionId = sessionIds.incrementAndGet()
          dashboardSessions.open(
            sessionId,
            call.request.origin.remoteAddress,
            call.request.headers[HttpHeaders.UserAgent],
            pageId(call.request.queryParameters["page"]),
          )
          // Outgoing: push each StateFlow's current value on connect + every subsequent update. One job
          // per channel so the slow taskList feed broadcasts on its own cadence, not the telemetry tick.
          val sendJob =
            launch {
              telemetryState.collect { data ->
                if (data != null) {
                  val message: ServerMessage = ServerMessage.Telemetry(data)
                  send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
                }
              }
            }
          // The optional channels broadcast their null too: null means "mod not installed" (file gone),
          // and the app keeps whatever it was last sent — swallowing the null would leave it rendering
          // a stale panel for a mod that has since been uninstalled.
          val taskListJob =
            launch {
              taskListState.collect { data ->
                val message: ServerMessage = ServerMessage.TaskList(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val cropRotationJob =
            launch {
              cropRotationState.collect { data ->
                val message: ServerMessage = ServerMessage.CropRotation(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val realisticCropRotationJob =
            launch {
              realisticCropRotationState.collect { data ->
                val message: ServerMessage = ServerMessage.RealisticCropRotation(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val mapJob =
            launch {
              mapState.collect { data ->
                val message: ServerMessage = ServerMessage.MapUpdate(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val mapVehiclesJob =
            launch {
              mapVehiclesState.collect { data ->
                val message: ServerMessage = ServerMessage.MapVehicles(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val gpsCourseJob =
            launch {
              gpsCourseState.collect { data ->
                val message: ServerMessage = ServerMessage.GpsCourse(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val courseProgressJob =
            launch {
              courseProgressState.collect { data ->
                val message: ServerMessage = ServerMessage.GpsCourseProgress(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val fieldInfoJob =
            launch {
              fieldInfoState.collect { data ->
                val message: ServerMessage = ServerMessage.FieldInfo(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val productionJob =
            launch {
              productionState.collect { data ->
                val message: ServerMessage = ServerMessage.Production(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val storageJob =
            launch {
              storageState.collect { data ->
                val message: ServerMessage = ServerMessage.Storage(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val husbandryJob =
            launch {
              husbandryState.collect { data ->
                val message: ServerMessage = ServerMessage.Husbandry(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val fleetJob =
            launch {
              fleetState.collect { data ->
                val message: ServerMessage = ServerMessage.Fleet(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val pricesJob =
            launch {
              pricesState.collect { data ->
                val message: ServerMessage = ServerMessage.Prices(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val autoDriveJob =
            launch {
              autoDriveState.collect { data ->
                val message: ServerMessage = ServerMessage.AutoDrive(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val missionsJob =
            launch {
              missionsState.collect { data ->
                val message: ServerMessage = ServerMessage.Missions(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val financeJob =
            launch {
              financeState.collect { data ->
                val message: ServerMessage = ServerMessage.Finance(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val invoicesJob =
            launch {
              invoicesState.collect { data ->
                val message: ServerMessage = ServerMessage.Invoices(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val cropCalendarJob =
            launch {
              cropCalendarState.collect { data ->
                val message: ServerMessage = ServerMessage.CropCalendar(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val weatherJob =
            launch {
              weatherState.collect { data ->
                val message: ServerMessage = ServerMessage.Weather(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val channelStatsJob =
            launch {
              channelStatsState.collect { data ->
                val message: ServerMessage = ServerMessage.ChannelStats(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val fieldStatusJob =
            launch {
              fieldStatusState.collect { data ->
                val message: ServerMessage = ServerMessage.FieldStatus(data)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          // Undispatched, so it listens before the dashboard is told anything: a request is not kept for
          // whoever comes later.
          val profileRequestJob =
            launch(start = CoroutineStart.UNDISPATCHED) {
              profileRequests.collect { (id, profile) ->
                if (id != sessionId) return@collect
                val message: ServerMessage = ServerMessage.UseProfile(profile)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          val profilesJob =
            launch {
              profiles.profiles.collect { data ->
                val message: ServerMessage = ServerMessage.Profiles(data, TerminalVersion.raw)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          // The raster rows never cross the WebSocket -- only legends + a content-derived version, so
          // the app knows when to refetch the PNG from /api/map-layer/{id}.
          val mapLayersJob =
            launch {
              // The catalogue names the mod's planes; the rasters fill in each one's legend + version as
              // they are swept; coverage is the server's own and rides along on the same broadcast.
              combine(mapLayerCatalogState, mapLayerState, coverageState) { catalog, rasters, worked ->
                layersInfo(catalog, rasters, worked)
              }.collect { info ->
                val message: ServerMessage = ServerMessage.MapLayers(info)
                send(Frame.Text(json.encodeToString(ServerMessage.serializer(), message)))
              }
            }
          // Incoming: app -> mod commands. Decode and hand to the writer; ignore anything unparseable
          // so a bad frame can't kill the session. Reading `incoming` also keeps the socket alive.
          try {
            for (frame in incoming) {
              if (frame is Frame.Text) {
                try {
                  when (val message = json.decodeFromString(ClientMessage.serializer(), frame.readText())) {
                    // Session-scoped: what THIS dashboard is showing. The mod gets the union across all
                    // of them, which the registry submits when it changes -- so this one is not written
                    // through as sent. Coverage is stripped here rather than inside the registry: it is
                    // the server's own plane, and asking the mod to sweep one it has never heard of
                    // would be a mismatch its reconcile loop could never settle.
                    is ClientMessage.SetMapLayers -> {
                      mapLayerSubscriptions.show(sessionId, message.ids - COVERAGE_LAYER_ID)
                    }

                    else -> {
                      commandWriter.submit(message)
                    }
                  }
                } catch (e: Exception) {
                  log.warn("Ignoring unparseable client message", e)
                }
              }
            }
          } finally {
            dashboardSessions.close(sessionId)
            sendJob.cancel()
            taskListJob.cancel()
            cropRotationJob.cancel()
            realisticCropRotationJob.cancel()
            mapJob.cancel()
            mapVehiclesJob.cancel()
            gpsCourseJob.cancel()
            courseProgressJob.cancel()
            fieldInfoJob.cancel()
            productionJob.cancel()
            storageJob.cancel()
            husbandryJob.cancel()
            fleetJob.cancel()
            pricesJob.cancel()
            autoDriveJob.cancel()
            missionsJob.cancel()
            financeJob.cancel()
            invoicesJob.cancel()
            cropCalendarJob.cancel()
            weatherJob.cancel()
            channelStatsJob.cancel()
            fieldStatusJob.cancel()
            mapLayersJob.cancel()
            profilesJob.cancel()
            profileRequestJob.cancel()
            // This dashboard is gone, so its planes stop counting toward the union: the last one to
            // leave takes the mod's sweep with it. Last, because it can throw: a changed union is
            // written straight to commands.xml, and a failed write must not leave the session counted.
            // The session is out of the registry either way, and the mod's next catalogue write has
            // reconcile() restate the union it missed.
            try {
              mapLayerSubscriptions.forget(sessionId)
            } catch (e: Exception) {
              log.warn("Could not write the map-layer subscription after a dashboard left", e)
            }
          }
        }

        // The mod's swept planes plus the server's coverage mask, under one route: to the app they are
        // all just ground layers, fetched by id at the version the broadcast gave it.
        mapLayerRoute {
          val worked = coverageState.value
          if (worked == null) mapLayerState.value else mapLayerState.value + (COVERAGE_LAYER_ID to worked)
        }

        brandImageRoute(brandImages, { settings.gameDir }) { telemetryState.value?.vehicle?.brand }

        // Coverage is a trail the driver decides is finished — a new day, a new job, a field done — so
        // clearing it is a control rather than a rule. There is nothing for the mod to do here: the mask
        // never existed in the game, so this is the whole of it.
        post("/api/coverage/reset") {
          coverage.reset()
          // Published straight away rather than waiting for the timer: the app is about to be told a new
          // version exists and would otherwise refetch the old mask and redraw what was just cleared.
          coverage.snapshotIfChanged()?.let { coverageState.value = it }
          call.respondText("OK")
        }

        // The PDA overview: the only asset served from outside our own folders, at a path the *game*
        // chose on a machine we know nothing about. Every branch therefore says what it saw, and says
        // the same thing back to the browser — the failure looks like an empty map on someone else's
        // screen, and whoever is looking at it has neither this console nor the file.
        get("/api/map-image") {
          val filename =
            telemetryState.value
              ?.environment
              ?.pda
              ?.filename
          if (filename.isNullOrBlank()) {
            log.warn("Map image requested, but the mod has reported no PDA image for this map")
            call.respondText(
              "The mod reported no PDA image for this map. Its own log says why: look for 'PDA:' in log.txt.",
              status = HttpStatusCode.NotFound,
            )
            return@get
          }
          // INFO, not DEBUG: this is the line a bug report needs, and the request happens once a session.
          log.info("Map image requested: the mod reports {} (game folder {})", filename, gameDir)
          val lookup = AssetResolver.lookupTexture(gameDir, filename)
          val asset = lookup.asset
          if (asset == null) {
            log.warn("Map image not found: {}. Looked at: {}", filename, lookup.tried.joinToString(" | "))
            call.respondText(
              buildString {
                appendLine("Map image not found.")
                appendLine("The mod reported: $filename")
                appendLine("Game folder:     $gameDir")
                appendLine("Looked at:")
                lookup.tried.forEach { appendLine("  $it") }
                append("If the game or its mods live somewhere else, point the server there with VDT_GAME_DIR.")
              },
              status = HttpStatusCode.NotFound,
            )
            return@get
          }
          try {
            // Decoded by the file actually found, not the one declared: a declared .png is usually a .dds.
            val (bytes, contentType) = ImagePipeline.process(asset.bytes, asset.entry ?: asset.path.toString())
            log.info("Map image served from {} as {} ({} bytes)", asset.source, contentType, bytes.size)
            call.respondBytes(bytes, ContentType.parse(contentType))
          } catch (e: Exception) {
            log.error("Failed to process map image {} from {}", filename, asset.source, e)
            call.respondText(
              "Map image could not be decoded: ${e.message}\nSource: ${asset.source}",
              status = HttpStatusCode.InternalServerError,
            )
          }
        }

        wakeLockLogRoute(dashboardSessions::report)

        profileRoutes(profiles, dashboardSessions::usesProfile)

        // The built wasm dashboard. Declared last so /health, /ws and /api take precedence.
        dashboardRoute()
      }
    }
    // Kept before it binds, so a bind that fails half-way (HTTP up, HTTPS refused) is still stopped.
    engine = server
    server.start(wait = false)
    // Only now, with the listeners up: a failed bind must not leave an address behind that nothing
    // answers on. Published after the engine is kept, so even a stop() it set off on this very thread
    // would find the engine to stop.
    addressesState.value = addresses
  }
}

/**
 * The headless terminal: one server from `settings.yml` and the environment, running until the
 * process is stopped.
 */
fun main() {
  val dataDir = Config.dataDir()
  val stored = SettingsFile.read(dataDir)
  LogLevels.apply(stored.logLevel)
  val server = VdtServer(ServerSettings.resolve(stored, dataDir))
  server.start()
  server.awaitStop()
}
