package com.onetouch.translator.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

data class PreparedImage(
    val previewBitmap: Bitmap,
    val jpegBytes: ByteArray,
    val tempFilePath: String,
    val width: Int,
    val height: Int
)

/**
 * Handles memory-safe EXIF-upright bitmap decoding, region cropping, aspect-preserving resizing
 * (1024px for on-device VLM, 1536px for online Gemini 2.5 Flash), and JPEG compression.
 */
object VisionImageProcessor {

    private const val VLM_INPUT_DIR = "vlm_inputs"
    private const val MAX_DECODE_LONG_EDGE = 3072
    private const val ON_DEVICE_JPEG_QUALITY = 85

    suspend fun loadUprightBitmap(
        context: Context,
        uri: Uri,
        decodeMaxLongEdge: Int = MAX_DECODE_LONG_EDGE,
        extraRotationDegrees: Int = 0
    ): Bitmap = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: error("이미지를 열 수 없습니다.")

        val sampleSize = ImageCropMath.calculateInSampleSize(
            rawWidth = boundsOpts.outWidth,
            rawHeight = boundsOpts.outHeight,
            targetMaxLongEdge = decodeMaxLongEdge
        )

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: error("이미지 디코딩에 실패했습니다.")

        val exifOrientation = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix().apply {
            applyExifTransform(this, exifOrientation)
            val normalizedExtra = ((extraRotationDegrees % 360) + 360) % 360
            if (normalizedExtra != 0) {
                postRotate(normalizedExtra.toFloat())
            }
        }

        if (matrix.isIdentity) {
            decoded
        } else {
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated !== decoded) {
                decoded.recycle()
            }
            rotated
        }
    }

    fun rotateBitmap90(source: Bitmap): Bitmap {
        val matrix = Matrix().apply { postRotate(90f) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    /**
     * Crops the user-selected region from an upright bitmap, resizes the longest edge to <= 1024px,
     * writes a temp JPEG file for LiteRT-LM `Content.ImageFile`, and returns preview + bytes.
     */
    suspend fun cropAndPrepareForOnDeviceVlm(
        context: Context,
        source: Bitmap,
        cropRect: NormalizedRect,
        maxLongEdge: Int = ImageCropMath.ON_DEVICE_MAX_LONG_EDGE,
        jpegQuality: Int = ON_DEVICE_JPEG_QUALITY
    ): PreparedImage = withContext(Dispatchers.Default) {
        val bounds = ImageCropMath.mapNormalizedToPixels(cropRect, source.width, source.height)
        val cropped = Bitmap.createBitmap(
            source,
            bounds.left,
            bounds.top,
            bounds.width,
            bounds.height
        )

        val (targetW, targetH) = ImageCropMath.calculateScaledDimensions(
            width = cropped.width,
            height = cropped.height,
            maxLongEdge = maxLongEdge
        )

        val resized = if (targetW != cropped.width || targetH != cropped.height) {
            Bitmap.createScaledBitmap(cropped, targetW, targetH, true).also {
                if (it !== cropped && cropped !== source) {
                    cropped.recycle()
                }
            }
        } else {
            cropped
        }

        val safeCopy = if (resized === source) {
            resized.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            resized
        }

        val jpegBytes = compressToJpegBytes(safeCopy, jpegQuality)
        val tempFile = writeTempJpeg(context, jpegBytes, prefix = "vlm_crop_")

        PreparedImage(
            previewBitmap = safeCopy,
            jpegBytes = jpegBytes,
            tempFilePath = tempFile.absolutePath,
            width = safeCopy.width,
            height = safeCopy.height
        )
    }

    /**
     * Prepares a full menu page for online Gemini 2.5 Flash parsing:
     * upright EXIF orientation, longest edge capped at 1536px, compressed as JPEG 80%.
     */
    suspend fun prepareMenuPageForOnlineGemini(
        context: Context,
        uri: Uri,
        maxLongEdge: Int = ImageCropMath.ONLINE_MENU_MAX_LONG_EDGE,
        jpegQuality: Int = ImageCropMath.ONLINE_MENU_JPEG_QUALITY
    ): PreparedImage = withContext(Dispatchers.Default) {
        val upright = loadUprightBitmap(context, uri, decodeMaxLongEdge = MAX_DECODE_LONG_EDGE)
        val (targetW, targetH) = ImageCropMath.calculateScaledDimensions(
            width = upright.width,
            height = upright.height,
            maxLongEdge = maxLongEdge
        )

        val resized = if (targetW != upright.width || targetH != upright.height) {
            Bitmap.createScaledBitmap(upright, targetW, targetH, true).also {
                if (it !== upright) upright.recycle()
            }
        } else {
            upright
        }

        val jpegBytes = compressToJpegBytes(resized, jpegQuality)
        val tempFile = writeTempJpeg(context, jpegBytes, prefix = "menu_page_")

        PreparedImage(
            previewBitmap = resized,
            jpegBytes = jpegBytes,
            tempFilePath = tempFile.absolutePath,
            width = resized.width,
            height = resized.height
        )
    }

    fun cleanupTempInputs(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, VLM_INPUT_DIR)
            if (dir.exists()) {
                dir.listFiles()?.forEach { it.delete() }
            }
        }
    }

    private fun compressToJpegBytes(bitmap: Bitmap, quality: Int): ByteArray {
        val clampedQuality = quality.coerceIn(50, 100)
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, clampedQuality, out)
            out.toByteArray()
        }
    }

    private fun writeTempJpeg(context: Context, bytes: ByteArray, prefix: String): File {
        val dir = File(context.cacheDir, VLM_INPUT_DIR).apply { mkdirs() }
        // Keep cache tidy by pruning older temporary input files beyond the latest few.
        dir.listFiles()
            ?.sortedByDescending { it.lastModified() }
            ?.drop(8)
            ?.forEach { it.delete() }

        val file = File(dir, "$prefix${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { out ->
            out.write(bytes)
            out.flush()
        }
        return file
    }

    private fun applyExifTransform(matrix: Matrix, orientation: Int) {
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
        }
    }
}
