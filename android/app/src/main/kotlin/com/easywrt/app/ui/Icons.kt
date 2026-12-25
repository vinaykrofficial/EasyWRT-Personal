package com.easywrt.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun strokeIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector {
    return ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()
}

private fun ImageVector.Builder.stroke(d: () -> Unit) = d()

private val stroke = SolidColor(Color.Black)

object UnifiIcons {
    val Dashboard: ImageVector by lazy {
        strokeIcon("Dashboard") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 14f); lineTo(16f, 10f)
                moveTo(3.34f, 19f); curveTo(1.8f, 16.3f, 2.2f, 12.5f, 4.3f, 9.3f)
                curveTo(6.4f, 6.1f, 9.6f, 4.5f, 12f, 4.5f)
                curveTo(14.4f, 4.5f, 17.6f, 6.1f, 19.7f, 9.3f)
                curveTo(21.8f, 12.5f, 22.2f, 16.3f, 20.66f, 19f)
            }
        }
    }

    val Topology: ImageVector by lazy {
        strokeIcon("Topology") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 5f); lineTo(12f, 11f)
                moveTo(5f, 11f); lineTo(19f, 11f)
                moveTo(5f, 11f); lineTo(5f, 17f)
                moveTo(19f, 11f); lineTo(19f, 17f)
                moveTo(12f, 11f); lineTo(12f, 17f)
            }
            path(stroke = stroke, strokeLineWidth = 1.6f) {
                moveTo(10f, 3f); lineTo(14f, 3f); lineTo(14f, 5f); lineTo(10f, 5f); close()
                moveTo(3f, 17f); lineTo(7f, 17f); lineTo(7f, 21f); lineTo(3f, 21f); close()
                moveTo(10f, 17f); lineTo(14f, 17f); lineTo(14f, 21f); lineTo(10f, 21f); close()
                moveTo(17f, 17f); lineTo(21f, 17f); lineTo(21f, 21f); lineTo(17f, 21f); close()
            }
        }
    }

    val Clients: ImageVector by lazy {
        strokeIcon("Clients") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 6f); lineTo(14f, 6f); lineTo(14f, 14f); lineTo(3f, 14f); close()
                moveTo(6f, 18f); lineTo(11f, 18f)
                moveTo(8.5f, 14f); lineTo(8.5f, 18f)
                moveTo(16f, 9f); lineTo(21f, 9f); lineTo(21f, 19f); lineTo(16f, 19f); close()
            }
        }
    }

    val Traffic: ImageVector by lazy {
        strokeIcon("Traffic") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 3f); lineTo(3f, 20f); lineTo(21f, 20f)
                moveTo(6f, 15f); lineTo(10f, 10f); lineTo(14f, 13f); lineTo(20f, 6f)
            }
        }
    }

    val Settings: ImageVector by lazy {
        strokeIcon("Settings") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 8.5f); curveTo(10.1f, 8.5f, 8.5f, 10.1f, 8.5f, 12f)
                curveTo(8.5f, 13.9f, 10.1f, 15.5f, 12f, 15.5f)
                curveTo(13.9f, 15.5f, 15.5f, 13.9f, 15.5f, 12f)
                curveTo(15.5f, 10.1f, 13.9f, 8.5f, 12f, 8.5f); close()
                moveTo(12f, 2.5f); lineTo(12f, 5f)
                moveTo(12f, 19f); lineTo(12f, 21.5f)
                moveTo(2.5f, 12f); lineTo(5f, 12f)
                moveTo(19f, 12f); lineTo(21.5f, 12f)
                moveTo(5.3f, 5.3f); lineTo(7.1f, 7.1f)
                moveTo(16.9f, 16.9f); lineTo(18.7f, 18.7f)
                moveTo(18.7f, 5.3f); lineTo(16.9f, 7.1f)
                moveTo(7.1f, 16.9f); lineTo(5.3f, 18.7f)
            }
        }
    }

    val Wifi: ImageVector by lazy {
        strokeIcon("Wifi") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(2f, 9f); curveTo(7.5f, 3.8f, 16.5f, 3.8f, 22f, 9f)
                moveTo(5.5f, 12.5f); curveTo(9.1f, 9f, 14.9f, 9f, 18.5f, 12.5f)
                moveTo(9f, 16f); curveTo(10.7f, 14.4f, 13.3f, 14.4f, 15f, 16f)
                moveTo(12f, 19.5f); lineTo(12.01f, 19.5f)
            }
        }
    }

    val Router: ImageVector by lazy {
        strokeIcon("Router") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 14f); lineTo(21f, 14f); lineTo(21f, 20f); lineTo(3f, 20f); close()
                moveTo(7f, 17f); lineTo(7.01f, 17f)
                moveTo(11f, 17f); lineTo(11.01f, 17f)
                moveTo(16f, 14f); lineTo(16f, 9f)
                moveTo(13f, 6.5f); curveTo(14.8f, 4.8f, 17.2f, 4.8f, 19f, 6.5f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        strokeIcon("Shield") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f); lineTo(20f, 6f); lineTo(20f, 12f)
                curveTo(20f, 16.5f, 16.5f, 19.8f, 12f, 21f)
                curveTo(7.5f, 19.8f, 4f, 16.5f, 4f, 12f); lineTo(4f, 6f); close()
            }
        }
    }

    val Globe: ImageVector by lazy {
        strokeIcon("Globe") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f); curveTo(7f, 3f, 3f, 7f, 3f, 12f); curveTo(3f, 17f, 7f, 21f, 12f, 21f)
                curveTo(17f, 21f, 21f, 17f, 21f, 12f); curveTo(21f, 7f, 17f, 3f, 12f, 3f); close()
                moveTo(3f, 12f); lineTo(21f, 12f)
                moveTo(12f, 3f); curveTo(9.5f, 6.5f, 9.5f, 17.5f, 12f, 21f)
                moveTo(12f, 3f); curveTo(14.5f, 6.5f, 14.5f, 17.5f, 12f, 21f)
            }
        }
    }

    val Sun: ImageVector by lazy {
        strokeIcon("Sun") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round) {
                moveTo(12f, 8f); curveTo(9.8f, 8f, 8f, 9.8f, 8f, 12f); curveTo(8f, 14.2f, 9.8f, 16f, 12f, 16f)
                curveTo(14.2f, 16f, 16f, 14.2f, 16f, 12f); curveTo(16f, 9.8f, 14.2f, 8f, 12f, 8f); close()
                moveTo(12f, 2.5f); lineTo(12f, 4.5f); moveTo(12f, 19.5f); lineTo(12f, 21.5f)
                moveTo(2.5f, 12f); lineTo(4.5f, 12f); moveTo(19.5f, 12f); lineTo(21.5f, 12f)
                moveTo(5.3f, 5.3f); lineTo(6.7f, 6.7f); moveTo(17.3f, 17.3f); lineTo(18.7f, 18.7f)
                moveTo(18.7f, 5.3f); lineTo(17.3f, 6.7f); moveTo(6.7f, 17.3f); lineTo(5.3f, 18.7f)
            }
        }
    }

    val Moon: ImageVector by lazy {
        strokeIcon("Moon") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(20.5f, 13.5f); curveTo(19.5f, 17.8f, 15.6f, 21f, 11f, 21f)
                curveTo(5.8f, 21f, 2f, 16.8f, 2f, 12f)
                curveTo(2f, 7.4f, 5.2f, 3.6f, 9.6f, 2.6f)
                curveTo(8.5f, 5.3f, 8.8f, 8.6f, 11f, 11.2f)
                curveTo(13.5f, 14.1f, 17.3f, 14.8f, 20.5f, 13.5f); close()
            }
        }
    }

    val Logout: ImageVector by lazy {
        strokeIcon("Logout") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9f, 21f); lineTo(5f, 21f); lineTo(5f, 3f); lineTo(9f, 3f)
                moveTo(16f, 17f); lineTo(21f, 12f); lineTo(16f, 7f)
                moveTo(21f, 12f); lineTo(9f, 12f)
            }
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round) {
                moveTo(11f, 4f); curveTo(7.1f, 4f, 4f, 7.1f, 4f, 11f); curveTo(4f, 14.9f, 7.1f, 18f, 11f, 18f)
                curveTo(14.9f, 18f, 18f, 14.9f, 18f, 11f); curveTo(18f, 7.1f, 14.9f, 4f, 11f, 4f); close()
                moveTo(20.5f, 20.5f); lineTo(16.2f, 16.2f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("Refresh") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(20f, 11f); curveTo(19.5f, 6.8f, 16f, 3.8f, 12f, 3.8f)
                curveTo(8.5f, 3.8f, 5.5f, 6f, 4.4f, 9f)
                moveTo(4f, 13f); curveTo(4.5f, 17.2f, 8f, 20.2f, 12f, 20.2f)
                curveTo(15.5f, 20.2f, 18.5f, 18f, 19.6f, 15f)
                moveTo(20f, 5f); lineTo(20f, 11f); lineTo(14f, 11f)
            }
        }
    }

    val Power: ImageVector by lazy {
        strokeIcon("Power") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round) {
                moveTo(12f, 3f); lineTo(12f, 11f)
                moveTo(17.7f, 6.3f); curveTo(20.5f, 9.1f, 20.5f, 14.4f, 17.2f, 17.7f)
                curveTo(14.3f, 20.6f, 9.7f, 20.6f, 6.8f, 17.7f)
                curveTo(3.5f, 14.4f, 3.5f, 9.1f, 6.3f, 6.3f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f)
            }
        }
    }

    val Port: ImageVector by lazy {
        strokeIcon("Port") {
            path(stroke = stroke, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 15f); lineTo(16f, 15f); lineTo(15f, 18f); lineTo(9f, 18f); lineTo(8f, 15f); lineTo(4f, 15f); close()
                moveTo(8f, 10f); lineTo(8f, 12f); moveTo(12f, 10f); lineTo(12f, 12f); moveTo(16f, 10f); lineTo(16f, 12f)
            }
        }
    }
}
