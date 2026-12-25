package com.onetouch.translator.vision

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.onetouch.translator.network.ResilientDohFallbackDns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

data class LocalModelFileInfo(
    val absolutePath: String,
    val sizeBytes: Long
)

data class RecoverableDownloadModel(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long
)

/**
 * Manages discovery, resilient resumable download (with DoH DNS fallback & automatic Range retry),
 * SAF local import, and public `Downloads` backup of the `gemma-4-E4B-it.litertlm` model file.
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

    private fun candidateExactFiles(): List<File> = buildList {
        add(primaryModelFile)
        // Standard adb push destination documented by Google AI Edge
        add(File(appContext.filesDir, MODEL_FILE_NAME))
        appContext.getExternalFilesDir(null)?.let { extDir ->
            add(File(File(extDir, MODELS_DIR_NAME), MODEL_FILE_NAME))
            add(File(extDir, MODEL_FILE_NAME))
        }
        runCatching {
            appContext.externalMediaDirs?.filterNotNull()?.forEach { mediaDir ->
                add(File(File(mediaDir, MODELS_DIR_NAME), MODEL_FILE_NAME))
                add(File(mediaDir, MODEL_FILE_NAME))
            }
        }
        runCatching {
            appContext.obbDirs?.filterNotNull()?.forEach { obbDir ->
                add(File(obbDir, MODEL_FILE_NAME))
            }
        }
        runCatching {
            @Suppress("DEPRECATION")
            val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (publicDownloads != null) {
                add(File(File(publicDownloads, PUBLIC_BACKUP_SUBDIR), MODEL_FILE_NAME))
                add(File(publicDownloads, MODEL_FILE_NAME))
            }
        }
    }

    private fun candidateScanDirectories(): List<File> = buildList {
        add(File(appContext.filesDir, MODELS_DIR_NAME))
        add(appContext.filesDir)
        appContext.getExternalFilesDir(null)?.let { extDir ->
            add(File(extDir, MODELS_DIR_NAME))
            add(extDir)
        }
        runCatching {
            appContext.externalMediaDirs?.filterNotNull()?.forEach { mediaDir ->
                add(File(mediaDir, MODELS_DIR_NAME))
                add(mediaDir)
            }
        }
        runCatching {
            @Suppress("DEPRECATION")
            val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (publicDownloads != null) {
                add(File(publicDownloads, PUBLIC_BACKUP_SUBDIR))
                add(publicDownloads)
            }
        }
    }

    fun findInstalledModel(): LocalModelFileInfo? {
        for (candidate in candidateExactFiles()) {
            if (isValidReadableModelFile(candidate)) {
                return LocalModelFileInfo(
                    absolutePath = candidate.absolutePath,
                    sizeBytes = candidate.length()
                )
            }
        }

        // Also scan candidate directories for browser-downloaded variants such as `gemma-4-E4B-it (1).litertlm`.
        for (dir in candidateScanDirectories()) {
            val found = findValidLitertlmInDirectory(dir)
            if (found != null) {
                return LocalModelFileInfo(
                    absolutePath = found.absolutePath,
                    sizeBytes = found.length()
                )
            }
        }

        // Check MediaStore.Downloads for a directly readable filesystem path if available.
        findDirectFileViaMediaStore()?.let { mediaFile ->
            return LocalModelFileInfo(
                absolutePath = mediaFile.absolutePath,
                sizeBytes = mediaFile.length()
            )
        }

        return null
    }

    /**
     * Checks `MediaStore.Downloads` for an accessible `.litertlm` entry that can be imported via
     * `ContentResolver` in 1 tap when direct raw `File` read access is restricted by Scoped Storage.
     */
    fun findRecoverableDownloadModel(): RecoverableDownloadModel? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val projection = arrayOf(
                MediaStore.Downloads._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE
            )
            val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND ${MediaStore.MediaColumns.SIZE} >= ?"
            val selectionArgs = arrayOf("%.litertlm", MIN_VALID_MODEL_BYTES.toString())
            val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"

            appContext.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol).orEmpty()
                    val size = cursor.getLong(sizeCol)
                    if (!isMatchingLitertlmFileName(name) || size < MIN_VALID_MODEL_BYTES) continue
                    val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
                    val canOpen = runCatching {
                        appContext.contentResolver.openInputStream(uri)?.use { true } ?: false
                    }.getOrDefault(false)
                    if (canOpen) {
                        return@use RecoverableDownloadModel(
                            uri = uri,
                            displayName = name,
                            sizeBytes = size
                        )
                    }
                }
                null
            }
        }.getOrNull()
    }

    fun getPartialDownloadBytes(): Long {
        val part = partModelFile
        return if (part.exists() && part.isFile) part.length().coerceAtLeast(0L) else 0L
    }

    fun getAvailableStorageBytes(): Long {
        return runCatching { appContext.filesDir.usableSpace }.getOrDefault(0L)
    }

    /**
     * Downloads `gemma-4-E4B-it.litertlm` from the ungated Hugging Face `litert-community` repo
     * with DoH DNS fallback, HTTP Range `.part` resume, and automatic transient-error retries.
     */
    suspend fun downloadModel(
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): LocalModelFileInfo = withContext(Dispatchers.IO) {
        val targetDir = primaryModelFile.parentFile ?: error("모델 저장 경로를 생성할 수 없습니다.")
        targetDir.mkdirs()

        val initialPartBytes = getPartialDownloadBytes()
        ensureEnoughDiskSpace(requiredAdditionalBytes = (EXPECTED_APPROX_SIZE_BYTES - initialPartBytes).coerceAtLeast(0L))

        var attempt = 0
        var lastFailure: Throwable? = null

        while (attempt < MAX_AUTO_RESUME_ATTEMPTS) {
            currentCoroutineContext().ensureActive()
            attempt += 1
            val bytesBeforeAttempt = getPartialDownloadBytes()

            try {
                return@withContext executeSingleDownloadAttempt(onProgress)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                lastFailure = e
                val bytesAfterAttempt = getPartialDownloadBytes()
                val madeProgress = bytesAfterAttempt > bytesBeforeAttempt
                val hasNetwork = hasActiveNetworkConnection()

                val shouldRetry = isRetryableDownloadFailure(e) && (
                    (hasNetwork && attempt < MAX_AUTO_RESUME_ATTEMPTS) ||
                        (madeProgress && attempt < MAX_AUTO_RESUME_ATTEMPTS) ||
                        (!hasNetwork && attempt == 1)
                    )

                if (!shouldRetry) {
                    break
                }

                val backoffMs = if (!hasNetwork) {
                    800L
                } else {
                    (1_200L * attempt).coerceAtMost(4_500L)
                }
                delay(backoffMs)
            }
        }

        val finalError = lastFailure ?: IllegalStateException("모델 다운로드에 실패했습니다.")
        val friendlyMessage = formatDownloadFailureMessage(
            error = finalError,
            hasActiveNetwork = hasActiveNetworkConnection(),
            partialBytes = getPartialDownloadBytes()
        )
        throw IllegalStateException(friendlyMessage, finalError)
    }

    private suspend fun executeSingleDownloadAttempt(
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): LocalModelFileInfo {
        val part = partModelFile
        var existingBytes = if (part.exists()) part.length() else 0L

        val requestBuilder = Request.Builder()
            .url(GEMMA_4_E4B_DOWNLOAD_URL)
            .header("User-Agent", "OneTouchTranslator-Android")

        if (existingBytes > 0L) {
            requestBuilder.header("Range", "bytes=$existingBytes-")
        }

        val call = httpClient.newCall(requestBuilder.build())
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                runCatching { call.cancel() }
            }
        }

        try {
            return call.execute().use { response ->
                val code = response.code
                if (code == 416) {
                    val remoteTotal = parseContentRangeTotal(response.header("Content-Range"))
                    if (remoteTotal >= MIN_VALID_MODEL_BYTES && existingBytes == remoteTotal) {
                        onProgress(existingBytes, remoteTotal)
                        return@use finalizeDownloadedPartFile(part)
                    }
                    part.delete()
                    existingBytes = 0L
                    error("이전 임시 다운로드 파일 크기가 일치하지 않아 초기화했습니다. 다시 다운로드를 눌러 주세요.")
                }
                if (!response.isSuccessful) {
                    throw HttpDownloadException(
                        code = code,
                        message = "모델 서버 응답 오류 (HTTP $code). 잠시 후 다시 시도해 주세요."
                    )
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
        } finally {
            cancelHandle?.dispose()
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
    suspend fun importModelFromUri(
        sourceUri: Uri,
        onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): LocalModelFileInfo = withContext(Dispatchers.IO) {
        if (sourceUri.scheme.equals("file", ignoreCase = true)) {
            val directFile = sourceUri.path?.let(::File)
            if (directFile != null &&
                directFile.canonicalPath == primaryModelFile.canonicalPath &&
                isValidReadableModelFile(directFile)
            ) {
                onProgress(directFile.length(), directFile.length())
                return@withContext LocalModelFileInfo(directFile.absolutePath, directFile.length())
            }
        }

        val targetDir = primaryModelFile.parentFile ?: error("모델 저장 경로를 생성할 수 없습니다.")
        targetDir.mkdirs()

        val estimatedTotal = queryUriContentSize(sourceUri).let { queried ->
            if (queried > 0L) queried else EXPECTED_APPROX_SIZE_BYTES
        }
        ensureEnoughDiskSpace(requiredAdditionalBytes = estimatedTotal)

        val tempImportFile = File(targetDir, "$MODEL_FILE_NAME.import.tmp")
        if (tempImportFile.exists()) tempImportFile.delete()

        val input = appContext.contentResolver.openInputStream(sourceUri)
            ?: error("선택한 모델 파일을 열 수 없습니다. 다운로드(Download) 폴더의 .litertlm 파일을 선택해 주세요.")

        onProgress(0L, estimatedTotal)

        try {
            input.use { stream ->
                FileOutputStream(tempImportFile).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE_BYTES)
                    var copied = 0L
                    var lastEmitTime = 0L

                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = stream.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        copied += read

                        val now = System.currentTimeMillis()
                        if (now - lastEmitTime >= PROGRESS_THROTTLE_MS || copied >= estimatedTotal) {
                            lastEmitTime = now
                            onProgress(copied, estimatedTotal.coerceAtLeast(copied))
                        }
                    }
                    output.flush()
                }
            }
        } catch (e: Throwable) {
            runCatching { tempImportFile.delete() }
            throw e
        }

        if (tempImportFile.length() < MIN_VALID_MODEL_BYTES) {
            val badLen = tempImportFile.length()
            tempImportFile.delete()
            error("유효한 .litertlm 모델 파일이 아닙니다 (${badLen / (1024 * 1024)} MB). 약 3.5GB 크기의 gemma-4-E4B-it.litertlm 파일인지 확인해 주세요.")
        }

        if (primaryModelFile.exists()) {
            primaryModelFile.delete()
        }
        if (!tempImportFile.renameTo(primaryModelFile)) {
            tempImportFile.copyTo(primaryModelFile, overwrite = true)
            tempImportFile.delete()
        }
        // Clean up any stale partial download once a complete model is imported.
        if (partModelFile.exists()) {
            runCatching { partModelFile.delete() }
        }

        LocalModelFileInfo(
            absolutePath = primaryModelFile.absolutePath,
            sizeBytes = primaryModelFile.length()
        )
    }

    /**
     * Exports the installed `.litertlm` model to public `Download/OneTouchTranslator/gemma-4-E4B-it.litertlm`
     * via `MediaStore.Downloads` (zero permissions required on Android 10+) so the 3.5 GB file survives
     * even if the user completely uninstalls the app.
     */
    suspend fun backupInstalledModelToDownloads(
        onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): String = withContext(Dispatchers.IO) {
        val installed = findInstalledModel()
            ?: error("백업할 설치된 Gemma 4 E4B 모델이 없습니다.")
        val sourceFile = File(installed.absolutePath)
        val totalBytes = sourceFile.length()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = appContext.contentResolver
            val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$PUBLIC_BACKUP_SUBDIR/"

            // Remove any prior pending/duplicate entry owned by this app before writing fresh backup.
            runCatching {
                resolver.delete(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    "${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
                    arrayOf(MODEL_FILE_NAME)
                )
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, MODEL_FILE_NAME)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val targetUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("다운로드(Download) 폴더에 백업 파일을 생성할 수 없습니다.")

            try {
                onProgress(0L, totalBytes)
                FileInputStream(sourceFile).use { input ->
                    val outStream = resolver.openOutputStream(targetUri)
                        ?: error("다운로드 폴더 출력 스트림을 열 수 없습니다.")
                    outStream.use { output ->
                        val buffer = ByteArray(BUFFER_SIZE_BYTES)
                        var copied = 0L
                        var lastEmitTime = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            copied += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitTime >= PROGRESS_THROTTLE_MS || copied >= totalBytes) {
                                lastEmitTime = now
                                onProgress(copied, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }

                val publishValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(targetUri, publishValues, null, null)
                return@withContext "내 파일 → 다운로드(Download) → $PUBLIC_BACKUP_SUBDIR/$MODEL_FILE_NAME"
            } catch (e: Throwable) {
                runCatching { resolver.delete(targetUri, null, null) }
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                ?: error("다운로드 폴더를 찾을 수 없습니다.")
            val backupDir = File(downloadsDir, PUBLIC_BACKUP_SUBDIR).apply { mkdirs() }
            val destFile = File(backupDir, MODEL_FILE_NAME)
            if (sourceFile.canonicalPath == destFile.canonicalPath) {
                onProgress(totalBytes, totalBytes)
                return@withContext destFile.absolutePath
            }
            onProgress(0L, totalBytes)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE_BYTES)
                    var copied = 0L
                    var lastEmitTime = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        copied += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitTime >= PROGRESS_THROTTLE_MS || copied >= totalBytes) {
                            lastEmitTime = now
                            onProgress(copied, totalBytes)
                        }
                    }
                    output.flush()
                }
            }
            destFile.absolutePath
        }
    }

    fun deleteInstalledModels(): Boolean {
        var deletedAny = false
        val appOwnedFiles = buildList {
            add(primaryModelFile)
            add(File(appContext.filesDir, MODEL_FILE_NAME))
            appContext.getExternalFilesDir(null)?.let { extDir ->
                add(File(File(extDir, MODELS_DIR_NAME), MODEL_FILE_NAME))
                add(File(extDir, MODEL_FILE_NAME))
            }
        }
        for (candidate in appOwnedFiles) {
            if (candidate.exists()) {
                deletedAny = candidate.delete() || deletedAny
            }
        }
        if (partModelFile.exists()) {
            deletedAny = partModelFile.delete() || deletedAny
        }
        return deletedAny
    }

    private fun ensureEnoughDiskSpace(requiredAdditionalBytes: Long) {
        if (requiredAdditionalBytes <= 0L) return
        val usable = getAvailableStorageBytes()
        // Only enforce when usableSpace reports a valid positive value and is clearly insufficient.
        if (usable in 1L until (requiredAdditionalBytes + STORAGE_SAFETY_MARGIN_BYTES)) {
            val needGb = String.format("%.1f", requiredAdditionalBytes / (1024.0 * 1024.0 * 1024.0))
            val freeGb = String.format("%.1f", usable / (1024.0 * 1024.0 * 1024.0))
            error("기기 여유 저장 공간이 부족합니다 (필요 약 ${needGb}GB / 현재 여유 ${freeGb}GB). 불필요한 파일을 정리한 뒤 다시 시도해 주세요.")
        }
    }

    private fun queryUriContentSize(uri: Uri): Long {
        return runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
                } else {
                    -1L
                }
            } ?: -1L
        }.getOrDefault(-1L)
    }

    private fun findValidLitertlmInDirectory(dir: File): File? {
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return null
        val files = runCatching { dir.listFiles() }.getOrNull() ?: return null
        return files
            .filter { file ->
                isMatchingLitertlmFileName(file.name) && isValidReadableModelFile(file)
            }
            .maxByOrNull { it.lastModified() }
    }

    private fun findDirectFileViaMediaStore(): File? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            @Suppress("DEPRECATION")
            val dataColName = MediaStore.MediaColumns.DATA
            val projection = arrayOf(
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                dataColName
            )
            val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND ${MediaStore.MediaColumns.SIZE} >= ?"
            val selectionArgs = arrayOf("%.litertlm", MIN_VALID_MODEL_BYTES.toString())
            val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"

            appContext.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(dataColName)
                if (nameCol < 0 || dataCol < 0) return@use null
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameCol).orEmpty()
                    val path = cursor.getString(dataCol).orEmpty()
                    if (!isMatchingLitertlmFileName(name) || path.isBlank()) continue
                    val candidate = File(path)
                    if (isValidReadableModelFile(candidate)) {
                        return@use candidate
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun isValidReadableModelFile(file: File): Boolean {
        return runCatching {
            file.exists() && file.isFile && file.canRead() && file.length() >= MIN_VALID_MODEL_BYTES
        }.getOrDefault(false)
    }

    private fun hasActiveNetworkConnection(): Boolean {
        val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        return runCatching {
            val active = manager.activeNetwork ?: return@runCatching false
            val caps = manager.getNetworkCapabilities(active) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    private class HttpDownloadException(
        val code: Int,
        override val message: String
    ) : IOException(message)

    companion object {
        const val MODELS_DIR_NAME = "models"
        const val PUBLIC_BACKUP_SUBDIR = "OneTouchTranslator"
        const val MODEL_FILE_NAME = "gemma-4-E4B-it.litertlm"
        const val GEMMA_4_E4B_DOWNLOAD_URL =
            "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm?download=true"

        // Actual Gemma 4 E4B LiteRT-LM artifact is ~3.49 GB (3,486,040,064 bytes); enforce sanity floor of 100 MB.
        internal const val MIN_VALID_MODEL_BYTES = 100L * 1024L * 1024L
        internal const val EXPECTED_APPROX_SIZE_BYTES = 3_486_040_064L
        private const val STORAGE_SAFETY_MARGIN_BYTES = 128L * 1024L * 1024L
        private const val BUFFER_SIZE_BYTES = 256 * 1024
        private const val PROGRESS_THROTTLE_MS = 250L
        private const val MAX_AUTO_RESUME_ATTEMPTS = 4

        internal fun isMatchingLitertlmFileName(name: String): Boolean {
            val clean = name.trim().lowercase()
            if (!clean.endsWith(".litertlm")) return false
            if (clean.endsWith(".part") || clean.endsWith(".tmp") || clean.endsWith(".crdownload")) {
                return false
            }
            // Prefer Gemma 4 E4B or any explicit `.litertlm` model file selected/placed by user.
            return clean.contains("gemma") || clean == MODEL_FILE_NAME.lowercase()
        }

        internal fun isRetryableDownloadFailure(error: Throwable): Boolean {
            return when (error) {
                is HttpDownloadException -> error.code == 408 || error.code == 429 || error.code in 500..599
                is UnknownHostException,
                is SocketTimeoutException,
                is ConnectException,
                is NoRouteToHostException,
                is SocketException,
                is EOFException,
                is SSLException -> true
                is IOException -> {
                    val msg = error.message.orEmpty().lowercase()
                    !msg.contains("enospc") && !msg.contains("no space left")
                }
                else -> false
            }
        }

        internal fun formatDownloadFailureMessage(
            error: Throwable,
            hasActiveNetwork: Boolean,
            partialBytes: Long
        ): String {
            val resumeSuffix = if (partialBytes >= 1024L * 1024L) {
                " (현재까지 받은 ${partialBytes / (1024L * 1024L)} MB는 보관되어 다시 누르면 이어받습니다.)"
            } else {
                ""
            }

            return when (error) {
                is UnknownHostException -> {
                    if (!hasActiveNetwork) {
                        "인터넷(Wi-Fi 또는 모바일 데이터)이 꺼져 있어 모델 서버(huggingface.co)에 연결할 수 없습니다. Wi-Fi를 켜고 다시 시도하거나, 이미 받아둔 파일이 있다면 '기기 파일에서 불러오기 (.litertlm)'를 이용해 주세요.$resumeSuffix"
                    } else {
                        "네트워크 DNS에서 huggingface.co 주소를 찾지 못했습니다. 기기의 사설 DNS/VPN/데이터 차단 설정을 확인하거나, 아래 '브라우저로 다운로드'로 받은 뒤 '기기 파일에서 불러오기 (.litertlm)'에서 다운로드 폴더의 파일을 선택해 주세요.$resumeSuffix"
                    }
                }
                is SocketTimeoutException ->
                    "네트워크 응답 시간이 초과되었습니다. Wi-Fi 신호가 안정적인 곳에서 다시 누르면 이어서 다운로드합니다.$resumeSuffix"
                is ConnectException, is NoRouteToHostException ->
                    "모델 다운로드 서버에 연결하지 못했습니다. 인터넷 연결 상태를 확인한 뒤 다시 시도해 주세요.$resumeSuffix"
                is SSLException ->
                    "보안 연결(HTTPS) 중 네트워크가 끊어졌습니다. 공공 Wi-Fi 로그인(캡티브 포털) 여부를 확인하거나 다시 눌러 이어받아 주세요.$resumeSuffix"
                is IOException -> {
                    val msg = error.message.orEmpty()
                    if (msg.contains("ENOSPC", ignoreCase = true) || msg.contains("No space left", ignoreCase = true)) {
                        "기기 저장 공간이 부족하여 다운로드가 중단되었습니다. 여유 공간을 확보한 뒤 다시 눌러 이어받아 주세요.$resumeSuffix"
                    } else {
                        "네트워크 연결이 일시적으로 끊어졌습니다. 다시 다운로드를 누르면 이어서 진행합니다.$resumeSuffix"
                    }
                }
                else -> (error.message?.takeIf { it.isNotBlank() } ?: "모델 다운로드 중 오류가 발생했습니다.") + resumeSuffix
            }
        }

        internal fun parseContentRangeTotal(contentRange: String?): Long {
            if (contentRange.isNullOrBlank()) return -1L
            return contentRange.substringAfterLast('/', "").trim().toLongOrNull() ?: -1L
        }

        internal fun defaultDownloadClient(): OkHttpClient = OkHttpClient.Builder()
            .dns(ResilientDohFallbackDns())
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
