package dev.tortugas.artemis.desktop.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object DesktopIcons {
    private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
    }

    private fun ImageVector.Builder.strokePath(pathData: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) {
        path(
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.75f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathFillType = PathFillType.NonZero,
            pathBuilder = pathData
        )
    }

    val Monitor: ImageVector by lazy {
        icon("Monitor") {
            strokePath {
                moveTo(3f, 5f); lineTo(21f, 5f); lineTo(21f, 16f); lineTo(3f, 16f); close()
                moveTo(8f, 20f); lineTo(16f, 20f)
                moveTo(12f, 16f); lineTo(12f, 20f)
            }
        }
    }

    val Gamepad: ImageVector by lazy {
        icon("Gamepad") {
            strokePath {
                moveTo(6f, 8f); lineTo(18f, 8f)
                moveTo(18f, 8f); curveTo(20.5f, 8f, 21.5f, 12f, 20.5f, 16f)
                moveTo(20.5f, 16f); curveTo(20f, 18f, 17.5f, 18.5f, 16f, 16.5f)
                moveTo(16f, 16.5f); lineTo(14.5f, 15f); lineTo(9.5f, 15f); lineTo(8f, 16.5f)
                moveTo(8f, 16.5f); curveTo(6.5f, 18.5f, 4f, 18f, 3.5f, 16f)
                moveTo(3.5f, 16f); curveTo(2.5f, 12f, 3.5f, 8f, 6f, 8f)
                moveTo(7f, 11.5f); lineTo(10f, 11.5f)
                moveTo(8.5f, 10f); lineTo(8.5f, 13f)
                moveTo(15.5f, 11f); lineTo(15.6f, 11f)
                moveTo(17.5f, 12.5f); lineTo(17.6f, 12.5f)
            }
        }
    }

    val Mouse: ImageVector by lazy {
        icon("Mouse") {
            strokePath {
                moveTo(7f, 8f); curveTo(7f, 4.8f, 9.2f, 3f, 12f, 3f); curveTo(14.8f, 3f, 17f, 4.8f, 17f, 8f)
                lineTo(17f, 15f); curveTo(17f, 18.5f, 14.8f, 21f, 12f, 21f); curveTo(9.2f, 21f, 7f, 18.5f, 7f, 15f); close()
                moveTo(12f, 6.5f); lineTo(12f, 9.5f)
            }
        }
    }

    val Keyboard: ImageVector by lazy {
        icon("Keyboard") {
            strokePath {
                moveTo(3f, 6f); lineTo(21f, 6f); lineTo(21f, 18f); lineTo(3f, 18f); close()
                moveTo(6f, 10f); lineTo(8f, 10f); moveTo(11f, 10f); lineTo(13f, 10f); moveTo(16f, 10f); lineTo(18f, 10f)
                moveTo(7f, 14f); lineTo(17f, 14f)
            }
        }
    }

    val Settings: ImageVector by lazy {
        icon("Settings") {
            strokePath {
                moveTo(12f, 8.5f); curveTo(13.9f, 8.5f, 15.5f, 10.1f, 15.5f, 12f)
                curveTo(15.5f, 13.9f, 13.9f, 15.5f, 12f, 15.5f)
                curveTo(10.1f, 15.5f, 8.5f, 13.9f, 8.5f, 12f)
                curveTo(8.5f, 10.1f, 10.1f, 8.5f, 12f, 8.5f)
                moveTo(12f, 3f); lineTo(12f, 5.5f)
                moveTo(12f, 18.5f); lineTo(12f, 21f)
                moveTo(3f, 12f); lineTo(5.5f, 12f)
                moveTo(18.5f, 12f); lineTo(21f, 12f)
                moveTo(5.6f, 5.6f); lineTo(7.4f, 7.4f)
                moveTo(16.6f, 16.6f); lineTo(18.4f, 18.4f)
                moveTo(18.4f, 5.6f); lineTo(16.6f, 7.4f)
                moveTo(7.4f, 16.6f); lineTo(5.6f, 18.4f)
            }
        }
    }

    val Add: ImageVector by lazy {
        icon("Add") {
            strokePath {
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(5f, 12f); lineTo(19f, 12f)
            }
        }
    }

    val Power: ImageVector by lazy {
        icon("Power") {
            strokePath {
                moveTo(12f, 3f); lineTo(12f, 11f)
                moveTo(7.5f, 5.8f); curveTo(4.8f, 7.7f, 4f, 11.4f, 5.4f, 14.8f)
                curveTo(6.8f, 18.1f, 10.4f, 20f, 14f, 19.3f)
                curveTo(17.7f, 18.6f, 20f, 15.2f, 19.5f, 11.4f)
                curveTo(19.2f, 9f, 17.9f, 6.9f, 16.5f, 5.8f)
            }
        }
    }

    val Search: ImageVector by lazy {
        icon("Search") {
            strokePath {
                moveTo(10.5f, 4f); curveTo(14.1f, 4f, 17f, 6.9f, 17f, 10.5f)
                curveTo(17f, 14.1f, 14.1f, 17f, 10.5f, 17f)
                curveTo(6.9f, 17f, 4f, 14.1f, 4f, 10.5f)
                curveTo(4f, 6.9f, 6.9f, 4f, 10.5f, 4f)
                moveTo(15.5f, 15.5f); lineTo(20f, 20f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        icon("Refresh") {
            strokePath {
                moveTo(19f, 8f); curveTo(17.4f, 5.5f, 14.5f, 4f, 11.5f, 4.2f)
                curveTo(7.3f, 4.5f, 4f, 8f, 4f, 12.2f)
                curveTo(4f, 16.5f, 7.6f, 20f, 12f, 20f)
                curveTo(15.6f, 20f, 18.7f, 17.6f, 19.6f, 14.2f)
                moveTo(19.5f, 4.5f); lineTo(19.5f, 8.5f); lineTo(15.5f, 8.5f)
            }
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            strokePath {
                moveTo(6f, 6f); lineTo(18f, 18f)
                moveTo(18f, 6f); lineTo(6f, 18f)
            }
        }
    }

    val Windowed: ImageVector by lazy {
        icon("Windowed") {
            strokePath {
                moveTo(4f, 7f); lineTo(16f, 7f); lineTo(16f, 19f); lineTo(4f, 19f); close()
                moveTo(8f, 4f); lineTo(20f, 4f); lineTo(20f, 15f)
            }
        }
    }

    val Fullscreen: ImageVector by lazy {
        icon("Fullscreen") {
            strokePath {
                moveTo(4f, 9f); lineTo(4f, 4f); lineTo(9f, 4f)
                moveTo(15f, 4f); lineTo(20f, 4f); lineTo(20f, 9f)
                moveTo(20f, 15f); lineTo(20f, 20f); lineTo(15f, 20f)
                moveTo(9f, 20f); lineTo(4f, 20f); lineTo(4f, 15f)
            }
        }
    }

    val Stats: ImageVector by lazy {
        icon("Stats") {
            strokePath {
                moveTo(4f, 15f); lineTo(8f, 11f); lineTo(12f, 14f); lineTo(20f, 6f)
                moveTo(4f, 20f); lineTo(20f, 20f)
            }
        }
    }

    val Clipboard: ImageVector by lazy {
        icon("Clipboard") {
            strokePath {
                moveTo(8f, 5f); lineTo(16f, 5f); lineTo(16f, 7f); lineTo(8f, 7f); close()
                moveTo(6f, 6f); lineTo(5f, 6f); lineTo(5f, 20f); lineTo(19f, 20f); lineTo(19f, 6f); lineTo(18f, 6f)
            }
        }
    }

    val Play: ImageVector by lazy {
        icon("Play") {
            strokePath {
                moveTo(7f, 5f); lineTo(19f, 12f); lineTo(7f, 19f); close()
            }
        }
    }

    val More: ImageVector by lazy {
        icon("More") {
            strokePath {
                moveTo(6f, 12f); lineTo(6.1f, 12f)
                moveTo(12f, 12f); lineTo(12.1f, 12f)
                moveTo(18f, 12f); lineTo(18.1f, 12f)
            }
        }
    }

    val Terminal: ImageVector by lazy {
        icon("Terminal") {
            strokePath {
                moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close()
                moveTo(8f, 10f); lineTo(11f, 12.5f); lineTo(8f, 15f)
                moveTo(13f, 15f); lineTo(16f, 15f)
            }
        }
    }

    val Library: ImageVector by lazy {
        icon("Library") {
            strokePath {
                moveTo(4f, 4f); lineTo(10.5f, 4f); lineTo(10.5f, 10.5f); lineTo(4f, 10.5f); close()
                moveTo(13.5f, 4f); lineTo(20f, 4f); lineTo(20f, 10.5f); lineTo(13.5f, 10.5f); close()
                moveTo(4f, 13.5f); lineTo(10.5f, 13.5f); lineTo(10.5f, 20f); lineTo(4f, 20f); close()
                moveTo(13.5f, 13.5f); lineTo(20f, 13.5f); lineTo(20f, 20f); lineTo(13.5f, 20f); close()
            }
        }
    }

    val Diagnostics: ImageVector by lazy {
        icon("Diagnostics") {
            strokePath {
                moveTo(3f, 12f); lineTo(7f, 12f); lineTo(9.5f, 5.5f); lineTo(14.5f, 18.5f); lineTo(17f, 12f); lineTo(21f, 12f)
            }
        }
    }

    val Logs: ImageVector by lazy {
        icon("Logs") {
            strokePath {
                moveTo(5f, 4f); lineTo(19f, 4f); lineTo(19f, 20f); lineTo(5f, 20f); close()
                moveTo(8.5f, 9f); lineTo(15.5f, 9f)
                moveTo(8.5f, 13f); lineTo(15.5f, 13f)
                moveTo(8.5f, 17f); lineTo(12.5f, 17f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        icon("ChevronDown") {
            strokePath {
                moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f)
            }
        }
    }
}
