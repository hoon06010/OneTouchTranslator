package com.onetouch.translator.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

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

    /**
     * Note: `BitmapFactory.decode*` ALWAYS returns `null` when `inJustDecodeBounds = true`;
     * validity is determined strictly by `outWidth > 0 && outHeight > 0`.
     */
    internal fun hasValidBounds(outWidth: Int, outHeight: Int): Boolean {
        return outWidth > 0 && outHeight > 0
    }

    suspend fun loadUprightBitmap(
        context: Context,
        uri: Uri,
        decodeMaxLongEdge: Int = MAX_DECODE_LONG_EDGE,
        extraRotationDegrees: Int = 0
    ): Bitmap = withContext(Dispatchers.IO) {
        val (sourceFile, isTempCopy) = resolveSeekableImageFile(context, uri)
        try {
            decodeUprightBitmapFromFile(
                sourceFile = sourceFile,
                decodeMaxLongEdge = decodeMaxLongEdge,
                extraRotationDegrees = extraRotationDegrees
            )
        } finally {
            if (isTempCopy) {
                runCatching { sourceFile.delete() }
            }
        }
    }

    internal fun decodeUprightBitmapFromFile(
        sourceFile: File,
        decodeMaxLongEdge: Int = MAX_DECODE_LONG_EDGE,
        extraRotationDegrees: Int = 0
    ): Bitmap {
        require(sourceFile.exists() && sourceFile.isFile && sourceFile.length() > 0L) {
            "이미지를 열 수 없습니다."
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // IMPORTANT: decodeFile intentionally returns null when inJustDecodeBounds = true!
        BitmapFactory.decodeFile(sourceFile.absolutePath, boundsOpts)

        val normalizedExtra = ((extraRotationDegrees % 360) + 360) % 360

        if (hasValidBounds(boundsOpts.outWidth, boundsOpts.outHeight)) {
            val sampleSize = ImageCropMath.calculateInSampleSize(
                rawWidth = boundsOpts.outWidth,
                rawHeight = boundsOpts.outHeight,
                targetMaxLongEdge = decodeMaxLongEdge
            )
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = false
            }

            val decoded = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts)
            if (decoded != null) {
                val exifOrientation = runCatching {
                    ExifInterface(sourceFile).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

                val matrix = Matrix().apply {
                    applyExifTransform(this, exifOrientation)
                    if (normalizedExtra != 0) {
                        postRotate(normalizedExtra.toFloat())
                    }
                }

                return if (matrix.isIdentity) {
                    ensureSoftwareBitmap(decoded)
                } else {
                    val rotated = Bitmap.createBitmap(
                        decoded,
                        0,
                        0,
                        decoded.width,
                        decoded.height,
                        matrix,
                        true
                    )
                    if (rotated !== decoded) {
                        decoded.recycle()
                    }
                    ensureSoftwareBitmap(rotated)
                }
            }
        }

        // Fallback for modern HEIC/HEIF/AVIF containers on API 28+ (ImageDecoder already applies EXIF orientation).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val fallbackDecoded = runCatching {
                val imgSource = ImageDecoder.createSource(sourceFile)
                ImageDecoder.decodeBitmap(imgSource) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val (targetW, targetH) = ImageCropMath.calculateScaledDimensions(
                        width = info.size.width,
                        height = info.size.height,
                        maxLongEdge = decodeMaxLongEdge
                    )
                    if (targetW != info.size.width || targetH != info.size.height) {
                        decoder.setTargetSize(targetW, targetH)
                    }
                }
            }.getOrNull()

            if (fallbackDecoded != null) {
                return if (normalizedExtra == 0) {
                    ensureSoftwareBitmap(fallbackDecoded)
                } else {
                    val matrix = Matrix().apply { postRotate(normalizedExtra.toFloat()) }
                    val rotated = Bitmap.createBitmap(
                        fallbackDecoded,
                        0,
                        0,
                        fallbackDecoded.width,
                        fallbackDecoded.height,
                        matrix,
                        true
                    )
                    if (rotated !== fallbackDecoded) {
                        fallbackDecoded.recycle()
                    }
                    ensureSoftwareBitmap(rotated)
                }
            }
        }

        error("이미지 디코딩에 실패했습니다. 다른 사진으로 다시 시도해 주세요.")
    }

    private fun ensureSoftwareBitmap(bitmap: Bitmap): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
            val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
            if (copy != null && copy !== bitmap) {
                bitmap.recycle()
                return copy
            }
        }
        return bitmap
    }

    private fun resolveSeekableImageFile(context: Context, uri: Uri): Pair<File, Boolean> {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val directPath = uri.path
            if (!directPath.isNullOrBlank()) {
                val directFile = File(directPath)
                if (directFile.exists() && directFile.isFile && directFile.length() > 0L) {
                    return directFile to false
                }
            }
        }

        val stream = openInputStreamCompat(context, uri)
            ?: error("이미지를 열 수 없습니다. 사진 파일 접근 권한을 확인하거나 다시 촬영해 주세요.")

        val dir = File(context.cacheDir, VLM_INPUT_DIR).apply { mkdirs() }
        val tempFile = File(dir, "src_${System.currentTimeMillis()}_${System.nanoTime()}.img")

        var totalCopied = 0L
        try {
            stream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        totalCopied += read
                    }
                    output.flush()
                }
            }
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            throw IllegalStateException("이미지를 읽어오지 못했습니다 (${e.message ?: "입출력 오류"}).", e)
        }

        if (totalCopied <= 0L || !tempFile.exists()) {
            runCatching { tempFile.delete() }
            error("선택한 이미지 파일이 비어 있습니다.")
        }

        return tempFile to true
    }

    private fun openInputStreamCompat(context: Context, uri: Uri): InputStream? {
        val resolver = context.contentResolver
        runCatching { resolver.openInputStream(uri) }.getOrNull()?.let { return it }
        runCatching { resolver.openAssetFileDescriptor(uri, "r")?.createInputStream() }.getOrNull()?.let { return it }
        if (uri.scheme.isNullOrBlank()) {
            val rawPath = uri.path
            if (!rawPath.isNullOrBlank()) {
                val file = File(rawPath)
                if (file.exists() && file.isFile) {
                    return runCatching { file.inputStream() }.getOrNull()
                }
            }
        }
        return null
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
        // Decode straight to ~maxLongEdge via inSampleSize (4x fewer pixels than a 3072px decode).
        val upright = loadUprightBitmap(context, uri, decodeMaxLongEdge = maxLongEdge)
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

        // Online upload only needs the in-memory JPEG bytes; skip the temp-file write.
        PreparedImage(
            previewBitmap = resized,
            jpegBytes = jpegBytes,
            tempFilePath = "",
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
