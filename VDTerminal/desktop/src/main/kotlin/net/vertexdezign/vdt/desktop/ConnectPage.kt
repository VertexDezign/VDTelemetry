package net.vertexdezign.vdt.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.server.ServerAddresses

/** How long a Copy button says "Copied" before it goes back to saying Copy. */
private const val COPIED_FEEDBACK_MS = 2000L

/**
 * Where to open the dashboard: the addresses, a QR code for the tablet's camera, and who is connected.
 * A server that did not start is offered again, unless something else is about to start one ([canRetry]).
 */
@Composable
fun ConnectPage(state: ServerState, canRetry: Boolean, onRetry: () -> Unit, modifier: Modifier = Modifier) {
  val strings = LocalDesktopStrings.current
  Column(
    modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 28.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    PageHeading(strings.connectTitle, strings.connectIntro)
    when (state) {
      is ServerState.Running -> {
        val addresses by state.server.addresses.collectAsState()
        val dashboards by state.server.dashboards.collectAsState()
        addresses?.let { Addresses(it) }
        DashboardsCard(dashboards)
      }

      ServerState.Starting, ServerState.Stopped -> {
        Text(strings.startingDetail, fontSize = 14.sp, color = VdtColors.DarkGray)
      }

      is ServerState.Failed -> {
        Failed(state.reason, canRetry, onRetry)
      }
    }
  }
}

/** The QR card's width beside the addresses, and the page width from which the two fit side by side. */
private val QR_CARD_WIDTH = 280.dp
private val SIDE_BY_SIDE_WIDTH = 780.dp

@Composable
private fun Addresses(addresses: ServerAddresses) {
  // Which address the QR card shows; a PC with two networks (a VM adapter beside the real one) has
  // two candidates. The likeliest comes first; only the player knows which one the tablet is on.
  var qrUrl by remember(addresses) { mutableStateOf(addresses.forTablets.firstOrNull()) }

  BoxWithConstraints(Modifier.fillMaxWidth()) {
    if (maxWidth >= SIDE_BY_SIDE_WIDTH) {
      // As tall as the taller of the two, which is the QR card or the list depending on the networks.
      Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        qrUrl?.let { QrCard(it, Modifier.width(QR_CARD_WIDTH).fillMaxHeight()) }
        AddressesCard(addresses, qrUrl, onQr = { qrUrl = it }, wrap = false, Modifier.weight(1f).fillMaxHeight())
      }
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        qrUrl?.let { QrCard(it, Modifier.fillMaxWidth()) }
        AddressesCard(addresses, qrUrl, onQr = { qrUrl = it }, wrap = true, Modifier.fillMaxWidth())
      }
    }
  }
}

@Composable
private fun QrCard(url: String, modifier: Modifier = Modifier) {
  val strings = LocalDesktopStrings.current
  Card(modifier) {
    Caption(strings.tabletCard)
    Column(
      Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      QrCode(url, strings.qrCodeFor(url))
      Text(
        url,
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = VdtColors.TextDark,
      )
      Text(
        // The address the code shows, not whether a secure one exists: a QR button can pick a plain one.
        if (url.startsWith("https://")) strings.qrCaptionSecure else strings.qrCaptionPlain,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        color = VdtColors.DarkGray,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun AddressesCard(
  addresses: ServerAddresses,
  qrUrl: String?,
  onQr: (String) -> Unit,
  wrap: Boolean,
  modifier: Modifier = Modifier,
) {
  val strings = LocalDesktopStrings.current
  Card(modifier, contentPadding = PaddingValues(vertical = 20.dp), spacing = 0.dp) {
    Caption(strings.addresses, Modifier.padding(start = 20.dp, bottom = 8.dp))
    AddressRow(DesktopIcons.Computer, strings.thisPc, addresses.local, wrap, primaryOpen = true)
    addresses.lan.forEach { url ->
      HorizontalDivider(color = VdtColors.TrackGray)
      AddressRow(DesktopIcons.TabletAndroid, strings.otherDevices, url, wrap, qrShown = url == qrUrl, onQr = {
        onQr(url)
      })
    }
    addresses.secure.forEach { url ->
      HorizontalDivider(color = VdtColors.TrackGray)
      AddressRow(DesktopIcons.Coffee, strings.otherDevicesScreenOn, url, wrap, qrShown = url == qrUrl, onQr = {
        onQr(url)
      })
    }
    if (addresses.lan.isEmpty()) {
      HorizontalDivider(color = VdtColors.TrackGray)
      Text(
        strings.noLanAddress,
        fontSize = 13.sp,
        color = VdtColors.DarkGray,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
      )
    }
  }
}

/**
 * One address: what it is for, the URL, and what to do with it. This PC's row opens the browser; a
 * row for another device offers its QR code instead, since that browser is in the player's hand.
 *
 * [wrap] lets the buttons drop under the address where the page is narrow. Not used beside the QR card:
 * the equal heights there are asked for as intrinsics, which a plain row answers exactly.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddressRow(
  icon: ImageVector,
  label: String,
  url: String,
  wrap: Boolean,
  primaryOpen: Boolean = false,
  qrShown: Boolean = false,
  onQr: (() -> Unit)? = null,
) {
  val strings = LocalDesktopStrings.current
  val rowModifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
  val spacing = Arrangement.spacedBy(12.dp)
  val content: @Composable RowScope.() -> Unit = {
    Icon(icon, contentDescription = null, tint = VdtColors.DarkGray, modifier = Modifier.size(18.dp))
    Column(Modifier.weight(1f).widthIn(min = 200.dp)) {
      Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = VdtColors.TextDark)
      Text(url, fontSize = 13.sp, fontFamily = FontFamily.Monospace, color = VdtColors.TextDark)
    }
    CopyButton(url)
    if (primaryOpen) {
      ActionButton(strings.open, DesktopIcons.OpenInNew, onClick = { Platform.openUrl(url) }, primary = true)
    }
    if (onQr != null) {
      // Shown or not is said in words and weight, never by colour alone.
      ActionButton(if (qrShown) strings.qrShown else strings.showQr, DesktopIcons.QrCode2, onClick = onQr)
    }
  }
  if (wrap) {
    FlowRow(
      rowModifier,
      horizontalArrangement = spacing,
      verticalArrangement = Arrangement.spacedBy(8.dp),
      itemVerticalAlignment = Alignment.CenterVertically,
    ) { content() }
  } else {
    Row(rowModifier, horizontalArrangement = spacing, verticalAlignment = Alignment.CenterVertically) { content() }
  }
}

/** Copy, which says "Copied" for a moment: the clipboard gives no other sign that anything happened. */
@Composable
private fun CopyButton(text: String) {
  val strings = LocalDesktopStrings.current
  var copied by remember { mutableIntStateOf(0) }
  LaunchedEffect(copied) {
    if (copied > 0) {
      delay(COPIED_FEEDBACK_MS)
      copied = 0
    }
  }
  ActionButton(
    label = if (copied > 0) strings.copied else strings.copy,
    icon = if (copied > 0) DesktopIcons.Check else DesktopIcons.ContentCopy,
    onClick = {
      // "Copied" only when it was: the clipboard can refuse, and the button is the only sign either way.
      if (Platform.copy(text)) copied++
    },
  )
}

@Composable
private fun Failed(reason: String, canRetry: Boolean, onRetry: () -> Unit) {
  val strings = LocalDesktopStrings.current
  Card(Modifier.widthIn(max = 720.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Icon(
        DesktopIcons.ErrorOutline,
        contentDescription = null,
        tint = VdtColors.Red,
        modifier = Modifier.size(20.dp),
      )
      Text(strings.failedTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = VdtColors.Red)
    }
    Text(reason, fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = VdtColors.TextDark)
    Text(strings.failedHint, fontSize = 13.sp, lineHeight = 19.sp, color = VdtColors.DarkGray)
    ActionButton(strings.tryAgain, icon = null, onClick = onRetry, primary = true, enabled = canRetry)
  }
}
