package com.onetouch.translator.vision

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * One recognized OCR line with its bounding box in source-bitmap pixel coordinates.
 */
data class OcrLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val height: Int get() = (bottom - top).coerceAtLeast(1)
    val centerY: Float get() = (top + bottom) / 2f
}

data class OcrResult(
    val lines: List<OcrLine>,
    val imageWidth: Int,
    val imageHeight: Int
) {
    /** Lines in natural reading order (top -> bottom, left -> right). */
    val fullText: String
        get() = lines.joinToString("\n") { it.text }

    val letterCount: Int
        get() = lines.sumOf { line -> line.text.count { it.isLetter() } }
}

/**
 * Fast on-device text extraction (ML Kit bundled Latin model, supports Vietnamese diacritics).
 *
 * This is the first stage of the split "OCR -> text LLM" pipeline: reading text takes ~50-300 ms,
 * versus tens of seconds for a 4B VLM to encode an image and generate structured JSON.
 */
object OcrTextRecognizer {
    /** ML Kit needs ~16-24 px glyphs; larger inputs only add latency. */
    private const val OCR_MAX_LONG_EDGE = 2048

    private val recognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    /** Loads native OCR model ahead of the first real request (call from a background warm-up). */
    fun warmUp() {
        runCatching { recognizer }
    }

    suspend fun recognize(bitmap: Bitmap): OcrResult {
        val (input, scaleBack) = withContext(Dispatchers.Default) { downscaleForOcr(bitmap) }
        val text = suspendCancellableCoroutine { cont ->
            recognizer.process(InputImage.fromBitmap(input, 0))
                .addOnSuccessListener { result -> if (cont.isActive) cont.resume(result) }
                .addOnFailureListener { error -> if (cont.isActive) cont.resumeWithException(error) }
        }
        if (input !== bitmap) {
            input.recycle()
        }

        val lines = mutableListOf<OcrLine>()
        for (block in text.textBlocks) {
            for (line in block.lines) {
                val box = line.boundingBox ?: continue
                val content = line.text.trim()
                if (content.isEmpty()) continue
                lines += OcrLine(
                    text = content,
                    left = (box.left * scaleBack).toInt(),
                    top = (box.top * scaleBack).toInt(),
                    right = (box.right * scaleBack).toInt(),
                    bottom = (box.bottom * scaleBack).toInt()
                )
            }
        }
        return OcrResult(
            lines = sortReadingOrder(lines),
            imageWidth = bitmap.width,
            imageHeight = bitmap.height
        )
    }

    internal fun sortReadingOrder(lines: List<OcrLine>): List<OcrLine> {
        if (lines.size < 2) return lines
        val medianHeight = lines.map { it.height }.sorted()[lines.size / 2].toFloat()
        val rowTolerance = medianHeight * 0.5f
        val byY = lines.sortedBy { it.centerY }
        val ordered = ArrayList<OcrLine>(lines.size)
        var row = mutableListOf<OcrLine>()
        var rowAnchorY = byY.first().centerY
        for (line in byY) {
            if (row.isNotEmpty() && line.centerY - rowAnchorY > rowTolerance) {
                ordered += row.sortedBy { it.left }
                row = mutableListOf()
            }
            if (row.isEmpty()) rowAnchorY = line.centerY
            row += line
        }
        ordered += row.sortedBy { it.left }
        return ordered
    }

    private fun downscaleForOcr(source: Bitmap): Pair<Bitmap, Float> {
        val longEdge = maxOf(source.width, source.height)
        if (longEdge <= OCR_MAX_LONG_EDGE) return source to 1f
        val (w, h) = ImageCropMath.calculateScaledDimensions(source.width, source.height, OCR_MAX_LONG_EDGE)
        val scaled = Bitmap.createScaledBitmap(source, w, h, true)
        return scaled to (source.width.toFloat() / w.toFloat())
    }
}
