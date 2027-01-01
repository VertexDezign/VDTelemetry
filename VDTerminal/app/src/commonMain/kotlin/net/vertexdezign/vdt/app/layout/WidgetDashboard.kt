package net.vertexdezign.vdt.app.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.drop
import net.vertexdezign.vdt.app.LocalNavigator
import net.vertexdezign.vdt.app.Screen
import net.vertexdezign.vdt.app.components.ConfirmDialog
import net.vertexdezign.vdt.app.components.ToolButton
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.pages.AutoShow
import net.vertexdezign.vdt.app.pages.Page
import net.vertexdezign.vdt.app.pages.PageIcon
import net.vertexdezign.vdt.app.pages.PageStore
import net.vertexdezign.vdt.app.pages.PageVehicle
import net.vertexdezign.vdt.app.pages.displayTitle
import net.vertexdezign.vdt.app.pages.toPageVehicle
import net.vertexdezign.vdt.app.state.LocalVdtStore
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.app.widgets.Widget
import net.vertexdezign.vdt.app.widgets.WidgetConfig
import net.vertexdezign.vdt.app.widgets.WidgetConfigDialog
import net.vertexdezign.vdt.app.widgets.WidgetPicker
import net.vertexdezign.vdt.app.widgets.WidgetRegistry
import net.vertexdezign.vdt.app.widgets.availableWidgets

/**
 * What the config dialog is currently open for: a widget being placed, or a tile already on the page.
 * One dialog serves both, so the difference is only what SAVE does — add a tile, or update one.
 */
private sealed interface ConfigTarget {
  data class New(val widget: Widget, val emptyId: String) : ConfigTarget

  data class Placed(val tile: Tile) : ConfigTarget
}

/**
 * The body of a [Page]: the arrangement for the body's own [GridAspect], rendered as a
 * [SplitLayoutView], with every edit written straight back through [PageStore] (which persists).
 * [editing] is the shell-wide edit toggle from the header; when on, the page's edit toolbar sits above
 * the page and the page shows its editing affordances. The status footer is rendered by the shell, not here.
 *
 * The aspect is measured here, from the box the page is actually given, rather than passed down from
 * the shell — see [GridAspect.of]. Edit mode therefore edits whichever arrangement is on screen:
 * rotate the device and you are editing the other one, and the first is left as you had it.
 *
 * [pageToolbar] false leaves the page's own settings (name, icon, auto-show, delete) out of edit mode.
 * A display edits its layout without them: the toolbar would take its height from the page, and the
 * point of editing on the display is to edit the page at exactly the size it is shown.
 */
@Composable
fun ColumnScope.WidgetDashboard(
  page: Page,
  editing: Boolean,
  modifier: Modifier = Modifier,
  pageToolbar: Boolean = true,
) {
  val store = LocalVdtStore.current
  val pageStore = store.pages
  // The empty being filled, by id: a path would go stale if the tree changed under the picker.
  var addTo by remember(page.id, editing) { mutableStateOf<String?>(null) }
  var configuring by remember(page.id, editing) { mutableStateOf<ConfigTarget?>(null) }
  // Deleting a page is destructive, so it's held here until the user confirms.
  var confirmDelete by remember(page.id) { mutableStateOf(false) }

  // Hide the toolbar while the confirmation is pending: its dialog only scrims the page area below, so
  // an exposed toolbar would let a second destructive request stack up behind the modal.
  if (editing && pageToolbar && !confirmDelete) {
    PageEditToolbar(page, pageStore, onDeleteRequest = { confirmDelete = true })
    val telemetry by store.telemetry.collectAsState()
    telemetry?.vehicle?.model.toPageVehicle()?.let { VehicleToolbar(page, it, pageStore) }
  }

  BoxWithConstraints(modifier.fillMaxWidth().weight(1f)) {
    val aspect = GridAspect.of(maxWidth, maxHeight)
    val layout = page.layoutFor(aspect)

    fun apply(next: LayoutNode) = pageStore.update(page.withLayout(aspect, next))

    // Measured on the box the tiles actually get, inside the padding, so a floor is checked against
    // what is drawn.
    val frame = layoutFrame(maxWidth - GRID_PADDING * 2, maxHeight - GRID_PADDING * 2)

    // A widget placed into an empty takes the whole of it — there is no default size any more. Every
    // placement goes through here — the picker's fit probe, a direct add, and the add-after-configuring
    // path — so all three agree on what "placing this widget here" means.
    fun place(widget: Widget, emptyId: String, config: WidgetConfig = emptyMap()): LayoutNode {
      val path = layout.pathOfEmpty(emptyId) ?: return layout
      return layout.place(path, Tile(newInstanceId(), widget.id, config), frame)
    }

    SplitLayoutView(
      layout,
      Modifier.fillMaxSize().padding(GRID_PADDING),
      editing = editing,
      onLayoutChange = ::apply,
      onAddRequest = { addTo = it },
      onConfigureRequest = { configuring = ConfigTarget.Placed(it) },
    )

    val pending = addTo?.takeIf { editing && layout.pathOfEmpty(it) != null }
    if (pending != null) {
      // Which widgets want the config dialog has to be settled here: `configOptions` is composable
      // and the picker's onPick callback is not.
      val needsConfig = mutableSetOf<String>()
      for (widget in availableWidgets()) {
        if (widget.configOptions().isNotEmpty()) needsConfig += widget.id
      }

      WidgetPicker(
        // An empty space doesn't mean every widget fits it: one whose floor is bigger than the space
        // is refused, and place() is then a no-op — listing it would give a row that silently does
        // nothing when tapped. Trying the placement is the only honest filter.
        //
        // Fit is now the *only* filter. Widgets already on the page used to be withheld, back when a
        // page could hold one tile per type; a second map with its own zoom and layers is a normal
        // thing to want.
        available = availableWidgets().filter { place(it, pending) != layout },
        onPick = { widget ->
          // A configurable widget is never placed unanswered: the same dialog that edits a tile later
          // collects the answers first, and cancelling it places nothing.
          if (widget.id in needsConfig) {
            configuring = ConfigTarget.New(widget, pending)
          } else {
            apply(place(widget, pending))
            addTo = null
          }
        },
        onDismiss = { addTo = null },
      )
    }

    when (val target = configuring) {
      null -> Unit

      is ConfigTarget.New ->
        WidgetConfigDialog(
          title = LocalStrings.current.widgets.addTitle(target.widget.title(LocalStrings.current)),
          options = target.widget.configOptions(),
          initial = emptyMap(),
          confirmLabel = LocalStrings.current.widgets.add,
          onConfirm = { config ->
            apply(place(target.widget, target.emptyId, config))
            configuring = null
            addTo = null
          },
          // Back out of configuring, not out of adding: the picker is still open underneath.
          onDismiss = { configuring = null },
        )

      // Only the gear opens this, and it only renders for a widget that resolved and declared
      // options — so an unknown id here means the page changed under the dialog; drop it.
      is ConfigTarget.Placed ->
        WidgetRegistry.byId(target.tile.widgetId)?.let { widget ->
          WidgetConfigDialog(
            title = widget.title(LocalStrings.current),
            options = widget.configOptions(),
            initial = target.tile.config,
            confirmLabel = LocalStrings.current.widgets.save,
            onConfirm = { config ->
              apply(layout.reconfigure(target.tile.instanceId, config))
              configuring = null
            },
            onDismiss = { configuring = null },
          )
        }
    }

    if (confirmDelete) {
      ConfirmDialog(
        title = LocalStrings.current.widgets.deletePageTitle,
        message = LocalStrings.current.widgets.deletePageMessage(page.displayTitle(LocalStrings.current)),
        confirmLabel = LocalStrings.current.widgets.delete,
        onConfirm = {
          confirmDelete = false
          pageStore.remove(page.id)
        },
        onDismiss = { confirmDelete = false },
      )
    }
  }
}

/**
 * Page-level editing: rename, icon, when it auto-shows, and delete. Delete goes through
 * [onDeleteRequest] so the parent can guard it; the non-destructive edits write straight back through
 * [store].
 *
 * There is no control for editing the *other* orientation's arrangement (see [GridAspect]) — turn the
 * device and edit it there, which is the only way to see what you are arranging.
 */
@Composable
private fun PageEditToolbar(page: Page, store: PageStore, onDeleteRequest: () -> Unit) {
  // The field holds the name while it is edited and the page follows it, never the other way round.
  val strings = LocalStrings.current
  val title = remember(page.id) { TextFieldState(page.displayTitle(strings)) }
  val currentPage by rememberUpdatedState(page)
  LaunchedEffect(title) {
    // Dropping the first value: opening the editor is not a rename.
    snapshotFlow { title.text.toString() }.drop(1).collect { store.update(currentPage.copy(title = it)) }
  }
  Row(
    Modifier
      .fillMaxWidth()
      .background(VdtColors.Green.copy(alpha = 0.12f))
      .padding(horizontal = 12.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    BasicTextField(
      state = title,
      lineLimits = TextFieldLineLimits.SingleLine,
      textStyle = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = VdtColors.TextDark),
      modifier =
      Modifier
        .width(120.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(VdtColors.Surface)
        .border(1.dp, VdtColors.PanelBorder, RoundedCornerShape(4.dp))
        .padding(horizontal = 6.dp, vertical = 4.dp),
    )

    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
      for (option in PageIcon.entries) {
        ToolButton(
          option.vector,
          LocalStrings.current.widgets.icon(option.name),
          active = page.icon == option,
          onClick = { store.update(page.copy(icon = option)) },
        )
      }
    }

    // A vehicle's own page opens by being its default, see [VehicleToolbar].
    if (page.vehicle == null) {
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(LocalStrings.current.widgets.show)
        for (mode in AutoShow.entries) {
          Chip(mode.label(LocalStrings.current), selected = page.autoShow == mode) {
            store.update(page.copy(autoShow = mode))
          }
        }
      }
    }

    Spacer(Modifier.weight(1f))

    // The address that pins a second device to this page (see DisplayStore). A page the user created
    // has a generated id, which is otherwise only visible by reading browser storage — without this,
    // display mode would only reach the seeded pages and the apps.
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
      Label(LocalStrings.current.widgets.display)
      // Selectable: a generated id is a dozen random characters, which is exactly the kind of thing
      // you want to copy rather than re-read letter by letter onto the other device.
      SelectionContainer {
        // Darker than its label, like the title field beside it: this is a value to be read off and
        // typed into another device, so it outranks the word naming it.
        Text("?display=${page.id}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = VdtColors.TextDark)
      }
    }

    Spacer(Modifier.weight(1f))

    ToolButton(
      Icons.Filled.Delete,
      LocalStrings.current.widgets.deletePage,
      tint = VdtColors.Red,
      onClick = onDeleteRequest,
    )
  }
}

/**
 * What the page is to the [vehicle] being driven: whether it is there for this one only, whether it opens
 * on getting in, and a copy for it. There is no choosing another vehicle here; one gets in to edit its pages.
 */
@Composable
private fun VehicleToolbar(page: Page, vehicle: PageVehicle, store: PageStore) {
  val strings = LocalStrings.current.widgets
  val openScreen = LocalNavigator.current
  FlowRow(
    Modifier
      .fillMaxWidth()
      .background(VdtColors.Green.copy(alpha = 0.12f))
      .padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
      Label(strings.vehicleLabel)
      Text(
        vehicle.name,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = VdtColors.TextDark,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
      Chip(strings.allVehicles, selected = page.vehicle == null) { store.setVehicle(page.id, null) }
      Chip(strings.onlyThisVehicle, selected = page.vehicle != null) { store.setVehicle(page.id, vehicle) }
    }
    val isDefault = vehicle.key in page.defaultFor
    Row(
      Modifier.toggleable(value = isDefault, role = Role.Checkbox) { store.setDefault(page.id, vehicle, it) },
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        if (isDefault) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
        contentDescription = null,
        tint = if (isDefault) VdtColors.Green else VdtColors.DarkGray,
        modifier = Modifier.size(20.dp),
      )
      Text(strings.defaultForVehicle, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = VdtColors.TextDark)
    }
    Chip(strings.copyForVehicle, selected = false) {
      store.copyForVehicle(page.id, vehicle)?.let { openScreen(Screen.OpenPage(it.id)) }
    }
  }
}

/**
 * A field name in the toolbar. [VdtColors.DarkGray] is the palette's quiet ink — see [VdtColors] for
 * why there is no paler one. It is the same tone the unselected [Chip]s and icons beside it use, so
 * the labels read as secondary without disappearing into the toolbar's tinted background.
 */
@Composable
private fun Label(text: String) {
  Text(text, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = VdtColors.DarkGray)
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
  Text(
    text.uppercase(),
    fontSize = 10.sp,
    fontWeight = FontWeight.Bold,
    color = if (selected) VdtColors.OnFill else VdtColors.DarkGray,
    modifier =
    Modifier
      .clip(RoundedCornerShape(3.dp))
      .background(if (selected) VdtColors.Green else VdtColors.Surface)
      .border(1.dp, VdtColors.PanelBorder, RoundedCornerShape(3.dp))
      .clickableNoRipple(onClick = onClick)
      .padding(horizontal = 6.dp, vertical = 3.dp),
  )
}

/** Click target without the material ripple; keeps these dense controls keyboard/AX-activatable. */
private fun Modifier.clickableNoRipple(enabled: Boolean = true, onClick: () -> Unit): Modifier =
  this.clickable(enabled = enabled, interactionSource = null, indication = null, onClick = onClick)
