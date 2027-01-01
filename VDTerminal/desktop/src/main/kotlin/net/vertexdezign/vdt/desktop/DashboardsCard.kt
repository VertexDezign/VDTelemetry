package net.vertexdezign.vdt.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.vertexdezign.vdt.app.theme.VdtColors
import net.vertexdezign.vdt.server.DashboardSession

private const val BROWSER_WEIGHT = 0.28f
private const val ADDRESS_WEIGHT = 0.22f
private const val CONNECTED_WEIGHT = 0.16f
private const val SCREEN_WEIGHT = 0.34f

/** The dashboards that are connected, and how each keeps its screen on. */
@Composable
internal fun DashboardsCard(dashboards: List<DashboardSession>) {
  val strings = LocalDesktopStrings.current
  val now by rememberNow()
  Card(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 16.dp), spacing = 0.dp) {
    val count = if (dashboards.isEmpty()) "" else " \u00b7 ${dashboards.size}"
    Caption(strings.dashboardsCaption + count, Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp))
    if (dashboards.isEmpty()) {
      Detail(strings.noDashboards, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
      return@Card
    }
    TableRow {
      Heading(strings.colDevice, BROWSER_WEIGHT)
      Heading(strings.colAddress, ADDRESS_WEIGHT)
      Heading(strings.colConnected, CONNECTED_WEIGHT)
      Heading(strings.colScreen, SCREEN_WEIGHT)
    }
    dashboards.forEach { dashboard ->
      HorizontalDivider(color = VdtColors.TrackGray)
      DashboardRow(dashboard, now)
    }
  }
}

@Composable
private fun DashboardRow(dashboard: DashboardSession, nowMs: Long) {
  val strings = LocalDesktopStrings.current
  TableRow {
    Box(Modifier.weight(BROWSER_WEIGHT)) { Plain(dashboard.browser ?: strings.unknownBrowser, bold = true) }
    Box(Modifier.weight(ADDRESS_WEIGHT)) {
      if (isLoopback(dashboard.address)) Plain(strings.thisPc) else Plain(dashboard.address, mono = true)
    }
    Box(Modifier.weight(CONNECTED_WEIGHT)) {
      Plain(strings.duration((nowMs - dashboard.connectedAtEpochMs).coerceAtLeast(0)))
    }
    Column(Modifier.weight(SCREEN_WEIGHT), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      if (dashboard.isStreamDeck) {
        Plain(strings.screenNone)
        return@Column
      }
      when (ScreenOn.of(dashboard.wakeLock)) {
        ScreenOn.NotReported -> Marked(DesktopIcons.HourglassTop, VdtColors.DarkGray, strings.screenNotReported)

        ScreenOn.Off -> Marked(DesktopIcons.DoNotDisturbOn, VdtColors.DarkGray, strings.screenOff)

        ScreenOn.Held -> Marked(DesktopIcons.CheckCircle, VdtColors.Green, strings.screenHeld)

        ScreenOn.VideoPlaying -> Marked(DesktopIcons.Check, VdtColors.DarkGray, strings.screenVideo)

        ScreenOn.VideoMuted -> Marked(DesktopIcons.Warning, VdtColors.Amber, strings.screenVideoMuted)

        ScreenOn.NotHeld -> {
          Marked(DesktopIcons.ErrorOutline, VdtColors.Red, strings.screenNotHeld)
          dashboard.wakeLock?.error?.let { Text(it, fontSize = 11.sp, color = VdtColors.DarkGray, maxLines = 2) }
        }
      }
    }
  }
}
