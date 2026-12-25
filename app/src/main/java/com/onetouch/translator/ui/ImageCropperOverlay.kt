package com.onetouch.translator.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onetouch.translator.ui.theme.TdsBadge
import com.onetouch.translator.ui.theme.TdsBadgeTone
import com.onetouch.translator.ui.theme.TdsButton
import com.onetouch.translator.ui.theme.TdsButtonSize
import com.onetouch.translator.ui.theme.TdsButtonVariant
import com.onetouch.translator.ui.theme.TdsColors
import com.onetouch.translator.vision.ImageCropMath
import com.onetouch.translator.vision.NormalizedRect
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private enum class CropDragHandle {
    NONE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    LEFT_EDGE,
    RIGHT_EDGE,
    TOP_EDGE,
    BOTTOM_EDGE,
    MOVE_INSIDE
}

/**
 * Full-screen custom Compose cropper designed to isolate Vietnamese text/labels cleanly
 * before resizing (<=1024px) so Vietnamese diacritics stay crisp for Gemma 4 E4B.
 */
@Composable
internal fun ImageCropperOverlay(
    bitmap: Bitmap,
    title: String,
    subtitle: String,
    confirmLabel: String,
    initialCrop: NormalizedRect = NormalizedRect.DEFAULT_PRODUCT,
    accentColor: Color = TdsColors.blue500,
    onRotate90: () -> Unit,
    onConfirmCrop: (NormalizedRect) -> Unit,
    onCancel: () -> Unit
) {
    var cropRect by remember(bitmap) { mutableStateOf(initialCrop.clamp()) }
    var activeHandle by remember { mutableStateOf(CropDragHandle.NONE) }
    var lastCanvasSize by remember { mutableStateOf(Size.Zero) }

    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val density = LocalDensity.current
    val cornerHitRadiusPx = with(density) { 30.dp.toPx() }
    val edgeHitThresholdPx = with(density) { 20.dp.toPx() }

    val pixelPreview = remember(cropRect, bitmap.width, bitmap.height) {
        val bounds = ImageCropMath.mapNormalizedToPixels(cropRect, bitmap.width, bitmap.height)
        val (scaledW, scaledH) = ImageCropMath.calculateScaledDimensions(
            width = bounds.width,
            height = bounds.height,
            maxLongEdge = ImageCropMath.ON_DEVICE_MAX_LONG_EDGE
        )
        "${bounds.width}×${bounds.height} → ${scaledW}×${scaledH}px"
    }

    fun computeFitRect(canvasW: Float, canvasH: Float, imgW: Int, imgH: Int): Triple<Float, Float, Size> {
        if (canvasW <= 0f || canvasH <= 0f || imgW <= 0 || imgH <= 0) {
            return Triple(0f, 0f, Size.Zero)
        }
        val scale = min(canvasW / imgW.toFloat(), canvasH / imgH.toFloat())
        val drawW = imgW * scale
        val drawH = imgH * scale
        val offsetX = (canvasW - drawW) / 2f
        val offsetY = (canvasH - drawH) / 2f
        return Triple(offsetX, offsetY, Size(drawW, drawH))
    }

    fun detectHandle(
        pos: Offset,
        imgLeft: Float,
        imgTop: Float,
        imgSize: Size,
        rect: NormalizedRect
    ): CropDragHandle {
        val l = imgLeft + rect.left * imgSize.width
        val t = imgTop + rect.top * imgSize.height
        val r = imgLeft + rect.right * imgSize.width
        val b = imgTop + rect.bottom * imgSize.height

        return when {
            hypot(pos.x - l, pos.y - t) <= cornerHitRadiusPx -> CropDragHandle.TOP_LEFT
            hypot(pos.x - r, pos.y - t) <= cornerHitRadiusPx -> CropDragHandle.TOP_RIGHT
            hypot(pos.x - l, pos.y - b) <= cornerHitRadiusPx -> CropDragHandle.BOTTOM_LEFT
            hypot(pos.x - r, pos.y - b) <= cornerHitRadiusPx -> CropDragHandle.BOTTOM_RIGHT
            abs(pos.x - l) <= edgeHitThresholdPx && pos.y in t..b -> CropDragHandle.LEFT_EDGE
            abs(pos.x - r) <= edgeHitThresholdPx && pos.y in t..b -> CropDragHandle.RIGHT_EDGE
            abs(pos.y - t) <= edgeHitThresholdPx && pos.x in l..r -> CropDragHandle.TOP_EDGE
            abs(pos.y - b) <= edgeHitThresholdPx && pos.x in l..r -> CropDragHandle.BOTTOM_EDGE
            pos.x in l..r && pos.y in t..b -> CropDragHandle.MOVE_INSIDE
            else -> CropDragHandle.NONE
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TdsColors.darkViewport)
            .safeDrawingPadding()
    ) {
        // TDS white header bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(TdsColors.white)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = CropVector,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = title,
                        color = TdsColors.grey900,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                TdsBadge(
                    text = pixelPreview,
                    tone = if (accentColor == TdsColors.orange600) TdsBadgeTone.WARNING else TdsBadgeTone.PRIMARY
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                color = TdsColors.grey700,
                fontSize = 12.sp
            )
        }

        // High-contrast dark photo crop viewport
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(bitmap) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                val (imgLeft, imgTop, imgSize) = computeFitRect(
                                    lastCanvasSize.width,
                                    lastCanvasSize.height,
                                    bitmap.width,
                                    bitmap.height
                                )
                                activeHandle = detectHandle(
                                    startOffset,
                                    imgLeft,
                                    imgTop,
                                    imgSize,
                                    cropRect
                                )
                            },
                            onDragEnd = { activeHandle = CropDragHandle.NONE },
                            onDragCancel = { activeHandle = CropDragHandle.NONE },
                            onDrag = { change, dragAmount ->
                                if (activeHandle == CropDragHandle.NONE) return@detectDragGestures
                                change.consume()
                                val (_, _, imgSize) = computeFitRect(
                                    lastCanvasSize.width,
                                    lastCanvasSize.height,
                                    bitmap.width,
                                    bitmap.height
                                )
                                if (imgSize.width <= 1f || imgSize.height <= 1f) return@detectDragGestures

                                val dx = dragAmount.x / imgSize.width
                                val dy = dragAmount.y / imgSize.height
                                val minFrac = NormalizedRect.MIN_CROP_FRACTION

                                cropRect = when (activeHandle) {
                                    CropDragHandle.TOP_LEFT -> NormalizedRect(
                                        left = (cropRect.left + dx).coerceIn(0f, cropRect.right - minFrac),
                                        top = (cropRect.top + dy).coerceIn(0f, cropRect.bottom - minFrac),
                                        right = cropRect.right,
                                        bottom = cropRect.bottom
                                    )
                                    CropDragHandle.TOP_RIGHT -> NormalizedRect(
                                        left = cropRect.left,
                                        top = (cropRect.top + dy).coerceIn(0f, cropRect.bottom - minFrac),
                                        right = (cropRect.right + dx).coerceIn(cropRect.left + minFrac, 1f),
                                        bottom = cropRect.bottom
                                    )
                                    CropDragHandle.BOTTOM_LEFT -> NormalizedRect(
                                        left = (cropRect.left + dx).coerceIn(0f, cropRect.right - minFrac),
                                        top = cropRect.top,
                                        right = cropRect.right,
                                        bottom = (cropRect.bottom + dy).coerceIn(cropRect.top + minFrac, 1f)
                                    )
                                    CropDragHandle.BOTTOM_RIGHT -> NormalizedRect(
                                        left = cropRect.left,
                                        top = cropRect.top,
                                        right = (cropRect.right + dx).coerceIn(cropRect.left + minFrac, 1f),
                                        bottom = (cropRect.bottom + dy).coerceIn(cropRect.top + minFrac, 1f)
                                    )
                                    CropDragHandle.LEFT_EDGE -> cropRect.copy(
                                        left = (cropRect.left + dx).coerceIn(0f, cropRect.right - minFrac)
                                    )
                                    CropDragHandle.RIGHT_EDGE -> cropRect.copy(
                                        right = (cropRect.right + dx).coerceIn(cropRect.left + minFrac, 1f)
                                    )
                                    CropDragHandle.TOP_EDGE -> cropRect.copy(
                                        top = (cropRect.top + dy).coerceIn(0f, cropRect.bottom - minFrac)
                                    )
                                    CropDragHandle.BOTTOM_EDGE -> cropRect.copy(
                                        bottom = (cropRect.bottom + dy).coerceIn(cropRect.top + minFrac, 1f)
                                    )
                                    CropDragHandle.MOVE_INSIDE -> {
                                        val w = cropRect.width
                                        val h = cropRect.height
                                        val nextLeft = (cropRect.left + dx).coerceIn(0f, 1f - w)
                                        val nextTop = (cropRect.top + dy).coerceIn(0f, 1f - h)
                                        NormalizedRect(nextLeft, nextTop, nextLeft + w, nextTop + h)
                                    }
                                    CropDragHandle.NONE -> cropRect
                                }
                            }
                        )
                    }
            ) {
                lastCanvasSize = size
                val (imgLeft, imgTop, imgSize) = computeFitRect(
                    size.width,
                    size.height,
                    bitmap.width,
                    bitmap.height
                )
                if (imgSize.width <= 0f || imgSize.height <= 0f) return@Canvas

                drawImage(
                    image = imageBitmap,
                    dstOffset = IntOffset(imgLeft.roundToInt(), imgTop.roundToInt()),
                    dstSize = IntSize(imgSize.width.roundToInt(), imgSize.height.roundToInt())
                )

                val l = imgLeft + cropRect.left * imgSize.width
                val t = imgTop + cropRect.top * imgSize.height
                val r = imgLeft + cropRect.right * imgSize.width
                val b = imgTop + cropRect.bottom * imgSize.height
                val imgRight = imgLeft + imgSize.width
                val imgBottom = imgTop + imgSize.height
                val scrimColor = Color.Black.copy(alpha = 0.6f)

                drawRect(scrimColor, Offset(imgLeft, imgTop), Size(imgSize.width, (t - imgTop).coerceAtLeast(0f)))
                drawRect(scrimColor, Offset(imgLeft, b), Size(imgSize.width, (imgBottom - b).coerceAtLeast(0f)))
                drawRect(scrimColor, Offset(imgLeft, t), Size((l - imgLeft).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))
                drawRect(scrimColor, Offset(r, t), Size((imgRight - r).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))

                val thirdW = (r - l) / 3f
                val thirdH = (b - t) / 3f
                val gridColor = Color.White.copy(alpha = 0.32f)
                drawLine(gridColor, Offset(l + thirdW, t), Offset(l + thirdW, b), strokeWidth = 1.dp.toPx())
                drawLine(gridColor, Offset(l + thirdW * 2f, t), Offset(l + thirdW * 2f, b), strokeWidth = 1.dp.toPx())
                drawLine(gridColor, Offset(l, t + thirdH), Offset(r, t + thirdH), strokeWidth = 1.dp.toPx())
                drawLine(gridColor, Offset(l, t + thirdH * 2f), Offset(r, t + thirdH * 2f), strokeWidth = 1.dp.toPx())

                drawRect(
                    color = accentColor,
                    topLeft = Offset(l, t),
                    size = Size((r - l).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)),
                    style = Stroke(width = 2.dp.toPx())
                )

                val arm = 22.dp.toPx()
                val stroke = 4.dp.toPx()
                drawLine(Color.White, Offset(l, t), Offset(l + arm, t), stroke)
                drawLine(Color.White, Offset(l, t), Offset(l, t + arm), stroke)
                drawLine(Color.White, Offset(r, t), Offset(r - arm, t), stroke)
                drawLine(Color.White, Offset(r, t), Offset(r, t + arm), stroke)
                drawLine(Color.White, Offset(l, b), Offset(l + arm, b), stroke)
                drawLine(Color.White, Offset(l, b), Offset(l, b - arm), stroke)
                drawLine(Color.White, Offset(r, b), Offset(r - arm, b), stroke)
                drawLine(Color.White, Offset(r, b), Offset(r, b - arm), stroke)
            }
        }

        // TDS white bottom control sheet
        Column(modifier = Modifier.fillMaxWidth().background(TdsColors.white)) {
            HorizontalDivider(color = TdsColors.grey200)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TdsButton(
                        text = "90° 회전",
                        onClick = onRotate90,
                        size = TdsButtonSize.MEDIUM,
                        variant = TdsButtonVariant.OUTLINE_NEUTRAL,
                        leadingIcon = RotateRightVector,
                        modifier = Modifier.weight(1f)
                    )
                    TdsButton(
                        text = "전체 영역",
                        onClick = { cropRect = NormalizedRect.FULL },
                        size = TdsButtonSize.MEDIUM,
                        variant = TdsButtonVariant.WEAK_NEUTRAL,
                        modifier = Modifier.weight(1f)
                    )
                    TdsButton(
                        text = "취소",
                        onClick = onCancel,
                        size = TdsButtonSize.MEDIUM,
                        variant = TdsButtonVariant.WEAK_DANGER,
                        modifier = Modifier.weight(0.9f)
                    )
                }

                TdsButton(
                    text = confirmLabel,
                    onClick = { onConfirmCrop(cropRect.clamp()) },
                    size = TdsButtonSize.XLARGE,
                    variant = TdsButtonVariant.FILL_PRIMARY,
                    leadingIcon = CheckVector,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
