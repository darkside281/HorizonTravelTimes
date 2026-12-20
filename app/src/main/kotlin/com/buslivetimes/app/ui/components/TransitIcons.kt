package com.buslivetimes.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object TransitIcons {

    val Search: ImageVector by lazy {
        ImageVector.Builder("Search", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(11f, 4f)
                arcToRelative(7f, 7f, 0f, true, false, 0f, 14f)
                arcToRelative(7f, 7f, 0f, true, false, 0f, -14f)
                close()
                moveTo(16.2f, 16.2f)
                lineTo(20.5f, 20.5f)
            }
        }.build()
    }

    val ArrowBack: ImageVector by lazy {
        ImageVector.Builder("ArrowBack", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19f, 12f)
                lineTo(5f, 12f)
                moveTo(11f, 18f)
                lineTo(5f, 12f)
                lineTo(11f, 6f)
            }
        }.build()
    }

    val BookmarkOutline: ImageVector by lazy {
        ImageVector.Builder("BookmarkOutline", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 4f)
                lineTo(18f, 4f)
                lineTo(18f, 20f)
                lineTo(12f, 16f)
                lineTo(6f, 20f)
                close()
            }
        }.build()
    }

    val BookmarkFilled: ImageVector by lazy {
        ImageVector.Builder("BookmarkFilled", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6f, 4f)
                lineTo(18f, 4f)
                lineTo(18f, 20f)
                lineTo(12f, 16f)
                lineTo(6f, 20f)
                close()
            }
        }.build()
    }

    val Map: ImageVector by lazy {
        ImageVector.Builder("Map", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 6f)
                lineTo(9f, 4f)
                lineTo(15f, 6f)
                lineTo(21f, 4f)
                lineTo(21f, 18f)
                lineTo(15f, 20f)
                lineTo(9f, 18f)
                lineTo(3f, 20f)
                close()
                moveTo(9f, 4f)
                lineTo(9f, 18f)
                moveTo(15f, 6f)
                lineTo(15f, 20f)
            }
        }.build()
    }

    val ClockBoard: ImageVector by lazy {
        ImageVector.Builder("ClockBoard", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                arcToRelative(9f, 9f, 0f, true, false, 0f, 18f)
                arcToRelative(9f, 9f, 0f, true, false, 0f, -18f)
                close()
                moveTo(12f, 7f)
                lineTo(12f, 12f)
                lineTo(15.5f, 14f)
            }
        }.build()
    }

    val Moon: ImageVector by lazy {
        ImageVector.Builder("Moon", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20f, 14.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 9.5f, 4f)
                arcTo(6.8f, 6.8f, 0f, false, false, 20f, 14.5f)
                close()
            }
        }.build()
    }

    val Sun: ImageVector by lazy {
        ImageVector.Builder("Sun", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(12f, 8f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, 8f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, -8f)
                close()
                moveTo(12f, 2.5f); lineTo(12f, 4.5f)
                moveTo(12f, 19.5f); lineTo(12f, 21.5f)
                moveTo(2.5f, 12f); lineTo(4.5f, 12f)
                moveTo(19.5f, 12f); lineTo(21.5f, 12f)
                moveTo(5.3f, 5.3f); lineTo(6.7f, 6.7f)
                moveTo(17.3f, 17.3f); lineTo(18.7f, 18.7f)
                moveTo(18.7f, 5.3f); lineTo(17.3f, 6.7f)
                moveTo(6.7f, 17.3f); lineTo(5.3f, 18.7f)
            }
        }.build()
    }

    val Bus: ImageVector by lazy {
        ImageVector.Builder("Bus", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 4f)
                lineTo(18f, 4f)
                arcTo(2f, 2f, 0f, false, true, 20f, 6f)
                lineTo(20f, 16f)
                arcTo(2f, 2f, 0f, false, true, 18f, 18f)
                lineTo(6f, 18f)
                arcTo(2f, 2f, 0f, false, true, 4f, 16f)
                lineTo(4f, 6f)
                arcTo(2f, 2f, 0f, false, true, 6f, 4f)
                close()
                moveTo(4f, 11f)
                lineTo(20f, 11f)
                moveTo(7f, 18f)
                lineTo(7f, 20.5f)
                moveTo(17f, 18f)
                lineTo(17f, 20.5f)
                moveTo(8f, 14.5f)
                lineTo(8.5f, 14.5f)
                moveTo(15.5f, 14.5f)
                lineTo(16f, 14.5f)
            }
        }.build()
    }

    val People: ImageVector by lazy {
        ImageVector.Builder("People", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(9f, 11f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, 6f)
                close()
                moveTo(16f, 11.5f)
                arcToRelative(2.2f, 2.2f, 0f, true, false, 0f, -4.4f)
                arcToRelative(2.2f, 2.2f, 0f, true, false, 0f, 4.4f)
                close()
                moveTo(3.5f, 18.5f)
                curveTo(3.5f, 15.2f, 5.9f, 13f, 9f, 13f)
                curveTo(12.1f, 13f, 14.5f, 15.2f, 14.5f, 18.5f)
                close()
                moveTo(15f, 18.5f)
                curveTo(15f, 16.2f, 16f, 14.4f, 17.8f, 13.7f)
                curveTo(19.6f, 14.2f, 20.8f, 16f, 20.8f, 18.5f)
                close()
            }
        }.build()
    }

    val Wheelchair: ImageVector by lazy {
        ImageVector.Builder("Wheelchair", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(11f, 4.5f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, 3f)
                arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, -3f)
                close()
                moveTo(11f, 9f)
                lineTo(11f, 13.5f)
                lineTo(16f, 13.5f)
                lineTo(17.5f, 18.5f)
                moveTo(10.5f, 12.5f)
                arcToRelative(4f, 4f, 0f, true, false, 3.8f, 5.3f)
            }
        }.build()
    }

    val Close: ImageVector by lazy {
        ImageVector.Builder("Close", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(6f, 6f)
                lineTo(18f, 18f)
                moveTo(18f, 6f)
                lineTo(6f, 18f)
            }
        }.build()
    }

    val MyLocation: ImageVector by lazy {
        ImageVector.Builder("MyLocation", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(12f, 5f)
                arcToRelative(7f, 7f, 0f, true, false, 0f, 14f)
                arcToRelative(7f, 7f, 0f, true, false, 0f, -14f)
                close()
                moveTo(12f, 2f); lineTo(12f, 5f)
                moveTo(12f, 19f); lineTo(12f, 22f)
                moveTo(2f, 12f); lineTo(5f, 12f)
                moveTo(19f, 12f); lineTo(22f, 12f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 9.5f)
                arcToRelative(2.5f, 2.5f, 0f, true, false, 0f, 5f)
                arcToRelative(2.5f, 2.5f, 0f, true, false, 0f, -5f)
                close()
            }
        }.build()
    }

    val Menu: ImageVector by lazy {
        ImageVector.Builder("Menu", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 7f); lineTo(20f, 7f)
                moveTo(4f, 12f); lineTo(20f, 12f)
                moveTo(4f, 17f); lineTo(20f, 17f)
            }
        }.build()
    }

    val Refresh: ImageVector by lazy {
        ImageVector.Builder("Refresh", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20f, 12f)
                arcToRelative(8f, 8f, 0f, true, true, -2.34f, -5.66f)
                lineTo(20f, 8.5f)
                moveTo(20f, 4f)
                lineTo(20f, 8.5f)
                lineTo(15.5f, 8.5f)
            }
        }.build()
    }

    val RoutePlan: ImageVector by lazy {
        ImageVector.Builder("RoutePlan", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 4f)
                arcToRelative(2.2f, 2.2f, 0f, true, false, 0f, 4.4f)
                arcToRelative(2.2f, 2.2f, 0f, true, false, 0f, -4.4f)
                close()
                moveTo(18f, 15.6f)
                arcToRelative(2.2f, 2.2f, 0f, true, false, 0f, 4.4f)
                arcToRelative(2.2f, 2.2f, 0f, true, false, 0f, -4.4f)
                close()
                moveTo(8.2f, 6.2f)
                lineTo(14.5f, 6.2f)
                curveTo(17.5f, 6.2f, 17.5f, 11.8f, 12f, 11.8f)
                curveTo(6.5f, 11.8f, 6.5f, 17.8f, 9.5f, 17.8f)
                lineTo(15.8f, 17.8f)
            }
        }.build()
    }
}
