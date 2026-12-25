package com.onetouch.translator.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * OkHttp [Dns] implementation that uses Android [Dns.SYSTEM] first and automatically falls back
 * to IP-literal DNS-over-HTTPS (Cloudflare `1.1.1.1` and Google `8.8.8.8`) when system/carrier/router
 * DNS throws [UnknownHostException] (e.g., `Unable to resolve host "huggingface.co"`).
 *
 * Preserves the original hostname on returned [InetAddress] instances via [InetAddress.getByAddress]
 * so TLS SNI and HTTPS certificate hostname verification remain strictly enforced.
 */
class ResilientDohFallbackDns(
    private val primaryDns: Dns = Dns.SYSTEM,
    private val dohJsonFetcher: (dohEndpointUrl: String) -> String? = ::defaultFetchDohJson
) : Dns {

    override fun lookup(hostname: String): List<InetAddress> {
        val cleanHost = hostname.trim()
        if (cleanHost.isEmpty()) {
            throw UnknownHostException("Empty hostname")
        }

        val primaryFailure: UnknownHostException = try {
            val resolved = primaryDns.lookup(cleanHost)
            if (resolved.isNotEmpty()) {
                return resolved
            }
            UnknownHostException("System DNS returned empty address list for $cleanHost")
        } catch (e: UnknownHostException) {
            e
        }

        if (looksLikeIpLiteral(cleanHost)) {
            throw primaryFailure
        }

        val dohAddresses = resolveViaDoh(cleanHost)
        if (dohAddresses.isNotEmpty()) {
            return dohAddresses
        }

        throw primaryFailure
    }

    private fun resolveViaDoh(hostname: String): List<InetAddress> {
        val results = LinkedHashMap<String, InetAddress>()
        for (providerBase in DOH_PROVIDERS) {
            for (recordType in RECORD_TYPES) {
                val url = buildDohQueryUrl(providerBase, hostname, recordType) ?: continue
                val body = runCatching { dohJsonFetcher(url) }.getOrNull() ?: continue
                val ipStrings = parseDohAnswerIpLiterals(body)
                for (ipLiteral in ipStrings) {
                    val addr = runCatching {
                        val rawBytes = InetAddress.getByName(ipLiteral).address
                        InetAddress.getByAddress(hostname, rawBytes)
                    }.getOrNull()
                    if (addr != null) {
                        results.putIfAbsent(ipLiteral, addr)
                    }
                }
            }
            if (results.isNotEmpty()) {
                return results.values.toList()
            }
        }
        return emptyList()
    }

    internal companion object {
        private const val DNS_TYPE_A = 1
        private const val DNS_TYPE_AAAA = 28

        private val RECORD_TYPES = listOf("A", "AAAA")

        // IP-literal DoH endpoints require zero DNS resolution to establish HTTPS.
        private val DOH_PROVIDERS = listOf(
            "https://1.1.1.1/dns-query",
            "https://8.8.8.8/resolve"
        )

        private val lenientJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        private val bootstrapDohHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .dns(Dns.SYSTEM)
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(4, TimeUnit.SECONDS)
                .followRedirects(false)
                .build()
        }

        internal fun buildDohQueryUrl(baseUrl: String, hostname: String, recordType: String): String? {
            val parsed = baseUrl.toHttpUrlOrNull() ?: return null
            return parsed.newBuilder()
                .addQueryParameter("name", hostname)
                .addQueryParameter("type", recordType)
                .build()
                .toString()
        }

        internal fun parseDohAnswerIpLiterals(rawJson: String): List<String> {
            if (rawJson.isBlank()) return emptyList()
            val root = runCatching { lenientJson.parseToJsonElement(rawJson).jsonObject }.getOrNull()
                ?: return emptyList()
            val status = (root["Status"] as? JsonPrimitive)?.intOrNull ?: -1
            if (status != 0) return emptyList()

            val answers = root["Answer"] as? JsonArray ?: return emptyList()
            val ips = mutableListOf<String>()
            for (entry in answers) {
                val obj = runCatching { entry.jsonObject }.getOrNull() ?: continue
                val type = (obj["type"] as? JsonPrimitive)?.intOrNull ?: continue
                if (type != DNS_TYPE_A && type != DNS_TYPE_AAAA) continue
                val data = (obj["data"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (data.isNotEmpty() && looksLikeIpLiteral(data)) {
                    ips += data
                }
            }
            return ips
        }

        internal fun looksLikeIpLiteral(host: String): Boolean {
            val trimmed = host.trim()
            if (trimmed.contains(':')) return true
            val parts = trimmed.split('.')
            if (parts.size != 4) return false
            return parts.all { part ->
                val num = part.toIntOrNull()
                num != null && num in 0..255
            }
        }

        private fun defaultFetchDohJson(url: String): String? {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/dns-json")
                .build()
            return bootstrapDohHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                response.body?.string()
            }
        }
    }
}
