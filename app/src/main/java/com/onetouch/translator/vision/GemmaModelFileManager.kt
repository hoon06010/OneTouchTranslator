package com.onetouch.translator.vision

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit

data class LocalModelFileInfo(
    val absolutePath: String,
    val sizeBytes: Long
)

/**
 * Manages discovery, resumable download, SAF local import, and deletion of the
 * `gemma-4-E4B-it.litertlm` model file outside the APK.
 */
class GemmaModelFileManager(
    context: Context,
    private val httpClient: OkHttpClient = defaultDownloadClient()
) {
    private val appContext = context.applicationContext

    private val primaryModelFile: File
        get() = File(File(appContext.filesDir, MODELS_DIR_NAME), MODEL_FILE_NAME)

    private val partModelFile: File
        get() = File(File(appContext.filesDir, MODELS_DIR_NAME), "$MODEL_FILE_NAME.part")

    private fun candidateFiles(): List<File> = buildList {
        add(primaryModelFile)
        // Standard adb push destination documented by Google AI Edge
        add(File(appContext.filesDir, MODEL_FILE_NAME))
        appContext.getExternalFilesDir(null)?.let { extDir ->
            add(File(File(extDir, MODELS_DIR_NAME), MODEL_FILE_NAME))
            add(File(extDir, MODEL_FILE_NAME))
        }
    }

    fun findInstalledModel(): LocalModelFileInfo? {
        for (candidate in candidateFiles()) {
            if (candidate.exists() && candidate.isFile && candidate.length() >= MIN_VALID_MODEL_BYTES) {
                return LocalModelFileInfo(
                    absolutePath = candidate.absolutePath,
                    sizeBytes = candidate.length()
                )
            }
        }
        return null
    }

    fun getAvailableStorageBytes(): Long {
        return runCatching { appContext.filesDir.usableSpace }.getOrDefault(0L)
    }

    /**
     * Downloads `gemma-4-E4B-it.litertlm` from the ungated Hugging Face `litert-community` repo
     * with HTTP Range resume support via a `.part` file.
     */
    suspend fun downloadModel(
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): LocalModelFileInfo = withContext(Dispatchers.IO) {
        val targetDir = primaryModelFile.parentFile ?: error("모델 저장 경로를 생성할 수 없습니다.")
        targetDir.mkdirs()

        val part = partModelFile
        var existingBytes = if (part.exists()) part.length() else 0L

        val requestBuilder = Request.Builder()
            .url(GEMMA_4_E4B_DOWNLOAD_URL)
            .header("User-Agent", "OneTouchTranslator-Android")

        if (existingBytes > 0L) {
            requestBuilder.header("Range", "bytes=$existingBytes-")
        }

        val call = httpClient.newCall(requestBuilder.build())
        call.execute().use { response ->
            val code = response.code
            if (code == 416) {
                val remoteTotal = parseContentRangeTotal(response.header("Content-Range"))
                if (remoteTotal >= MIN_VALID_MODEL_BYTES && existingBytes == remoteTotal) {
                    onProgress(existingBytes, remoteTotal)
                    return@use finalizeDownloadedPartFile(part)
                }
                // Range not satisfiable: restart from scratch cleanly.
                part.delete()
                existingBytes = 0L
                error("이전 다운로드 파일이 손상되어 초기화했습니다. 다시 시도해 주세요.")
            }
            if (!response.isSuccessful) {
                error("모델 다운로드에 실패했습니다 (HTTP $code). 네트워크 상태를 확인해 주세요.")
            }

            val body = response.body ?: error("다운로드 응답이 비어 있습니다.")
            val isResumed = code == 206 && existingBytes > 0L
            if (!isResumed && existingBytes > 0L) {
                part.delete()
                existingBytes = 0L
            }

            val contentLength = body.contentLength()
            val totalBytes = when {
                isResumed && contentLength > 0L -> existingBytes + contentLength
                contentLength > 0L -> contentLength
                else -> EXPECTED_APPROX_SIZE_BYTES
            }

            onProgress(existingBytes, totalBytes)

            body.byteStream().use { input ->
                RandomAccessFile(part, "rw").use { raf ->
                    if (isResumed) {
                        raf.seek(existingBytes)
                    } else {
                        raf.setLength(0L)
                    }

                    val buffer = ByteArray(BUFFER_SIZE_BYTES)
                    var downloaded = existingBytes
                    var lastEmitTime = 0L

                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        raf.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastEmitTime >= PROGRESS_THROTTLE_MS || downloaded >= totalBytes) {
                            lastEmitTime = now
                            onProgress(downloaded, totalBytes)
                        }
                    }
                }
            }

            finalizeDownloadedPartFile(part)
        }
    }

    private fun finalizeDownloadedPartFile(part: File): LocalModelFileInfo {
        if (part.length() < MIN_VALID_MODEL_BYTES) {
            error("다운로드된 모델 크기가 비정상적으로 작습니다 (${part.length()} bytes).")
        }

        if (primaryModelFile.exists()) {
            primaryModelFile.delete()
        }
        if (!part.renameTo(primaryModelFile)) {
            part.copyTo(primaryModelFile, overwrite = true)
            part.delete()
        }

        return LocalModelFileInfo(
            absolutePath = primaryModelFile.absolutePath,
            sizeBytes = primaryModelFile.length()
        )
    }

    /**
     * Copies a user-selected `.litertlm` file via Storage Access Framework into internal app storage
     * for completely offline installation without network usage.
     */
    suspend fun importModelFromUri(sourceUri: Uri): LocalModelFileInfo = withContext(Dispatchers.IO) {
        val targetDir = primaryModelFile.parentFile ?: error("모델 저장 경로를 생성할 수 없습니다.")
        targetDir.mkdirs()

        val tempFile = partModelFile
        if (tempFile.exists()) tempFile.delete()

        val input = appContext.contentResolver.openInputStream(sourceUri)
            ?: error("선택한 모델 파일을 열 수 없습니다.")

        input.use { stream ->
            FileOutputStream(tempFile).use { output ->
                val buffer = ByteArray(BUFFER_SIZE_BYTES)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = stream.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                }
                output.flush()
            }
        }

        if (tempFile.length() < MIN_VALID_MODEL_BYTES) {
            tempFile.delete()
            error("유효한 .litertlm 모델 파일이 아닌 것 같습니다. 파일 크기와 형식을 확인해 주세요.")
        }

        if (primaryModelFile.exists()) {
            primaryModelFile.delete()
        }
        if (!tempFile.renameTo(primaryModelFile)) {
            tempFile.copyTo(primaryModelFile, overwrite = true)
            tempFile.delete()
        }

        LocalModelFileInfo(
            absolutePath = primaryModelFile.absolutePath,
            sizeBytes = primaryModelFile.length()
        )
    }

    fun deleteInstalledModels(): Boolean {
        var deletedAny = false
        for (candidate in candidateFiles()) {
            if (candidate.exists()) {
                deletedAny = candidate.delete() || deletedAny
            }
        }
        if (partModelFile.exists()) {
            deletedAny = partModelFile.delete() || deletedAny
        }
        return deletedAny
    }

    companion object {
        const val MODELS_DIR_NAME = "models"
        const val MODEL_FILE_NAME = "gemma-4-E4B-it.litertlm"
        const val GEMMA_4_E4B_DOWNLOAD_URL =
            "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm?download=true"

        // Actual Gemma 4 E4B LiteRT-LM artifact is ~3.49 GB (3,486,040,064 bytes); enforce sanity floor of 100 MB.
        private const val MIN_VALID_MODEL_BYTES = 100L * 1024L * 1024L
        private const val EXPECTED_APPROX_SIZE_BYTES = 3_486_040_064L
        private const val BUFFER_SIZE_BYTES = 256 * 1024
        private const val PROGRESS_THROTTLE_MS = 250L

        internal fun parseContentRangeTotal(contentRange: String?): Long {
            if (contentRange.isNullOrBlank()) return -1L
            return contentRange.substringAfterLast('/', "").trim().toLongOrNull() ?: -1L
        }

        internal fun defaultDownloadClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
