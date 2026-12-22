package net.vertexdezign.vdt.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitDialogParent
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.openDirectoryPicker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.server.CloseAction
import net.vertexdezign.vdt.server.Config
import net.vertexdezign.vdt.server.LogLevels
import net.vertexdezign.vdt.server.ServerSettings
import net.vertexdezign.vdt.server.StoredSettings
import net.vertexdezign.vdt.server.ThemeChoice
import org.slf4j.LoggerFactory
import java.awt.Window
import java.io.File
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.isDirectory

/** How often the game folder's status line looks again: the mod's last write ages while you watch. */
private const val FOLDER_RECHECK_MS = 2000L

/**
 * `settings.yml`, editable: the game folder (checked as it is typed or chosen), the ports, the
 * window's own choices and the log level.
 *
 * Nothing applies until Apply, which saves the file and then does what the change needs: the log level
 * and the window's choices take effect at once, and a change the server is built from — the folder, a
 * port, the update check — restarts it. The button says which of the two it will do.
 *
 * What is saved is what runs. A file that can't be written changes nothing (see [SettingsStore.save]).
 * A restart that fails — a port another program holds — puts the previous settings back, in the file
 * and in a server started from them, and leaves the attempted values in the form to correct and apply
 * again: saving a port the server can't bind would only make the next start fail the same way.
 */
@Composable
fun SettingsPage(
  controller: ServerController,
  store: SettingsStore,
  apply: SettingsApply,
  parent: Window?,
  modifier: Modifier = Modifier,
) {
  val strings = LocalDesktopStrings.current
  val stored by store.stored.collectAsState()
  val effective by controller.settings.collectAsState()
  val serverState by controller.state.collectAsState()
  val locks = remember { Locks.from() }
  val base = remember(stored, effective) { SettingsForm.of(stored, effective) }
  // Reset by every Apply that took, too: one that saved what was already there (`3001 ` for 3001)
  // changes neither settings flow, and would otherwise leave its form showing as unapplied.
  // A retry takes the window choices saved since it was kept (the close question's), so applying it
  // again does not write the old ones back.
  var form by remember(base, apply.applied) {
    mutableStateOf(apply.retry?.let { it.form.withLaterChoices(it.against, stored) } ?: base)
  }
  // The form is still while an Apply runs: the baseline moves under it twice (the save, then the
  // restart), and every move resets it — an edit made meanwhile would vanish without being applied.
  val idle = !apply.applying

  val errors = form.errors(locks)
  val probed = remember(effective) { defaultGameDir(effective) }
  // What the server would be built from, once the form can be saved; compared with what it runs on.
  val next =
    remember(form, stored, probed) {
      if (errors.isEmpty()) ServerSettings.resolve(form.toStored(stored, locks, probed), effective.dataDir) else null
    }
  val restart = restartNeeded(next, effective, serverState)
  val changes = changedFields(base, form)

  Column(modifier.fillMaxSize()) {
    Column(
      Modifier.weight(
        1f,
      ).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 28.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      PageHeading(strings.settingsTitle, strings.settingsIntro)

      GameSection(form, locks, errors, parent, idle, onFolder = { if (!apply.applying) form = form.copy(gameDir = it) })

      Card(Modifier.fillMaxWidth()) {
        Caption(strings.sectionNetwork)
        EqualColumns(minColumn = 240.dp, gap = 16.dp) {
          Field(strings.dashboardPort, strings.restartsServer) {
            TextInput(
              value = form.port,
              onValue = { form = form.copy(port = it) },
              enabled = locks.port == null && idle,
              mono = true,
              error = (FormError.InvalidPort in errors).then(strings.errorInvalidPort),
            )
            locks.port?.let { LockNote(it) }
            // A dashboard reconnects to the address it was opened at, so a new port is a new address.
            if (form.port.trim() != base.port) Help(strings.portMoveHelp)
          }
          Field(strings.securePort, strings.restartsServer) {
            TextInput(
              value = form.httpsPort,
              onValue = { form = form.copy(httpsPort = it) },
              enabled = locks.httpsPort == null && form.httpsEnabled && idle,
              mono = true,
              error =
              when {
                FormError.InvalidSecurePort in errors -> strings.errorInvalidPort
                FormError.SamePorts in errors -> strings.errorSamePorts
                else -> null
              },
            )
            locks.httpsPort?.let { LockNote(it) }
            // Under its port rather than above it, so that the two ports line up.
            LabeledCheckbox(
              checked = form.httpsEnabled,
              onChange = { form = form.copy(httpsEnabled = it) },
              label = strings.secureAddress,
              help = strings.secureAddressHelp,
              enabled = locks.httpsPort == null && idle,
            )
          }
        }
      }

      EqualColumns(minColumn = 340.dp, gap = 18.dp) {
        Card {
          Caption(strings.sectionApp)
          Field(strings.language) {
            Segmented(
              options = listOf(null to strings.languageSystem, "en" to "English", "de" to "Deutsch"),
              selected = form.language,
              onSelect = { form = form.copy(language = it) },
              enabled = idle,
            )
          }
          Field(strings.theme) {
            Segmented(
              options =
              listOf(
                ThemeChoice.System to strings.themeSystem,
                ThemeChoice.Light to strings.themeLight,
                ThemeChoice.Dark to strings.themeDark,
              ),
              selected = form.theme,
              onSelect = { form = form.copy(theme = it) },
              enabled = idle,
            )
          }
          LabeledCheckbox(
            checked = form.startMinimized,
            onChange = { form = form.copy(startMinimized = it) },
            label = strings.startMinimized,
            help = strings.startMinimizedHelp,
            enabled = idle,
          )
          Field(strings.whenClosed) {
            Segmented(
              options =
              listOf(
                CloseAction.Ask to strings.closeAsk,
                CloseAction.KeepRunning to strings.closeKeepRunning,
                CloseAction.Quit to strings.closeQuit,
              ),
              selected = form.onClose,
              onSelect = { form = form.copy(onClose = it) },
              enabled = idle,
            )
          }
          LabeledCheckbox(
            checked = form.updateCheck,
            onChange = { form = form.copy(updateCheck = it) },
            label = strings.updateCheck,
            help = strings.updateCheckHelp + " " + strings.restartsServer + ".",
            enabled = locks.updateCheck == null && idle,
          )
          locks.updateCheck?.let { LockNote(it) }
        }
        Card {
          Caption(strings.sectionTroubleshooting)
          Field(strings.logDetail) {
            Segmented(
              options = listOf("DEBUG" to strings.logDebug, "INFO" to strings.logInfo, "WARN" to strings.logWarn),
              selected = form.logLevel,
              onSelect = { form = form.copy(logLevel = it) },
              enabled = locks.logLevel == null && idle,
            )
            Help(strings.logDetailHelp)
            locks.logLevel?.let { LockNote(it) }
          }
          ActionButton(strings.openSettingsFolder, DesktopIcons.FolderOpen, onClick = {
            Platform.openOwnFolder(effective.dataDir)
          })
        }
      }
    }

    ApplyBar(
      file = store.file,
      changes = changes,
      blocked = errors.isNotEmpty(),
      restart = restart,
      problem = apply.problem,
      applying = apply.applying,
      onDiscard = {
        apply.discard()
        form = base
      },
      onApply = {
        val attempt = form
        val previous = stored
        val previousServer = effective
        val saved = attempt.toStored(previous, locks, probed)
        val target = next
        apply.run { keepAttempt ->
          applySettings(controller, store, attempt, saved, previous, target, previousServer, keepAttempt)
        }
      },
    )
  }
}

/**
 * An Apply under way, and how the last one ended. Held by the window rather than the Settings page:
 * a page left during a restart is disposed with its coroutine scope, and the rollback after a failed
 * start must not be cancelled with it, nor its outcome forgotten.
 */
class SettingsApply(private val scope: CoroutineScope) {
  var applying by mutableStateOf(false)
    private set

  var problem by mutableStateOf<ApplyProblem?>(null)
    private set

  /** An attempt that was rolled back: the form shows it again instead of the restored baseline. */
  var retry by mutableStateOf<Retry?>(null)
    private set

  /** How many Applies took; the page resets its form on each. */
  var applied by mutableIntStateOf(0)
    private set

  /**
   * Runs [work] to the end even when the page goes away. It hands its argument the form to offer
   * again when the attempt did not take. A second Apply while one runs is ignored: one that slips in
   * before the page redraws would restart from the same old settings and cross the first's rollback.
   */
  fun run(work: suspend (keepAttempt: (Retry) -> Unit) -> ApplyProblem?) {
    if (applying) return
    applying = true
    problem = null
    scope.launch {
      // Shown again once the restored baseline arrives.
      val outcome = withContext(NonCancellable) { work { retry = it } }
      problem = outcome
      if (outcome == null || outcome.tookEffect) {
        retry = null
        applied++
      }
      applying = false
    }
  }

  fun discard() {
    retry = null
    problem = null
  }
}

/**
 * A form offered again after its Apply did not take, with the settings file as it stood then: a window
 * choice that differs from [against] by the time the form is shown again was made later, and wins.
 */
data class Retry(val form: SettingsForm, val against: StoredSettings)

/** Why the last Apply did not take, or what it could not do. */
sealed interface ApplyProblem {
  /** The settings are in force anyway, and the form starts over from them. */
  val tookEffect: Boolean get() = false

  data object NotSaved : ApplyProblem

  /** The server runs on the new settings, but without the HTTPS listener they ask for — the log says why. */
  data object HttpsOff : ApplyProblem {
    override val tookEffect = true
  }

  /**
   * The new server did not start ([reason]), and the previous settings were put back: in the file when
   * [savedBack] (else it still holds the attempt, which the next start would try again), and running
   * when [runningAgain] (else the old port was taken meanwhile, say).
   */
  data class NotStarted(val reason: String, val savedBack: Boolean = true, val runningAgain: Boolean = true) :
    ApplyProblem
}

/**
 * Saves [saved], then restarts the server on [target] when that differs from [previousServer]. A
 * restart that fails puts [previous] back in the file and [previousServer] back running, after handing
 * [attempt] to [keepAttempt] to be offered again. Null when everything took.
 */
private suspend fun applySettings(
  controller: ServerController,
  store: SettingsStore,
  attempt: SettingsForm,
  saved: StoredSettings,
  previous: StoredSettings,
  target: ServerSettings?,
  previousServer: ServerSettings,
  keepAttempt: (Retry) -> Unit,
): ApplyProblem? {
  if (!store.save(saved)) {
    keepAttempt(Retry(attempt, store.stored.value))
    return ApplyProblem.NotSaved
  }
  LogLevels.apply(saved.logLevel)
  if (target == null) return null
  val running = controller.state.value
  // No restart can still leave HTTPS missing (both listeners on one port): the warning stays rather than
  // clear as though this Apply had brought it back.
  if (!restartNeeded(target, previousServer, running)) {
    return if (httpsMissing(target, running)) ApplyProblem.HttpsOff else null
  }
  val result = controller.restartAndWait(target)
  if (result is ServerState.Running) return if (httpsMissing(target, result)) ApplyProblem.HttpsOff else null
  // Quit while it restarted: the new settings were never tried, so nothing says they are wrong. They stay
  // saved for the next start.
  if (controller.stopping && result !is ServerState.Failed) return null
  // Only what this Apply changed goes back: a close choice remembered while the restart ran stays —
  // in the file, and in the attempt offered again, so a retry does not write the old choice back.
  val offered = attempt.withLaterChoices(saved, store.stored.value)
  val restored = store.update { current -> current.rolledBack(saved, previous) }
  // Kept against the file as rolled back, before anything can redraw the page from it.
  keepAttempt(Retry(offered, store.stored.value))
  val current = store.stored.value
  LogLevels.apply(current.logLevel)
  val runningAgain = controller.restartAndWait(previousServer) is ServerState.Running
  return ApplyProblem.NotStarted(
    reason = (result as? ServerState.Failed)?.reason ?: result.toString(),
    savedBack = restored,
    runningAgain = runningAgain,
  )
}

/**
 * Whether applying [target] restarts the server — decided here for the button's label and for the
 * Apply itself alike, so the button never says "Apply" for one that disconnects the dashboards.
 * Settings other than those it [runs] on restart it, and so do the same ones while the HTTPS listener
 * they ask for did not come up: a restart is how that is tried again. Not when both listeners are given
 * the same port, which only the environment can do (the form refuses it): no restart would change that,
 * so the warning stays without an Apply that only disconnects the dashboards again.
 */
internal fun restartNeeded(target: ServerSettings?, runs: ServerSettings, state: ServerState): Boolean =
  target != null && (target != runs || (httpsMissing(target, state) && target.httpsPort != target.port))

/** The server runs, but without the HTTPS listener [settings] ask for — its certificate could not be made, say. */
internal fun httpsMissing(settings: ServerSettings, state: ServerState): Boolean = state is ServerState.Running &&
  settings.httpsPort != null &&
  state.server.addresses.value?.let { it.securePort == null } == true

/** How many fields [form] changed from [base]. */
private fun changedFields(base: SettingsForm, form: SettingsForm): Int = listOf(
  base.gameDir != form.gameDir,
  base.port != form.port,
  base.httpsEnabled != form.httpsEnabled,
  base.httpsPort != form.httpsPort,
  base.updateCheck != form.updateCheck,
  base.logLevel != form.logLevel,
  base.language != form.language,
  base.theme != form.theme,
  base.startMinimized != form.startMinimized,
  base.onClose != form.onClose,
).count { it }

private fun Boolean.then(text: String): String? = if (this) text else null

@Composable
private fun GameSection(
  form: SettingsForm,
  locks: Locks,
  errors: Set<FormError>,
  parent: Window?,
  editable: Boolean,
  onFolder: (String) -> Unit,
) {
  val strings = LocalDesktopStrings.current
  val scope = rememberCoroutineScope()
  // One chooser at a time: a second click while one is open would stack another behind it.
  var choosing by remember { mutableStateOf(false) }
  var showCandidates by remember { mutableStateOf(false) }
  val folder = form.gameDir.trim()
  val status by produceState<GameFolderStatus?>(null, folder) {
    while (true) {
      value = withContext(Dispatchers.IO) { folderOrNull(folder)?.let { GameFolderStatus.of(it) } }
      delay(FOLDER_RECHECK_MS)
    }
  }

  Card(Modifier.fillMaxWidth()) {
    Caption(strings.sectionGame)
    Field(strings.gameFolder, strings.restartsServer) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        TextInput(
          value = form.gameDir,
          onValue = onFolder,
          enabled = locks.gameDir == null && editable,
          mono = true,
          error =
          when {
            FormError.EmptyFolder in errors -> strings.errorEmptyFolder
            FormError.InvalidFolder in errors -> strings.errorInvalidFolder
            else -> null
          },
          modifier = Modifier.weight(1f),
        )
        // Not while an environment variable decides the folder: what Browse picked would be shown, and
        // then never used.
        if (locks.gameDir == null) {
          ActionButton(
            strings.browse,
            DesktopIcons.FolderOpen,
            onClick = {
              if (!choosing) {
                choosing = true
                scope.launch {
                  chooseFolder(folder, strings.gameFolder, parent)?.let(onFolder)
                  choosing = false
                }
              }
            },
            enabled = editable,
          )
        }
      }
    }
    locks.gameDir?.let { LockNote(it) }
    status?.let { FolderStatusLine(it) }

    Row(
      Modifier
        .clip(RoundedCornerShape(6.dp))
        .toggleable(value = showCandidates, role = Role.Button, onValueChange = { showCandidates = it })
        .padding(vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        if (showCandidates) DesktopIcons.KeyboardArrowUp else DesktopIcons.KeyboardArrowDown,
        contentDescription = null,
        tint = VdtColors.DarkGray,
        modifier = Modifier.size(16.dp),
      )
      Text(strings.whereLooked, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = VdtColors.DarkGray)
    }
    if (showCandidates) Candidates()
  }
}

/** The folder's state in an icon and words; the colour only reinforces them. Also on the Status page. */
@Composable
internal fun FolderStatusLine(status: GameFolderStatus) {
  val strings = LocalDesktopStrings.current
  val (icon, tint, text) =
    when (status) {
      GameFolderStatus.Missing -> Triple(DesktopIcons.ErrorOutline, VdtColors.Red, strings.folderMissing)

      GameFolderStatus.NotAProfile -> Triple(DesktopIcons.Warning, VdtColors.Amber, strings.folderNotAProfile)

      GameFolderStatus.NoTelemetryYet -> Triple(DesktopIcons.Warning, VdtColors.Amber, strings.folderNoTelemetry)

      is GameFolderStatus.Written -> Triple(
        DesktopIcons.CheckCircle,
        VdtColors.Green,
        strings.folderWritten(status.ageMs),
      )
    }
  StatusLine(icon, tint, text)
}

/** The folders VDTerminal guesses at, and which of them exist. */
@Composable
private fun Candidates() {
  val strings = LocalDesktopStrings.current
  val candidates by produceState(emptyList<Pair<Path, Boolean>>()) {
    value = withContext(Dispatchers.IO) { Config.gameDirCandidates().map { it to it.isDirectory() } }
  }
  Column(Modifier.padding(start = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    candidates.forEach { (path, found) ->
      Text(
        "$path — ${if (found) strings.candidateFound else strings.candidateMissing}",
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        fontWeight = if (found) FontWeight.SemiBold else FontWeight.Normal,
        color = if (found) VdtColors.TextDark else VdtColors.DarkGray,
      )
    }
  }
}

/** The bar under the page: where it is saved, what is not applied yet, and the two buttons. */
@Composable
private fun ApplyBar(
  file: Path,
  changes: Int,
  blocked: Boolean,
  restart: Boolean,
  problem: ApplyProblem?,
  applying: Boolean,
  onDiscard: () -> Unit,
  onApply: () -> Unit,
) {
  val strings = LocalDesktopStrings.current
  Row(
    Modifier
      .fillMaxWidth()
      .background(VdtColors.Panel)
      .padding(horizontal = 32.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(Modifier.weight(1f)) {
      when {
        applying -> StatusLine(DesktopIcons.HourglassTop, VdtColors.DarkGray, strings.applying)

        problem is ApplyProblem.NotSaved -> StatusLine(
          DesktopIcons.ErrorOutline,
          VdtColors.Red,
          strings.errorSaveFailed,
        )

        problem is ApplyProblem.HttpsOff -> StatusLine(DesktopIcons.Warning, VdtColors.Amber, strings.warnHttpsOff)

        problem is ApplyProblem.NotStarted ->
          StatusLine(
            DesktopIcons.ErrorOutline,
            VdtColors.Red,
            strings.errorRestartFailed(problem.reason, problem.savedBack, problem.runningAgain),
          )

        changes > 0 -> {
          Text(
            strings.unapplied(changes),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = VdtColors.TextDark,
          )
        }
      }
      Text(strings.savedTo(file.toString()), fontSize = 12.sp, color = VdtColors.DarkGray)
    }
    // Still offered after a refused Apply, so the same request can be tried again.
    if ((changes > 0 || problem != null) && !applying) {
      ActionButton(strings.discard, icon = null, onClick = onDiscard)
      // Disabled while a field is refused: the field says why.
      if (!blocked) {
        ActionButton(
          if (restart) strings.applyAndRestart else strings.apply,
          icon = null,
          onClick = onApply,
          primary = true,
        )
      }
    }
  }
}

// --- The page's small parts ----------------------------------------------------------------------

/**
 * Its children side by side in columns of one width and one height, filling the page; under each other
 * where a column would be narrower than [minColumn].
 */
@Composable
private fun EqualColumns(minColumn: Dp, gap: Dp, content: @Composable () -> Unit) {
  Layout(content) { measurables, constraints ->
    val count = measurables.size
    val gapPx = gap.roundToPx()
    val gaps = gapPx * (count - 1)
    val sideBySide = constraints.maxWidth >= minColumn.roundToPx() * count + gaps
    val width = if (sideBySide) (constraints.maxWidth - gaps) / count else constraints.maxWidth
    // At least as tall as the tallest, never cut to it.
    val height = if (sideBySide) measurables.maxOf { it.minIntrinsicHeight(width) } else 0
    val placed =
      measurables.map { it.measure(Constraints(minWidth = width, maxWidth = width, minHeight = height)) }
    val total = if (sideBySide) placed.maxOf { it.height } else placed.sumOf { it.height } + gaps
    layout(constraints.maxWidth, total) {
      var offset = 0
      placed.forEach {
        if (sideBySide) it.placeRelative(offset, 0) else it.placeRelative(0, offset)
        offset += (if (sideBySide) it.width else it.height) + gapPx
      }
    }
  }
}

/** One setting: its name, at the far end what changing it does ([note]), and under them the control. */
@Composable
private fun Field(label: String, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        label,
        Modifier.weight(1f),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = VdtColors.TextDark,
      )
      note?.let { Text(it, fontSize = 12.sp, color = VdtColors.DarkGray) }
    }
    content()
  }
}

@Composable
private fun Help(text: String) {
  Text(text, fontSize = 12.sp, lineHeight = 17.sp, color = VdtColors.DarkGray)
}

/** Says which environment variable decides a locked field — with a lock, not merely a greyed box. */
@Composable
private fun LockNote(variable: String) {
  val strings = LocalDesktopStrings.current
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(DesktopIcons.Lock, contentDescription = null, tint = VdtColors.DarkGray, modifier = Modifier.size(14.dp))
    Help(strings.lockedBy(variable))
  }
}

/**
 * A text field; a refused value says why under it in words.
 *
 * On the field that takes a value rather than the newer one with a state of its own: the form holds the
 * text, and Discard, Browse and every Apply set it from outside. A second copy to keep in step with it
 * could drop a letter typed in between.
 */
@Suppress("DEPRECATION")
@Composable
private fun TextInput(
  value: String,
  onValue: (String) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  mono: Boolean = false,
  error: String? = null,
) {
  val interactions = remember { MutableInteractionSource() }
  val focused by interactions.collectIsFocusedAsState()
  Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    BasicTextField(
      value = value,
      onValueChange = onValue,
      modifier = Modifier.fillMaxWidth(),
      enabled = enabled,
      singleLine = true,
      textStyle = fieldTextStyle(enabled, mono),
      cursorBrush = SolidColor(VdtColors.TextDark),
      interactionSource = interactions,
      decorationBox = { input ->
        FieldFrame(focused, enabled = enabled, error = error != null) {
          Box(Modifier.weight(1f)) { input() }
        }
      },
    )
    error?.let { StatusLine(DesktopIcons.ErrorOutline, VdtColors.Red, it) }
  }
}

@Composable
private fun LabeledCheckbox(
  checked: Boolean,
  onChange: (Boolean) -> Unit,
  label: String,
  help: String? = null,
  enabled: Boolean = true,
) {
  Row(
    Modifier
      .clip(RoundedCornerShape(6.dp))
      .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
      .padding(vertical = 2.dp),
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Checkbox(
      checked = checked,
      onCheckedChange = null,
      enabled = enabled,
      colors = CheckboxDefaults.colors(checkedColor = VdtColors.Green, checkmarkColor = VdtColors.OnFill),
    )
    Column {
      Text(
        label,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (enabled) VdtColors.TextDark else VdtColors.TextDisabled,
      )
      help?.let { Help(it) }
    }
  }
}

private val log = LoggerFactory.getLogger("Settings")

/**
 * The desktop's own folder chooser, owned by [parent]: the XDG portal's on Linux, the native one on
 * Windows and macOS (FileKit). Not Swing's `JFileChooser`: opened from Compose without an owner it
 * stayed invisible on Hyprland while holding the keyboard, and a dialog nobody can see that swallows
 * input is the worst way a button can fail. Every outcome is logged — a picker that does nothing
 * visible otherwise leaves no trace.
 */
private suspend fun chooseFolder(start: String, title: String, parent: Window?): String? {
  log.info("Opening the folder chooser at {}", start.ifBlank { "(no folder)" })
  return try {
    FileKit
      .openDirectoryPicker(
        directory = File(start).takeIf { it.isDirectory }?.let(::PlatformFile),
        dialogSettings = FileKitDialogSettings(title = title, parent = parent?.let(FileKitDialogParent::awt)),
      )?.file
      ?.absolutePath
      .also { log.info("Folder chooser: {}", it ?: "cancelled") }
  } catch (e: CancellationException) {
    throw e // the page was left, not a failure
  } catch (e: Exception) {
    log.warn("The folder chooser could not be shown", e)
    null
  }
}
