package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.AiModelOption
import com.example.data.CaseEntity
import com.example.data.CaseType
import com.example.data.RefinementMessage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

private const val TAG = "JudicialAiEngine"
private const val PRIMARY_TIMEOUT_MS = 45_000L
private const val FALLBACK_TIMEOUT_MS = 45_000L
private const val MAX_RETRIES = 3

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class JudicialAiEngine {

    private val okHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    private fun createFirebaseModel(modelOption: AiModelOption): GenerativeModel {
        val level = when (modelOption) {
            AiModelOption.ARGON -> ThinkingLevel.MEDIUM
            AiModelOption.HYDROGEN, AiModelOption.FLASH_38 -> ThinkingLevel.LOW
        }
        return Firebase.ai.generativeModel(
            modelName = modelOption.modelId,
            generationConfig = generationConfig {
                maxOutputTokens = 16384
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(JudicialPrompts.SYSTEM_INSTRUCTION) }
        )
    }

    private val fallbackFirebaseModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                maxOutputTokens = 16384
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content { text(JudicialPrompts.SYSTEM_INSTRUCTION) }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> executeFirebaseWithRetryAndFallback(
        primaryOption: AiModelOption,
        block: suspend (GenerativeModel) -> T
    ): T {
        val primaryModel = createFirebaseModel(primaryOption)
        var lastError: Exception? = null

        for (attempt in 0 until MAX_RETRIES) {
            currentCoroutineContext().ensureActive()
            try {
                return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = e
                Log.w(TAG, "Primary model ${primaryOption.modelId} timed out (attempt ${attempt + 1})", e)
                break
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e)) throw e
                lastError = e
                Log.w(TAG, "Transient failure on ${primaryOption.modelId} (attempt ${attempt + 1})", e)
                if (attempt < MAX_RETRIES - 1) {
                    delay(1200L * (1 shl attempt))
                }
            }
        }

        // Fallback to gemini-3.5-flash-lite (ThinkingLevel.MINIMAL)
        Log.w(TAG, "Falling back to gemini-3.5-flash-lite after error: ${lastError?.message}")
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackFirebaseModel) }
    }

    suspend fun testConnection(
        customApiKey: String,
        useCustomKey: Boolean,
        modelOption: AiModelOption
    ): Result<String> {
        val start = System.currentTimeMillis()
        return try {
            val reply = if (useCustomKey && customApiKey.isNotBlank()) {
                callCustomRestGenerate(
                    apiKey = customApiKey,
                    modelId = modelOption.modelId,
                    promptText = "ሰላም! የግንኙነት ፍተሻ ነው። በአንድ አጭር ዓረፍተ ነገር 'ግንኙነቱ ዝግጁ ነው' ብለህ መልስ።",
                    images = emptyList()
                )
            } else {
                executeFirebaseWithRetryAndFallback(modelOption) { model ->
                    model.generateContent(
                        "ሰላም! የግንኙነት ፍተሻ ነው። በአንድ አጭር ዓረፍተ ነገር 'ግንኙነቱ ዝግጁ ነው' ብለህ መልስ።"
                    ).text.orEmpty()
                }
            }
            val elapsed = System.currentTimeMillis() - start
            if (reply.isBlank()) {
                Result.failure(IllegalStateException("ሞዴሉ ባዶ ምላሽ መልሷል።"))
            } else {
                val modeLabel = if (useCustomKey && customApiKey.isNotBlank()) {
                    "የግል API Key"
                } else {
                    "Firebase AI Logic"
                }
                Result.success("$modeLabel (${modelOption.modelId}) ተገናኝቷል • ${elapsed}ms")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Connection test failed", e)
            Result.failure(IllegalStateException(toAmharicErrorMessage(e)))
        }
    }

    suspend fun runStep1Extraction(
        caseType: CaseType,
        fileNumber: String,
        ethiopianDate: String,
        judgesText: String,
        plaintiffLabel: String,
        defendantLabel: String,
        judgeDirection: String,
        plaintiffBitmaps: List<Bitmap>,
        defendantBitmaps: List<Bitmap>,
        customApiKey: String,
        useCustomKey: Boolean,
        modelOption: AiModelOption,
        onStreamProgress: (String) -> Unit
    ): String {
        val promptText = JudicialPrompts.buildStep1ExtractionPrompt(
            caseType = caseType,
            fileNumber = fileNumber,
            ethiopianDate = ethiopianDate,
            judgesText = judgesText,
            plaintiffLabel = plaintiffLabel,
            defendantLabel = defendantLabel,
            judgeDirection = judgeDirection,
            plaintiffCount = plaintiffBitmaps.size,
            defendantCount = defendantBitmaps.size
        )

        if (useCustomKey && customApiKey.isNotBlank()) {
            val combinedImages = buildList {
                addAll(plaintiffBitmaps)
                addAll(defendantBitmaps)
            }
            val result = callCustomRestGenerate(
                apiKey = customApiKey,
                modelId = modelOption.modelId,
                promptText = buildString {
                    appendLine(promptText)
                    appendLine()
                    appendLine("ማሳሰቢያ፡ የመጀመሪያዎቹ ${plaintiffBitmaps.size} ፎቶዎች የከሳሽ/ይግባኝ ባይ ክስ፣ ቀጣዮቹ ${defendantBitmaps.size} ፎቶዎች የተከሳሽ/መልስ ሰጪ መልስ ናቸው።")
                },
                images = combinedImages
            )
            onStreamProgress(result)
            return result
        }

        val multiModalContent: Content = content {
            text(promptText)
            if (plaintiffBitmaps.isNotEmpty()) {
                text("\n--- የከሳሽ / ይግባኝ ባይ የክስ ገጽ ፎቶዎች (${plaintiffBitmaps.size} ገጾች) ---")
                plaintiffBitmaps.forEachIndexed { index, bmp ->
                    text("የከሳሽ ገጽ ${index + 1}:")
                    image(bmp)
                }
            }
            if (defendantBitmaps.isNotEmpty()) {
                text("\n--- የተከሳሽ / መልስ ሰጪ የመልስ ገጽ ፎቶዎች (${defendantBitmaps.size} ገጾች) ---")
                defendantBitmaps.forEachIndexed { index, bmp ->
                    text("የተከሳሽ ገጽ ${index + 1}:")
                    image(bmp)
                }
            }
        }

        return executeFirebaseWithRetryAndFallback(modelOption) { model ->
            val sb = StringBuilder()
            model.generateContentStream(multiModalContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onStreamProgress(sb.toString())
                }
            }
            sb.toString().trim()
        }
    }

    suspend fun runStep2JudgmentDrafting(
        caseType: CaseType,
        fileNumber: String,
        ethiopianDate: String,
        judgesText: String,
        plaintiffLabel: String,
        defendantLabel: String,
        judgeDirection: String,
        step1Extraction: String,
        styleReferences: List<CaseEntity>,
        customApiKey: String,
        useCustomKey: Boolean,
        modelOption: AiModelOption,
        onStreamProgress: (String) -> Unit
    ): String {
        val promptText = JudicialPrompts.buildStep2DraftingPrompt(
            caseType = caseType,
            fileNumber = fileNumber,
            ethiopianDate = ethiopianDate,
            judgesText = judgesText,
            plaintiffLabel = plaintiffLabel,
            defendantLabel = defendantLabel,
            judgeDirection = judgeDirection,
            step1Extraction = step1Extraction,
            styleReferences = styleReferences
        )

        if (useCustomKey && customApiKey.isNotBlank()) {
            val result = callCustomRestGenerate(
                apiKey = customApiKey,
                modelId = modelOption.modelId,
                promptText = promptText,
                images = emptyList()
            )
            onStreamProgress(result)
            return result
        }

        return executeFirebaseWithRetryAndFallback(modelOption) { model ->
            val sb = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onStreamProgress(sb.toString())
                }
            }
            sb.toString().trim()
        }
    }

    suspend fun refineDraftWithChat(
        caseType: CaseType,
        currentDraft: String,
        step1Extraction: String,
        history: List<RefinementMessage>,
        userInstruction: String,
        customApiKey: String,
        useCustomKey: Boolean,
        modelOption: AiModelOption,
        onStreamProgress: (String) -> Unit
    ): String {
        val prompt = JudicialPrompts.buildRefinementPrompt(
            caseType = caseType,
            currentDraft = currentDraft,
            step1Extraction = step1Extraction,
            userInstruction = userInstruction
        )

        if (useCustomKey && customApiKey.isNotBlank()) {
            val result = callCustomRestGenerate(
                apiKey = customApiKey,
                modelId = modelOption.modelId,
                promptText = prompt,
                images = emptyList()
            )
            onStreamProgress(result)
            return result
        }

        val chatHistory = history.takeLast(6).map { msg ->
            content(role = if (msg.role == "model") "model" else "user") {
                text(msg.content)
            }
        }

        return executeFirebaseWithRetryAndFallback(modelOption) { model ->
            val chat = model.startChat(history = chatHistory)
            val sb = StringBuilder()
            chat.sendMessageStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onStreamProgress(sb.toString())
                }
            }
            sb.toString().trim()
        }
    }

    suspend fun transcribePdfPages(
        pages: List<Bitmap>,
        customApiKey: String,
        useCustomKey: Boolean,
        modelOption: AiModelOption
    ): String {
        if (useCustomKey && customApiKey.isNotBlank()) {
            return callCustomRestGenerate(
                apiKey = customApiKey,
                modelId = modelOption.modelId,
                promptText = JudicialPrompts.PDF_TRANSCRIPTION_PROMPT,
                images = pages
            )
        }

        val payload = content {
            text(JudicialPrompts.PDF_TRANSCRIPTION_PROMPT)
            pages.forEachIndexed { index, bitmap ->
                text("ገጽ ${index + 1}:")
                image(bitmap)
            }
        }

        return executeFirebaseWithRetryAndFallback(modelOption) { model ->
            val sb = StringBuilder()
            model.generateContentStream(payload).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) sb.append(delta)
            }
            sb.toString().trim()
        }
    }

    private suspend fun callCustomRestGenerate(
        apiKey: String,
        modelId: String,
        promptText: String,
        images: List<Bitmap>
    ): String = withContext(Dispatchers.IO) {
        val parts = JSONArray().apply {
            put(JSONObject().put("text", promptText))
            images.forEach { bmp ->
                val baos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 78, baos)
                val base64 = android.util.Base64.encodeToString(
                    baos.toByteArray(),
                    android.util.Base64.NO_WRAP
                )
                put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", "image/jpeg")
                            .put("data", base64)
                    )
                )
            }
        }

        val bodyJson = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", JudicialPrompts.SYSTEM_INSTRUCTION)))
            )
            put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            put("generationConfig", JSONObject().put("maxOutputTokens", 16384))
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
        var lastException: Exception? = null

        for (attempt in 0 until MAX_RETRIES) {
            currentCoroutineContext().ensureActive()
            val request = Request.Builder()
                .url(url)
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            try {
                okHttpClient.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        val json = JSONObject(rawBody)
                        val candidates = json.optJSONArray("candidates")
                        val contentObj = candidates?.optJSONObject(0)?.optJSONObject("content")
                        val respParts = contentObj?.optJSONArray("parts")
                        val textOut = buildString {
                            if (respParts != null) {
                                for (i in 0 until respParts.length()) {
                                    append(respParts.optJSONObject(i)?.optString("text").orEmpty())
                                }
                            }
                        }.trim()
                        if (textOut.isBlank()) {
                            throw IllegalStateException("ሞዴሉ ባዶ ምላሽ መልሷል።")
                        }
                        return@withContext textOut
                    }

                    val code = response.code
                    if ((code == 429 || code == 503 || code == 504) && attempt < MAX_RETRIES - 1) {
                        lastException = IllegalStateException("HTTP $code: $rawBody")
                        delay(1200L * (1 shl attempt))
                    } else {
                        throw IllegalStateException("የAPI ስህተት ($code): ${extractRestErrorMessage(rawBody)}")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastException = e
                if (attempt < MAX_RETRIES - 1 && (e.message?.contains("429") == true || e.message?.contains("503") == true)) {
                    delay(1200L * (1 shl attempt))
                } else {
                    throw e
                }
            }
        }
        throw lastException ?: IllegalStateException("ያልታወቀ የግንኙነት ስህተት ተከስቷል።")
    }

    private fun extractRestErrorMessage(rawBody: String): String {
        return runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault(rawBody.take(180))
    }

    fun toAmharicErrorMessage(e: Throwable): String {
        val msg = e.message.orEmpty()
        val lower = msg.lowercase()
        return when {
            e is TimeoutCancellationException || "timeout" in lower || "deadline" in lower ->
                "የጥያቄው ጊዜ አልቋል። የፎቶዎችን ብዛት ይቀንሱ ወይም እንደገና ይሞክሩ።"
            "429" in lower || "quota" in lower || "resource_exhausted" in lower || "rate limit" in lower ->
                "የአገልግሎት ኮታ (429) ለጊዜው ሞልቷል። እባክዎ ትንሽ ቆይተው ይሞክሩ።"
            "503" in lower || "overloaded" in lower || "unavailable" in lower ->
                "የGemini አገልጋይ ለጊዜው ተጨናንቋል (503)። እባክዎ እንደገና ይሞክሩ።"
            "401" in lower || "403" in lower || "api key" in lower || "permission" in lower ->
                "የማረጋገጫ ወይም የAPI Key ችግር ተከስቷል ($msg)።"
            "unknownhost" in lower || "connect" in lower || "network" in lower ->
                "የኢንተርኔት ግንኙነት የለም። መረጃዎ በስልኩ ላይ ተቀምጧል፤ መስመር ሲኖር ይሞክሩ።"
            msg.isNotBlank() -> "ስህተት ተከስቷል፡ $msg"
            else -> "ያልታወቀ ስህተት ተከስቷል። እባክዎ እንደገና ይሞክሩ።"
        }
    }
}
