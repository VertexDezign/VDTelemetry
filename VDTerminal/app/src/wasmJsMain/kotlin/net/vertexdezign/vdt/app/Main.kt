package net.vertexdezign.vdt.app

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.russhwolf.settings.StorageSettings
import io.ktor.client.HttpClient
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import net.vertexdezign.vdt.ProfileInUse
import net.vertexdezign.vdt.WakeLockReport
import net.vertexdezign.vdt.app.alerts.AlertEngine
import net.vertexdezign.vdt.app.alerts.AlertInputs
import net.vertexdezign.vdt.app.alerts.AlertSeverity
import net.vertexdezign.vdt.app.alerts.ModFormatAlerts
import net.vertexdezign.vdt.app.apps.AppRegistry
import net.vertexdezign.vdt.app.net.ConnectionState
import net.vertexdezign.vdt.app.net.TelemetryRepository
import net.vertexdezign.vdt.app.pages.PageStore
import net.vertexdezign.vdt.app.profiles.HttpProfileApi
import net.vertexdezign.vdt.app.profiles.ProfileSync
import net.vertexdezign.vdt.app.state.DisplayRequest
import net.vertexdezign.vdt.app.state.DisplayStore
import net.vertexdezign.vdt.app.state.FavouritesStore
import net.vertexdezign.vdt.app.state.LanguageStore
import net.vertexdezign.vdt.app.state.ThemeStore
import net.vertexdezign.vdt.app.state.UiScaleStore
import net.vertexdezign.vdt.app.state.VdtStore
import kotlin.random.Random

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
  // Before anything reads storage: a hand-over from the plain-HTTP address has to be in place before
  // the stores load, or they load their defaults and the user's pages land behind them.
  SecureOrigin.importHandover()

  val scope = MainScope()

  // Build URLs from the page location, same as the old socket.ts / API proxy.
  val location = window.location
  val wsProtocol = if (location.protocol == "https:") "wss:" else "ws:"
  // Made up once per page load and sent with the socket and the wake-lock reports alike, so the server
  // can tell which reports belong to which dashboard — an address can't, two browsers share one.
  val page = Random.nextLong().toULong().toString(36)
  val wsUrl = "$wsProtocol//${location.host}/ws?page=$page"
  val mapUrl = "${location.protocol}//${location.host}/api/map-image"
  val mapLayerUrl = "${location.protocol}//${location.host}/api/map-layer"
  val brandImageUrl = "${location.protocol}//${location.host}/api/brand-image"
  // The coverage mask lives on the server, so clearing it is an HTTP call rather than a mod command.
  val coverageResetUrl = "${location.protocol}//${location.host}/api/coverage/reset"

  val repository = TelemetryRepository(scope, wsUrl)
  repository.start()

  val settings = StorageSettings()

  // Display mode is settled before the first composition: the URL sets it, storage keeps it. Reading
  // `location.search` here is the app's only routing — everything downstream just sees a pinned id.
  val display = DisplayStore(settings)
  display.apply(DisplayRequest.parse(location.search))

  // Screen wake lock: reflect whether the lock is *actually* held. The request resolves
  // asynchronously and can fail (e.g. Firefox iOS), and the browser drops the lock when the tab
  // hides, so poll the flag into a flow the store exposes.
  //
  // A display asks for it up front — there is no header toggle on one, and a cluster that dims after
  // 30 seconds is useless. The Wake Lock spec needs no user gesture, but a browser that declines the
  // unprompted request gets one more try on the first touch; if it still refuses, the reveal overlay
  // is where that shows.
  if (display.target.value != null) WakeLock.enable()
  val wakeLock = MutableStateFlow(currentWakeStatus())
  // The same poll tells the server which route this page took and whether it held, for its console
  // (see WakeLockReport) — once each time that settles into something new.
  val wakeReports = SettledChange<WakeLockReport>()
  val wakeReportUrl = "${location.protocol}//${location.host}/api/wake-lock?page=$page"
  // Posted one at a time, so a slow post can't land after the newer one; conflated, so only the newest
  // waits. The last one goes again whenever the socket connects: a restarted server knows no report,
  // and an unchanged state would not be sent again on its own.
  val reportQueue = Channel<WakeLockReport>(Channel.CONFLATED)
  var lastReport: WakeLockReport? = null
  scope.launch { for (report in reportQueue) postWakeLockReport(wakeReportUrl, report) }
  scope.launch {
    repository.connection.collect { if (it == ConnectionState.Connected) lastReport?.let(reportQueue::trySend) }
  }
  scope.launch {
    while (isActive && WakeLock.supported) {
      wakeLock.value = currentWakeStatus()
      wakeReports.offer(WakeLock.report())?.let { report ->
        println("VDT: wake lock $report")
        lastReport = report
        reportQueue.trySend(report)
      }
      delay(500)
    }
  }

  // The HTTPS address, offered when this page can't keep the screen on properly (see SecureOrigin).
  val httpsPort = MutableStateFlow<Int?>(null)
  scope.launch { httpsPort.value = SecureOrigin.httpsPort() }

  // Every app's alert rules run shell-wide over the raw data streams, whatever is on screen. A
  // tick of any channel re-evaluates all rules against the latest snapshot of every channel.
  // Ahead of the alert engine, which writes each message in the language this device is showing.
  val language = LanguageStore(settings, window.navigator.language)
  val alerts =
    AlertEngine(AppRegistry.apps.flatMap { it.alerts } + ModFormatAlerts.rules) {
      language.currentStrings()
    }
  // The document's own lang, so the browser hyphenates, spell-checks and reads aloud in the language the
  // terminal is drawn in rather than the English index.html ships with.
  scope.launch {
    combine(language.choice, language.gameLanguage) { choice, game -> language.resolve(choice, game) }
      .collect { document.documentElement?.setAttribute("lang", it.code) }
  }
  scope.launch {
    combine(
      repository.telemetry,
      repository.taskList,
      repository.mapData,
      repository.fieldInfo,
      repository.fieldStatus,
    ) { telemetry, taskList, mapData, fieldInfo, fieldStatus ->
      AlertInputs(
        telemetry = telemetry,
        taskList = taskList,
        mapData = mapData,
        fieldInfo = fieldInfo,
        fieldStatus = fieldStatus,
      )
    }.combine(repository.formatVersions) { inputs, formatVersions -> inputs.copy(formatVersions = formatVersions) }
      .collect { alerts.process(it) }
  }

  // Audible cue per raise, alongside the banner. Info stays silent — it's passive by definition;
  // a chime the driver must react to means at least Warning.
  //
  // Silent on a display, which shows no banners either: the tablet announces things, so two screens in
  // one cab don't chime at each other slightly out of sync. Read live rather than at startup so
  // leaving display mode restores the sound without a reload.
  AlertSound.install()
  scope.launch {
    alerts.raised.collect {
      if (display.target.value == null && it.rule.severity != AlertSeverity.Info) AlertSound.play()
    }
  }

  // The layout, and the profile on the server it may follow.
  val pages = PageStore(settings)
  val favourites = FavouritesStore(settings)
  val profileApi = HttpProfileApi("${location.protocol}//${location.host}")
  val profiles =
    ProfileSync(scope, settings, pages, favourites, profileApi, { language.currentStrings().profiles.ownLayoutName })
  profiles.start(repository.profileMessages)
  // Said again on every connect, since a restarted server has not heard it.
  scope.launch {
    combine(repository.connection, profiles.inUse) { connection, inUse ->
      if (connection == ConnectionState.Connected) ProfileInUse(inUse) else null
    }.distinctUntilChanged().collect { report -> report?.let { profileApi.reportInUse(page, it.profile) } }
  }

  val store =
    VdtStore(
      telemetry = repository.telemetry,
      connection = repository.connection,
      sampleIntervalMs = repository.sampleIntervalMs,
      taskList = repository.taskList,
      cropRotation = repository.cropRotation,
      realisticCropRotation = repository.realisticCropRotation,
      mapData = repository.mapData,
      mapVehicles = repository.mapVehicles,
      gpsCourse = repository.gpsCourse,
      courseProgress = repository.courseProgress,
      mapLayers = repository.mapLayers,
      fieldInfo = repository.fieldInfo,
      fieldStatus = repository.fieldStatus,
      production = repository.production,
      storage = repository.storage,
      husbandry = repository.husbandry,
      prices = repository.prices,
      fleet = repository.fleet,
      missions = repository.missions,
      finance = repository.finance,
      invoices = repository.invoices,
      cropCalendar = repository.cropCalendar,
      weather = repository.weather,
      autoDrive = repository.autoDrive,
      channelStats = repository.channelStats,
      wakeLock = wakeLock.asStateFlow(),
      secureAddressOffered = httpsPort.map { it != null }.stateIn(scope, SharingStarted.Eagerly, false),
      mapUrl = mapUrl,
      mapLayerUrl = mapLayerUrl,
      brandImageUrl = brandImageUrl,
      coverageResetUrl = coverageResetUrl,
      settings = settings,
      pages = pages,
      profiles = profiles,
      alerts = alerts,
      favourites = favourites,
      display = display,
      theme = ThemeStore(settings, systemPrefersDark()),
      uiScale = UiScaleStore(settings),
      language = language,
      onToggleWakeLock = {
        WakeLock.toggle()
        wakeLock.value = currentWakeStatus()
      },
      onOpenSecureAddress = { httpsPort.value?.let(SecureOrigin::open) },
      onReload = {
        // Without the query once display mode was left: `?display=` would pin the device again.
        if (display.target.value == null && location.search.isNotEmpty()) {
          location.assign(location.pathname)
        } else {
          location.reload()
        }
      },
      onCommand = repository::send,
    )

  ComposeViewport(document.body!!) { App(store) }
}

private fun currentWakeStatus(): WakeLockStatus = when {
  !WakeLock.supported -> WakeLockStatus.Unsupported
  WakeLock.active -> WakeLockStatus.On
  else -> WakeLockStatus.Off
}

private val reportJson = Json { encodeDefaults = false }

/**
 * Best-effort: a report that doesn't arrive costs a line in the console, and the next change sends
 * its own state whole rather than a difference, so nothing has to be resent.
 */
private suspend fun postWakeLockReport(url: String, report: WakeLockReport) {
  val client = HttpClient()
  try {
    // Bounded: reports go one at a time, and a post the network never settles would hold every newer
    // one behind it. A report given up on is only a line the console misses; the next one follows.
    withTimeoutOrNull(WAKE_REPORT_TIMEOUT_MS) {
      client.post(url) {
        contentType(ContentType.Application.Json)
        setBody(reportJson.encodeToString(WakeLockReport.serializer(), report))
      }
    }
  } catch (_: Exception) {
  } finally {
    client.close()
  }
}

private const val WAKE_REPORT_TIMEOUT_MS = 5_000L
