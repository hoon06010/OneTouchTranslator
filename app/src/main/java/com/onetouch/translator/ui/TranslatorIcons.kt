package com.onetouch.translator.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

internal val MicVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "MicVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(12f, 14f)
            curveTo(13.66f, 14f, 15f, 12.66f, 15f, 11f)
            verticalLineTo(5f)
            curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
            curveTo(10.34f, 2f, 9f, 3.34f, 9f, 5f)
            verticalLineTo(11f)
            curveTo(9f, 12.66f, 10.34f, 14f, 12f, 14f)
            close()
        }
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(5f, 11f)
            curveTo(5f, 14.87f, 8.13f, 18f, 12f, 18f)
            curveTo(15.87f, 18f, 19f, 14.87f, 19f, 11f)
            moveTo(12f, 18f)
            verticalLineTo(22f)
            moveTo(8.5f, 22f)
            horizontalLineTo(15.5f)
        }
    }.build()
}

internal val VolumeUpVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "VolumeUpVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(3f, 9f)
            verticalLineTo(15f)
            horizontalLineTo(7f)
            lineTo(12f, 20f)
            verticalLineTo(4f)
            lineTo(7f, 9f)
            horizontalLineTo(3f)
            close()
        }
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(15.5f, 8.5f)
            curveTo(16.8f, 9.8f, 16.8f, 14.2f, 15.5f, 15.5f)
            moveTo(18.5f, 5.5f)
            curveTo(21.5f, 8.5f, 21.5f, 15.5f, 18.5f, 18.5f)
        }
    }.build()
}

internal val RefreshVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "RefreshVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(20f, 11f)
            curveTo(19.5f, 6.8f, 16f, 3.8f, 11.9f, 4f)
            curveTo(8.3f, 4.1f, 5.2f, 6.6f, 4.3f, 10f)
            moveTo(20f, 4.5f)
            verticalLineTo(11f)
            horizontalLineTo(13.5f)
            moveTo(4f, 13f)
            curveTo(4.5f, 17.2f, 8f, 20.2f, 12.1f, 20f)
            curveTo(15.7f, 19.9f, 18.8f, 17.4f, 19.7f, 14f)
            moveTo(4f, 19.5f)
            verticalLineTo(13f)
            horizontalLineTo(10.5f)
        }
    }.build()
}

internal val SwapHorizVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "SwapHorizVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4f, 8f)
            horizontalLineTo(20f)
            moveTo(16f, 4f)
            lineTo(20f, 8f)
            lineTo(16f, 12f)
            moveTo(20f, 16f)
            horizontalLineTo(4f)
            moveTo(8f, 12f)
            lineTo(4f, 16f)
            lineTo(8f, 20f)
        }
    }.build()
}

internal val KeyboardVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "KeyboardVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(3f, 6f)
            horizontalLineTo(21f)
            verticalLineTo(18f)
            horizontalLineTo(3f)
            close()
        }
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(7f, 10f)
            horizontalLineTo(7.5f)
            moveTo(11.75f, 10f)
            horizontalLineTo(12.25f)
            moveTo(16.5f, 10f)
            horizontalLineTo(17f)
            moveTo(7f, 14f)
            horizontalLineTo(17f)
        }
    }.build()
}

internal val BookVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "BookVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4f, 5f)
            curveTo(4f, 4f, 5f, 3f, 6f, 3f)
            horizontalLineTo(19f)
            verticalLineTo(21f)
            horizontalLineTo(6f)
            curveTo(5f, 21f, 4f, 20f, 4f, 19f)
            close()
            moveTo(4f, 17f)
            horizontalLineTo(19f)
            moveTo(9f, 8f)
            horizontalLineTo(15f)
            moveTo(9f, 12f)
            horizontalLineTo(13f)
        }
    }.build()
}

internal val HistoryVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "HistoryVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(3f, 12f)
            curveTo(3f, 7.03f, 7.03f, 3f, 12f, 3f)
            curveTo(16.97f, 3f, 21f, 7.03f, 21f, 12f)
            curveTo(21f, 16.97f, 16.97f, 21f, 12f, 21f)
            curveTo(8.5f, 21f, 5.45f, 19f, 4f, 16f)
            moveTo(3f, 7f)
            verticalLineTo(12f)
            horizontalLineTo(8f)
            moveTo(12f, 7f)
            verticalLineTo(12f)
            lineTo(15.5f, 14f)
        }
    }.build()
}

internal val SettingsVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "SettingsVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 15f)
            curveTo(13.66f, 15f, 15f, 13.66f, 15f, 12f)
            curveTo(15f, 10.34f, 13.66f, 9f, 12f, 9f)
            curveTo(10.34f, 9f, 9f, 10.34f, 9f, 12f)
            curveTo(9f, 13.66f, 10.34f, 15f, 12f, 15f)
            close()
            moveTo(12f, 3f)
            verticalLineTo(5f)
            moveTo(12f, 19f)
            verticalLineTo(21f)
            moveTo(3f, 12f)
            horizontalLineTo(5f)
            moveTo(19f, 12f)
            horizontalLineTo(21f)
            moveTo(5.6f, 5.6f)
            lineTo(7f, 7f)
            moveTo(17f, 17f)
            lineTo(18.4f, 18.4f)
            moveTo(18.4f, 5.6f)
            lineTo(17f, 7f)
            moveTo(7f, 17f)
            lineTo(5.6f, 18.4f)
        }
    }.build()
}

internal val CopyVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "CopyVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(9f, 9f)
            horizontalLineTo(20f)
            verticalLineTo(20f)
            horizontalLineTo(9f)
            close()
            moveTo(5f, 15f)
            horizontalLineTo(4f)
            verticalLineTo(4f)
            horizontalLineTo(15f)
            verticalLineTo(5f)
        }
    }.build()
}

internal val FlipVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "FlipVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(7f, 4f)
            verticalLineTo(18f)
            moveTo(3.5f, 7.5f)
            lineTo(7f, 4f)
            lineTo(10.5f, 7.5f)
            moveTo(17f, 20f)
            verticalLineTo(6f)
            moveTo(13.5f, 16.5f)
            lineTo(17f, 20f)
            lineTo(20.5f, 16.5f)
        }
    }.build()
}

internal val DeleteVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "DeleteVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4f, 7f)
            horizontalLineTo(20f)
            moveTo(9f, 7f)
            verticalLineTo(4f)
            horizontalLineTo(15f)
            verticalLineTo(7f)
            moveTo(6f, 7f)
            lineTo(7f, 20f)
            horizontalLineTo(17f)
            lineTo(18f, 7f)
        }
    }.build()
}

internal val DownloadVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "DownloadVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 3f)
            verticalLineTo(15f)
            moveTo(7.5f, 10.5f)
            lineTo(12f, 15f)
            lineTo(16.5f, 10.5f)
            moveTo(4f, 19f)
            horizontalLineTo(20f)
        }
    }.build()
}

internal val CloseVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "CloseVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.2f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(6f, 6f)
            lineTo(18f, 18f)
            moveTo(18f, 6f)
            lineTo(6f, 18f)
        }
    }.build()
}

internal val CheckVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "CheckVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.4f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(5f, 12.5f)
            lineTo(10f, 17.5f)
            lineTo(19f, 6.5f)
        }
    }.build()
}

internal val CameraVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "CameraVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4f, 8f)
            horizontalLineTo(7f)
            lineTo(9f, 5f)
            horizontalLineTo(15f)
            lineTo(17f, 8f)
            horizontalLineTo(20f)
            verticalLineTo(19f)
            horizontalLineTo(4f)
            close()
            moveTo(12f, 10.5f)
            curveTo(13.93f, 10.5f, 15.5f, 12.07f, 15.5f, 14f)
            curveTo(15.5f, 15.93f, 13.93f, 17.5f, 12f, 17.5f)
            curveTo(10.07f, 17.5f, 8.5f, 15.93f, 8.5f, 14f)
            curveTo(8.5f, 12.07f, 10.07f, 10.5f, 12f, 10.5f)
            close()
        }
    }.build()
}

internal val ImageGalleryVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "ImageGalleryVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4f, 5f)
            horizontalLineTo(20f)
            verticalLineTo(19f)
            horizontalLineTo(4f)
            close()
            moveTo(4f, 16f)
            lineTo(9f, 11f)
            lineTo(13f, 15f)
            lineTo(16f, 12f)
            lineTo(20f, 16f)
        }
        path(fill = SolidColor(Color.White)) {
            moveTo(8.5f, 8.2f)
            curveTo(9.33f, 8.2f, 10f, 8.87f, 10f, 9.7f)
            curveTo(10f, 10.53f, 9.33f, 11.2f, 8.5f, 11.2f)
            curveTo(7.67f, 11.2f, 7f, 10.53f, 7f, 9.7f)
            curveTo(7f, 8.87f, 7.67f, 8.2f, 8.5f, 8.2f)
            close()
        }
    }.build()
}

internal val CropVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "CropVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(7f, 3f)
            verticalLineTo(17f)
            horizontalLineTo(21f)
            moveTo(3f, 7f)
            horizontalLineTo(17f)
            verticalLineTo(21f)
        }
    }.build()
}

internal val ReceiptVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "ReceiptVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(6f, 3f)
            horizontalLineTo(18f)
            verticalLineTo(21f)
            lineTo(15f, 19f)
            lineTo(12f, 21f)
            lineTo(9f, 19f)
            lineTo(6f, 21f)
            close()
            moveTo(9f, 8f)
            horizontalLineTo(15f)
            moveTo(9f, 12f)
            horizontalLineTo(15f)
            moveTo(9f, 16f)
            horizontalLineTo(12.5f)
        }
    }.build()
}

internal val ProductBoxVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "ProductBoxVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 3f)
            lineTo(20f, 7.5f)
            verticalLineTo(16.5f)
            lineTo(12f, 21f)
            lineTo(4f, 16.5f)
            verticalLineTo(7.5f)
            close()
            moveTo(4f, 7.5f)
            lineTo(12f, 12f)
            lineTo(20f, 7.5f)
            moveTo(12f, 12f)
            verticalLineTo(21f)
        }
    }.build()
}

internal val EditVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "EditVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4f, 20f)
            horizontalLineTo(8f)
            lineTo(19f, 9f)
            lineTo(15f, 5f)
            lineTo(4f, 16f)
            close()
            moveTo(13f, 7f)
            lineTo(17f, 11f)
        }
    }.build()
}

internal val PlusVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "PlusVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.4f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(12f, 5f)
            verticalLineTo(19f)
            moveTo(5f, 12f)
            horizontalLineTo(19f)
        }
    }.build()
}

internal val MinusVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "MinusVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.4f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(5f, 12f)
            horizontalLineTo(19f)
        }
    }.build()
}

internal val WarningVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "WarningVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 4f)
            lineTo(21f, 20f)
            horizontalLineTo(3f)
            close()
            moveTo(12f, 10f)
            verticalLineTo(14f)
            moveTo(12f, 17f)
            verticalLineTo(17.2f)
        }
    }.build()
}

internal val CpuGpuVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "CpuGpuVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(7f, 7f)
            horizontalLineTo(17f)
            verticalLineTo(17f)
            horizontalLineTo(7f)
            close()
            moveTo(10f, 10f)
            horizontalLineTo(14f)
            verticalLineTo(14f)
            horizontalLineTo(10f)
            close()
            moveTo(9f, 3f)
            verticalLineTo(7f)
            moveTo(15f, 3f)
            verticalLineTo(7f)
            moveTo(9f, 17f)
            verticalLineTo(21f)
            moveTo(15f, 17f)
            verticalLineTo(21f)
            moveTo(3f, 9f)
            horizontalLineTo(7f)
            moveTo(3f, 15f)
            horizontalLineTo(7f)
            moveTo(17f, 9f)
            horizontalLineTo(21f)
            moveTo(17f, 15f)
            horizontalLineTo(21f)
        }
    }.build()
}

internal val RotateRightVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "RotateRightVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(18f, 13f)
            curveTo(18f, 16.31f, 15.31f, 19f, 12f, 19f)
            curveTo(8.69f, 19f, 6f, 16.31f, 6f, 13f)
            curveTo(6f, 9.69f, 8.69f, 7f, 12f, 7f)
            horizontalLineTo(17f)
            moveTo(14f, 4f)
            lineTo(17f, 7f)
            lineTo(14f, 10f)
        }
    }.build()
}

internal val FlashVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "FlashVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(13f, 2f)
            lineTo(5f, 13f)
            horizontalLineTo(11f)
            lineTo(10f, 22f)
            lineTo(19f, 10f)
            horizontalLineTo(13f)
            close()
        }
    }.build()
}

internal val SendTranslateVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "SendTranslateVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4f, 5f)
            horizontalLineTo(20f)
            verticalLineTo(15f)
            horizontalLineTo(10f)
            lineTo(5f, 19f)
            verticalLineTo(15f)
            horizontalLineTo(4f)
            close()
            moveTo(9f, 10f)
            horizontalLineTo(16f)
            moveTo(13f, 7.5f)
            lineTo(16f, 10f)
            lineTo(13f, 12.5f)
        }
    }.build()
}

internal val ChevronRightVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "ChevronRightVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.1f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(9.5f, 6f)
            lineTo(15.5f, 12f)
            lineTo(9.5f, 18f)
        }
    }.build()
}

internal val ChevronLeftVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "ChevronLeftVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(15f, 5.5f)
            lineTo(8.5f, 12f)
            lineTo(15f, 18.5f)
        }
    }.build()
}

internal val ChevronDownVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "ChevronDownVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.1f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(6.5f, 9.5f)
            lineTo(12f, 15f)
            lineTo(17.5f, 9.5f)
        }
    }.build()
}

internal val MoreHorizVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "MoreHorizVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(6f, 10.25f)
            curveTo(6.97f, 10.25f, 7.75f, 11.03f, 7.75f, 12f)
            curveTo(7.75f, 12.97f, 6.97f, 13.75f, 6f, 13.75f)
            curveTo(5.03f, 13.75f, 4.25f, 12.97f, 4.25f, 12f)
            curveTo(4.25f, 11.03f, 5.03f, 10.25f, 6f, 10.25f)
            close()
            moveTo(12f, 10.25f)
            curveTo(12.97f, 10.25f, 13.75f, 11.03f, 13.75f, 12f)
            curveTo(13.75f, 12.97f, 12.97f, 13.75f, 12f, 13.75f)
            curveTo(11.03f, 13.75f, 10.25f, 12.97f, 10.25f, 12f)
            curveTo(10.25f, 11.03f, 11.03f, 10.25f, 12f, 10.25f)
            close()
            moveTo(18f, 10.25f)
            curveTo(18.97f, 10.25f, 19.75f, 11.03f, 19.75f, 12f)
            curveTo(19.75f, 12.97f, 18.97f, 13.75f, 18f, 13.75f)
            curveTo(17.03f, 13.75f, 16.25f, 12.97f, 16.25f, 12f)
            curveTo(16.25f, 11.03f, 17.03f, 10.25f, 18f, 10.25f)
            close()
        }
    }.build()
}

internal val TranslateBrandVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "TranslateBrandVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.1f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4f, 6.5f)
            horizontalLineTo(13.5f)
            moveTo(8.75f, 4f)
            verticalLineTo(6.5f)
            moveTo(6f, 6.5f)
            curveTo(6.5f, 10.2f, 8.8f, 13f, 12.5f, 14.5f)
            moveTo(11.5f, 6.5f)
            curveTo(10.8f, 10f, 8.4f, 12.8f, 4.8f, 14.5f)
            moveTo(13.5f, 19.5f)
            lineTo(16.75f, 11f)
            lineTo(20f, 19.5f)
            moveTo(14.6f, 17f)
            horizontalLineTo(18.9f)
        }
    }.build()
}

internal val WalletVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "WalletVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4f, 6.5f)
            curveTo(4f, 5.4f, 4.9f, 4.5f, 6f, 4.5f)
            horizontalLineTo(18f)
            curveTo(19.1f, 4.5f, 20f, 5.4f, 20f, 6.5f)
            verticalLineTo(17.5f)
            curveTo(20f, 18.6f, 19.1f, 19.5f, 18f, 19.5f)
            horizontalLineTo(6f)
            curveTo(4.9f, 19.5f, 4f, 18.6f, 4f, 17.5f)
            close()
            moveTo(15f, 10.5f)
            horizontalLineTo(20f)
            verticalLineTo(14.5f)
            horizontalLineTo(15f)
            curveTo(13.9f, 14.5f, 13f, 13.6f, 13f, 12.5f)
            curveTo(13f, 11.4f, 13.9f, 10.5f, 15f, 10.5f)
            close()
        }
        path(fill = SolidColor(Color.White)) {
            moveTo(15.6f, 12.5f)
            curveTo(15.6f, 12.9f, 15.3f, 13.2f, 14.9f, 13.2f)
            curveTo(14.5f, 13.2f, 14.2f, 12.9f, 14.2f, 12.5f)
            curveTo(14.2f, 12.1f, 14.5f, 11.8f, 14.9f, 11.8f)
            curveTo(15.3f, 11.8f, 15.6f, 12.1f, 15.6f, 12.5f)
            close()
        }
    }.build()
}
