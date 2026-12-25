package com.onetouch.translator.vision

import com.onetouch.translator.network.ResilientDohFallbackDns
import com.onetouch.translator.ui.resolveGemmaStatusBadge
import okhttp3.Dns
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class GemmaDownloadAndVisionFixTest {

    @Test
    fun resilientDohFallbackDns_returnsPrimaryResultWithoutCallingDohWhenSystemDnsSucceeds() {
        var dohCalled = false
        val expected = InetAddress.getByAddress("huggingface.co", byteArrayOf(3, (168).toByte(), 73, (129).toByte()))
        val dns = ResilientDohFallbackDns(
            primaryDns = object : Dns {
                override fun lookup(hostname: String): List<InetAddress> = listOf(expected)
            },
            dohJsonFetcher = {
                dohCalled = true
                null
            }
        )

        val resolved = dns.lookup("huggingface.co")
        assertEquals(1, resolved.size)
        assertEquals("huggingface.co", resolved.single().hostName)
        assertFalse(dohCalled)
    }

    @Test
    fun resilientDohFallbackDns_resolvesHuggingFaceViaDohAndPreservesHostnameForTlsSni() {
        val dns = ResilientDohFallbackDns(
            primaryDns = object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    throw UnknownHostException("Unable to resolve host \"$hostname\": No address associated with hostname")
                }
            },
            dohJsonFetcher = { url ->
                if (url.contains("1.1.1.1") && url.contains("type=A")) {
                    """
                    {
                      "Status": 0,
                      "Answer": [
                        {"name": "huggingface.co", "type": 5, "TTL": 60, "data": "hf.cdn.example.net."},
                        {"name": "hf.cdn.example.net.", "type": 1, "TTL": 59, "data": "3.168.73.129"},
                        {"name": "hf.cdn.example.net.", "type": 1, "TTL": 59, "data": "3.168.73.38"}
                      ]
                    }
                    """.trimIndent()
                } else {
                    """{"Status": 0}"""
                }
            }
        )

        val resolved = dns.lookup("huggingface.co")
        assertEquals(2, resolved.size)
        assertEquals("huggingface.co", resolved[0].hostName)
        assertArrayEquals(byteArrayOf(3, (168).toByte(), 73, (129).toByte()), resolved[0].address)
        assertEquals("huggingface.co", resolved[1].hostName)
        assertArrayEquals(byteArrayOf(3, (168).toByte(), 73, 38), resolved[1].address)
    }

    @Test(expected = UnknownHostException::class)
    fun resilientDohFallbackDns_rethrowsOriginalUnknownHostWhenOfflineAndDohUnavailable() {
        val dns = ResilientDohFallbackDns(
            primaryDns = object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    throw UnknownHostException("Unable to resolve host \"$hostname\": No address associated with hostname")
                }
            },
            dohJsonFetcher = { null }
        )
        dns.lookup("huggingface.co")
    }

    @Test
    fun litertlmFileNameMatcher_recognizesOfficialAndBrowserDuplicateNamesWhileSkippingTempFiles() {
        assertTrue(GemmaModelFileManager.isMatchingLitertlmFileName("gemma-4-E4B-it.litertlm"))
        assertTrue(GemmaModelFileManager.isMatchingLitertlmFileName("gemma-4-E4B-it (1).litertlm"))
        assertTrue(GemmaModelFileManager.isMatchingLitertlmFileName("Gemma-4-E4B-it-copy.litertlm"))

        assertFalse(GemmaModelFileManager.isMatchingLitertlmFileName("gemma-4-E4B-it.litertlm.part"))
        assertFalse(GemmaModelFileManager.isMatchingLitertlmFileName("gemma-4-E4B-it.litertlm.crdownload"))
        assertFalse(GemmaModelFileManager.isMatchingLitertlmFileName("gemma-4-E4B-it.litertlm.import.tmp"))
        assertFalse(GemmaModelFileManager.isMatchingLitertlmFileName("notes.txt"))
    }

    @Test
    fun formatDownloadFailureMessage_translatesUnknownHostToActionableKoreanWithResumeMb() {
        val uhe = UnknownHostException("Unable to resolve host \"huggingface.co\": No address associated with hostname")

        val offlineMsg = GemmaModelFileManager.formatDownloadFailureMessage(
            error = uhe,
            hasActiveNetwork = false,
            partialBytes = 512L * 1024L * 1024L
        )
        assertTrue(offlineMsg.contains("인터넷(Wi-Fi 또는 모바일 데이터)이 꺼져 있어"))
        assertTrue(offlineMsg.contains("512 MB"))

        val dnsBlockedMsg = GemmaModelFileManager.formatDownloadFailureMessage(
            error = uhe,
            hasActiveNetwork = true,
            partialBytes = 0L
        )
        assertTrue(dnsBlockedMsg.contains("네트워크 DNS에서 huggingface.co"))
        assertTrue(dnsBlockedMsg.contains("브라우저로 다운로드"))
    }

    @Test
    fun isRetryableDownloadFailure_retriesTransientNetworkErrorsButNotOutOfSpace() {
        assertTrue(GemmaModelFileManager.isRetryableDownloadFailure(UnknownHostException("huggingface.co")))
        assertTrue(GemmaModelFileManager.isRetryableDownloadFailure(SocketTimeoutException("read timed out")))
        assertFalse(GemmaModelFileManager.isRetryableDownloadFailure(IOException("write failed: ENOSPC (No space left on device)")))
    }

    @Test
    fun visionImageProcessorBoundsCheck_validatesOutWidthAndOutHeightInsteadOfNullBitmapReturn() {
        assertTrue(VisionImageProcessor.hasValidBounds(4032, 3024))
        assertFalse(VisionImageProcessor.hasValidBounds(0, 3024))
        assertFalse(VisionImageProcessor.hasValidBounds(-1, -1))
    }

    @Test
    fun importingProgressState_computesPercentageAndTopBarBadges() {
        val importing = GemmaModelLoadState.Importing(
            copiedBytes = 1_743_020_032L,
            totalBytes = 3_486_040_064L,
            isBackupExport = false
        )
        assertEquals(50, importing.progressPercent)
        val importBadge = resolveGemmaStatusBadge(importing)
        assertTrue(importBadge.label.contains("불러오기 50%"))

        val backup = GemmaModelLoadState.Importing(
            copiedBytes = 3_486_040_064L,
            totalBytes = 3_486_040_064L,
            isBackupExport = true
        )
        val backupBadge = resolveGemmaStatusBadge(backup)
        assertTrue(backupBadge.label.contains("백업 100%"))
    }
}
