package dev.tortugas.artemis.desktop.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object AppArtworkIcons {
    private fun artIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

    private fun ImageVector.Builder.filled(fill: Color = Color.White, alpha: Float = 1f, block: PathBuilder.() -> Unit) {
        path(fill = SolidColor(fill), fillAlpha = alpha, pathFillType = PathFillType.NonZero, pathBuilder = block)
    }

    private fun ImageVector.Builder.stroked(width: Float = 1.75f, block: PathBuilder.() -> Unit) {
        path(fill = null, stroke = SolidColor(Color.White), strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = block)
    }

    val ArtemisEmblem: ImageVector by lazy {
        artIcon("ArtemisEmblem") {
            filled(alpha = 0.22f) { moveTo(12f, 2f); lineTo(20.5f, 6.8f); lineTo(20.5f, 17.2f); lineTo(12f, 22f); lineTo(3.5f, 17.2f); lineTo(3.5f, 6.8f); close() }
            stroked(1.9f) {
                moveTo(12f, 2.5f); lineTo(20f, 7f); lineTo(20f, 17f); lineTo(12f, 21.5f); lineTo(4f, 17f); lineTo(4f, 7f); close()
                moveTo(8.5f, 15.5f); lineTo(12f, 7.5f); lineTo(15.5f, 15.5f)
                moveTo(9.8f, 13f); lineTo(14.2f, 13f)
            }
        }
    }

    val MonitorArt: ImageVector by lazy {
        artIcon("MonitorArt") {
            filled(alpha = 0.24f) { moveTo(3f, 4.5f); lineTo(21f, 4.5f); lineTo(21f, 16f); lineTo(3f, 16f); close() }
            stroked(1.8f) {
                moveTo(3f, 4.5f); lineTo(21f, 4.5f); lineTo(21f, 16f); lineTo(3f, 16f); close()
                moveTo(8f, 20f); lineTo(16f, 20f); moveTo(12f, 16f); lineTo(12f, 20f)
                moveTo(6.5f, 8.5f); lineTo(12.5f, 8.5f); moveTo(6.5f, 11.5f); lineTo(10.5f, 11.5f)
            }
        }
    }

    val GamepadArt: ImageVector by lazy {
        artIcon("GamepadArt") {
            filled(alpha = 0.24f) {
                moveTo(6.5f, 7f); lineTo(17.5f, 7f); curveTo(20f, 7f, 21.5f, 10f, 21f, 14f); lineTo(20f, 17.5f)
                curveTo(19.5f, 19f, 17.8f, 19.2f, 16.5f, 18f); lineTo(14.5f, 16f); lineTo(9.5f, 16f)
                lineTo(7.5f, 18f); curveTo(6.2f, 19.2f, 4.5f, 19f, 4f, 17.5f); lineTo(3f, 14f)
                curveTo(2.5f, 10f, 4f, 7f, 6.5f, 7f); close()
            }
            stroked(1.8f) {
                moveTo(6.5f, 7f); lineTo(17.5f, 7f); curveTo(20f, 7f, 21.5f, 10f, 21f, 14f); lineTo(20f, 17.5f)
                curveTo(19.5f, 19f, 17.8f, 19.2f, 16.5f, 18f); lineTo(14.5f, 16f); lineTo(9.5f, 16f)
                lineTo(7.5f, 18f); curveTo(6.2f, 19.2f, 4.5f, 19f, 4f, 17.5f); lineTo(3f, 14f)
                curveTo(2.5f, 10f, 4f, 7f, 6.5f, 7f); close()
                moveTo(6.5f, 11.5f); lineTo(9.5f, 11.5f); moveTo(8f, 10f); lineTo(8f, 13f)
                moveTo(15.5f, 10.5f); lineTo(15.6f, 10.5f); moveTo(17.2f, 12.2f); lineTo(17.3f, 12.2f)
            }
        }
    }

    val SteamArt: ImageVector by lazy {
        artIcon("SteamArt") {
            filled(alpha = 0.24f) {
                moveTo(12f, 3f); curveTo(17f, 3f, 21f, 7f, 21f, 12f); curveTo(21f, 17f, 17f, 21f, 12f, 21f)
                curveTo(7f, 21f, 3f, 17f, 3f, 12f); curveTo(3f, 7f, 7f, 3f, 12f, 3f); close()
            }
            stroked(1.8f) {
                moveTo(12f, 3.5f); curveTo(16.7f, 3.5f, 20.5f, 7.3f, 20.5f, 12f); curveTo(20.5f, 16.7f, 16.7f, 20.5f, 12f, 20.5f)
                curveTo(7.3f, 20.5f, 3.5f, 16.7f, 3.5f, 12f); curveTo(3.5f, 7.3f, 7.3f, 3.5f, 12f, 3.5f); close()
                moveTo(14.5f, 7.5f); curveTo(16f, 7.5f, 17f, 8.5f, 17f, 10f); curveTo(17f, 11.5f, 16f, 12.5f, 14.5f, 12.5f)
                curveTo(13f, 12.5f, 12f, 11.5f, 12f, 10f); curveTo(12f, 8.5f, 13f, 7.5f, 14.5f, 7.5f); close()
                moveTo(12.6f, 11.4f); lineTo(9.2f, 15.2f)
                moveTo(4.2f, 13.5f); lineTo(8.5f, 15.6f)
            }
        }
    }

    val RemoteInputArt: ImageVector by lazy {
        artIcon("RemoteInputArt") {
            filled(alpha = 0.24f) { moveTo(5f, 3.5f); lineTo(19f, 11f); lineTo(12.5f, 13f); lineTo(10f, 19.5f); close() }
            stroked(1.8f) {
                moveTo(5f, 3.5f); lineTo(19f, 11f); lineTo(12.5f, 13f); lineTo(10f, 19.5f); close()
                moveTo(13f, 13.5f); lineTo(18f, 18.5f)
            }
        }
    }

    val RemoteMonitorArt: ImageVector by lazy {
        artIcon("RemoteMonitorArt") {
            filled(alpha = 0.22f) { moveTo(2.5f, 5.5f); lineTo(15.5f, 5.5f); lineTo(15.5f, 14.5f); lineTo(2.5f, 14.5f); close() }
            stroked(1.8f) {
                moveTo(2.5f, 5.5f); lineTo(15.5f, 5.5f); lineTo(15.5f, 14.5f); lineTo(2.5f, 14.5f); close()
                moveTo(9f, 14.5f); lineTo(9f, 18f); moveTo(6f, 18f); lineTo(12f, 18f)
                moveTo(17.5f, 8.5f); lineTo(21.5f, 8.5f); lineTo(21.5f, 16.5f); lineTo(14f, 16.5f)
            }
        }
    }

    fun resolveAppArtwork(appName: String, isDesktopMode: Boolean): ImageVector {
        val lower = appName.lowercase()
        return when {
            "steam" in lower -> SteamArt
            "input" in lower -> RemoteInputArt
            "monitor" in lower -> RemoteMonitorArt
            "desktop" in lower || isDesktopMode -> MonitorArt
            else -> GamepadArt
        }
    }
}
