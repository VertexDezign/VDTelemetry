package net.vertexdezign.vdt.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import net.vertexdezign.vdt.app.alerts.AlertBannerHost
import net.vertexdezign.vdt.app.alerts.NotificationCenter
import net.vertexdezign.vdt.app.apps.AppRegistry
import net.vertexdezign.vdt.app.apps.availableApps
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.net.ConnectionState
import net.vertexdezign.vdt.app.pages.Page
import net.vertexdezign.vdt.app.pages.Situation
import net.vertexdezign.vdt.app.pages.VehiclePagesPicker
import net.vertexdezign.vdt.app.pages.autoPage
import net.vertexdezign.vdt.app.pages.autoSwitch
import net.vertexdezign.vdt.app.pages.pageSources
import net.vertexdezign.vdt.app.pages.visibleIn
import net.vertexdezign.vdt.app.panels.Footer
import net.vertexdezign.vdt.app.panels.Header
import net.vertexdezign.vdt.app.panels.rememberBrandLogo
import net.vertexdezign.vdt.app.profiles.ProfileNoticeBar
import net.vertexdezign.vdt.app.profiles.ProfilePicker
import net.vertexdezign.vdt.app.state.Favourite
import net.vertexdezign.vdt.app.state.FavouritesStore
import net.vertexdezign.vdt.app.state.LocalVdtStore
import net.vertexdezign.vdt.app.state.ThemeStore
import net.vertexdezign.vdt.app.state.VdtStore
import net.vertexdezign.vdt.app.state.resolveDisplay
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.app.theme.VdtPalette
import net.vertexdezign.vdt.app.theme.VdtTheme
import net.vertexdezign.vdt.model.VdtData

/**
 * The navigator a display gets: it is pinned to one screen, so asking to open another is a no-op.
 * A top-level value rather than a lambda in the composition because [LocalNavigator] is static — a
 * value that changes identity would recompose the whole subtree.
 */
private val NoNavigation: (Screen) -> Unit = {}

@Composable
fun App(store: VdtStore, modifier: Modifier = Modifier) {
  CompositionLocalProvider(LocalVdtStore provides store) {
    val telemetry by store.telemetry.collectAsState()
    val connection by store.connection.collectAsState()
    val pages by store.pages.pages.collectAsState()
    val favourites by store.favourites.favourites.collectAsState()
    val display by store.display.target.collectAsState()

    val layoutGeneration by store.profiles.generation.collectAsState()

    // Where the player is decides which pages there are (a vehicle's own only in that vehicle) and which
    // one opens. Null on a display: a screen pinned to the cluster must not flip to the Farm page because
    // you stepped out of the tractor. Leaving display mode counts as arriving, so the shell it hands back
    // to lands on the right page.
    val situation = telemetry?.let(Situation::of).takeIf { display == null }
    val visiblePages = remember(pages, situation) { pages.visibleIn(situation) }

    var screen by remember { mutableStateOf(initialScreen(pages, situation)) }
    // Auto-switch on getting in, getting out and changing vehicles. Keyed on that and not on the page it
    // leads to, so a manual pick stays put until the next change, and so does the page whose own
    // auto-show setting is being edited. Only pages auto-show; apps are opened by hand.
    val arrived = remember { mutableStateOf<Arrival?>(null) }
    LaunchedEffect(situation, layoutGeneration) {
      val last = arrived.value
      val next =
        when {
          situation == null -> null

          // Another profile's pages: what opened before was one of the old ones.
          last != null && last.generation != layoutGeneration ->
            pages.autoPage(situation)?.takeIf { it.id != last.autoPageId }

          else -> pages.autoSwitch(last?.situation, situation)
        }
      next?.let { screen = Screen.OpenPage(it.id) }
      arrived.value = situation?.let { Arrival(it, layoutGeneration, pages.autoPage(it)?.id) }
    }
    // The open page can vanish: deleted in edit mode, or its vehicle left. What is shown falls back in the
    // same frame, since the pager must never get pages without the one it is on; [screen] follows.
    val shown = screen.orFallback(pages, situation)
    LaunchedEffect(pages, situation, screen) {
      // Against the store's own list: a page made a moment ago may not have reached this composition.
      screen = screen.orFallback(store.pages.pages.value, situation)
    }

    val currentVehicle = situation?.vehicle
    var launcherOpen by remember { mutableStateOf(false) }
    var notificationsOpen by remember { mutableStateOf(false) }
    var profilesOpen by remember { mutableStateOf(false) }
    var copyingPages by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }

    // The one way into a screen change, shared by the shell, the launcher and any widget that
    // navigates (see LocalNavigator). Remembered so the composition local's value is stable — a
    // static local recomposes its whole subtree when the value changes, and this one never should.
    // Apps aren't editable, so opening one ends edit mode.
    val openScreen =
      remember {
        { target: Screen ->
          if (target is Screen.OpenApp) editing = false
          screen = target
        }
      }

    // The language: the device's pick, else the game's. Recorded as it arrives so a cold load or a
    // dropped connection keeps speaking it; see LanguageStore.
    val gameLanguage = telemetry?.environment?.language
    LaunchedEffect(gameLanguage) { store.language.observeGame(gameLanguage) }
    val languageChoice by store.language.choice.collectAsState()
    val lastGameLanguage by store.language.gameLanguage.collectAsState()
    val numberChoice by store.language.numberChoice.collectAsState()
    val strings = store.language.strings(languageChoice, lastGameLanguage, numberChoice)

    val themeMode by store.theme.mode.collectAsState()
    val systemDark by store.theme.systemDark.collectAsState()
    val uiScale by store.uiScale.percent.collectAsState()
    // The per-device UI size, applied as a density: every dp and sp below scales together, touch
    // targets included, so nothing has to know about it. See UiScaleStore.
    val baseDensity = LocalDensity.current
    val scaled = remember(baseDensity, uiScale) { Density(baseDensity.density * uiScale / 100f, baseDensity.fontScale) }
    CompositionLocalProvider(LocalDensity provides scaled, LocalStrings provides strings) {
      VdtTheme(if (ThemeStore.isDark(themeMode, systemDark)) VdtPalette.Dark else VdtPalette.Light) {
        val pinned = display
        // A pinned display goes black, and only a pinned display. The tablet is a thing you hold under
        // a cab roof and its light panels are right for that; a phone clamped to the A-pillar is an
        // instrument in the driver's eyeline at night, and the cluster tiles it carries are black
        // already — on the terminal's grey the gutters between them lit up as a grid of seams, which is
        // the one part of the picture that isn't the instrument. Leaving display mode restores it.
        Box(modifier.fillMaxSize().background(if (pinned != null) VdtColors.Black else VdtColors.Light)) {
          val data = telemetry
          // A layout taken from a profile starts its screen afresh: a tile reads its view state once, and
          // would go on with the zoom and filters it had before.
          key(layoutGeneration) {
            when {
              // A display owns the whole viewport, including the pre-first-frame state — see [DisplayShell].
              // Navigation is inert there: the device is pinned to one screen, so a widget that would
              // otherwise open an app has nowhere to go, and the way to change what's shown is the URL.
              pinned != null ->
                CompositionLocalProvider(LocalNavigator provides NoNavigation) {
                  DisplayShell(
                    screen = resolveDisplay(pinned, pages),
                    target = pinned,
                    pages = pages,
                    ready = data != null,
                    onExit = store.display::clear,
                  )
                }

              data == null -> LoadingScreen()

              else ->
                CompositionLocalProvider(LocalNavigator provides openScreen) {
                  Shell(
                    data,
                    shown,
                    visiblePages,
                    editing = editing,
                    onOpenScreen = openScreen,
                    onToggleEdit = { editing = !editing },
                    onOpenLauncher = { launcherOpen = true },
                    onOpenNotifications = { notificationsOpen = true },
                    onOpenProfiles = { profilesOpen = true },
                  )
                }
            }
          }

          // Over the display's screen, at the foot: it has no header to go under. The shell has its own.
          // Dark whatever the theme, like the screen it covers: this is in the driver's eyeline at night.
          if (pinned != null) {
            VdtTheme(VdtPalette.Dark) {
              ProfileNoticeBar(Modifier.align(Alignment.BottomCenter).padding(12.dp).clip(RoundedCornerShape(10.dp)))
            }
          }

          // Shell-level, so banners survive navigation; below the header so they don't cover its
          // controls. Deliberately under the connection scrim — stale-data banners shouldn't outrank
          // "connection lost".
          //
          // Not on a display: the tablet owns announcing things, so one alert doesn't raise itself twice
          // in one cab, and the cluster keeps the readout it exists for.
          if (pinned == null) {
            AlertBannerHost(
              store.alerts.raised,
              Modifier.align(Alignment.TopCenter).padding(top = 72.dp),
            )
          }

          if (notificationsOpen) {
            NotificationCenter(
              history = store.alerts.history.collectAsState().value,
              // Marks the entries whose condition is still true, so the log reads differently from a
              // second copy of the active set.
              activeIds = store.alerts.active.collectAsState().value.mapTo(mutableSetOf()) { it.rule.id },
              onClear = store.alerts::clearHistory,
              onDismiss = { notificationsOpen = false },
            )
          }

          if (profilesOpen) {
            ProfilePicker(
              profiles = store.profiles.profiles.collectAsState().value,
              inUse = store.profiles.inUse.collectAsState().value,
              onUse = { id ->
                profilesOpen = false
                scope.launch { if (id == null) store.profiles.stopFollowing() else store.profiles.use(id) }
              },
              onSaveAsNew = { name ->
                profilesOpen = false
                scope.launch { store.profiles.saveAsNew(name) }
              },
              onDismiss = { profilesOpen = false },
            )
          }

          // Gone with the vehicle the pages were to be copied to.
          if (copyingPages && currentVehicle != null) {
            VehiclePagesPicker(
              vehicle = currentVehicle,
              sources = pages.pageSources(currentVehicle),
              onCopy = { source ->
                copyingPages = false
                val copies = store.pages.copyVehicle(source.vehicle.key, currentVehicle)
                val opened = copies.firstOrNull { currentVehicle.key in it.defaultFor } ?: copies.firstOrNull()
                opened?.let { openScreen(Screen.OpenPage(it.id)) }
              },
              onDismiss = { copyingPages = false },
            )
          }

          if (launcherOpen) {
            Launcher(
              apps = availableApps(),
              pages = visiblePages,
              screen = shown,
              onOpen = {
                openScreen(it)
                launcherOpen = false
              },
              onCreatePage = {
                // Open the new (empty) page straight into edit mode — there's nothing on it yet.
                screen = Screen.OpenPage(store.pages.create().id)
                editing = true
                launcherOpen = false
              },
              // The launcher counts the pages it shows, the store all of them.
              onReorder = { from, to ->
                store.pages.reorder(pages.indexOf(visiblePages[from]), pages.indexOf(visiblePages[to]))
              },
              // Keep the launcher open so the restored pages appear in place for the user to pick. Not
              // offered while the starter pages exist, given to vehicles: there is nothing to bring back.
              onRestoreDefaults = store.pages::restoreDefaults.takeIf { pages.isEmpty() },
              onCopyPages = {
                launcherOpen = false
                copyingPages = true
              }.takeIf { currentVehicle != null && pages.pageSources(currentVehicle).isNotEmpty() },
              onDismiss = { launcherOpen = false },
              // Pinning happens here because the launcher is the drawer everything else lives in —
              // it's where you decide what gets promoted out of it onto the bar.
              pinned = favourites.mapTo(mutableSetOf()) { it.toScreen() },
              canPinMore = favourites.size < FavouritesStore.MAX,
              onTogglePin = { store.favourites.toggle(Favourite.of(it)) },
            )
          }
        }

        // Last, so it sits above the launcher and the notification centre as well: nothing outranks
        // "connection lost", and an overlay drawn over it would take the taps it is there to swallow.
        if (connection != ConnectionState.Connected) {
          Box(
            Modifier
              .fillMaxSize()
              .background(VdtColors.Black.copy(alpha = 0.55f))
              // Swallows every touch. A background alone lets them through to the controls it dims,
              // and a command tapped there has nowhere to go: it waits, and CommandQueue drops it.
              .pointerInput(Unit) {
                awaitPointerEventScope {
                  while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
              },
            contentAlignment = Alignment.Center,
          ) {
            Text(
              if (connection == ConnectionState.Connecting) strings.shell.connecting else strings.shell.connectionLost,
              color = VdtColors.White,
              fontSize = 22.sp,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
    }
  }
}

/** The last [Situation] a page was opened for, and which one that was. */
private data class Arrival(val situation: Situation, val generation: Int, val autoPageId: String?)

/** The page that should auto-show, else any page, else the first app (the user deleted every page). */
private fun initialScreen(pages: List<Page>, situation: Situation?): Screen =
  (situation?.let(pages::autoPage) ?: pages.visibleIn(situation).firstOrNull())?.let { Screen.OpenPage(it.id) }
    ?: Screen.OpenApp(AppRegistry.apps.first().id)

/** This screen, or [initialScreen] when it is a page there is none of here. */
private fun Screen.orFallback(pages: List<Page>, situation: Situation?): Screen =
  if (this is Screen.OpenPage && pages.visibleIn(situation).none { it.id == pageId }) {
    initialScreen(pages, situation)
  } else {
    this
  }

@Composable
internal fun LoadingScreen() {
  Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Text(LocalStrings.current.shell.loading, color = VdtColors.Green, fontSize = 28.sp, fontWeight = FontWeight.Bold)
  }
}

@Composable
private fun Shell(
  data: VdtData,
  screen: Screen,
  pages: List<Page>,
  editing: Boolean,
  onOpenScreen: (Screen) -> Unit,
  onToggleEdit: () -> Unit,
  onOpenLauncher: () -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenProfiles: () -> Unit,
) {
  val store = LocalVdtStore.current
  val profiles by store.profiles.profiles.collectAsState()
  val profileInUse by store.profiles.inUse.collectAsState()
  val wakeLock by store.wakeLock.collectAsState()
  val theme by store.theme.mode.collectAsState()
  val uiScale by store.uiScale.percent.collectAsState()
  val language by store.language.choice.collectAsState()
  val numberStyle by store.language.numberChoice.collectAsState()
  val secureOffered by store.secureAddressOffered.collectAsState()
  var secureDismissed by remember { mutableStateOf(SecureNoticeDismissal.isDismissed(store.settings)) }

  Column(Modifier.fillMaxSize()) {
    Header(
      data.environment,
      data.vehicle,
      wakeLock = wakeLock,
      editing = editing,
      // Only pages have an editable layout; the edit toggle is hidden while an app is open.
      canEdit = screen is Screen.OpenPage,
      onToggleWakeLock = store.onToggleWakeLock,
      onToggleEdit = onToggleEdit,
      theme = theme,
      onThemeChange = store.theme::set,
      uiScale = uiScale,
      onUiScaleChange = store.uiScale::set,
      language = language,
      onLanguageChange = store.language::set,
      numberStyle = numberStyle,
      onNumberStyleChange = store.language::setNumbers,
      profileName = profiles.firstOrNull { it.id == profileInUse }?.name,
      onOpenProfiles = onOpenProfiles,
      brandLogo = rememberBrandLogo(store.brandImageUrl, data.vehicle?.brand),
    )

    if (secureOffered && !secureDismissed) {
      SecureAddressNotice(
        onOpen = store.onOpenSecureAddress,
        onDismiss = {
          SecureNoticeDismissal.dismiss(store.settings)
          secureDismissed = true
        },
      )
    }

    ProfileNoticeBar()

    when (screen) {
      is Screen.OpenPage ->
        if (pages.isEmpty()) {
          Box(Modifier.fillMaxWidth().weight(1f))
        } else {
          // A pager of its own per set of pages. One kept across a change holds on to its position, which
          // is then some other page, and would report that as where the user swiped to.
          key(pages.map { it.id }) {
            PagePager(pages, screen.pageId, editing, onPageChange = { onOpenScreen(Screen.OpenPage(it)) })
          }
        }

      is Screen.OpenApp -> {
        val app = AppRegistry.byId(screen.appId)
        Box(Modifier.fillMaxWidth().weight(1f).padding(8.dp)) {
          app?.FullPage(Modifier.fillMaxSize())
        }
      }
    }

    // The bar is shell chrome, so it stays put whichever screen is open. While an app is open there
    // is no current page, so the centre shows dots without a title rather than lying about position.
    Footer(
      pages = pages,
      currentPageId = (screen as? Screen.OpenPage)?.pageId,
      screen = screen,
      onOpenLauncher = onOpenLauncher,
      onSelectPage = { onOpenScreen(Screen.OpenPage(it)) },
      onOpenScreen = onOpenScreen,
      onOpenNotifications = onOpenNotifications,
    )
  }
}
