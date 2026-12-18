/*
 * The vector icons below are copied from Material Icons Extended 1.7.3
 * (org.jetbrains.compose.material:material-icons-extended), which carries this notice:
 *
 * Copyright 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.vertexdezign.vdt.desktop

import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The outlined Material icons the window uses beyond Material Icons Core, copied rather than taken
 * from Material Icons Extended: that artifact is a single 38 MB jar of several thousand icons, which
 * would have been the largest library in the download for these thirteen. The dashboard (wasm) keeps
 * using the artifact itself, where the bundler leaves out what isn't drawn.
 *
 * Copy another from the same artifact's sources (`icons/outlined/<Name>.kt`) when one is needed.
 */
object DesktopIcons {
  val Link: ImageVector by lazy {
    materialIcon(name = "Outlined.Link") {
      materialPath {
        moveTo(17.0f, 7.0f)
        horizontalLineToRelative(-4.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(4.0f)
        curveToRelative(1.65f, 0.0f, 3.0f, 1.35f, 3.0f, 3.0f)
        reflectiveCurveToRelative(-1.35f, 3.0f, -3.0f, 3.0f)
        horizontalLineToRelative(-4.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(4.0f)
        curveToRelative(2.76f, 0.0f, 5.0f, -2.24f, 5.0f, -5.0f)
        reflectiveCurveToRelative(-2.24f, -5.0f, -5.0f, -5.0f)
        close()
        moveTo(11.0f, 15.0f)
        lineTo(7.0f, 15.0f)
        curveToRelative(-1.65f, 0.0f, -3.0f, -1.35f, -3.0f, -3.0f)
        reflectiveCurveToRelative(1.35f, -3.0f, 3.0f, -3.0f)
        horizontalLineToRelative(4.0f)
        lineTo(11.0f, 7.0f)
        lineTo(7.0f, 7.0f)
        curveToRelative(-2.76f, 0.0f, -5.0f, 2.24f, -5.0f, 5.0f)
        reflectiveCurveToRelative(2.24f, 5.0f, 5.0f, 5.0f)
        horizontalLineToRelative(4.0f)
        verticalLineToRelative(-2.0f)
        close()
        moveTo(8.0f, 11.0f)
        horizontalLineToRelative(8.0f)
        verticalLineToRelative(2.0f)
        lineTo(8.0f, 13.0f)
        close()
      }
    }
  }

  val ListAlt: ImageVector by lazy {
    materialIcon(name = "AutoMirrored.Outlined.ListAlt", autoMirror = true) {
      materialPath {
        moveTo(11.0f, 7.0f)
        horizontalLineToRelative(6.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(-6.0f)
        close()
        moveTo(11.0f, 11.0f)
        horizontalLineToRelative(6.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(-6.0f)
        close()
        moveTo(11.0f, 15.0f)
        horizontalLineToRelative(6.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(-6.0f)
        close()
        moveTo(7.0f, 7.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(2.0f)
        lineTo(7.0f, 9.0f)
        close()
        moveTo(7.0f, 11.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(2.0f)
        lineTo(7.0f, 13.0f)
        close()
        moveTo(7.0f, 15.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(2.0f)
        lineTo(7.0f, 17.0f)
        close()
        moveTo(20.1f, 3.0f)
        lineTo(3.9f, 3.0f)
        curveToRelative(-0.5f, 0.0f, -0.9f, 0.4f, -0.9f, 0.9f)
        verticalLineToRelative(16.2f)
        curveToRelative(0.0f, 0.4f, 0.4f, 0.9f, 0.9f, 0.9f)
        horizontalLineToRelative(16.2f)
        curveToRelative(0.4f, 0.0f, 0.9f, -0.5f, 0.9f, -0.9f)
        lineTo(21.0f, 3.9f)
        curveToRelative(0.0f, -0.5f, -0.5f, -0.9f, -0.9f, -0.9f)
        close()
        moveTo(19.0f, 19.0f)
        lineTo(5.0f, 19.0f)
        lineTo(5.0f, 5.0f)
        horizontalLineToRelative(14.0f)
        verticalLineToRelative(14.0f)
        close()
      }
    }
  }

  val ErrorOutline: ImageVector by lazy {
    materialIcon(name = "Outlined.ErrorOutline") {
      materialPath {
        moveTo(11.0f, 15.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(-2.0f)
        close()
        moveTo(11.0f, 7.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(6.0f)
        horizontalLineToRelative(-2.0f)
        lineTo(11.0f, 7.0f)
        close()
        moveTo(11.99f, 2.0f)
        curveTo(6.47f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
        reflectiveCurveToRelative(4.47f, 10.0f, 9.99f, 10.0f)
        curveTo(17.52f, 22.0f, 22.0f, 17.52f, 22.0f, 12.0f)
        reflectiveCurveTo(17.52f, 2.0f, 11.99f, 2.0f)
        close()
        moveTo(12.0f, 20.0f)
        curveToRelative(-4.42f, 0.0f, -8.0f, -3.58f, -8.0f, -8.0f)
        reflectiveCurveToRelative(3.58f, -8.0f, 8.0f, -8.0f)
        reflectiveCurveToRelative(8.0f, 3.58f, 8.0f, 8.0f)
        reflectiveCurveToRelative(-3.58f, 8.0f, -8.0f, 8.0f)
        close()
      }
    }
  }

  val HourglassTop: ImageVector by lazy {
    materialIcon(name = "Outlined.HourglassTop") {
      materialPath {
        moveTo(6.0f, 2.0f)
        lineToRelative(0.01f, 6.0f)
        lineTo(10.0f, 12.0f)
        lineToRelative(-3.99f, 4.01f)
        lineTo(6.0f, 22.0f)
        horizontalLineToRelative(12.0f)
        verticalLineToRelative(-6.0f)
        lineToRelative(-4.0f, -4.0f)
        lineToRelative(4.0f, -3.99f)
        verticalLineTo(2.0f)
        horizontalLineTo(6.0f)
        close()
        moveTo(16.0f, 16.5f)
        verticalLineTo(20.0f)
        horizontalLineTo(8.0f)
        verticalLineToRelative(-3.5f)
        lineToRelative(4.0f, -4.0f)
        lineTo(16.0f, 16.5f)
        close()
      }
    }
  }

  val PowerSettingsNew: ImageVector by lazy {
    materialIcon(name = "Outlined.PowerSettingsNew") {
      materialPath {
        moveTo(13.0f, 3.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(10.0f)
        horizontalLineToRelative(2.0f)
        lineTo(13.0f, 3.0f)
        close()
        moveTo(17.83f, 5.17f)
        lineToRelative(-1.42f, 1.42f)
        curveTo(17.99f, 7.86f, 19.0f, 9.81f, 19.0f, 12.0f)
        curveToRelative(0.0f, 3.87f, -3.13f, 7.0f, -7.0f, 7.0f)
        reflectiveCurveToRelative(-7.0f, -3.13f, -7.0f, -7.0f)
        curveToRelative(0.0f, -2.19f, 1.01f, -4.14f, 2.58f, -5.42f)
        lineTo(6.17f, 5.17f)
        curveTo(4.23f, 6.82f, 3.0f, 9.26f, 3.0f, 12.0f)
        curveToRelative(0.0f, 4.97f, 4.03f, 9.0f, 9.0f, 9.0f)
        reflectiveCurveToRelative(9.0f, -4.03f, 9.0f, -9.0f)
        curveToRelative(0.0f, -2.74f, -1.23f, -5.18f, -3.17f, -6.83f)
        close()
      }
    }
  }

  val StopCircle: ImageVector by lazy {
    materialIcon(name = "Outlined.StopCircle") {
      materialPath {
        moveTo(12.0f, 2.0f)
        curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
        curveToRelative(0.0f, 5.52f, 4.48f, 10.0f, 10.0f, 10.0f)
        reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
        curveTo(22.0f, 6.48f, 17.52f, 2.0f, 12.0f, 2.0f)
        close()
        moveTo(12.0f, 20.0f)
        curveToRelative(-4.42f, 0.0f, -8.0f, -3.58f, -8.0f, -8.0f)
        reflectiveCurveToRelative(3.58f, -8.0f, 8.0f, -8.0f)
        reflectiveCurveToRelative(8.0f, 3.58f, 8.0f, 8.0f)
        reflectiveCurveTo(16.42f, 20.0f, 12.0f, 20.0f)
        close()
        moveTo(16.0f, 16.0f)
        horizontalLineTo(8.0f)
        verticalLineTo(8.0f)
        horizontalLineToRelative(8.0f)
        verticalLineTo(16.0f)
        close()
      }
    }
  }

  val Computer: ImageVector by lazy {
    materialIcon(name = "Outlined.Computer") {
      materialPath {
        moveTo(20.0f, 18.0f)
        curveToRelative(1.1f, 0.0f, 1.99f, -0.9f, 1.99f, -2.0f)
        lineTo(22.0f, 6.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
        horizontalLineTo(4.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(10.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineTo(0.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(24.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineToRelative(-4.0f)
        close()
        moveTo(4.0f, 6.0f)
        horizontalLineToRelative(16.0f)
        verticalLineToRelative(10.0f)
        horizontalLineTo(4.0f)
        verticalLineTo(6.0f)
        close()
      }
    }
  }

  val ContentCopy: ImageVector by lazy {
    materialIcon(name = "Outlined.ContentCopy") {
      materialPath {
        moveTo(16.0f, 1.0f)
        lineTo(4.0f, 1.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(14.0f)
        horizontalLineToRelative(2.0f)
        lineTo(4.0f, 3.0f)
        horizontalLineToRelative(12.0f)
        lineTo(16.0f, 1.0f)
        close()
        moveTo(19.0f, 5.0f)
        lineTo(8.0f, 5.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(14.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(11.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        lineTo(21.0f, 7.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
        close()
        moveTo(19.0f, 21.0f)
        lineTo(8.0f, 21.0f)
        lineTo(8.0f, 7.0f)
        horizontalLineToRelative(11.0f)
        verticalLineToRelative(14.0f)
        close()
      }
    }
  }

  val Coffee: ImageVector by lazy {
    materialIcon(name = "Outlined.Coffee") {
      materialPath {
        moveTo(18.5f, 3.0f)
        horizontalLineTo(6.0f)
        curveTo(4.9f, 3.0f, 4.0f, 3.9f, 4.0f, 5.0f)
        verticalLineToRelative(5.71f)
        curveToRelative(0.0f, 3.83f, 2.95f, 7.18f, 6.78f, 7.29f)
        curveToRelative(3.96f, 0.12f, 7.22f, -3.06f, 7.22f, -7.0f)
        verticalLineToRelative(-1.0f)
        horizontalLineToRelative(0.5f)
        curveToRelative(1.93f, 0.0f, 3.5f, -1.57f, 3.5f, -3.5f)
        reflectiveCurveTo(20.43f, 3.0f, 18.5f, 3.0f)
        close()
        moveTo(16.0f, 5.0f)
        verticalLineToRelative(3.0f)
        horizontalLineTo(6.0f)
        verticalLineTo(5.0f)
        horizontalLineTo(16.0f)
        close()
        moveTo(16.0f, 10.0f)
        verticalLineToRelative(1.0f)
        curveToRelative(0.0f, 2.76f, -2.24f, 5.0f, -5.0f, 5.0f)
        reflectiveCurveToRelative(-5.0f, -2.24f, -5.0f, -5.0f)
        verticalLineToRelative(-1.0f)
        moveTo(18.5f, 8.0f)
        horizontalLineTo(18.0f)
        verticalLineTo(5.0f)
        horizontalLineToRelative(0.5f)
        curveTo(19.33f, 5.0f, 20.0f, 5.67f, 20.0f, 6.5f)
        reflectiveCurveTo(19.33f, 8.0f, 18.5f, 8.0f)
        close()
        moveTo(4.0f, 19.0f)
        horizontalLineToRelative(16.0f)
        verticalLineToRelative(2.0f)
        horizontalLineTo(4.0f)
        verticalLineTo(19.0f)
        close()
      }
    }
  }

  val OpenInNew: ImageVector by lazy {
    materialIcon(name = "Outlined.OpenInNew") {
      materialPath {
        moveTo(19.0f, 19.0f)
        horizontalLineTo(5.0f)
        verticalLineTo(5.0f)
        horizontalLineToRelative(7.0f)
        verticalLineTo(3.0f)
        horizontalLineTo(5.0f)
        curveToRelative(-1.11f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(14.0f)
        curveToRelative(0.0f, 1.1f, 0.89f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(14.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        verticalLineToRelative(-7.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(7.0f)
        close()
        moveTo(14.0f, 3.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(3.59f)
        lineToRelative(-9.83f, 9.83f)
        lineToRelative(1.41f, 1.41f)
        lineTo(19.0f, 6.41f)
        verticalLineTo(10.0f)
        horizontalLineToRelative(2.0f)
        verticalLineTo(3.0f)
        horizontalLineToRelative(-7.0f)
        close()
      }
    }
  }

  val QrCode2: ImageVector by lazy {
    materialIcon(name = "Outlined.QrCode2") {
      materialPath {
        moveTo(15.0f, 21.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineToRelative(2.0f)
        verticalLineTo(21.0f)
        close()
        moveTo(13.0f, 14.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(5.0f)
        horizontalLineToRelative(2.0f)
        verticalLineTo(14.0f)
        close()
        moveTo(21.0f, 12.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(4.0f)
        horizontalLineToRelative(2.0f)
        verticalLineTo(12.0f)
        close()
        moveTo(19.0f, 10.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(2.0f)
        verticalLineTo(10.0f)
        close()
        moveTo(7.0f, 12.0f)
        horizontalLineTo(5.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(2.0f)
        verticalLineTo(12.0f)
        close()
        moveTo(5.0f, 10.0f)
        horizontalLineTo(3.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(2.0f)
        verticalLineTo(10.0f)
        close()
        moveTo(12.0f, 5.0f)
        horizontalLineToRelative(2.0f)
        verticalLineTo(3.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineTo(5.0f)
        close()
        moveTo(4.5f, 4.5f)
        verticalLineToRelative(3.0f)
        horizontalLineToRelative(3.0f)
        verticalLineToRelative(-3.0f)
        horizontalLineTo(4.5f)
        close()
        moveTo(9.0f, 9.0f)
        horizontalLineTo(3.0f)
        verticalLineTo(3.0f)
        horizontalLineToRelative(6.0f)
        verticalLineTo(9.0f)
        close()
        moveTo(4.5f, 16.5f)
        verticalLineToRelative(3.0f)
        horizontalLineToRelative(3.0f)
        verticalLineToRelative(-3.0f)
        horizontalLineTo(4.5f)
        close()
        moveTo(9.0f, 21.0f)
        horizontalLineTo(3.0f)
        verticalLineToRelative(-6.0f)
        horizontalLineToRelative(6.0f)
        verticalLineTo(21.0f)
        close()
        moveTo(16.5f, 4.5f)
        verticalLineToRelative(3.0f)
        horizontalLineToRelative(3.0f)
        verticalLineToRelative(-3.0f)
        horizontalLineTo(16.5f)
        close()
        moveTo(21.0f, 9.0f)
        horizontalLineToRelative(-6.0f)
        verticalLineTo(3.0f)
        horizontalLineToRelative(6.0f)
        verticalLineTo(9.0f)
        close()
        moveTo(19.0f, 19.0f)
        verticalLineToRelative(-3.0f)
        lineToRelative(-4.0f, 0.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(3.0f)
        horizontalLineToRelative(4.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineTo(19.0f)
        close()
        moveTo(17.0f, 12.0f)
        lineToRelative(-4.0f, 0.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(4.0f)
        verticalLineTo(12.0f)
        close()
        moveTo(13.0f, 10.0f)
        horizontalLineTo(7.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineToRelative(2.0f)
        verticalLineTo(10.0f)
        close()
        moveTo(14.0f, 9.0f)
        verticalLineTo(7.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineTo(5.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(4.0f)
        lineTo(14.0f, 9.0f)
        close()
        moveTo(6.75f, 5.25f)
        horizontalLineToRelative(-1.5f)
        verticalLineToRelative(1.5f)
        horizontalLineToRelative(1.5f)
        verticalLineTo(5.25f)
        close()
        moveTo(6.75f, 17.25f)
        horizontalLineToRelative(-1.5f)
        verticalLineToRelative(1.5f)
        horizontalLineToRelative(1.5f)
        verticalLineTo(17.25f)
        close()
        moveTo(18.75f, 5.25f)
        horizontalLineToRelative(-1.5f)
        verticalLineToRelative(1.5f)
        horizontalLineToRelative(1.5f)
        verticalLineTo(5.25f)
        close()
      }
    }
  }

  val TabletAndroid: ImageVector by lazy {
    materialIcon(name = "Outlined.TabletAndroid") {
      materialPath {
        moveTo(18.0f, 0.0f)
        lineTo(6.0f, 0.0f)
        curveTo(4.34f, 0.0f, 3.0f, 1.34f, 3.0f, 3.0f)
        verticalLineToRelative(18.0f)
        curveToRelative(0.0f, 1.66f, 1.34f, 3.0f, 3.0f, 3.0f)
        horizontalLineToRelative(12.0f)
        curveToRelative(1.66f, 0.0f, 3.0f, -1.34f, 3.0f, -3.0f)
        lineTo(21.0f, 3.0f)
        curveToRelative(0.0f, -1.66f, -1.34f, -3.0f, -3.0f, -3.0f)
        close()
        moveTo(14.0f, 22.0f)
        horizontalLineToRelative(-4.0f)
        verticalLineToRelative(-1.0f)
        horizontalLineToRelative(4.0f)
        verticalLineToRelative(1.0f)
        close()
        moveTo(19.25f, 19.0f)
        lineTo(4.75f, 19.0f)
        lineTo(4.75f, 3.0f)
        horizontalLineToRelative(14.5f)
        verticalLineToRelative(16.0f)
        close()
      }
    }
  }

  val FolderOpen: ImageVector by lazy {
    materialIcon(name = "Outlined.FolderOpen") {
      materialPath {
        moveTo(20.0f, 6.0f)
        horizontalLineToRelative(-8.0f)
        lineToRelative(-2.0f, -2.0f)
        lineTo(4.0f, 4.0f)
        curveToRelative(-1.1f, 0.0f, -1.99f, 0.9f, -1.99f, 2.0f)
        lineTo(2.0f, 18.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(16.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        lineTo(22.0f, 8.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
        close()
        moveTo(20.0f, 18.0f)
        lineTo(4.0f, 18.0f)
        lineTo(4.0f, 8.0f)
        horizontalLineToRelative(16.0f)
        verticalLineToRelative(10.0f)
        close()
      }
    }
  }
}
