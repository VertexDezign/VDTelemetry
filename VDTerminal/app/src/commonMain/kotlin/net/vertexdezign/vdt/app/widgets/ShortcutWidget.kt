package net.vertexdezign.vdt.app.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.vertexdezign.vdt.app.LocalNavigator
import net.vertexdezign.vdt.app.Screen
import net.vertexdezign.vdt.app.apps.AppRegistry
import net.vertexdezign.vdt.app.apps.availableApps
import net.vertexdezign.vdt.app.i18n.LocalStrings
import net.vertexdezign.vdt.app.i18n.Strings
import net.vertexdezign.vdt.app.theme.VdtColors

/**
 * A tile that opens an app — the app icon of a home screen, placed on a page like any other widget.
 * Which app is per-instance config, so a page can hold as many as it likes; tapping one opens that
 * app full-screen through [LocalNavigator].
 *
 * A shortcut is meaningful at a size no readout panel could work at, so it declares a thumb-sized
 * floor and everything else keeps its own. It also reaches the apps that
 * contribute no widget at all (Production, Storage, Animals, Diagnostics) — before this they were only
 * ever two taps deep behind the launcher, or one of the four pinned slots on the bar.
 *
 * There used to be one shortcut *type* per app, which put an "Open …" row in the picker for every app
 * ever registered and capped a page at one shortcut each. One configurable type keeps the picker to a
 * single row however many apps exist.
 */
object ShortcutWidget : Widget {
  override val id = "shortcut"
  override fun title(strings: Strings) = strings.widgets.shortcut
  override val icon: ImageVector = Icons.Filled.Apps

  // A thumb-sized square, comfortably over a thumb's 44dp — the smallest thing a page holds. A row of
  // these along the edge of a page is a dock, not a set of panels.
  override val minWidth = 56.dp
  override val minHeight = 56.dp

  /** The config key naming the app this shortcut opens — how a seeded layout points one somewhere. */
  const val APP_KEY = "app"

  /**
   * One choice per *available* app: there is no point offering a shortcut to a screen that can only
   * say "mod not installed". A tile already pointed at an app that has since gone quiet keeps
   * pointing there — see [Content].
   *
   * Composable, and so built per composition rather than held in a val like `RigSlotWidget`'s: the
   * choices are exactly the apps available right now.
   */
  @Composable
  private fun appOption() = ConfigOption(
    key = APP_KEY,
    label = LocalStrings.current.widgets.opens,
    choices = availableApps().map { ConfigOption.Choice(it.id, it.title(LocalStrings.current), it.icon) },
  )

  @Composable
  override fun configOptions(): List<ConfigOption> = listOf(appOption())

  @Composable
  override fun Content(modifier: Modifier, config: WidgetConfig) {
    val open = LocalNavigator.current
    // Through resolve() like any other config value, so a tile that was placed without an answer —
    // one seeded by hand, or added in the moment before any app had reported in — points at the
    // first available app once there is one, instead of staying dead.
    val app = appOption().resolve(config)?.let(AppRegistry::byId)

    // Resolved against the *whole* registry, not the available apps, and left alone when it isn't
    // there: a placed tile is the user's, so a mod going away — or simply not having sent its first
    // message yet — greys the shortcut out rather than repointing or deleting it. It lights up again
    // by itself, because availability is composable.
    if (app == null) {
      ShortcutTile(
        Icons.AutoMirrored.Filled.HelpOutline,
        LocalStrings.current.widgets.unavailable,
        tint = VdtColors.TextDisabled,
        onClick = null,
        modifier = modifier,
      )
    } else {
      ShortcutTile(app.icon, app.title(LocalStrings.current), onClick = {
        open(Screen.OpenApp(app.id))
      }, modifier = modifier)
    }
  }
}

/** The shortcut's tile: [IconTile], tappable when there is somewhere to go. A null [onClick] renders it inert. */
@Composable
private fun ShortcutTile(
  icon: ImageVector,
  label: String,
  onClick: (() -> Unit)?,
  modifier: Modifier = Modifier,
  tint: Color = VdtColors.Green,
) {
  IconTile(
    icon,
    label,
    modifier,
    interactionModifier = if (onClick == null) Modifier else Modifier.clickable(onClick = onClick),
    tint = tint,
  )
}

/**
 * The icon-and-label tile shared by the shortcut and the action button. It centres a square inside
 * whatever tile it was given rather than stretching to fill it: a tile is whatever share of a split it
 * holds, so the same shortcut can be square on one screen and tall and narrow on another, and an icon
 * that tracked those bounds would visibly distort on rotation. The square is also capped, so a shortcut
 * someone has deliberately given a big region stays an icon instead of becoming a billboard.
 *
 * [interactionModifier] is applied to the square, after the clip, so the ripple stays inside the rounded
 * corners. [caption] is a third line under the label (the action button's state word). It is dropped
 * when the square is too small for three lines, where it would push the icon out of the tile. With
 * [captionOverLabel] the label is dropped there instead, for a tile whose fill does not show its state.
 */
@Composable
internal fun IconTile(
  icon: ImageVector,
  label: String,
  modifier: Modifier = Modifier,
  interactionModifier: Modifier = Modifier,
  tint: Color = VdtColors.Green,
  labelColor: Color = VdtColors.DarkGray,
  background: Color = VdtColors.Panel,
  border: Color = VdtColors.PanelBorder,
  caption: String? = null,
  captionOverLabel: Boolean = false,
) {
  BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
    val side = minOf(maxWidth, maxHeight).coerceAtMost(MAX_TILE_SIDE)
    val showCaption = caption != null && side >= MIN_CAPTION_SIDE
    Column(
      Modifier
        .size(side)
        .clip(RoundedCornerShape(8.dp))
        .background(background)
        .border(1.dp, border, RoundedCornerShape(8.dp))
        .then(interactionModifier)
        .padding(6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(if (showCaption) 2.dp else 6.dp, Alignment.CenterVertically),
    ) {
      Icon(
        icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size((side * if (showCaption) 0.34f else 0.42f).coerceIn(20.dp, 48.dp)),
      )
      Text(
        (caption.takeIf { captionOverLabel && !showCaption } ?: label).uppercase(),
        fontSize = 10.sp,
        color = labelColor,
        textAlign = TextAlign.Center,
        // Two lines leave no room for the caption in a small square.
        maxLines = if (showCaption && side < MAX_TILE_SIDE) 1 else 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (showCaption) {
        Text(
          caption.uppercase(),
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          color = labelColor,
          textAlign = TextAlign.Center,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

/** Below this an icon, a label and a caption cannot all fit in the square, so one of the two texts is dropped. */
private val MIN_CAPTION_SIDE = 76.dp

/** Past this the icon stops reading as an icon and starts reading as a mistake. */
private val MAX_TILE_SIDE = 140.dp
