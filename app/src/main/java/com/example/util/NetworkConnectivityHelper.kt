package com.example.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.ContextCompat
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import javax.net.ssl.SSLException

/**
 * Cellular / Mobile-Data & Private-DNS resilient DNS resolver:
 * 1. Uses system DNS first and retries transient UnknownHostException once.
 * 2. Falls back to direct-IP DNS-over-HTTPS (8.8.8.8 & 1.1.1.1) when carrier or Private DNS
 *    returns "No address associated with hostname".
 * 3. Caches resolved IPv4 addresses for 10 minutes and prioritizes IPv4 ahead of IPv6.
 */
object MobileResilientDns : Dns {

    private const val CACHE_TTL_MS = 10 * 60 * 1000L

    private data class CachedDnsEntry(
        val addresses: List<InetAddress>,
        val timestampMs: Long
    )

    private val cache = ConcurrentHashMap<String, CachedDnsEntry>()

    // Direct-IP DoH client using default Dns.SYSTEM (IP literals bypass getaddrinfo DNS lookups)
    private val dohClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val systemResolved = try {
            Dns.SYSTEM.lookup(hostname)
        } catch (firstError: UnknownHostException) {
            try {
                Thread.sleep(250L)
                Dns.SYSTEM.lookup(hostname)
            } catch (_: Exception) {
                val dohResolved = resolveViaDoh(hostname)
                if (dohResolved.isNotEmpty()) {
                    cache[hostname] = CachedDnsEntry(dohResolved, System.currentTimeMillis())
                    return dohResolved
                }
                val cached = cache[hostname]
                if (cached != null && (System.currentTimeMillis() - cached.timestampMs) <= CACHE_TTL_MS) {
                    return cached.addresses
                }
                throw firstError
            }
        }
        val ordered = prioritizeIpv4(systemResolved)
        if (ordered.isNotEmpty()) {
            cache[hostname] = CachedDnsEntry(ordered, System.currentTimeMillis())
        }
        return ordered
    }

    private fun resolveViaDoh(hostname: String): List<InetAddress> {
        if (hostname.isBlank() || parseIpv4Bytes(hostname) != null) return emptyList()
        val encoded = try {
            URLEncoder.encode(hostname, "UTF-8")
        } catch (_: Exception) {
            hostname
        }
        val endpoints = listOf(
            "https://8.8.8.8/resolve?name=$encoded&type=A",
            "https://1.1.1.1/dns-query?name=$encoded&type=A"
        )
        for (url in endpoints) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .get()
                    .build()
                dohClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) continue
                    val body = resp.body?.string().orEmpty()
                    val resolved = parseDohAnswerJson(hostname, body)
                    if (resolved.isNotEmpty()) return resolved
                }
            } catch (_: Exception) {
                // Try next DoH provider
            }
        }
        return emptyList()
    }

    internal fun parseDohAnswerJson(hostname: String, jsonBody: String): List<InetAddress> {
        if (jsonBody.isBlank()) return emptyList()
        return try {
            val root = JSONObject(jsonBody)
            val answers = root.optJSONArray("Answer") ?: return emptyList()
            val result = ArrayList<InetAddress>()
            for (i in 0 until answers.length()) {
                val item = answers.optJSONObject(i) ?: continue
                if (item.optInt("type", -1) != 1) continue // IPv4 A record only
                val ipStr = item.optString("data", "").trim()
                val rawBytes = parseIpv4Bytes(ipStr) ?: continue
                result.add(InetAddress.getByAddress(hostname, rawBytes))
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun parseIpv4Bytes(ip: String): ByteArray? {
        val parts = ip.trim().split('.')
        if (parts.size != 4) return null
        val bytes = ByteArray(4)
        for (i in 0 until 4) {
            val value = parts[i].toIntOrNull() ?: return null
            if (value !in 0..255) return null
            bytes[i] = value.toByte()
        }
        return bytes
    }

    internal fun prioritizeIpv4(addresses: List<InetAddress>): List<InetAddress> {
        if (addresses.size <= 1) return addresses
        val ipv4 = ArrayList<InetAddress>(addresses.size)
        val ipv6 = ArrayList<InetAddress>(addresses.size)
        for (address in addresses) {
            if (address is Inet4Address) {
                ipv4.add(address)
            } else {
                ipv6.add(address)
            }
        }
        if (ipv4.isEmpty() || ipv6.isEmpty()) return addresses
        ipv4.addAll(ipv6)
        return ipv4
    }
}

object NetworkConnectivityHelper {

    private fun canReadNetworkState(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_NETWORK_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasAnyNetworkConnection(context: Context?): Boolean {
        if (context == null || !canReadNetworkState(context)) return true
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return true
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    fun isOnMobileData(context: Context?): Boolean {
        if (context == null || !canReadNetworkState(context)) return false
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Returns a lightweight token identifying the current active network + transport so callers can
     * flush stale pooled sockets immediately after Wi-Fi <-> Mobile Data transitions.
     */
    fun currentNetworkSignature(context: Context?): String? {
        if (context == null || !canReadNetworkState(context)) return null
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return null
            val active = cm.activeNetwork ?: return "none"
            val caps = cm.getNetworkCapabilities(active)
            val transport = when {
                caps == null -> "unknown"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "vpn"
                else -> "other"
            }
            "${active}_$transport"
        } catch (_: Exception) {
            null
        }
    }

    fun isTransientNetworkThrowable(error: Throwable?): Boolean {
        if (error is UserFacingAiException || error is RestHttpException) {
            return false
        }
        var cur: Throwable? = error
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur is UserFacingAiException || cur is RestHttpException) {
                return false
            }
            if (cur is UnknownHostException ||
                cur is SocketTimeoutException ||
                cur is ConnectException ||
                cur is SocketException ||
                cur is EOFException ||
                cur is SSLException ||
                cur is TimeoutException
            ) {
                return true
            }
            if (cur is IOException) {
                val ioMsg = cur.message.orEmpty()
                if (!ioMsg.startsWith("HTTP ", ignoreCase = true) &&
                    !ioMsg.contains("የኢንተርኔት") &&
                    !ioMsg.contains("በሞባይል ዳታ")
                ) {
                    return true
                }
            }
            val msg = cur.message?.lowercase().orEmpty()
            if (msg.contains("unable to resolve host") ||
                msg.contains("failed to connect") ||
                msg.contains("timeout") ||
                msg.contains("timed out") ||
                msg.contains("connection reset") ||
                msg.contains("connection abort") ||
                msg.contains("software caused connection abort") ||
                msg.contains("stream was reset") ||
                msg.contains("enetunreach") ||
                msg.contains("ehostunreach")
            ) {
                return true
            }
            cur = cur.cause
            depth++
        }
        return false
    }

    fun formatNetworkErrorAmharic(error: Throwable?, isMobileData: Boolean): String {
        if (error is UserFacingAiException) {
            return error.message ?: "የኢንተርኔት ግንኙነቱ ተቋርጧል።"
        }
        val raw = error?.localizedMessage?.takeIf { it.isNotBlank() }
        val networkHint = if (isMobileData) {
            "በሞባይል ዳታ (Mobile Data) ላይ ግንኙነቱ ተቋርጧል ወይም ዘግይቷል።"
        } else {
            "የኢንተርኔት ግንኙነቱ ተቋርጧል ወይም አልተገኘም።"
        }

        val specificCause = when {
            hasCause<UnknownHostException>(error) || raw?.contains("resolve host", ignoreCase = true) == true ->
                "የ DNS አድራሻ ማግኘት አልተቻለም።"
            hasCause<SocketTimeoutException>(error) || hasCause<TimeoutException>(error) ||
                raw?.contains("timeout", ignoreCase = true) == true || raw?.contains("timed out", ignoreCase = true) == true ->
                "የአገልጋዩ ምላሽ ጊዜ አልፏል (Connection Timeout)።"
            hasCause<SSLException>(error) ->
                "የደህንነት (SSL/TLS) ግንኙነት በኔትወርኩ ተቋርጧል።"
            else -> networkHint
        }

        val guidance = if (isMobileData) {
            "💡 መፍትሄ (Mobile Data):\n" +
                "• የሞባይል ዳታ ሲግናል (4G/3G) እና ቀሪ ዳታ መኖሩን ያረጋግጡ።\n" +
                "• በስልክዎ Settings > Network > Private DNS ወደ Automatic ወይም Off ቀይረው ይሞክሩ።\n" +
                "• VPN ከተከፈተ ለጊዜው ዘግተው እንደገና ይሞክሩ (ወይም አውሮፕላን ሞድ አብርተው ያጥፉ)።"
        } else {
            "💡 መፍትሄ:\n" +
                "• የ Wi-Fi ወይም የሞባይል ዳታ ግንኙነትዎን ያረጋግጡና እንደገና ይሞክሩ።"
        }

        return buildString {
            append(specificCause)
            if (specificCause != networkHint) {
                append(" ")
                append(networkHint)
            }
            append("\n\n")
            append(guidance)
            if (raw != null && !raw.contains("መፍትሄ")) {
                append("\n\n(ዝርዝር: ")
                append(raw.take(160))
                append(")")
            }
        }
    }

    private inline fun <reified T : Throwable> hasCause(error: Throwable?): Boolean {
        var cur: Throwable? = error
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur is T) return true
            cur = cur.cause
            depth++
        }
        return false
    }
}

class RestHttpException(
    val statusCode: Int,
    val serverDetail: String,
    cause: Throwable? = null
) : Exception("HTTP $statusCode: $serverDetail", cause)

class UserFacingAiException(
    message: String,
    cause: Throwable? = null
) : IOException(message, cause)
