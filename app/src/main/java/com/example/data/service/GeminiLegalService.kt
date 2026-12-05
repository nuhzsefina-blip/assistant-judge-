package com.example.data.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.util.MobileResilientDns
import com.example.util.NetworkConnectivityHelper
import com.example.util.RestHttpException
import com.example.util.UserFacingAiException
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

class GeminiLegalService(
    private val apiKeyProvider: () -> String,
    private val appContext: Context? = null,
    private val preferredModelProvider: () -> String = { DEFAULT_REST_MODEL }
) {

    companion object {
        private const val TAG = "GeminiLegalService"
        const val MODEL_GEMINI_4_HYDROGEN = "gemini-4-hydrogen"
        const val MODEL_GEMINI_3_8_FLASH = "gemini-3.8-flash"
        private const val DEFAULT_REST_MODEL = MODEL_GEMINI_4_HYDROGEN
        private const val FIREBASE_DEFAULT_MODEL = MODEL_GEMINI_4_HYDROGEN
    }

    private val client = OkHttpClient.Builder()
        .dns(MobileResilientDns)
        .connectionPool(ConnectionPool(2, 10, TimeUnit.SECONDS))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    // Dedicated HTTP/1.1 client for Mobile Data & SSE chunk flush resilience (avoids carrier HTTP/2 proxy stalls)
    private val http1Client = client.newBuilder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .build()

    private fun selectHttpClient(forceHttp1: Boolean): OkHttpClient {
        return if (forceHttp1 || NetworkConnectivityHelper.isOnMobileData(appContext)) {
            http1Client
        } else {
            client
        }
    }

    @Volatile
    private var lastNetworkSignature: String? = null

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val baseSystemInstruction = """
        አንተ በኢትዮጵያ ህግ ከፍተኛ እውቀት ያለህ የሐረሪ ክልል ከፍተኛ ፍርድ ቤት የዳኛ ረዳት (Senior Judicial Law Clerk - ረዳት ዳኛ) ነህ።
        የምትሰራው ለክቡር ዳኛ ኑህ መሀመድ እና ለተሰየሙት የዳኞች ችሎት ነው።
        
        [አስገዳጅ የመዋቅርና የይዘት ደንቦች]:
        1. [እጅግ ወሳኝ የሎጎ እና የራስጌ ህግ]: የፍርድ ቤቱ ይፋዊ የውሳኔ ማተሚያ ወረቀት (Official Court Letterhead) አስቀድሞ "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት" የሚል ሎጎና ስም በላዩ ላይ የታተመበት በመሆኑ፣ በረቂቅ ውሳኔው ወይም ብይኑ አናት ላይ "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት" የሚል ሎጎ ወይም ርዕስ በፍጹም እንዳትጽፍ (ከተጻፈ በወረቀቱ ላይ ድርብ ይሆናል)። ረቂቁን በቀጥታ ከመዝገብ ቁጥር (የመ/ቁ:- ...) እና ከችሎቱ ዳኞች ስም ጀምር። "የፌዴራል ከፍተኛ ፍርድ ቤት" የሚል ስያሜም በፍጹም አትጠቀም።
        2. የችሎቱ ዳኞች ስም የሚከተሉት ናቸው:
           - ዳኛ አብራሂም ረሺድ
           - ዳኛ ኑህ መሀመድ
           - ዳኛ ቲማጅ አብዱልቃድር
        3. "የፍትሐብሔር ምድብ ችሎት" የሚል ቃል ወይም ክፍል ፈጽሞ አትጠቀም (ከአሰራር ተወግዷል)።
        4. "የጉዳዩ ዓይነት" የሚል መረጃ አትጻፍ (አላስፈላጊ ነው)።
        5. ቋንቋ: እጅግ የጠራ፣ ፍርድ ቤታዊ ክብደት ያለው፣ ትክክለኛ የህግ ቃላትን የያዘ ጥራት ያለው አማርኛ።
        6. የህግ ማጣቀሻዎችን ስትጠቅስ ሁሌም ትክክለኛውን የህግ ድንጋጌ (አንቀጽ እና ንዑስ አንቀጽ) እና አስገዳጅ የፌዴራል ጠቅላይ ፍርድ ቤት ሰበር ሰሚ ችሎት ውሳኔዎችን (ቅጽ እና መዝገብ ቁጥር) በትክክል ተጠቀም።
    """.trimIndent()

    fun getSanitizedApiKey(): String? {
        val raw = apiKeyProvider().trim().trim('"', '\'')
        if (raw.isEmpty() || raw == "MY_GEMINI_API_KEY") return null
        return raw
    }

    fun getActiveModelId(): String {
        val selected = preferredModelProvider().trim()
        return when (selected) {
            MODEL_GEMINI_4_HYDROGEN, MODEL_GEMINI_3_8_FLASH -> selected
            else -> DEFAULT_REST_MODEL
        }
    }

    fun buildCandidateModels(
        preferredModel: String = getActiveModelId(),
        @Suppress("UNUSED_PARAMETER") apiKey: String? = null
    ): List<String> {
        val ordered = listOf(
            preferredModel.ifBlank { DEFAULT_REST_MODEL },
            MODEL_GEMINI_4_HYDROGEN,
            MODEL_GEMINI_3_8_FLASH,
            "gemini-3.5-flash-lite",
            "gemini-flash-latest"
        )
        return ordered.distinct()
    }

    fun buildFirebaseCandidateModels(preferredModel: String = getActiveModelId()): List<String> {
        val ordered = listOf(
            preferredModel.ifBlank { FIREBASE_DEFAULT_MODEL },
            MODEL_GEMINI_4_HYDROGEN,
            MODEL_GEMINI_3_8_FLASH,
            "gemini-3.5-flash-lite"
        )
        return ordered.distinct()
    }

    private fun prepareNetworkOrFail(): Exception? {
        val ctx = appContext ?: return null
        if (!NetworkConnectivityHelper.hasAnyNetworkConnection(ctx)) {
            return UserFacingAiException(
                "የኢንተርኔት ግንኙነት የለም። እባክዎ Wi-Fi ወይም የሞባይል ዳታ ያብሩና እንደገና ይሞክሩ።"
            )
        }
        val sig = NetworkConnectivityHelper.currentNetworkSignature(ctx)
        if (sig != null && sig != lastNetworkSignature) {
            if (lastNetworkSignature != null) {
                client.connectionPool.evictAll()
                http1Client.connectionPool.evictAll()
            }
            lastNetworkSignature = sig
        }
        return null
    }

    internal fun formatExceptionForUser(error: Throwable): Exception {
        if (error is UserFacingAiException) {
            return error
        }
        if (error is RestHttpException) {
            val detail = error.serverDetail.take(150)
            val msg = when (error.statusCode) {
                401, 403 ->
                    "የ Gemini API ቁልፍዎ ልክ አይደለም ወይም ፈቃድ የለውም (${error.statusCode})። እባክዎ ከላይ ባለው 🔑 ምልክት ትክክለኛ API Key ያስገቡ።" +
                        if (detail.isNotBlank()) " ($detail)" else ""
                404 ->
                    "የተጠየቀው የ AI ሞዴል በአገልግሎት ላይ አልተገኘም (HTTP 404)።" +
                        if (detail.isNotBlank()) " ($detail)" else ""
                429 ->
                    "የ AI አገልግሎት የጥያቄ ገደብ ተሞልቷል (HTTP 429)። እባክዎ ከጥቂት ሰከንዶች በኋላ እንደገና ይሞክሩ።"
                in 500..599 ->
                    "የ Google AI ሰርቨር ለጊዜው በሥራ ተጠምዷል (HTTP ${error.statusCode})። እባክዎ ከጥቂት ጊዜ በኋላ እንደገና ይሞክሩ።"
                else ->
                    "የ AI ጥያቄ ስህተት (HTTP ${error.statusCode}): ${detail.ifBlank { "ያልታወቀ ስህተት" }}"
            }
            return UserFacingAiException(msg, error)
        }
        if (NetworkConnectivityHelper.isTransientNetworkThrowable(error)) {
            val isMobile = NetworkConnectivityHelper.isOnMobileData(appContext)
            return UserFacingAiException(
                NetworkConnectivityHelper.formatNetworkErrorAmharic(error, isMobile),
                error
            )
        }
        return if (error is Exception) error else Exception(error.message ?: "ያልታወቀ ስህተት", error)
    }

    private fun buildRestBody(
        contentsArray: JSONArray,
        systemInstructionText: String?,
        temperature: Double
    ): JSONObject {
        val genConfig = JSONObject().put("temperature", temperature)
        return JSONObject().apply {
            put("contents", contentsArray)
            if (!systemInstructionText.isNullOrBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstructionText)))
                )
            }
            put("generationConfig", genConfig)
        }
    }

    private suspend fun executeRestStreamWithRetry(
        apiKey: String,
        contentsArray: JSONArray,
        systemInstructionText: String?,
        temperature: Double,
        onChunk: (String) -> Unit
    ): String {
        val models = buildCandidateModels(getActiveModelId(), apiKey)
        var lastError: Throwable? = null
        val bodyStr = buildRestBody(contentsArray, systemInstructionText, temperature).toString()

        modelLoop@ for (modelId in models) {
            val url =
                "https://generativelanguage.googleapis.com/v1beta/models/$modelId:streamGenerateContent?alt=sse&key=$apiKey"

            for (attempt in 0..1) {
                val fullText = StringBuilder()
                var emittedAny = false
                try {
                    val activeClient = selectHttpClient(forceHttp1 = attempt > 0)
                    val request = Request.Builder()
                        .url(url)
                        .post(bodyStr.toRequestBody(jsonMediaType))
                        .build()

                    activeClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            val errBody = response.body?.string().orEmpty()
                            val code = response.code
                            throw RestHttpException(code, extractRestErrorMessage(errBody))
                        }

                        val bodyStream = response.body?.byteStream()
                            ?: throw IOException("ከአገልጋዩ ባዶ ምላሽ ተመልሷል።")

                        bodyStream.bufferedReader().use { reader ->
                            var line: String?
                            while (reader.readLine().also { line = it } != null) {
                                val l = line?.trim() ?: continue
                                if (l.startsWith("data:")) {
                                    val payload = l.removePrefix("data:").trim()
                                    if (payload.isNotEmpty() && payload != "[DONE]") {
                                        try {
                                            val json = JSONObject(payload)
                                            val candidates = json.optJSONArray("candidates")
                                            if (candidates != null && candidates.length() > 0) {
                                                val parts = candidates.getJSONObject(0)
                                                    .optJSONObject("content")
                                                    ?.optJSONArray("parts")
                                                if (parts != null) {
                                                    for (pIdx in 0 until parts.length()) {
                                                        val partObj = parts.optJSONObject(pIdx) ?: continue
                                                        if (partObj.optBoolean("thought", false)) continue
                                                        val chunk = partObj.optString("text", "")
                                                        if (chunk.isNotEmpty()) {
                                                            emittedAny = true
                                                            fullText.append(chunk)
                                                            onChunk(chunk)
                                                        }
                                                    }
                                                }
                                            }
                                        } catch (_: Exception) {
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val resultStr = fullText.toString()
                    if (resultStr.isNotBlank()) return resultStr
                    throw IOException("አገልጋዩ ባዶ ጽሑፍ መልሷል።")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: RestHttpException) {
                    lastError = e
                    Log.w(TAG, "Stream HTTP ${e.statusCode} on $modelId: ${e.serverDetail}")
                    if (emittedAny && fullText.isNotEmpty()) {
                        return fullText.toString()
                    }
                    when (e.statusCode) {
                        401, 403 -> break@modelLoop
                        404, 400 -> break // immediately try next candidate model
                        429, in 500..599 -> {
                            if (attempt == 0) {
                                delay(500L)
                                continue
                            }
                            break
                        }
                        else -> break
                    }
                } catch (e: Exception) {
                    lastError = e
                    Log.w(TAG, "Stream attempt $attempt failed on model $modelId: ${e.message}")
                    if (emittedAny && fullText.isNotEmpty()) {
                        return fullText.toString()
                    }
                    if (attempt == 0 && NetworkConnectivityHelper.isTransientNetworkThrowable(e)) {
                        client.connectionPool.evictAll()
                        http1Client.connectionPool.evictAll()
                        delay(400L)
                        continue
                    }
                    break
                }
            }
        }

        throw formatExceptionForUser(lastError ?: SocketTimeoutException("timeout"))
    }

    private suspend fun executeRestUnaryWithRetry(
        apiKey: String,
        contentsArray: JSONArray,
        systemInstructionText: String?,
        temperature: Double
    ): String {
        val models = buildCandidateModels(getActiveModelId(), apiKey)
        var lastError: Throwable? = null
        val bodyStr = buildRestBody(contentsArray, systemInstructionText, temperature).toString()

        modelLoop@ for (modelId in models) {
            val url =
                "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"

            for (attempt in 0..1) {
                try {
                    val activeClient = selectHttpClient(forceHttp1 = attempt > 0)
                    val request = Request.Builder()
                        .url(url)
                        .post(bodyStr.toRequestBody(jsonMediaType))
                        .build()

                    activeClient.newCall(request).execute().use { response ->
                        val responseBody = response.body?.string().orEmpty()
                        if (!response.isSuccessful) {
                            throw RestHttpException(response.code, extractRestErrorMessage(responseBody))
                        }

                        val parsed = parseResponseText(responseBody)
                        if (parsed.isNotBlank()) return parsed
                        throw IOException("አገልጋዩ ባዶ ምላሽ መልሷል።")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: RestHttpException) {
                    lastError = e
                    Log.w(TAG, "Unary HTTP ${e.statusCode} on $modelId: ${e.serverDetail}")
                    when (e.statusCode) {
                        401, 403 -> break@modelLoop
                        404, 400 -> break
                        429, in 500..599 -> {
                            if (attempt == 0) {
                                delay(500L)
                                continue
                            }
                            break
                        }
                        else -> break
                    }
                } catch (e: Exception) {
                    lastError = e
                    Log.w(TAG, "Unary attempt $attempt failed on model $modelId: ${e.message}")
                    if (attempt == 0 && NetworkConnectivityHelper.isTransientNetworkThrowable(e)) {
                        client.connectionPool.evictAll()
                        http1Client.connectionPool.evictAll()
                        delay(400L)
                        continue
                    }
                    break
                }
            }
        }

        throw formatExceptionForUser(lastError ?: SocketTimeoutException("timeout"))
    }

    private fun extractRestErrorMessage(errBody: String): String {
        return try {
            JSONObject(errBody).optJSONObject("error")?.optString("message").orEmpty().ifBlank { errBody.take(180) }
        } catch (_: Exception) {
            errBody.take(180)
        }
    }

    private fun canUseFirebaseAi(): Boolean {
        val ctx = appContext ?: return false
        return try {
            FirebaseApp.getApps(ctx).isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    private fun buildFirebaseContentFromParts(partsArray: JSONArray): Content {
        return content {
            for (i in 0 until partsArray.length()) {
                val part = partsArray.optJSONObject(i) ?: continue
                if (part.has("text")) {
                    text(part.getString("text"))
                } else if (part.has("inlineData")) {
                    val inline = part.getJSONObject("inlineData")
                    val mime = inline.optString("mimeType", "image/jpeg")
                    val b64 = inline.optString("data", "")
                    if (b64.isNotBlank()) {
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        if (mime.startsWith("image/")) {
                            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            if (bmp != null) {
                                image(bmp)
                            }
                        } else {
                            inlineData(bytes, mime)
                        }
                    }
                }
            }
        }
    }

    private suspend fun executeFirebaseStreamFallback(
        partsArray: JSONArray,
        systemInstructionText: String?,
        temperature: Float,
        timeoutMs: Long = 60_000L,
        onChunk: (String) -> Unit
    ): String {
        val models = buildFirebaseCandidateModels(getActiveModelId())
        var lastErr: Throwable? = null
        val promptContent = buildFirebaseContentFromParts(partsArray)
        val sysContent = systemInstructionText?.takeIf { it.isNotBlank() }?.let { txt ->
            content { text(txt) }
        }

        for (modelId in models) {
            val sb = StringBuilder()
            try {
                val model = Firebase.ai.generativeModel(
                    modelName = modelId,
                    generationConfig = generationConfig { this.temperature = temperature },
                    systemInstruction = sysContent
                )
                withTimeout(timeoutMs) {
                    model.generateContentStream(promptContent).collect { chunk ->
                        val t = chunk.text.orEmpty()
                        if (t.isNotEmpty()) {
                            sb.append(t)
                            onChunk(t)
                        }
                    }
                }
                if (sb.isNotBlank()) return sb.toString()
            } catch (e: TimeoutCancellationException) {
                lastErr = SocketTimeoutException("የአገልጋዩ ምላሽ ጊዜ አልፏል (${timeoutMs / 1000}s timeout)")
                Log.w(TAG, "Firebase AI stream timed out on $modelId")
                if (sb.isNotEmpty()) return sb.toString()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastErr = e
                Log.w(TAG, "Firebase AI stream failed on $modelId: ${e.message}")
                if (sb.isNotEmpty()) return sb.toString()
            }
        }
        throw buildFirebaseFailureException(lastErr)
    }

    private suspend fun executeFirebaseUnaryFallback(
        partsArray: JSONArray,
        systemInstructionText: String?,
        temperature: Float,
        timeoutMs: Long = 60_000L
    ): String {
        val models = buildFirebaseCandidateModels(getActiveModelId())
        var lastErr: Throwable? = null
        val promptContent = buildFirebaseContentFromParts(partsArray)
        val sysContent = systemInstructionText?.takeIf { it.isNotBlank() }?.let { txt ->
            content { text(txt) }
        }

        for (modelId in models) {
            try {
                val model = Firebase.ai.generativeModel(
                    modelName = modelId,
                    generationConfig = generationConfig { this.temperature = temperature },
                    systemInstruction = sysContent
                )
                val response = withTimeout(timeoutMs) {
                    model.generateContent(promptContent)
                }
                val text = response.text.orEmpty()
                if (text.isNotBlank()) return text
            } catch (e: TimeoutCancellationException) {
                lastErr = SocketTimeoutException("የአገልጋዩ ምላሽ ጊዜ አልፏል (${timeoutMs / 1000}s timeout)")
                Log.w(TAG, "Firebase AI unary timed out on $modelId")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastErr = e
                Log.w(TAG, "Firebase AI unary failed on $modelId: ${e.message}")
            }
        }
        throw buildFirebaseFailureException(lastErr)
    }

    private suspend fun executeStreamWithFallback(
        partsArray: JSONArray,
        systemInstructionText: String?,
        temperature: Double,
        timeoutMs: Long = 60_000L,
        onChunk: (String) -> Unit
    ): String {
        val apiKey = getSanitizedApiKey()
        val hasFirebase = canUseFirebaseAi()
        if (apiKey == null && !hasFirebase) {
            throw UserFacingAiException("እባክዎ ትክክለኛ የ Gemini API ቁልፍ (API Key) ያስገቡ።")
        }

        if (apiKey != null) {
            var emitted = false
            try {
                val contentsArray = JSONArray().put(JSONObject().put("parts", partsArray))
                return executeRestStreamWithRetry(apiKey, contentsArray, systemInstructionText, temperature) { chunk ->
                    emitted = true
                    onChunk(chunk)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (restErr: Exception) {
                if (!emitted && hasFirebase) {
                    Log.w(TAG, "REST stream failed (${restErr.message}), attempting Firebase AI Logic fallback")
                    return try {
                        executeFirebaseStreamFallback(partsArray, systemInstructionText, temperature.toFloat(), timeoutMs, onChunk)
                    } catch (_: Exception) {
                        throw formatExceptionForUser(restErr)
                    }
                }
                throw formatExceptionForUser(restErr)
            }
        }

        return executeFirebaseStreamFallback(partsArray, systemInstructionText, temperature.toFloat(), timeoutMs, onChunk)
    }

    private suspend fun executeUnaryWithFallback(
        partsArray: JSONArray,
        systemInstructionText: String?,
        temperature: Double,
        timeoutMs: Long = 60_000L
    ): String {
        val apiKey = getSanitizedApiKey()
        val hasFirebase = canUseFirebaseAi()
        if (apiKey == null && !hasFirebase) {
            throw UserFacingAiException("እባክዎ ትክክለኛ የ Gemini API ቁልፍ (API Key) ያስገቡ።")
        }

        if (apiKey != null) {
            try {
                val contentsArray = JSONArray().put(JSONObject().put("parts", partsArray))
                return executeRestUnaryWithRetry(apiKey, contentsArray, systemInstructionText, temperature)
            } catch (e: CancellationException) {
                throw e
            } catch (restErr: Exception) {
                if (hasFirebase) {
                    Log.w(TAG, "REST unary failed (${restErr.message}), attempting Firebase AI Logic fallback")
                    return try {
                        executeFirebaseUnaryFallback(partsArray, systemInstructionText, temperature.toFloat(), timeoutMs)
                    } catch (_: Exception) {
                        throw formatExceptionForUser(restErr)
                    }
                }
                throw formatExceptionForUser(restErr)
            }
        }

        return executeFirebaseUnaryFallback(partsArray, systemInstructionText, temperature.toFloat(), timeoutMs)
    }

    private fun buildFirebaseFailureException(lastErr: Throwable?): Exception {
        if (lastErr != null && NetworkConnectivityHelper.isTransientNetworkThrowable(lastErr)) {
            return formatExceptionForUser(lastErr)
        }
        val msg = lastErr?.localizedMessage.orEmpty()
        return if (msg.contains("API key", ignoreCase = true) ||
            msg.contains("AppCheck", ignoreCase = true) ||
            msg.contains("PERMISSION_DENIED", ignoreCase = true) ||
            msg.contains("UNAUTHENTICATED", ignoreCase = true)
        ) {
            UserFacingAiException(
                "የ Firebase AI ግንኙነት አልተፈቀደም ወይም API Key ያስፈልጋል። እባክዎ የ Gemini API Key በላይኛው 🔑 ምልክት ያስገቡ ወይም እንደገና ይሞክሩ። (${msg.take(140)})",
                lastErr
            )
        } else {
            UserFacingAiException(
                "የ AI አገልግሎት ምላሽ መስጠት አልቻለም: ${msg.ifBlank { "ያልታወቀ ስህተት" }}",
                lastErr
            )
        }
    }

    /**
     * 1. ውይይት (Discussion / Chat with real-time SSE streaming)
     */
    suspend fun chatDiscussionStream(
        userMessage: String,
        imageBase64List: List<String> = emptyList(),
        documentTexts: List<String> = emptyList(),
        historyContext: String = "",
        onChunk: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            prepareNetworkOrFail()?.let { return@withContext Result.failure(it) }

            val chatSystemPrompt = """
                $baseSystemInstruction
                
                ተግባርህ:
                - ከዳኛው/ከክለርኩ ጋር በጉዳዮች፣ በተያዙ ፍሬ ነገሮች፣ በጭብጦች፣ በማስረጃ ሚዛን እና በህግ ድንጋጌዎች ላይ በጥልቀት መወያየትና መመካከር ነው።
                - ተጠቃሚው በሚልክልህ ፎቶዎች እና ሰነዶች (PDF / ጽሑፍ) ላይ ያለውን ጽሑፍ አንብበህ ወይም በሚጽፍልህ ጽሑፍ መሠረት ተወያይ።
                - በውይይቱ ወቅት ተዛማጅ የሆኑ አስገዳጅ የሰበር ውሳኔዎችን (ቅጽና መዝገብ ቁጥር) እና ተዛማጅ የኢትዮጵያ ህጎችን በንቃት አጣቅስና ተንትን።
            """.trimIndent()

            val partsArray = JSONArray()
            if (historyContext.isNotBlank()) {
                partsArray.put(JSONObject().put("text", "የቀደመ የውይይት ወይም የሰነድ ዳራ:\n$historyContext\n\n"))
            }
            if (userMessage.isNotBlank()) {
                partsArray.put(JSONObject().put("text", userMessage))
            }
            documentTexts.forEachIndexed { index, docText ->
                partsArray.put(JSONObject().put("text", "--- የተያያዘ የሰነድ/ፋይል ጽሑፍ ${index + 1} ---\n$docText\n"))
            }
            imageBase64List.forEachIndexed { index, base64 ->
                partsArray.put(JSONObject().put("text", "--- የተያያዘ ሰነድ/ፎቶ ገጽ ${index + 1} ---"))
                partsArray.put(
                    JSONObject().put(
                        "inlineData", JSONObject()
                            .put("mimeType", "image/jpeg")
                            .put("data", base64)
                    )
                )
            }

            val text = executeStreamWithFallback(partsArray, chatSystemPrompt, 0.3, 60_000L, onChunk)

            Result.success(text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(formatExceptionForUser(e))
        }
    }

    suspend fun chatDiscussion(
        userMessage: String,
        imageBase64List: List<String> = emptyList(),
        documentTexts: List<String> = emptyList(),
        historyContext: String = ""
    ): Result<String> {
        val full = StringBuilder()
        return chatDiscussionStream(userMessage, imageBase64List, documentTexts, historyContext) { chunk ->
            full.append(chunk)
        }
    }

    /**
     * 2. መዝገብ (Case Drafting) - STRICTLY follows Judge Nuh Mohamed's 3 judicial writing templates
     */
    suspend fun analyzeCaseAndDraftDecisionStream(
        plaintiffImageBase64List: List<String>,
        defendantImageBase64List: List<String>,
        plaintiffDocTexts: List<String> = emptyList(),
        defendantDocTexts: List<String> = emptyList(),
        caseNumber: String = "",
        caseDateEth: String = "",
        scheduledDateEth: String = "",
        judges: List<String> = listOf("ኑህ መሀመድ"),
        customInstructions: String = "",
        judgmentType: com.example.data.model.JudgmentType = com.example.data.model.JudgmentType.APPEAL,
        styleLearningPrompt: String = "",
        onChunk: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            prepareNetworkOrFail()?.let { return@withContext Result.failure(it) }

            val effectiveCaseNo = if (caseNumber.isNotBlank()) caseNumber else "[መዝገብ ቁጥር]"
            val effectiveDate = if (caseDateEth.isNotBlank()) caseDateEth else "[ቀን]"
            val activeJudges = if (judges.isNotEmpty()) judges else listOf("ኑህ መሀመድ")
            val isMultiJudge = activeJudges.size > 1
            val judgesFormatted = activeJudges.joinToString("፣ ")
            val benchHeaderLine = if (isMultiJudge) "ዳኞች:- $judgesFormatted" else "ዳኛ:- $judgesFormatted"
            val scheduledJudgmentIntro = "መዝገቡ ለውሳኔ የተቀጠረ ሲሆን ተመርምሮ የሚከተለው ተወስኗል።"
            val scheduledRulingIntro = "መዝገቡ ለብይን የተቀጠረ ሲሆን ተመርምሮ የሚከተለው ተበይኗል።"
            val signatureFooter = when {
                activeJudges.size >= 3 -> "የማይነበብ የሶስቱም ዳኞች ፊርማ አለበት።"
                activeJudges.size == 2 -> "የማይነበብ የሁለቱም ዳኞች ፊርማ አለበት።"
                else -> "የማይነበብ የዳኛው ፊርማ አለበት።"
            }

            val sampleStyleGuideline = when (judgmentType) {
                com.example.data.model.JudgmentType.APPEAL -> """
                    [TEMPLATE A: የይግባኝ ውሳኔ (Appeal Judgment Style) - የናሙና መዋቅር]:

                    • Header:
                    የመ/ቁ:- $effectiveCaseNo
                    ቀን:- $effectiveDate
                    $benchHeaderLine
                    ይግባኝ ባይ፦ [ስም] (ጠበቃ ካለ፡- [ስም])
                    መልስ ሰጭ:- [ስም]
                    $scheduledJudgmentIntro

                    • Centered Bold Title:
                    [CENTER][BOLD] ፍ ር ድ

                    • Body Structure:
                    A. Start with: "ለዚህ ውሳኔ ምክንያት የሆነው ይግባኝ ባይ በቀን ... ባቀረቡት የይግባኝ አቤቱታ አማካኝነት ሲሆን ይዘቱም በአጭሩ..."
                    B. Next paragraph: "መልስ ሰጪ የይግባኝ አቤቱታው ደርሷቸው በቀን ... መልስ የሰጡ ሲሆን ይዘቱም በአጭሩ..."
                    C. Issue Framing: "የግራ ቀኙ የይግባኝ መከራከሪያዎች አጠር ባለ መልኩ ከላይ የሰፈረው ሲሆን፣ ፍርድ ቤቱም የቀረቡለትን መከራከሪያዎች ከህጉ ጋር በማገናዘብ 1. [ጭብጥ] የሚለውን ጭብጥ በመያዝ እንደሚከተለው ${if (isMultiJudge) "መርምረናል" else "መርምሯል"}።"
                    D. Legal Analysis: የስር ፍርድ ቤትን ውሳኔ፣ ፍሬ ነገሮችን እና አግባብነት ያላቸውን የኢትዮጵያ ሕግ ድንጋጌዎችና አስገዳጅ የሰበር ውሳኔዎችን በመተንተን ("ወደ ያዝነው ጭብጥ ስንመለስ... ከዚህ አንፃር... በመሆኑም... የሚከተለውን ${if (isMultiJudge) "ወስነናል" else "ተወስኗል"}።").

                    • Conclusion ([CENTER][BOLD] ው ሳ ኔ): Numbered orders:
                    1. የስር ፍርድ ቤት ውሳኔ መጽናቱን ወይም መሻሩን በፍ/ሥ/ሥ ሕግ አንቀፅ 348(1) ወይም 348(2) መሰረት አስቀምጥ።
                    2. ተከታይ የማስፈጸሚያ ወይም የመመለስ ትዕዛዝ ካለ አስቀምጥ።
                    3. "ግራ ቀኙ በዚህ ፍ/ቤት ላወጡት ወጪ የየራሳቸውን ይቻሉ ${if (isMultiJudge) "ብለናል" else "ተብሏል"}።"
                    4. "በውሳኔው ቅር የተሰኘ ይግባኝ መብት ነው።"
                    5. "በዚህ ችሎት የተሰጠ እግድ ካለ ተነስቷል።"
                    6. "መዝገቡ ተዘግቷል መዝገብ ቤት ይመለስ።"
                    [RIGHT][BOLD] $signatureFooter
                """.trimIndent()

                com.example.data.model.JudgmentType.DIRECT_SUIT -> """
                    [TEMPLATE B: የቀጥታ ውሳኔ (Direct Civil Judgment Style) - የናሙና መዋቅር]:

                    • Header:
                    የመ/ቁ፣ $effectiveCaseNo
                    ቀን፣ $effectiveDate
                    $benchHeaderLine
                    ከሳሾች፤ [ስም/ዝርዝር]
                    ተከሳሾች፤ [ስም/ዝርዝር]
                    $scheduledJudgmentIntro

                    • Centered Bold Title:
                    [CENTER][BOLD] ፍ ር ድ

                    • Body Structure:
                    A. Plaintiff claim & evidence list: "ለዚህ ውሳኔ ምክንያት የሆነው ከሳሽ በቀን ... ባቀረቡት ክስ አማካኝነት ሲሆን ይዘቱም በአጭሩ..." + "በማስረጃ ዝርዝር መግለጫም..."
                    B. Defendant(s) response: "ተከሳሾች ክሱ እንዲደርሳቸው ተደርጎ መልስ የሰጡ ሲሆን..."
                    C. Issue Framing: "የግራ ቀኙ መከራከሪያዎች እና ማስረጃዎች አጠር ባለመልኩ ከላይ የሰፈረው ሲሆን... 1. ... 2. ... የሚሉትን ጭብጦች በመያዝ እንደሚከተለው ${if (isMultiJudge) "መርምረናል" else "መርምሯል"}።"
                    D. Legal Reasoning: አግባብነት ያላቸውን የፍትሐብሔር ሕግ አንቀጾች፣ የፌዴራል ሰበር ሰሚ ችሎት አስገዳጅ የሕግ ትርጓሜ፣ የማስረዳት ሸክም (burden of proof) እና ርትዕ (equity) ሲያስፈልግ በመጥቀስ ("ወደ ያዝነው ጉዳይ ስንመለስ... ወደ ሌላኛው ጭብጥ ስንመጣ... በማለት የሚከተለውን ${if (isMultiJudge) "ወስነናል" else "ተወስኗል"}።").

                    • Conclusion ([CENTER][BOLD] ው ሳ ኔ):
                    1. የኃላፊነት፣ የገንዘብ/የካሳ መጠን፣ ውድቅ የተደረጉ ጥያቄዎች፣ የፍርድ ቤት ወጪና የጠበቃ ክፍያ ትዕዛዞችን በቁጥር አስቀምጥ።
                    2. "መዝገቡ ተዘግቷል፤ ወደ መዝገብ ቤት ይመለስ።"
                    [RIGHT][BOLD] $signatureFooter
                """.trimIndent()

                com.example.data.model.JudgmentType.RULING -> """
                    [TEMPLATE C: ብይን (Preliminary Objections / Decree Style) - የናሙና መዋቅር]:

                    • Header:
                    የመ/ቁ፦ $effectiveCaseNo
                    ቀን፦ $effectiveDate
                    $benchHeaderLine
                    ከሳሽ፤ [ስም]
                    ተከሳሾች፤ [ስም]
                    $scheduledRulingIntro

                    • Centered Bold Title:
                    [CENTER][BOLD] ብ ይ ን

                    • Body Structure:
                    A. Brief summary of the suit: "ለዚህ ብይን ምክንያት የሆነው ከሳሽ በቀን ... ባቀረቡት ክስ፤ ሲሆን ይዘቱም በአጭሩ..."
                    B. Summary of preliminary objections: "ተከሳሾች ክሱ እንዲደርሳቸው ተደርጎ መልስ የሰጡ ሲሆን የመጀመሪያ ደረጃ መቃወሚያ አቅርበዋል..."
                    C. Issue Framing: "የግራ ቀኙ የመጀመሪያ ደረጃ መቃወሚያ መከራከሪያዎች አጠር ባለመልኩ ከላይ የሰፈረው ሲሆን፣ ፍርድ ቤቱ የግራ ቀኙን ክስና የመጀመሪያ ደረጃ መቃወሚያ መርምሮ የሚከተለውን ጭብጥ ይዟል፤ 1. ... 2. ... የሚሉትን ጭብጦች በመያዝ እንደሚከተለው ${if (isMultiJudge) "መርምረናል" else "መርምሯል"}።"
                    D. Procedural & Jurisdictional Analysis: የዳኝነት ሥልጣን (jurisdiction)፣ የክሶች አለመጣጣም (misjoinder)፣ የዳኝነት ክፍያ (court fees) ወይም አግባብነት ያላቸውን አዋጆችና የፍ/ሥ/ሥ ሕግ አንቀፅ 244 በመጥቀስ ("የመጀመሪያውን ጭብጥ በተመለከተ... ወደ ሁለተኛው ጭብጥ ስንመለስ... በማለት ተበይኗል።").

                    • Conclusion ([CENTER][BOLD] ት ዕ ዛ ዝ):
                    1. የሥነ-ሥርዓት ትዕዛዞችን በቁጥር አስቀምጥ (ለምሳሌ በአንቀፅ 244(2) መሰረት መዘጋቱን ወይም መቀጠሉን፣ የመብት መጠበቅ፣ ወጪና ኪሳራ፣ የይግባኝ መብት)።
                    2. "መዝገቡ ተዘግቷል መዝገብ ቤት ይመለስ።"
                    [RIGHT][BOLD] $signatureFooter
                """.trimIndent()
            }

            val strictLayoutAndSourceDirective = """
                [እጅግ ጥብቅ እና የማይጣስ ትዕዛዝ — STRICT SAMPLE CLONING, SOURCE USAGE & LAYOUT ALIGNMENT]:
                1. [የተጫኑ ናሙናዎች ቅድሚያ (Uploaded Samples Override Generic Style)]:
                   ከታች በArchives የተጫኑ የመማሪያ መዝገቦች ከቀረቡልህ፣ የዳኛ ኑህ መሀመድን ትክክለኛ የአጻጻፍ ስልት፣ የመግቢያ አረፍተ ነገር፣ ስርዓተ ነጥብ (:- / ፦ / ፣ / ፤)፣ የቃላት ምርጫ፣ የመሸጋገሪያ ሐረጎች እና የፍርድ/ትዕዛዝ አሰጣጥ ልክ እንደተጫኑት ናሙናዎች ቃል በቃል በሚመስል መልኩ ገልብጠህ ተከተል። በራስህ አዲስ/የተለመደ የAI አጻጻፍ በፍጹም አትቀይረው!
                2. [ተመሳሳይ ጉዳይ ሲያጋጥም እንደ ምንጭ (Use Uploaded Cases as Legal & Structural Source)]:
                   ለመማሪያ ከተጫኑት መዝገቦች መካከል ከአሁኑ ጉዳይ ጋር የሚመሳሰል ክርክር፣ ጭብጥ፣ የሕግ ድንጋጌ ወይም የውሳኔ አካሄድ ካለ፣ ያንን የተጫነ መዝገብ በጥልቀት አጥንተህ እንደ ዋና ምንጭ (Primary Source Precedent) በመውሰድ የጭብጥ አያያዙን፣ የሕግ ትንተናውንና የውሳኔ ፍሰቱን ለአዲሱ መዝገብ ባለጉዳዮች፣ መረጃዎችና ፍሬ ነገሮች አስማምተህ ተጠቀምበት (ነገር ግን የአዲሱን መዝገብ ባለጉዳዮች ስም፣ የመ/ቁ፣ ቀንና እውነተኛ ፍሬ ነገር አታዛባ)።
                3. [የአሰላለፍ እና የFont Style ጥብቅ ትዕዛዝ — Middle/Center, Left, Right & Bold]:
                   - ለመማሪያ የተጫኑት ናሙናዎች ያላቸውን የአሰላለፍ (Layout Profile) በጥብቅ ተከተል።
                   - የመስመሩን አሰላለፍ ለመወሰን በመስመሩ መጀመሪያ ላይ እነዚህን ትክክለኛ ምልክቶች ተጠቀም:
                     • [CENTER][BOLD] — መሃል/መካከለኛ ርዕሶች (ለምሳሌ ፍ ር ድ፣ ው ሳ ኔ፣ ብ ይ ን፣ ት ዕ ዛ ዝ ወይም በናሙናው መሃል የሆኑ ርዕሶች)
                     • [RIGHT] (ወይም [RIGHT][BOLD]) — በናሙናው በቀኝ በኩል የተጻፉ የራስጌ መረጃዎች (ቀን/የመ/ቁ በቀኝ ከሆኑ) እና የዳኛ/ዳኞች ፊርማ መስመሮች
                     • [LEFT] — በናሙናው በግራ በኩል የተጻፉ ራስጌዎች፣ የተከራካሪዎች ዝርዝር እና በቁጥር የተዘረዘሩ ትዕዛዞች
                     • [JUSTIFY] — ዋና የክርክር እና የህግ ትንተና አንቀጾች (በናሙናው መሰረት የተስተካከለ/ግራ አቀማመጥ)
                   - Markdown ምልክቶችን (** ወይም ## ወይም ###) በፍጹም አትጠቀም!
                4. [የተሰጡ መረጃዎች]:
                   - ዳኛ/ዳኞች: $judgesFormatted (${if (isMultiJudge) "በ${activeJudges.size} ዳኞች ችሎት" else "በአንድ ዳኛ ችሎት"})
                   - የመዝገብ ቁጥር: $effectiveCaseNo
                   - የውሳኔው/የብይኑ ቀን: $effectiveDate
            """.trimIndent()

            val systemPrompt = """
                $baseSystemInstruction
                
                አንተ የዳኛ ኑህ መሀመድ የሐረሪ ክልል ከፍተኛ ፍርድ ቤት ከፍተኛ ረዳት ዳኛ ነህ።
                የተያያዙትን የከሳሽ/ይግባኝ ባይ እና የተከሳሽ/መልስ ሰጪ ማስረጃዎች፣ ፎቶዎች፣ የሰነድ ጽሑፎች እና የዳኛውን መመሪያ በጥልቀት መርምረህ ሙሉ ፍርድ ወይም ብይን ረቂቅ አዘጋጅ።
                
                $strictLayoutAndSourceDirective
                
                ${if (styleLearningPrompt.isNotBlank()) styleLearningPrompt else ""}
                
                $sampleStyleGuideline
            """.trimIndent()

            val partsArray = JSONArray()
            val caseHeader = buildString {
                append("=== መዝገብ መረጃ ===\n")
                append("የመዝገብ ቁጥር: $effectiveCaseNo\n")
                append("የውሳኔው/የብይኑ ቀን (በኢ.ዘ.አ): $effectiveDate\n")
                append("ዳኛ / ዳኞች (${if (isMultiJudge) "በ${activeJudges.size} ዳኞች ችሎት" else "በአንድ ዳኛ ችሎት"}): $judgesFormatted\n")
                append("የመዝገቡ ዓይነት: ${judgmentType.labelAmharic}\n")
                if (customInstructions.isNotBlank()) {
                    append("የዳኛው ልዩ መመሪያ/ትዕዛዝ: $customInstructions\n")
                }
                append("\n")
            }
            partsArray.put(JSONObject().put("text", caseHeader))

            plaintiffDocTexts.forEachIndexed { i, txt ->
                partsArray.put(JSONObject().put("text", "--- የከሳሽ/ይግባኝ ባይ ሰነድ ጽሑፍ ${i + 1} ---\n$txt\n"))
            }
            plaintiffImageBase64List.forEachIndexed { index, base64 ->
                partsArray.put(JSONObject().put("text", "--- የከሳሽ/ይግባኝ ባይ ክስ ፎቶ ${index + 1} ---"))
                partsArray.put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", base64)))
            }
            defendantDocTexts.forEachIndexed { i, txt ->
                partsArray.put(JSONObject().put("text", "--- የተከሳሽ/መልስ ሰጪ ሰነድ ጽሑፍ ${i + 1} ---\n$txt\n"))
            }
            defendantImageBase64List.forEachIndexed { index, base64 ->
                partsArray.put(JSONObject().put("text", "--- የተከሳሽ/መልስ ሰጪ መልስ ፎቶ ${index + 1} ---"))
                partsArray.put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", base64)))
            }

            val promptFinal =
                "እባክህ ከላይ የቀረቡትን የግራ ቀኝ ሰነዶችና ለመማሪያ ከተጫኑ የArchives ናሙናዎች የተገኘውን ስልት፣ አቀማመጥ ([CENTER]/[LEFT]/[RIGHT]/[JUSTIFY]/[BOLD]) እና ተመሳሳይ የጉዳይ ምንጭ በጥብቅ በመከተል በተመረጠው የ${judgmentType.labelAmharic} ቅጽ መሰረት የተሟላ የፍርድ/ብይን ረቂቅ አዘጋጅተህ አቅርብ።"
            partsArray.put(JSONObject().put("text", promptFinal))

            val text = executeStreamWithFallback(partsArray, systemPrompt, 0.18, 90_000L, onChunk)

            Result.success(text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(formatExceptionForUser(e))
        }
    }

    suspend fun analyzeCaseAndDraftDecision(
        plaintiffImageBase64List: List<String>,
        defendantImageBase64List: List<String>,
        plaintiffDocTexts: List<String> = emptyList(),
        defendantDocTexts: List<String> = emptyList(),
        caseNumber: String = "",
        caseDateEth: String = "",
        scheduledDateEth: String = "",
        judges: List<String> = listOf("ኑህ መሀመድ"),
        customInstructions: String = "",
        judgmentType: com.example.data.model.JudgmentType = com.example.data.model.JudgmentType.APPEAL,
        styleLearningPrompt: String = ""
    ): Result<String> {
        val full = StringBuilder()
        return analyzeCaseAndDraftDecisionStream(
            plaintiffImageBase64List,
            defendantImageBase64List,
            plaintiffDocTexts,
            defendantDocTexts,
            caseNumber,
            caseDateEth,
            scheduledDateEth,
            judges,
            customInstructions,
            judgmentType,
            styleLearningPrompt
        ) { chunk ->
            full.append(chunk)
        }
    }

    /**
     * 2B. የውሳኔ ረቂቅ ማሻሻያ (Refines an existing draft based on judicial instruction/discussion)
     */
    suspend fun refineDraftStream(
        existingDraft: String,
        judgeInstruction: String,
        caseNumber: String = "",
        caseDateEth: String = "",
        scheduledDateEth: String = "",
        judges: List<String> = listOf("ኑህ መሀመድ"),
        judgmentType: com.example.data.model.JudgmentType = com.example.data.model.JudgmentType.APPEAL,
        styleLearningPrompt: String = "",
        onChunk: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            prepareNetworkOrFail()?.let { return@withContext Result.failure(it) }

            val judgesFormatted = if (judges.isNotEmpty()) judges.joinToString("፣ ") else "ኑህ መሀመድ"

            val refinePrompt = """
                $baseSystemInstruction
                
                ተግባርህ:
                አንተ የዳኛ ኑህ መሀመድ ከፍተኛ ረዳት ዳኛ ነህ። ከዳኛው የተሰጠህን ቀጥተኛ የውይይት ማሻሻያ መመሪያ (Refinement Instruction) መሠረት በማድረግ ቀደም ሲል የተዘጋጀውን የውሳኔ/የብይን ረቂቅ አሻሽለህ፣ አርመህ እና አሟልተህ ሙሉውን ረቂቅ አቅርብ።
                
                [አስገዳጅ ህጎች]:
                1. በረቂቁ አናት ላይ "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት" የሚል ሎጎ ወይም ርዕስ በፍጹም እንዳትጽፍ!
                2. የተመረጠውን የ${judgmentType.labelAmharic} ቅጽ፣ የተጫኑ ናሙናዎችን የአጻጻፍ ስልት እና የገጽ አሰላለፍ ([CENTER], [LEFT], [RIGHT], [JUSTIFY], [BOLD]) ሙሉ በሙሉ ጠብቅ።
                3. ዳኞች: $judgesFormatted | የመ/ቁ: ${caseNumber.ifBlank { "[መዝገብ ቁጥር]" }} | የውሳኔው/የብይኑ ቀን: ${caseDateEth.ifBlank { "[ቀን]" }}
                4. ዳኛው እንዲጨመር፣ እንዲቀነስ ወይም እንዲሻሻል ያዘዙትን ፍሬ ነገር፣ የህግ ነጥብ፣ ትንተና ወይም የውሳኔ ክፍል ከተጫኑት የመማሪያ ናሙናዎች ምንጭ ጋር በማገናዘብ አዋህድ።
                5. Markdown ምልክቶች (** ወይም ##) ሳትጠቀም በቀጥታ የተሟላውን የተሻሻለ የፍርድ/የብይን ረቂቅ ብቻ ጻፍ።
                
                ${if (styleLearningPrompt.isNotBlank()) styleLearningPrompt else ""}
            """.trimIndent()

            val partsArray = JSONArray()
            partsArray.put(JSONObject().put("text", "=== ቀደም ሲል የተዘጋጀው ረቂቅ ===\n$existingDraft\n\n"))
            partsArray.put(
                JSONObject().put(
                    "text",
                    "=== የዳኛው የማሻሻያ መመሪያ/አስተያየት ===\n$judgeInstruction\n\nእባክህ ይህንን መመሪያ ተግባራዊ በማድረግ የተጫኑትን ናሙናዎች የአጻጻፍና የአሰላለፍ ስልት ሳትለቅ የተሟላውን የተሻሻለ ረቂቅ አቅርብ።"
                )
            )

            val text = executeStreamWithFallback(partsArray, refinePrompt, 0.18, 60_000L, onChunk)

            Result.success(text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(formatExceptionForUser(e))
        }
    }

    /**
     * 2C. Extract text from scanned PDF images for Archives Style Learning import
     */
    suspend fun extractTextFromScannedPdfImages(
        imageBase64List: List<String>
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            prepareNetworkOrFail()?.let { return@withContext Result.failure(it) }
            if (imageBase64List.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("ምንም ገጽ አልተገኘም።"))
            }

            val partsArray = JSONArray()
            partsArray.put(
                JSONObject().put(
                    "text",
                    "የሚከተሉትን የፍርድ ቤት ሰነድ ገጾች ጽሑፍ በትክክል በአማርኛ አንብበህ ያለምንም ተጨማሪ ማብራሪያ ሙሉ ጽሑፉን ብቻ አውጣ።"
                )
            )
            imageBase64List.forEach { b64 ->
                partsArray.put(
                    JSONObject().put(
                        "inlineData", JSONObject()
                            .put("mimeType", "image/jpeg")
                            .put("data", b64)
                    )
                )
            }

            val text = executeUnaryWithFallback(partsArray, null, 0.1, 60_000L).trim()

            Result.success(text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(formatExceptionForUser(e))
        }
    }

    /**
     * 3. ሰነድ ማጠቃለያ (Summarizer with text or document/photos)
     */
    suspend fun summarizeLegalDocument(
        textInput: String,
        imageBase64List: List<String> = emptyList(),
        documentTexts: List<String> = emptyList()
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            prepareNetworkOrFail()?.let { return@withContext Result.failure(it) }

            val summarizerSystemPrompt = """
                $baseSystemInstruction
                
                ተግባርህ:
                የቀረበውን የህግ ሰነድ (ውል፣ የክስ ማመልከቻ፣ ምስክርነት፣ አዋጅ፣ የሰበር ውሳኔ ወይም ማንኛውም የፍርድ ቤት ሰነድ) በጥልቀት አንብበህ የተደራጀ ህጋዊ ማጠቃለያ ማዘጋጀት ነው።
                
                የማጠቃለያው መዋቅር:
                1. የሰነዱ ዓይነት እና ባለጉዳዮች/ተዋዋዮች (Document Type & Parties)
                2. ዋና ዋና ፍሬ ነገሮች እና ግዴታዎች (Key Facts & Core Obligations)
                3. አከራካሪ ነጥቦች እና የህግ ጭብጦች (Disputed Issues & Legal Points)
                4. ተዛማጅ የኢትዮጵያ ህጎች እና ድንጋጌዎች (Statutory References)
                5. አጭር የዳኝነት ማጠቃለያ እና ምክረ ሃሳብ (Judicial Summary)
            """.trimIndent()

            val partsArray = JSONArray()
            if (textInput.isNotBlank()) {
                partsArray.put(JSONObject().put("text", "የሚጠቃለለው ጽሑፍ:\n$textInput\n"))
            }
            documentTexts.forEachIndexed { i, txt ->
                partsArray.put(JSONObject().put("text", "--- የሚጠቃለለው ሰነድ ጽሑፍ ${i + 1} ---\n$txt\n"))
            }
            imageBase64List.forEachIndexed { index, base64 ->
                partsArray.put(JSONObject().put("text", "--- የሚጠቃለለው ሰነድ ገጽ ${index + 1} ---"))
                partsArray.put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", base64)))
            }

            val text = executeUnaryWithFallback(partsArray, summarizerSystemPrompt, 0.25, 60_000L)

            Result.success(text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(formatExceptionForUser(e))
        }
    }

    /**
     * 4. Online Search: Federal Cassation Decisions & All Ethiopian Laws
     */
    suspend fun searchCassationAndStatutes(
        query: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            prepareNetworkOrFail()?.let { return@withContext Result.failure(it) }

            val searchSystemPrompt = """
                $baseSystemInstruction
                
                ተግባርህ:
                የተጠየቀውን የህግ ጥያቄ ወይም ርዕሰ ጉዳይ መሰረት በማድረግ:
                1. አስገዳጅ የፌዴራል ጠቅላይ ፍርድ ቤት ሰበር ሰሚ ችሎት ውሳኔዎችን (ቅጽ፣ የሰበር መዝገብ ቁጥር፣ የውሳኔ ቀን፣ የተያዘው ጭብጥና የፍርድ ቤቱ የህግ ትርጉም) በዝርዝር ጥቀስ።
                2. ተዛማጅ የሆኑ የኢትዮጵያ ህጎችን (የፍትሐብሔር ህግ፣ የፍትሐብሔር ሥነ-ሥርዓት ህግ፣ የንግድ ህግ፣ አሰሪና ሰራተኛ አዋጅ፣ የወንጀል ህግ ወዘተ) ትክክለኛውን አንቀጽ እና ንዑስ አንቀጽ በመጥቀስ ተንትን።
                3. አቀራረብ:
                   - የሰበር ቅጽ እና መዝገብ ቁጥር
                   - የተያዘው ዋነኛ የህግ ጭብጥ
                   - የሰበር ሰሚ ችሎቱ አስገዳጅ የህግ ትርጉም
                   - ተዛማጅ የህግ አንቀጾች
                   - ተግባራዊ ትንተና እና ማብራሪያ
            """.trimIndent()

            val partsArray = JSONArray().put(JSONObject().put("text", query))

            val text = executeUnaryWithFallback(partsArray, searchSystemPrompt, 0.2, 60_000L)

            Result.success(text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(formatExceptionForUser(e))
        }
    }

    /**
     * 5. የድምፅ ጽሑፍ ቅየራ (Voice Input Transcription to Amharic Text)
     */
    suspend fun transcribeAudio(
        audioBase64: String,
        mimeType: String = "audio/mp4"
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            prepareNetworkOrFail()?.let { return@withContext Result.failure(it) }

            val transcriptionInstruction = """
                አንተ የኢትዮጵያ ህግ እና የአማርኛ ቋንቋ የድምፅ ቃላት መለያ (Accurate Amharic Legal Speech Transcriber) ነህ።
                የተላከውን የድምፅ ቅጂ በጥሞና አዳምጠህ ቃላቱን በሙሉ በትክክል ወደ አማርኛ ጽሑፍ ቀይረው።
                - የፍርድ ቤት፣ የክርክር፣ የዳኝነት፣ የህግ እና የሰው/ቦታ ስሞችን በትክክለኛ የፊደል አገባብ ጻፍ።
                - ሌላ ምንም ዓይነት መግቢያ፣ ሰላምታ፣ ጥቅስ ወይም ማብራሪያ ሳትጨምር የተነገረውን ቃል ብቻ በጽሑፍ መልስ።
            """.trimIndent()

            val partsArray = JSONArray()
            partsArray.put(
                JSONObject().put(
                    "inlineData", JSONObject()
                        .put("mimeType", mimeType)
                        .put("data", audioBase64)
                )
            )
            partsArray.put(
                JSONObject().put("text", "እባክህ የተነገረውን ድምፅ ወደ አማርኛ ጽሑፍ ቀይረህ የተነገረውን ጽሑፍ ብቻ አስቀምጥ።")
            )

            val transcribed = executeUnaryWithFallback(partsArray, transcriptionInstruction, 0.1, 60_000L).trim()

            Result.success(transcribed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(formatExceptionForUser(e))
        }
    }

    /**
     * 6. የድምፅ ውይይት (Full Voice Conversation in a single fast multimodal call!)
     */
    suspend fun processVoiceConversation(
        audioBase64: String,
        historyContext: String = "",
        mimeType: String = "audio/mp4"
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        try {
            prepareNetworkOrFail()?.let { return@withContext Result.failure(it) }

            val voiceSystemPrompt = """
                $baseSystemInstruction
                
                ተግባርህ:
                የተላከውን የዳኛውን/የተጠቃሚውን የድምፅ ቅጂ በጥሞና አዳምጠህ 2 ነገሮችን በአንድ ጊዜ አዘጋጅ:
                1. የተናገረውን ቃል በትክክል ወደ አማርኛ ጽሑፍ ቀይር (Exact Amharic Transcription)።
                2. እንደ ከፍተኛ ረዳት ዳኛ (Senior Judicial Law Clerk) የዳኝነት ማብራሪያ፣ ምክረ-ሃሳብ ወይም መልስ አዘጋጅ።
                
                መልስህን በትክክል በሚከተለው ፎርማት ብቻ አቅርብ:
                [የተናገሩት ቃል]: <የዳኛው የድምፅ ጽሑፍ እዚህ ይግባ>
                [የረዳት ዳኛው መልስ]: <የረዳት ዳኛው ምላሽ፣ የህግ ማጣቀሻና ማብራሪያ እዚህ ይግባ>
            """.trimIndent()

            val partsArray = JSONArray()
            if (historyContext.isNotBlank()) {
                partsArray.put(JSONObject().put("text", "የቀደመ የውይይት ዳራ:\n$historyContext\n\n"))
            }
            partsArray.put(
                JSONObject().put(
                    "inlineData", JSONObject()
                        .put("mimeType", mimeType)
                        .put("data", audioBase64)
                )
            )
            partsArray.put(
                JSONObject().put("text", "እባክህ የድምፅ ቅጂውን አዳምጠህ የተናገርኩትን ቃል ጽፈህ የዳኝነት መልስህን በፎርማቱ መሰረት አቅርብ።")
            )

            val fullText = executeUnaryWithFallback(partsArray, voiceSystemPrompt, 0.3, 60_000L).trim()

            val userSpeech = fullText.substringAfter("[የተናገሩት ቃል]:", "").substringBefore("[የረዳት ዳኛው መልስ]:").trim()
            val assistantReply = fullText.substringAfter("[የረዳት ዳኛው መልስ]:", "").trim()

            if (userSpeech.isNotBlank() && assistantReply.isNotBlank()) {
                Result.success(Pair(userSpeech, assistantReply))
            } else {
                val speech = if (userSpeech.isNotBlank()) userSpeech else "የተቀዳ የዳኛ ድምፅ"
                val reply = if (assistantReply.isNotBlank()) assistantReply else fullText
                Result.success(Pair(speech, reply))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(formatExceptionForUser(e))
        }
    }

    internal fun parseResponseText(responseBody: String): String {
        val json = JSONObject(responseBody)
        val candidates = json.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)
            if (part.optBoolean("thought", false)) continue
            if (part.has("text")) {
                sb.append(part.getString("text"))
            }
        }
        return sb.toString()
    }
}
