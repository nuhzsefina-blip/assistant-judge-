package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.AiModelOption
import com.example.data.AttachedDocumentFile
import com.example.data.CaseEntity
import com.example.data.CaseTriageResult
import com.example.data.CaseType
import com.example.data.GroundedSource
import com.example.data.RefinementMessage
import com.example.data.SemanticArchiveMatch
import com.example.data.TriageChecklistItem
import com.example.data.VoiceCommandAction
import com.example.data.VoiceCommandResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GroundingMetadata
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.SpeechMetadata
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.Voice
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
import java.io.File
import java.util.concurrent.TimeUnit

private const val TAG = "JudicialAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val DRAFTING_TIMEOUT_MS = 95_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_SAME_MODEL_ATTEMPTS = 2
private const val STREAM_UI_THROTTLE_MS = 85L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val IMMEDIATE_FAILOVER_HTTP_REGEX = Regex("\\b(?:400|403|404)\\b")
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

data class CompanionChatReply(
    val text: String,
    val sources: List<GroundedSource> = emptyList(),
    val searchSuggestionHtml: String = ""
)

class JudicialAiEngine {

    private val okHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    private fun normalizeModelId(modelId: String): String =
        if (modelId == "gemini-4-argon") AiModelOption.CARBON.modelId else modelId

    private fun thinkingLevelFor(modelOption: AiModelOption): ThinkingLevel = when (modelOption) {
        AiModelOption.CARBON -> ThinkingLevel.MEDIUM
        AiModelOption.HYDROGEN, AiModelOption.FLASH_38 -> ThinkingLevel.LOW
        AiModelOption.FLASH_LITE_35 -> ThinkingLevel.MINIMAL
    }

    private fun restThinkingLevelName(modelId: String): String = when (normalizeModelId(modelId)) {
        "gemini-4-carbon" -> "MEDIUM"
        "gemini-3.5-flash-lite" -> "MINIMAL"
        else -> "LOW"
    }

    private fun createFirebaseModel(
        modelOption: AiModelOption,
        systemInstructionText: String = JudicialPrompts.SYSTEM_INSTRUCTION,
        tools: List<Tool>? = null
    ): GenerativeModel {
        val level = thinkingLevelFor(modelOption)
        return Firebase.ai.generativeModel(
            modelName = modelOption.modelId,
            generationConfig = generationConfig {
                maxOutputTokens = 16384
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            tools = tools,
            systemInstruction = content { text(systemInstructionText) }
        )
    }

    private fun isNetworkOfflineError(e: Throwable): Boolean {
        if (e is java.net.UnknownHostException || e is java.net.ConnectException) return true
        val lower = e.message.orEmpty().lowercase()
        return "unknownhost" in lower ||
            "unable to resolve host" in lower ||
            "failed to connect" in lower ||
            "no address associated" in lower ||
            "network is unreachable" in lower
    }

    private fun isAppCheckFailure(e: Throwable): Boolean {
        val lower = e.message.orEmpty().lowercase()
        return "app check" in lower || "appcheck" in lower
    }

    private fun isInvalidApiKeyError(rawMessage: String): Boolean {
        val lower = rawMessage.lowercase()
        return "api key not valid" in lower ||
            "api_key_invalid" in lower ||
            "invalid api key" in lower
    }

    private fun isTransientRetryable(e: Throwable): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        val lower = e.message.orEmpty().lowercase()
        if (isAppCheckFailure(e)) return false
        return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(lower) ||
            TRANSIENT_SERVER_ERROR_PHRASES.any { it in lower }
    }

    private fun shouldAdvanceToNextModel(e: Throwable): Boolean {
        if (isAppCheckFailure(e) || isNetworkOfflineError(e)) return false
        if (e is TimeoutCancellationException || e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) return true
        val lower = e.message.orEmpty().lowercase()
        return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(lower) ||
            IMMEDIATE_FAILOVER_HTTP_REGEX.containsMatchIn(lower) ||
            TRANSIENT_SERVER_ERROR_PHRASES.any { it in lower } ||
            "not found" in lower ||
            "no longer available" in lower ||
            "billing" in lower ||
            "ባዶ ምላሽ" in lower
    }

    private fun candidateModelSequence(primaryOption: AiModelOption): List<AiModelOption> = buildList {
        add(primaryOption)
        if (primaryOption != AiModelOption.HYDROGEN) {
            add(AiModelOption.HYDROGEN)
        }
        add(AiModelOption.FLASH_LITE_35)
    }.distinct()

    private suspend fun <T> executeFirebaseWithRetryAndFallback(
        primaryOption: AiModelOption,
        systemInstructionText: String = JudicialPrompts.SYSTEM_INSTRUCTION,
        tools: List<Tool>? = null,
        timeoutMs: Long = PRIMARY_TIMEOUT_MS,
        block: suspend (GenerativeModel) -> T
    ): T {
        val candidates = candidateModelSequence(primaryOption)
        var lastError: Exception? = null

        for (candidate in candidates) {
            val model = createFirebaseModel(candidate, systemInstructionText, tools)
            for (attempt in 0 until MAX_SAME_MODEL_ATTEMPTS) {
                currentCoroutineContext().ensureActive()
                try {
                    return withTimeout(timeoutMs) { block(model) }
                } catch (e: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    lastError = e
                    Log.w(TAG, "Model ${candidate.modelId} timed out", e)
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    if (isNetworkOfflineError(e) || isAppCheckFailure(e)) throw e
                    val retrySame = isTransientRetryable(e) && attempt < MAX_SAME_MODEL_ATTEMPTS - 1
                    if (retrySame) {
                        Log.w(TAG, "Transient failure on ${candidate.modelId}, retrying shortly: ${e.message}")
                        delay(550L * (attempt + 1))
                        continue
                    }
                    if (shouldAdvanceToNextModel(e)) {
                        Log.w(TAG, "Advancing past ${candidate.modelId} due to: ${e.message}")
                        break
                    }
                    throw e
                }
            }
        }

        // If Google Search tool itself caused quota/billing/tool errors, degrade gracefully without search tool
        if (!tools.isNullOrEmpty() && lastError?.let { !isAppCheckFailure(it) && !isNetworkOfflineError(it) } == true) {
            Log.w(TAG, "Retrying without Google Search tool after grounded failure: ${lastError.message}")
            val plainFallbackOptions = listOf(AiModelOption.HYDROGEN, AiModelOption.FLASH_LITE_35)
            for (fallbackOption in plainFallbackOptions) {
                try {
                    val plainModel = createFirebaseModel(fallbackOption, systemInstructionText, tools = null)
                    return withTimeout(maxOf(FALLBACK_TIMEOUT_MS, timeoutMs)) { block(plainModel) }
                } catch (e: CancellationException) {
                    if (e !is TimeoutCancellationException) throw e
                    lastError = e
                } catch (e: Exception) {
                    lastError = e
                    Log.w(TAG, "Plain fallback ${fallbackOption.modelId} failed: ${e.message}")
                }
            }
        }

        throw lastError ?: IllegalStateException("ከGemini ጋር መገናኘት አልተቻለም።")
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

    suspend fun findMatchingArchivePrecedents(
        caseType: CaseType,
        fileNumber: String,
        plaintiffNotes: String,
        defendantNotes: String,
        witnessNotes: String,
        judgeDirection: String,
        plaintiffBitmaps: List<Bitmap>,
        defendantBitmaps: List<Bitmap>,
        witnessBitmaps: List<Bitmap>,
        plaintiffDocs: List<AttachedDocumentFile>,
        defendantDocs: List<AttachedDocumentFile>,
        witnessDocs: List<AttachedDocumentFile>,
        candidates: List<CaseEntity>,
        customApiKey: String = "",
        useCustomKey: Boolean = false
    ): List<MatchedArchivePrecedent> {
        if (candidates.isEmpty()) return emptyList()
        // Fast path: if only 1-3 archive candidates exist, include them directly without a blocking extra AI call.
        if (candidates.size <= 3) {
            return candidates.mapIndexed { idx, entity ->
                MatchedArchivePrecedent(
                    case = entity,
                    relevanceScore = (86 - idx * 6).coerceAtLeast(65),
                    reasonAmharic = "ከመዝገብ ቤት በተገኘ ቀጥተኛ ማዛመጃ የተመረጠ"
                )
            }
        }

        val allDocs = plaintiffDocs + defendantDocs + witnessDocs
        val docsTextSnippet = buildString {
            allDocs.filter { !it.isPdf && it.extractedText.isNotBlank() }
                .take(3)
                .forEach { d ->
                    appendLine("[${d.fileName}]: ${d.extractedText.take(900)}")
                }
        }.trim()

        val keyImages = buildList {
            addAll(plaintiffBitmaps.take(2))
            addAll(defendantBitmaps.take(1))
            addAll(witnessBitmaps.take(1))
        }
        val keyPdfs = withContext(Dispatchers.IO) {
            allDocs.filter { it.isPdf }.take(2).mapNotNull { doc ->
                val f = File(doc.localCachePath)
                if (f.exists()) f.readBytes() else null
            }
        }

        val finderSchema = Schema.obj(
            properties = mapOf(
                "matches" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "caseId" to Schema.string(description = "Exact ID of matching archived case"),
                            "relevanceScore" to Schema.integer(description = "Legal & factual similarity score 0-100"),
                            "reasonAmharic" to Schema.string(description = "Short Amharic explanation of the shared legal issue/reasoning")
                        )
                    ),
                    description = "Up to 3 closest matching archived precedents"
                )
            )
        )

        val prompt = JudicialPrompts.buildArchivePrecedentFinderPrompt(
            caseType = caseType,
            fileNumber = fileNumber,
            plaintiffNotes = plaintiffNotes,
            defendantNotes = defendantNotes,
            witnessNotes = witnessNotes,
            judgeDirection = judgeDirection,
            docsTextSnippet = docsTextSnippet,
            photoCount = plaintiffBitmaps.size + defendantBitmaps.size + witnessBitmaps.size,
            candidates = candidates
        )

        var rawJson = ""
        if (useCustomKey && customApiKey.isNotBlank()) {
            try {
                rawJson = callCustomRestGenerate(
                    apiKey = customApiKey,
                    modelId = AiModelOption.FLASH_LITE_35.modelId,
                    promptText = "$prompt\n\nReturn ONLY valid JSON: {\"matches\":[{\"caseId\":\"...\",\"relevanceScore\":0-100,\"reasonAmharic\":\"...\"}]}",
                    images = keyImages,
                    inlinePdfs = keyPdfs,
                    systemInstructionText = "You match current Ethiopian court cases against archived judgments to extract legal reasoning precedents. Return ONLY valid JSON."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isNetworkOfflineError(e)) {
                    Log.w(TAG, "Offline during precedent finder; using lexical fallback")
                } else {
                    Log.w(TAG, "Custom REST precedent finder failed, trying Firebase AI Logic: ${e.message}")
                }
            }
        }

        if (rawJson.isBlank()) {
            val payload = content {
                text(prompt)
                keyImages.forEach { bmp -> image(bmp) }
                keyPdfs.forEach { pdfBytes -> inlineData(pdfBytes, "application/pdf") }
            }
            val finderModels = listOf(
                AiModelOption.FLASH_LITE_35.modelId to ThinkingLevel.MINIMAL
            )
            for ((modelName, level) in finderModels) {
                try {
                    val finderModel = Firebase.ai.generativeModel(
                        modelName = modelName,
                        generationConfig = generationConfig {
                            responseMimeType = "application/json"
                            responseSchema = finderSchema
                            maxOutputTokens = 1024
                            thinkingConfig = thinkingConfig {
                                thinkingLevel = level
                            }
                        },
                        systemInstruction = content {
                            text("You match current Ethiopian court cases against archived judgments to extract legal reasoning precedents. Return ONLY valid JSON.")
                        }
                    )
                    rawJson = withTimeout(12_000L) {
                        val sb = StringBuilder()
                        finderModel.generateContentStream(payload).collect { chunk ->
                            sb.append(chunk.text.orEmpty())
                        }
                        sb.toString()
                    }
                    if (rawJson.isNotBlank()) break
                } catch (e: CancellationException) {
                    if (e !is TimeoutCancellationException) throw e
                    Log.w(TAG, "Precedent finder timed out on $modelName")
                } catch (e: Exception) {
                    if (isNetworkOfflineError(e) || isAppCheckFailure(e)) break
                    Log.w(TAG, "Precedent finder failed on $modelName: ${e.message}")
                }
            }
        }

        val byId = candidates.associateBy { it.id }
        val aiMatches = if (rawJson.isNotBlank()) {
            runCatching {
                val root = JSONObject(stripMarkdownJsonFence(rawJson))
                val arr = root.optJSONArray("matches") ?: JSONArray()
                (0 until arr.length()).mapNotNull { idx ->
                    val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                    val cid = obj.optString("caseId", "").trim()
                    val entity = byId[cid] ?: return@mapNotNull null
                    val score = obj.optInt("relevanceScore", 0).coerceIn(0, 100)
                    if (score < 40) return@mapNotNull null
                    MatchedArchivePrecedent(
                        case = entity,
                        relevanceScore = score,
                        reasonAmharic = obj.optString("reasonAmharic", "").trim()
                    )
                }.distinctBy { it.case.id }
                    .sortedByDescending { it.relevanceScore }
                    .take(3)
            }.getOrElse { emptyList() }
        } else {
            emptyList()
        }

        if (aiMatches.isNotEmpty()) return aiMatches

        // Safe deterministic lexical fallback if AI finder returned nothing or was unavailable
        val clueText = listOf(judgeDirection, plaintiffNotes, defendantNotes, witnessNotes, docsTextSnippet)
            .joinToString(" ")
        val clueTokens = clueText.lowercase()
            .split(Regex("""[\s,.;:!?()\[\]{}"'“”«»/\\|።፣፤፥፦\n\r\t]+"""))
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinct()
            .take(30)
        if (clueTokens.isEmpty()) return emptyList()

        return candidates.mapNotNull { entity ->
            val haystack = "${entity.judgeDirection} ${entity.plaintiffLabel} ${entity.defendantLabel} ${entity.draftText.take(6000)}".lowercase()
            val hits = clueTokens.count { it in haystack }
            if (hits >= 2) {
                val score = (45 + hits * 7).coerceAtMost(88)
                MatchedArchivePrecedent(
                    case = entity,
                    relevanceScore = score,
                    reasonAmharic = "በቁልፍ የሕግ ቃላትና ጭብጥ ($hits ተዛማጅ ነጥቦች) የተገኘ"
                )
            } else {
                null
            }
        }.sortedByDescending { it.relevanceScore }.take(2)
    }

    suspend fun runDirectJudgmentFromEvidence(
        caseType: CaseType,
        fileNumber: String,
        ethiopianDate: String,
        judgesText: String,
        plaintiffLabel: String,
        defendantLabel: String,
        witnessLabel: String = "",
        judgeDirection: String,
        plaintiffBitmaps: List<Bitmap>,
        defendantBitmaps: List<Bitmap>,
        witnessBitmaps: List<Bitmap> = emptyList(),
        plaintiffDocs: List<AttachedDocumentFile> = emptyList(),
        defendantDocs: List<AttachedDocumentFile> = emptyList(),
        witnessDocs: List<AttachedDocumentFile> = emptyList(),
        matchedPrecedents: List<MatchedArchivePrecedent> = emptyList(),
        styleReferences: List<CaseEntity> = emptyList(),
        customApiKey: String,
        useCustomKey: Boolean,
        modelOption: AiModelOption,
        onStreamProgress: (String) -> Unit
    ): String {
        val promptText = JudicialPrompts.buildDirectJudgmentFromEvidencePrompt(
            caseType = caseType,
            fileNumber = fileNumber,
            ethiopianDate = ethiopianDate,
            judgesText = judgesText,
            plaintiffLabel = plaintiffLabel,
            defendantLabel = defendantLabel,
            witnessLabel = witnessLabel,
            judgeDirection = judgeDirection,
            plaintiffCount = plaintiffBitmaps.size,
            defendantCount = defendantBitmaps.size,
            witnessCount = witnessBitmaps.size,
            plaintiffDocCount = plaintiffDocs.size,
            defendantDocCount = defendantDocs.size,
            witnessDocCount = witnessDocs.size,
            matchedPrecedents = matchedPrecedents,
            styleReferences = styleReferences
        )

        val inlinePdfs = withContext(Dispatchers.IO) {
            buildList {
                (plaintiffDocs + defendantDocs + witnessDocs).filter { it.isPdf }.forEach { doc ->
                    val f = File(doc.localCachePath)
                    if (f.exists()) {
                        add(doc to f.readBytes())
                    }
                }
            }
        }
        val textDocBundle = buildString {
            val pTextDocs = plaintiffDocs.filter { !it.isPdf && it.extractedText.isNotBlank() }
            val dTextDocs = defendantDocs.filter { !it.isPdf && it.extractedText.isNotBlank() }
            val wTextDocs = witnessDocs.filter { !it.isPdf && it.extractedText.isNotBlank() }
            if (pTextDocs.isNotEmpty()) {
                appendLine("\n--- የከሳሽ / ይግባኝ ባይ የተጫኑ ሰነዶች (DOCX/TXT) ---")
                pTextDocs.forEach { d ->
                    appendLine("[ሰነድ: ${d.fileName}]")
                    appendLine(d.extractedText.take(12_000))
                }
            }
            if (dTextDocs.isNotEmpty()) {
                appendLine("\n--- የተከሳሽ / መልስ ሰጪ የተጫኑ ሰነዶች (DOCX/TXT) ---")
                dTextDocs.forEach { d ->
                    appendLine("[ሰነድ: ${d.fileName}]")
                    appendLine(d.extractedText.take(12_000))
                }
            }
            if (wTextDocs.isNotEmpty()) {
                appendLine("\n--- የምስክሮች ቃል እና ከችሎት የቀረቡ ሌሎች ሰነዶች (DOCX/TXT) ---")
                wTextDocs.forEach { d ->
                    appendLine("[ሰነድ: ${d.fileName}]")
                    appendLine(d.extractedText.take(12_000))
                }
            }
        }

        if (useCustomKey && customApiKey.isNotBlank()) {
            val combinedImages = buildList {
                addAll(plaintiffBitmaps)
                addAll(defendantBitmaps)
                addAll(witnessBitmaps)
            }
            try {
                val result = callCustomRestGenerate(
                    apiKey = customApiKey,
                    modelId = modelOption.modelId,
                    promptText = buildString {
                        appendLine(promptText)
                        if (textDocBundle.isNotBlank()) appendLine(textDocBundle)
                        appendLine()
                        appendLine("ማሳሰቢያ፡ የመጀመሪያዎቹ ${plaintiffBitmaps.size} ፎቶዎች የከሳሽ/ይግባኝ ባይ ክስ፣ ቀጣዮቹ ${defendantBitmaps.size} ፎቶዎች የተከሳሽ/መልስ ሰጪ መልስ፣ የመጨረሻዎቹ ${witnessBitmaps.size} ፎቶዎች ደግሞ የምስክሮች ቃል እና ከችሎት የቀረቡ ሌሎች ሰነዶች ናቸው።")
                    },
                    images = combinedImages,
                    inlinePdfs = inlinePdfs.map { it.second }
                )
                onStreamProgress(result)
                return result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isNetworkOfflineError(e)) throw e
                Log.w(TAG, "Custom API key failed in direct judgment generation, falling back to Firebase AI Logic: ${e.message}")
            }
        }

        val multiModalContent: Content = content {
            text(promptText)
            if (textDocBundle.isNotBlank()) {
                text(textDocBundle)
            }
            if (plaintiffBitmaps.isNotEmpty()) {
                text("\n--- የከሳሽ / ይግባኝ ባይ የክስ ገጽ ፎቶዎች (${plaintiffBitmaps.size} ገጾች) ---")
                plaintiffBitmaps.forEachIndexed { index, bmp ->
                    text("የከሳሽ ገጽ ${index + 1}:")
                    image(bmp)
                }
            }
            plaintiffDocs.filter { it.isPdf }.forEach { doc ->
                inlinePdfs.firstOrNull { it.first.id == doc.id }?.second?.let { pdfBytes ->
                    text("የከሳሽ PDF ሰነድ (${doc.fileName}):")
                    inlineData(pdfBytes, "application/pdf")
                }
            }
            if (defendantBitmaps.isNotEmpty()) {
                text("\n--- የተከሳሽ / መልስ ሰጪ የመልስ ገጽ ፎቶዎች (${defendantBitmaps.size} ገጾች) ---")
                defendantBitmaps.forEachIndexed { index, bmp ->
                    text("የተከሳሽ ገጽ ${index + 1}:")
                    image(bmp)
                }
            }
            defendantDocs.filter { it.isPdf }.forEach { doc ->
                inlinePdfs.firstOrNull { it.first.id == doc.id }?.second?.let { pdfBytes ->
                    text("የተከሳሽ PDF ሰነድ (${doc.fileName}):")
                    inlineData(pdfBytes, "application/pdf")
                }
            }
            if (witnessBitmaps.isNotEmpty()) {
                text("\n--- የምስክሮች ቃል እና ከችሎት የቀረቡ ሌሎች ሰነዶች ፎቶዎች (${witnessBitmaps.size} ገጾች) ---")
                witnessBitmaps.forEachIndexed { index, bmp ->
                    text("የምስክር/የችሎት ሰነድ ገጽ ${index + 1}:")
                    image(bmp)
                }
            }
            witnessDocs.filter { it.isPdf }.forEach { doc ->
                inlinePdfs.firstOrNull { it.first.id == doc.id }?.second?.let { pdfBytes ->
                    text("የምስክር/የችሎት PDF ሰነድ (${doc.fileName}):")
                    inlineData(pdfBytes, "application/pdf")
                }
            }
        }

        return executeFirebaseWithRetryAndFallback(
            primaryOption = modelOption,
            timeoutMs = DRAFTING_TIMEOUT_MS
        ) { model ->
            val sb = StringBuilder()
            var lastEmitMs = 0L
            model.generateContentStream(multiModalContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= STREAM_UI_THROTTLE_MS) {
                        lastEmitMs = now
                        onStreamProgress(sb.toString())
                    }
                }
            }
            val finalText = sb.toString().trim()
            if (finalText.isNotEmpty()) onStreamProgress(finalText)
            finalText
        }
    }

    suspend fun refineDraftWithChat(
        caseType: CaseType,
        currentDraft: String,
        step1Extraction: String,
        history: List<RefinementMessage>,
        userInstruction: String,
        styleReferences: List<CaseEntity> = emptyList(),
        customApiKey: String,
        useCustomKey: Boolean,
        modelOption: AiModelOption,
        onStreamProgress: (String) -> Unit
    ): String {
        val prompt = JudicialPrompts.buildRefinementPrompt(
            caseType = caseType,
            currentDraft = currentDraft,
            step1Extraction = step1Extraction,
            userInstruction = userInstruction,
            styleReferences = styleReferences
        )

        if (useCustomKey && customApiKey.isNotBlank()) {
            try {
                val result = callCustomRestGenerate(
                    apiKey = customApiKey,
                    modelId = modelOption.modelId,
                    promptText = prompt,
                    images = emptyList(),
                    history = history.takeLast(6)
                )
                onStreamProgress(result)
                return result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isNetworkOfflineError(e)) throw e
                Log.w(TAG, "Custom API key failed in refineDraftWithChat, falling back to Firebase AI Logic: ${e.message}")
            }
        }

        val chatHistory = history.takeLast(6).map { msg ->
            content(role = if (msg.role == "model") "model" else "user") {
                text(msg.content)
            }
        }

        return executeFirebaseWithRetryAndFallback(
            primaryOption = modelOption,
            timeoutMs = DRAFTING_TIMEOUT_MS
        ) { model ->
            val chat = model.startChat(history = chatHistory)
            val sb = StringBuilder()
            var lastEmitMs = 0L
            chat.sendMessageStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= STREAM_UI_THROTTLE_MS) {
                        lastEmitMs = now
                        onStreamProgress(sb.toString())
                    }
                }
            }
            val finalText = sb.toString().trim()
            if (finalText.isNotEmpty()) onStreamProgress(finalText)
            finalText
        }
    }

    suspend fun transcribePdfPages(
        pages: List<Bitmap>,
        customApiKey: String,
        useCustomKey: Boolean,
        modelOption: AiModelOption
    ): String {
        if (useCustomKey && customApiKey.isNotBlank()) {
            try {
                return callCustomRestGenerate(
                    apiKey = customApiKey,
                    modelId = modelOption.modelId,
                    promptText = JudicialPrompts.PDF_TRANSCRIPTION_PROMPT,
                    images = pages
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isNetworkOfflineError(e)) throw e
                Log.w(TAG, "Custom API key failed in transcribePdfPages, falling back to Firebase AI Logic: ${e.message}")
            }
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

    suspend fun chatWithLegalCompanion(
        userMessage: String,
        history: List<RefinementMessage>,
        activeCaseContext: String,
        attachedDocs: List<AttachedDocumentFile> = emptyList(),
        workspacePlaintiffBitmaps: List<Bitmap> = emptyList(),
        workspaceDefendantBitmaps: List<Bitmap> = emptyList(),
        workspaceWitnessBitmaps: List<Bitmap> = emptyList(),
        workspacePlaintiffDocs: List<AttachedDocumentFile> = emptyList(),
        workspaceDefendantDocs: List<AttachedDocumentFile> = emptyList(),
        workspaceWitnessDocs: List<AttachedDocumentFile> = emptyList(),
        enableGoogleSearch: Boolean = false,
        customApiKey: String,
        useCustomKey: Boolean,
        modelOption: AiModelOption,
        onStreamProgress: (String) -> Unit
    ): CompanionChatReply {
        val workspaceAllDocs = workspacePlaintiffDocs + workspaceDefendantDocs + workspaceWitnessDocs
        val allPdfDocs = (attachedDocs + workspaceAllDocs)
            .filter { it.isPdf }
            .distinctBy { it.id }
            .take(5)

        val inlinePdfs = withContext(Dispatchers.IO) {
            allPdfDocs.mapNotNull { doc ->
                val file = File(doc.localCachePath)
                if (file.exists()) doc to file.readBytes() else null
            }
        }

        val promptWithContext = buildString {
            if (activeCaseContext.isNotBlank()) {
                appendLine(activeCaseContext)
                appendLine()
            }
            fun appendDocGroup(header: String, docs: List<AttachedDocumentFile>, maxPerDoc: Int) {
                val textDocs = docs.filter { !it.isPdf && it.extractedText.isNotBlank() }
                if (textDocs.isNotEmpty()) {
                    appendLine(header)
                    textDocs.forEach { doc ->
                        appendLine("--- ${doc.fileName} ---")
                        appendLine(doc.extractedText.take(maxPerDoc))
                        appendLine()
                    }
                }
            }
            appendDocGroup("【ከWorkspace የተያያዙ የከሳሽ/ይግባኝ ባይ ሰነዶች (DOCX/TXT)】", workspacePlaintiffDocs, 9_000)
            appendDocGroup("【ከWorkspace የተያያዙ የተከሳሽ/መልስ ሰጪ ሰነዶች (DOCX/TXT)】", workspaceDefendantDocs, 9_000)
            appendDocGroup("【ከWorkspace የተያያዙ የምስክሮች ቃል / የችሎት ሰነዶች (DOCX/TXT)】", workspaceWitnessDocs, 9_000)
            appendDocGroup("【በውይይቱ የተያያዙ ተጨማሪ ሰነዶች (Attached Documents)】", attachedDocs, 14_000)

            val totalWorkspacePhotos = workspacePlaintiffBitmaps.size +
                workspaceDefendantBitmaps.size +
                workspaceWitnessBitmaps.size
            if (totalWorkspacePhotos > 0) {
                appendLine(
                    "ማሳሰቢያ፡ ከWorkspace መዝገብ ውስጥ በድምሩ $totalWorkspacePhotos ፎቶዎች " +
                        "(የከሳሽ=${workspacePlaintiffBitmaps.size}፣ የተከሳሽ=${workspaceDefendantBitmaps.size}፣ " +
                        "የምስክር/ችሎት=${workspaceWitnessBitmaps.size}) ከዚህ መልእክት ጋር አብረው ቀርበዋል። ፎቶዎቹን አንብበህ መልስ ስጥ።"
                )
                appendLine()
            }
            appendLine("የዳኛ ኑህ መሀመድ መልእክት / ጥያቄ:")
            append(userMessage)
        }

        val recentHistory = history.takeLast(12)
        val combinedRestImages = buildList {
            addAll(workspacePlaintiffBitmaps)
            addAll(workspaceDefendantBitmaps)
            addAll(workspaceWitnessBitmaps)
        }

        if (useCustomKey && customApiKey.isNotBlank()) {
            try {
                val restResp = callCustomRestGenerateDetailed(
                    apiKey = customApiKey,
                    modelId = modelOption.modelId,
                    promptText = promptWithContext,
                    images = combinedRestImages,
                    inlinePdfs = inlinePdfs.map { it.second },
                    enableGoogleSearch = enableGoogleSearch,
                    systemInstructionText = JudicialPrompts.COMPANION_LEGAL_SYSTEM_INSTRUCTION,
                    history = recentHistory
                )
                onStreamProgress(restResp.text)
                return restResp
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isNetworkOfflineError(e)) throw e
                Log.w(TAG, "Custom API key failed in companion chat, falling back to Firebase AI Logic: ${e.message}")
            }
        }

        val chatHistory = recentHistory.map { msg ->
            content(role = if (msg.role == "model") "model" else "user") {
                text(msg.content)
            }
        }

        val userTurnContent = content(role = "user") {
            if (workspacePlaintiffBitmaps.isNotEmpty()) {
                text("--- የWorkspace የከሳሽ / ይግባኝ ባይ ፎቶዎች (${workspacePlaintiffBitmaps.size}) ---")
                workspacePlaintiffBitmaps.forEachIndexed { idx, bmp ->
                    text("የከሳሽ ፎቶ ${idx + 1}:")
                    image(bmp)
                }
            }
            if (workspaceDefendantBitmaps.isNotEmpty()) {
                text("--- የWorkspace የተከሳሽ / መልስ ሰጪ ፎቶዎች (${workspaceDefendantBitmaps.size}) ---")
                workspaceDefendantBitmaps.forEachIndexed { idx, bmp ->
                    text("የተከሳሽ ፎቶ ${idx + 1}:")
                    image(bmp)
                }
            }
            if (workspaceWitnessBitmaps.isNotEmpty()) {
                text("--- የWorkspace የምስክሮች ቃል እና ከችሎት የቀረቡ ሰነዶች ፎቶዎች (${workspaceWitnessBitmaps.size}) ---")
                workspaceWitnessBitmaps.forEachIndexed { idx, bmp ->
                    text("የምስክር/ችሎት ፎቶ ${idx + 1}:")
                    image(bmp)
                }
            }
            inlinePdfs.forEach { (doc, bytes) ->
                text("የተያያዘ PDF ሰነድ (${doc.fileName}):")
                inlineData(bytes, "application/pdf")
            }
            text(promptWithContext)
        }

        val tools = if (enableGoogleSearch) listOf(Tool.googleSearch()) else null
        val companionTimeoutMs = if (combinedRestImages.isNotEmpty() || inlinePdfs.isNotEmpty()) {
            DRAFTING_TIMEOUT_MS
        } else {
            PRIMARY_TIMEOUT_MS
        }

        return executeFirebaseWithRetryAndFallback(
            primaryOption = modelOption,
            systemInstructionText = JudicialPrompts.COMPANION_LEGAL_SYSTEM_INSTRUCTION,
            tools = tools,
            timeoutMs = companionTimeoutMs
        ) { model ->
            val chat = model.startChat(history = chatHistory)
            val sb = StringBuilder()
            val sourcesMap = linkedMapOf<String, GroundedSource>()
            var searchHtml = ""
            var lastEmitMs = 0L

            chat.sendMessageStream(userTurnContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= STREAM_UI_THROTTLE_MS) {
                        lastEmitMs = now
                        onStreamProgress(sb.toString())
                    }
                }
                val grounding: GroundingMetadata? = chunk.candidates.firstOrNull()?.groundingMetadata
                grounding?.groundingChunks?.forEach { gChunk ->
                    val web = gChunk.web
                    val uri = web?.uri.orEmpty()
                    if (uri.isNotBlank()) {
                        sourcesMap[uri] = GroundedSource(
                            title = web?.title?.takeIf { it.isNotBlank() } ?: uri,
                            uri = uri
                        )
                    }
                }
                val rendered = grounding?.searchEntryPoint?.renderedContent
                if (!rendered.isNullOrBlank()) {
                    searchHtml = rendered
                }
            }
            val finalText = sb.toString().trim()
            if (finalText.isNotEmpty()) onStreamProgress(finalText)
            CompanionChatReply(
                text = finalText,
                sources = sourcesMap.values.toList(),
                searchSuggestionHtml = searchHtml
            )
        }
    }

    suspend fun evaluateCaseTriage(
        selectedCaseType: CaseType,
        fileNumber: String,
        plaintiffNotes: String,
        defendantNotes: String,
        witnessNotes: String = "",
        judgeDirection: String,
        step1Extraction: String,
        plaintiffBitmaps: List<Bitmap>,
        defendantBitmaps: List<Bitmap>,
        witnessBitmaps: List<Bitmap> = emptyList(),
        plaintiffDocs: List<AttachedDocumentFile>,
        defendantDocs: List<AttachedDocumentFile>,
        witnessDocs: List<AttachedDocumentFile> = emptyList(),
        customApiKey: String = "",
        useCustomKey: Boolean = false,
        modelOption: AiModelOption = AiModelOption.FLASH_LITE_35
    ): CaseTriageResult {
        val triageSchema = Schema.obj(
            properties = mapOf(
                "recommendedCaseType" to Schema.enumeration(
                    values = listOf("APPEAL", "DIRECT", "DECREE"),
                    description = "Recommended judicial filing category"
                ),
                "legalDomain" to Schema.string(description = "Primary Ethiopian legal domain in Amharic"),
                "readinessScore" to Schema.integer(description = "Readiness score from 0 to 100"),
                "urgencyLevel" to Schema.string(description = "Urgency tier in Amharic"),
                "decisionLabel" to Schema.string(description = "Decision status in Amharic"),
                "summaryReason" to Schema.string(description = "Short judicial assessment in Amharic"),
                "checklist" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "label" to Schema.string(description = "Check criterion in Amharic"),
                            "passed" to Schema.boolean(description = "True if satisfied/clear"),
                            "note" to Schema.string(description = "Brief observation in Amharic")
                        ),
                        optionalProperties = listOf("note")
                    ),
                    description = "Calibrated yes/no judicial checks"
                ),
                "missingItems" to Schema.array(
                    items = Schema.string(),
                    description = "Missing items or procedural risks in Amharic"
                )
            ),
            optionalProperties = listOf("missingItems")
        )

        val inlinePdfs = withContext(Dispatchers.IO) {
            (plaintiffDocs + defendantDocs + witnessDocs).filter { it.isPdf }.take(4).mapNotNull { doc ->
                val f = File(doc.localCachePath)
                if (f.exists()) doc.fileName to f.readBytes() else null
            }
        }
        val textDocsSummary = buildString {
            (plaintiffDocs + defendantDocs + witnessDocs).filter { !it.isPdf && it.extractedText.isNotBlank() }
                .take(3)
                .forEach { doc ->
                    appendLine("ሰነድ (${doc.fileName}): ${doc.extractedText.take(4000)}")
                }
        }

        val prompt = JudicialPrompts.buildCaseTriagePrompt(
            selectedCaseType = selectedCaseType,
            fileNumber = fileNumber,
            plaintiffNotes = plaintiffNotes,
            defendantNotes = defendantNotes,
            witnessNotes = witnessNotes,
            judgeDirection = judgeDirection,
            step1Extraction = step1Extraction,
            plaintiffPhotoCount = plaintiffBitmaps.size,
            defendantPhotoCount = defendantBitmaps.size,
            witnessPhotoCount = witnessBitmaps.size,
            plaintiffDocCount = plaintiffDocs.size,
            defendantDocCount = defendantDocs.size,
            witnessDocCount = witnessDocs.size
        )

        var rawJson = ""
        if (useCustomKey && customApiKey.isNotBlank()) {
            try {
                val restPrompt = buildString {
                    appendLine(prompt)
                    if (textDocsSummary.isNotBlank()) appendLine(textDocsSummary)
                    appendLine()
                    appendLine("Return ONLY a single valid JSON object with keys: recommendedCaseType (APPEAL/DIRECT/DECREE), legalDomain, readinessScore (0-100 int), urgencyLevel, decisionLabel, summaryReason, checklist (array of {label, passed, note}), missingItems (array of strings).")
                }
                rawJson = callCustomRestGenerate(
                    apiKey = customApiKey,
                    modelId = modelOption.modelId,
                    promptText = restPrompt,
                    images = plaintiffBitmaps.take(3) + defendantBitmaps.take(3) + witnessBitmaps.take(3),
                    inlinePdfs = inlinePdfs.map { it.second },
                    systemInstructionText = "You are an Ethiopian court case triage engine. Return strictly valid JSON with Amharic text values."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isNetworkOfflineError(e)) throw e
                Log.w(TAG, "Custom API key failed in evaluateCaseTriage, falling back to Firebase AI Logic", e)
            }
        }

        if (rawJson.isBlank()) {
            val payload = content {
                text(prompt)
                plaintiffBitmaps.take(3).forEach { bmp -> image(bmp) }
                defendantBitmaps.take(3).forEach { bmp -> image(bmp) }
                witnessBitmaps.take(3).forEach { bmp -> image(bmp) }
                inlinePdfs.forEach { (_, bytes) -> inlineData(bytes, "application/pdf") }
                if (textDocsSummary.isNotBlank()) {
                    text(textDocsSummary)
                }
            }

            val triageCandidates = listOf(
                "gemini-3.5-flash-lite" to ThinkingLevel.MINIMAL,
                "gemini-4-hydrogen" to ThinkingLevel.LOW
            )
            var lastTriageErr: Exception? = null
            for ((modelName, level) in triageCandidates) {
                try {
                    val triageModel = Firebase.ai.generativeModel(
                        modelName = modelName,
                        generationConfig = generationConfig {
                            responseMimeType = "application/json"
                            responseSchema = triageSchema
                            maxOutputTokens = 4096
                            thinkingConfig = thinkingConfig {
                                thinkingLevel = level
                            }
                        },
                        systemInstruction = content {
                            text("You are an Ethiopian court case triage engine. Return strictly valid JSON matching the schema with Amharic text values.")
                        }
                    )
                    rawJson = withTimeout(40_000L) {
                        val sb = StringBuilder()
                        triageModel.generateContentStream(payload).collect { chunk ->
                            sb.append(chunk.text.orEmpty())
                        }
                        sb.toString()
                    }
                    if (rawJson.isNotBlank()) break
                } catch (e: CancellationException) {
                    if (e !is TimeoutCancellationException) throw e
                    lastTriageErr = e
                } catch (e: Exception) {
                    lastTriageErr = e
                    if (isNetworkOfflineError(e) || isAppCheckFailure(e)) throw e
                    Log.w(TAG, "Triage model $modelName failed, trying fallback", e)
                }
            }
            if (rawJson.isBlank()) {
                throw lastTriageErr ?: IllegalStateException("የመዝገብ ፍተሻ ውጤት አልተገኘም።")
            }
        }

        val cleanJson = stripMarkdownJsonFence(rawJson)
        val json = JSONObject(cleanJson)
        val recType = CaseType.fromName(json.optString("recommendedCaseType", selectedCaseType.name))
        val checklistArr = json.optJSONArray("checklist") ?: JSONArray()
        val checklist = (0 until checklistArr.length()).mapNotNull { idx ->
            val item = checklistArr.optJSONObject(idx) ?: return@mapNotNull null
            TriageChecklistItem(
                label = item.optString("label", "").trim(),
                passed = item.optBoolean("passed", false),
                note = item.optString("note", "").trim()
            )
        }
        val missingArr = json.optJSONArray("missingItems") ?: JSONArray()
        val missing = (0 until missingArr.length()).mapNotNull { idx ->
            missingArr.optString(idx).trim().takeIf { it.isNotBlank() }
        }

        return CaseTriageResult(
            recommendedCaseType = recType,
            legalDomain = json.optString("legalDomain", "ጠቅላላ ፍትሐ ብሔር"),
            readinessScore = json.optInt("readinessScore", 50).coerceIn(0, 100),
            urgencyLevel = json.optString("urgencyLevel", "መደበኛ"),
            decisionLabel = json.optString("decisionLabel", "ምዘና ተጠናቋል"),
            summaryReason = json.optString("summaryReason", ""),
            checklist = checklist,
            missingItems = missing
        )
    }

    suspend fun semanticSearchArchives(
        query: String,
        candidates: List<CaseEntity>,
        customApiKey: String = "",
        useCustomKey: Boolean = false,
        modelOption: AiModelOption = AiModelOption.FLASH_LITE_35
    ): List<SemanticArchiveMatch> {
        if (query.isBlank() || candidates.isEmpty()) return emptyList()

        val searchSchema = Schema.obj(
            properties = mapOf(
                "matches" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "caseId" to Schema.string(description = "Exact ID of matching archived case"),
                            "relevanceScore" to Schema.integer(description = "Semantic similarity score 0-100"),
                            "reasonAmharic" to Schema.string(description = "Why this case matches legally in Amharic"),
                            "matchedConcepts" to Schema.array(
                                items = Schema.string(),
                                description = "Short matched legal concepts in Amharic"
                            )
                        ),
                        optionalProperties = listOf("matchedConcepts")
                    ),
                    description = "Ranked list of matching archived cases"
                )
            )
        )

        val prompt = JudicialPrompts.buildSemanticSearchPrompt(query, candidates.take(45))
        var rawJson = ""
        if (useCustomKey && customApiKey.isNotBlank()) {
            try {
                rawJson = callCustomRestGenerate(
                    apiKey = customApiKey,
                    modelId = modelOption.modelId,
                    promptText = "$prompt\n\nReturn ONLY valid JSON: {\"matches\":[{\"caseId\":\"...\",\"relevanceScore\":0-100,\"reasonAmharic\":\"...\",\"matchedConcepts\":[\"...\"]}]}",
                    images = emptyList(),
                    systemInstructionText = "You rank Ethiopian judicial archives by semantic legal relevance. Return only valid JSON matching the schema."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isNetworkOfflineError(e)) throw e
                Log.w(TAG, "Custom API key failed in semanticSearchArchives, falling back to Firebase AI Logic", e)
            }
        }

        if (rawJson.isBlank()) {
            val searchCandidates = listOf(
                "gemini-3.5-flash-lite" to ThinkingLevel.MINIMAL,
                "gemini-4-hydrogen" to ThinkingLevel.LOW
            )
            var lastSearchErr: Exception? = null
            for ((modelName, level) in searchCandidates) {
                try {
                    val searchModel = Firebase.ai.generativeModel(
                        modelName = modelName,
                        generationConfig = generationConfig {
                            responseMimeType = "application/json"
                            responseSchema = searchSchema
                            maxOutputTokens = 4096
                            thinkingConfig = thinkingConfig {
                                thinkingLevel = level
                            }
                        },
                        systemInstruction = content {
                            text("You rank Ethiopian judicial archives by semantic legal relevance. Return only valid JSON matching the schema.")
                        }
                    )
                    rawJson = withTimeout(35_000L) {
                        val sb = StringBuilder()
                        searchModel.generateContentStream(prompt).collect { chunk ->
                            sb.append(chunk.text.orEmpty())
                        }
                        sb.toString()
                    }
                    if (rawJson.isNotBlank()) break
                } catch (e: CancellationException) {
                    if (e !is TimeoutCancellationException) throw e
                    lastSearchErr = e
                } catch (e: Exception) {
                    lastSearchErr = e
                    if (isNetworkOfflineError(e) || isAppCheckFailure(e)) throw e
                    Log.w(TAG, "Semantic search model $modelName failed, trying fallback", e)
                }
            }
            if (rawJson.isBlank()) {
                if (lastSearchErr != null) throw lastSearchErr
                return emptyList()
            }
        }

        val root = JSONObject(stripMarkdownJsonFence(rawJson))
        val arr = root.optJSONArray("matches") ?: return emptyList()
        val validIds = candidates.map { it.id }.toSet()
        return (0 until arr.length()).mapNotNull { idx ->
            val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
            val cid = obj.optString("caseId", "")
            if (cid !in validIds) return@mapNotNull null
            val conceptsArr = obj.optJSONArray("matchedConcepts")
            val concepts = if (conceptsArr != null) {
                (0 until conceptsArr.length()).mapNotNull { cIdx ->
                    conceptsArr.optString(cIdx).trim().takeIf { it.isNotBlank() }
                }
            } else {
                emptyList()
            }
            SemanticArchiveMatch(
                caseId = cid,
                relevanceScore = obj.optInt("relevanceScore", 0).coerceIn(0, 100),
                reasonAmharic = obj.optString("reasonAmharic", ""),
                matchedConcepts = concepts
            )
        }.sortedByDescending { it.relevanceScore }
    }

    suspend fun transcribeAudioToText(
        audioBytes: ByteArray,
        mimeType: String,
        contextHint: String,
        customApiKey: String,
        useCustomKey: Boolean,
        modelOption: AiModelOption,
        onStreamProgress: (String) -> Unit
    ): String {
        val promptText = JudicialPrompts.buildAudioTranscriptionPrompt(contextHint)

        if (useCustomKey && customApiKey.isNotBlank()) {
            try {
                val result = callCustomRestGenerate(
                    apiKey = customApiKey,
                    modelId = modelOption.modelId,
                    promptText = promptText,
                    images = emptyList(),
                    inlineAudio = audioBytes to mimeType,
                    systemInstructionText = JudicialPrompts.AUDIO_TRANSCRIPTION_SYSTEM_INSTRUCTION
                )
                onStreamProgress(result)
                return result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isNetworkOfflineError(e)) throw e
                Log.w(TAG, "Custom API key failed in transcribeAudioToText, falling back to Firebase AI Logic: ${e.message}")
            }
        }

        val payload = content {
            inlineData(audioBytes, mimeType)
            text(promptText)
        }

        return executeFirebaseWithRetryAndFallback(
            primaryOption = modelOption,
            systemInstructionText = JudicialPrompts.AUDIO_TRANSCRIPTION_SYSTEM_INSTRUCTION
        ) { model ->
            val sb = StringBuilder()
            model.generateContentStream(payload).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onStreamProgress(sb.toString())
                }
            }
            sb.toString().trim()
        }
    }

    suspend fun parseVoiceCommandFromAudio(
        audioBytes: ByteArray,
        mimeType: String,
        activeTabName: String,
        activeFileNumber: String,
        archiveCount: Int,
        customApiKey: String,
        useCustomKey: Boolean
    ): VoiceCommandResult {
        val actionValues = VoiceCommandAction.entries.map { it.name }
        val commandSchema = Schema.obj(
            properties = mapOf(
                "transcript" to Schema.string(description = "Verbatim Amharic/English transcription of the spoken audio"),
                "action" to Schema.enumeration(
                    values = actionValues,
                    description = "Classified judicial voice command action"
                ),
                "query" to Schema.string(description = "Clean search keywords without filler command words"),
                "fileNumber" to Schema.string(description = "Extracted case file number if any"),
                "legalScope" to Schema.enumeration(
                    values = listOf("ALL", "CASSATION", "LAW"),
                    description = "Legal search scope"
                ),
                "useSmartSearch" to Schema.boolean(description = "True if semantic/conceptual archive search is intended"),
                "feedbackAmharic" to Schema.string(description = "Short polite Amharic confirmation phrase")
            ),
            optionalProperties = listOf("query", "fileNumber", "legalScope", "useSmartSearch", "feedbackAmharic")
        )

        val userPrompt = JudicialPrompts.buildVoiceCommandPrompt(
            activeTabName = activeTabName,
            activeFileNumber = activeFileNumber,
            archiveCount = archiveCount
        )

        var rawJson = ""
        if (useCustomKey && customApiKey.isNotBlank()) {
            try {
                rawJson = callCustomRestGenerate(
                    apiKey = customApiKey,
                    modelId = AiModelOption.FLASH_LITE_35.modelId,
                    promptText = "$userPrompt\n\nReturn ONLY a single JSON object with keys: transcript, action (${actionValues.joinToString("/")}), query, fileNumber, legalScope (ALL/CASSATION/LAW), useSmartSearch (boolean), feedbackAmharic.",
                    images = emptyList(),
                    inlineAudio = audioBytes to mimeType,
                    systemInstructionText = JudicialPrompts.VOICE_COMMAND_SYSTEM_INSTRUCTION
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isNetworkOfflineError(e)) throw e
                Log.w(TAG, "Custom REST voice command failed, falling back to Firebase AI Logic", e)
            }
        }

        if (rawJson.isBlank()) {
            val payload = content {
                inlineData(audioBytes, mimeType)
                text(userPrompt)
            }
            val modelCandidates = listOf(
                AiModelOption.FLASH_LITE_35.modelId to ThinkingLevel.MINIMAL,
                AiModelOption.HYDROGEN.modelId to ThinkingLevel.LOW
            )
            var lastErr: Exception? = null
            for ((modelName, level) in modelCandidates) {
                try {
                    val cmdModel = Firebase.ai.generativeModel(
                        modelName = modelName,
                        generationConfig = generationConfig {
                            responseMimeType = "application/json"
                            responseSchema = commandSchema
                            maxOutputTokens = 2048
                            thinkingConfig = thinkingConfig {
                                thinkingLevel = level
                            }
                        },
                        systemInstruction = content {
                            text(JudicialPrompts.VOICE_COMMAND_SYSTEM_INSTRUCTION)
                        }
                    )
                    rawJson = withTimeout(35_000L) {
                        val sb = StringBuilder()
                        cmdModel.generateContentStream(payload).collect { chunk ->
                            sb.append(chunk.text.orEmpty())
                        }
                        sb.toString()
                    }
                    if (rawJson.isNotBlank()) break
                } catch (e: CancellationException) {
                    if (e !is TimeoutCancellationException) throw e
                    lastErr = e
                } catch (e: Exception) {
                    lastErr = e
                    if (isNetworkOfflineError(e) || isAppCheckFailure(e)) throw e
                    Log.w(TAG, "Voice command model $modelName failed, trying fallback", e)
                }
            }
            if (rawJson.isBlank()) {
                throw lastErr ?: IllegalStateException("የድምፅ ትዕዛዙን መረዳት አልተቻለም።")
            }
        }

        return parseVoiceCommandJson(rawJson)
    }

    private fun parseVoiceCommandJson(rawJson: String): VoiceCommandResult {
        val clean = stripMarkdownJsonFence(rawJson)
        val parsed = runCatching {
            val json = JSONObject(clean)
            val transcript = json.optString("transcript", "").trim()
            val actionName = json.optString("action", "UNKNOWN").trim().uppercase()
            val action = runCatching { VoiceCommandAction.valueOf(actionName) }
                .getOrDefault(VoiceCommandAction.UNKNOWN)
            val query = json.optString("query", "").trim()
            val fileNum = json.optString("fileNumber", "").trim()
            val scope = json.optString("legalScope", "ALL").trim().uppercase()
                .takeIf { it in setOf("ALL", "CASSATION", "LAW") } ?: "ALL"
            val smart = json.optBoolean("useSmartSearch", false)
            val feedback = json.optString("feedbackAmharic", "").trim()

            if (action == VoiceCommandAction.UNKNOWN && transcript.isNotBlank()) {
                inferVoiceCommandFromText(transcript)
            } else {
                VoiceCommandResult(
                    transcript = transcript,
                    action = action,
                    query = query,
                    fileNumber = fileNum,
                    legalScope = scope,
                    useSmartSearch = smart,
                    feedbackAmharic = feedback
                )
            }
        }
        return parsed.getOrElse {
            inferVoiceCommandFromText(clean)
        }
    }

    fun inferVoiceCommandFromText(rawText: String): VoiceCommandResult {
        val text = rawText.trim()
        val lower = text.lowercase()
        val fileNumMatch = Regex("""(?:መ/ቁ|መዝገብ\s*ቁጥር|case\s*#?|file\s*#?)[:፡\s]*([0-9A-Za-z/\-]+)""", RegexOption.IGNORE_CASE)
            .find(text)
        val standaloneDigits = Regex("""\b(\d{3,8}(?:/\d{2,4})?)\b""").find(text)
        val extractedFileNum = (fileNumMatch?.groupValues?.getOrNull(1) ?: standaloneDigits?.groupValues?.getOrNull(1)).orEmpty().trim()

        val scope = when {
            "ሰበር" in lower || "cassation" in lower -> "CASSATION"
            "አዋጅ" in lower || "ሕግ" in lower || "ህግ" in lower || "አንቀጽ" in lower || "proclamation" in lower || "law" in lower -> "LAW"
            else -> "ALL"
        }

        val cleanQuery = text
            .replace(Regex("""(በሰበር|የሰበር ውሳኔ|በማህደር|በትርጉም|በጎግል|በ\s*google|ኦንላይን|የኢትዮጵያ ሕግ|ሕግ|ፈልግ|ክፈት|አምጣ|search|for|in archives)""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        return when {
            "ቀጣይ መዝገብ" in lower || "ቀጣዩን መዝገብ" in lower || "next case" in lower ->
                VoiceCommandResult(text, VoiceCommandAction.OPEN_NEXT_ARCHIVE_CASE, feedbackAmharic = "ወደ ቀጣዩ መዝገብ በመሸጋገር ላይ...")

            "ቀዳሚ መዝገብ" in lower || "የቀድሞውን መዝገብ" in lower || "previous case" in lower ->
                VoiceCommandResult(text, VoiceCommandAction.OPEN_PREVIOUS_ARCHIVE_CASE, feedbackAmharic = "ወደ ቀዳሚው መዝገብ በመመለስ ላይ...")

            "አዲስ መዝገብ" in lower || "new case" in lower ->
                VoiceCommandResult(text, VoiceCommandAction.NEW_CASE, feedbackAmharic = "አዲስ መዝገብ ተከፍቷል።")

            extractedFileNum.isNotBlank() && ("ክፈት" in lower || "አምጣ" in lower || "ጫን" in lower || "open" in lower || "መ/ቁ" in lower || "መዝገብ ቁጥር" in lower) ->
                VoiceCommandResult(text, VoiceCommandAction.OPEN_ARCHIVE_CASE, fileNumber = extractedFileNum, query = cleanQuery, feedbackAmharic = "መ/ቁ $extractedFileNum በመፈለግ ላይ...")

            "ጎግል" in lower || "google" in lower || "ኦንላይን" in lower ->
                VoiceCommandResult(text, VoiceCommandAction.SEARCH_GOOGLE_WEB, query = cleanQuery.ifBlank { text }, legalScope = scope, feedbackAmharic = "በ Google ድረ-ገጽ ላይ በመፈለግ ላይ...")

            ("ማህደር" in lower || "archive" in lower) && ("ፈልግ" in lower || "search" in lower || "በትርጉም" in lower) ->
                VoiceCommandResult(
                    transcript = text,
                    action = VoiceCommandAction.SEARCH_ARCHIVES,
                    query = cleanQuery.ifBlank { text },
                    useSmartSearch = "ትርጉም" in lower || "smart" in lower,
                    feedbackAmharic = "በማህደር ውስጥ በመፈለግ ላይ..."
                )

            "ሰበር" in lower || "አንቀጽ" in lower || "አዋጅ" in lower || "ሕግ" in lower || "ህግ" in lower || "ፈልግ" in lower || "search" in lower ->
                VoiceCommandResult(
                    transcript = text,
                    action = VoiceCommandAction.SEARCH_LEGAL_MODAL,
                    query = cleanQuery.ifBlank { text },
                    legalScope = scope,
                    feedbackAmharic = "የሰበርና የሕግ ፍለጋ ሞዳል ተከፍቷል።"
                )

            "ማህደር" in lower || "archive" in lower ->
                VoiceCommandResult(text, VoiceCommandAction.OPEN_TAB_ARCHIVES, feedbackAmharic = "ወደ ማህደር ገጽ ተሸጋግሯል።")

            "ወዳጅ" in lower || "gemini" in lower || "ውይይት" in lower || "chat" in lower ->
                VoiceCommandResult(text, VoiceCommandAction.OPEN_TAB_COMPANION, feedbackAmharic = "ወደ ወዳጄ Gemini ውይይት ተሸጋግሯል።")

            "መሥሪያ" in lower || "መስሪያ" in lower || "workspace" in lower ->
                VoiceCommandResult(text, VoiceCommandAction.OPEN_TAB_WORKSPACE, feedbackAmharic = "ወደ መሥሪያ ቦታ ተሸጋግሯል።")

            "ጭብጥ" in lower || "ውሳኔውን ጀምር" in lower || "ብይኑን ጀምር" in lower || "ረቂቅ" in lower || "ውሳኔ" in lower || "draft" in lower ->
                VoiceCommandResult(text, VoiceCommandAction.RUN_STEP2_DRAFT, feedbackAmharic = "ከፎቶዎቹና ከመማሪያ መዝገቦች በመነሳት ውሳኔ/ብይን በቀጥታ በመዘጋጀት ላይ...")

            "ፍተሻ" in lower || "triage" in lower ->
                VoiceCommandResult(text, VoiceCommandAction.RUN_TRIAGE, feedbackAmharic = "የመዝገብ ዝግጁነት ፍተሻ ተጀምሯል።")

            "አስቀምጥ" in lower || "save" in lower ->
                VoiceCommandResult(text, VoiceCommandAction.SAVE_TO_ARCHIVE, feedbackAmharic = "መዝገቡ ወደ ማህደር በመቀመጥ ላይ...")

            "pdf" in lower || "ፒዲኤፍ" in lower ->
                VoiceCommandResult(text, VoiceCommandAction.EXPORT_PDF, feedbackAmharic = "PDF በመዘጋጀት ላይ...")

            "ማንበቢያ" in lower || "አንብብ" in lower || "reader" in lower ->
                VoiceCommandResult(text, VoiceCommandAction.OPEN_DOC_READER, feedbackAmharic = "የመዝገብ ማንበቢያ ተከፍቷል።")

            "drive" in lower || "ድራይቭ" in lower || "አመሳስል" in lower ->
                VoiceCommandResult(text, VoiceCommandAction.OPEN_DRIVE_SYNC, feedbackAmharic = "የGoogle Drive ማመሳሰያ ተከፍቷል።")

            else ->
                VoiceCommandResult(
                    transcript = text,
                    action = VoiceCommandAction.ASK_COMPANION,
                    query = text,
                    feedbackAmharic = "ጥያቄው ወደ ወዳጅህ Gemini ተልኳል።"
                )
        }
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun synthesizeSpeechWav(
        textToSpeak: String,
        voiceName: String = "Charon",
        customApiKey: String = "",
        useCustomKey: Boolean = false
    ): Result<ByteArray> {
        val cleanText = textToSpeak
            .replace(Regex("""[*_`#>]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(2400)
        if (cleanText.isBlank()) {
            return Result.failure(IllegalArgumentException("ለማንበብ ጽሁፍ የለም።"))
        }

        val ttsModels = listOf("gemini-3.8-flash-tts", "gemini-3.1-flash-tts-preview")

        if (useCustomKey && customApiKey.isNotBlank()) {
            try {
                val wavBytes = callCustomRestTts(
                    apiKey = customApiKey,
                    textToSpeak = cleanText,
                    voiceName = voiceName,
                    modelIds = ttsModels
                )
                return Result.success(wavBytes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isNetworkOfflineError(e) || isInvalidApiKeyError(e.message.orEmpty())) {
                    return Result.failure(e)
                }
                Log.w(TAG, "Custom REST TTS failed, falling back to Firebase AI Logic: ${e.message}")
            }
        }

        var lastError: Throwable? = null
        for (modelName in ttsModels) {
            currentCoroutineContext().ensureActive()
            try {
                val ttsConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(voice = Voice(voiceName))
                }
                val ttsModel = Firebase.ai.generativeModel(
                    modelName = modelName,
                    generationConfig = ttsConfig
                )
                val prompt = content {
                    text(
                        text = cleanText,
                        speechMetadata = SpeechMetadata(style = "calm, respectful, clear Ethiopian judicial colleague")
                    )
                }
                val response = withTimeout(45_000L) {
                    ttsModel.generateContent(prompt)
                }
                val inlinePart = response.candidates.firstOrNull()
                    ?.content
                    ?.parts
                    ?.filterIsInstance<InlineDataPart>()
                    ?.firstOrNull()
                    ?: error("የድምፅ ምላሽ አልተገኘም።")
                val rawBytes = inlinePart.inlineData
                return Result.success(ensurePlayableWavBytes(rawBytes, inlinePart.mimeType))
            } catch (e: CancellationException) {
                if (e !is TimeoutCancellationException) throw e
                lastError = e
            } catch (e: Exception) {
                lastError = e
                if (isNetworkOfflineError(e) || isAppCheckFailure(e)) {
                    return Result.failure(e)
                }
                Log.w(TAG, "Firebase TTS model $modelName failed: ${e.message}")
            }
        }
        return Result.failure(lastError ?: IllegalStateException("የድምፅ ምላሽ ማዘጋጀት አልተቻለም።"))
    }

    private suspend fun callCustomRestTts(
        apiKey: String,
        textToSpeak: String,
        voiceName: String,
        modelIds: List<String>
    ): ByteArray = withContext(Dispatchers.IO) {
        var lastError: Exception? = null
        for (modelId in modelIds) {
            currentCoroutineContext().ensureActive()
            val bodyJson = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", textToSpeak)))
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("responseModalities", JSONArray().put("AUDIO"))
                        put(
                            "speechConfig",
                            JSONObject().put(
                                "voiceConfig",
                                JSONObject().put(
                                    "prebuiltVoiceConfig",
                                    JSONObject().put("voiceName", voiceName)
                                )
                            )
                        )
                    }
                )
            }

            val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
            val request = Request.Builder()
                .url(url)
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            try {
                okHttpClient.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        val json = JSONObject(rawBody)
                        val respParts = json.optJSONArray("candidates")
                            ?.optJSONObject(0)
                            ?.optJSONObject("content")
                            ?.optJSONArray("parts")
                        if (respParts != null) {
                            for (i in 0 until respParts.length()) {
                                val partObj = respParts.optJSONObject(i) ?: continue
                                val inline = partObj.optJSONObject("inlineData")
                                    ?: partObj.optJSONObject("inline_data")
                                    ?: continue
                                val b64 = inline.optString("data", "")
                                if (b64.isNotBlank()) {
                                    val mime = inline.optString("mimeType", "").ifBlank {
                                        inline.optString("mime_type", "audio/wav")
                                    }
                                    val decoded = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                                    return@withContext ensurePlayableWavBytes(decoded, mime)
                                }
                            }
                        }
                        throw IllegalStateException("ከGemini TTS ድምፅ አልተገኘም።")
                    } else {
                        val errMsg = extractRestErrorMessage(rawBody)
                        val ex = IllegalStateException("የTTS API ስህተት (${response.code}): $errMsg")
                        if (isInvalidApiKeyError(errMsg) || response.code == 401) throw ex
                        lastError = ex
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isNetworkOfflineError(e) || isInvalidApiKeyError(e.message.orEmpty())) throw e
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("የTTS አገልግሎት ስህተት ተከስቷል።")
    }

    private fun ensurePlayableWavBytes(audioBytes: ByteArray, mimeType: String): ByteArray {
        val hasRiffHeader = audioBytes.size >= 12 &&
            audioBytes[0] == 'R'.code.toByte() &&
            audioBytes[1] == 'I'.code.toByte() &&
            audioBytes[2] == 'F'.code.toByte() &&
            audioBytes[3] == 'F'.code.toByte()
        if (hasRiffHeader) return audioBytes

        val lowerMime = mimeType.lowercase()
        val isCompressedFormat = "mp3" in lowerMime || "mpeg" in lowerMime ||
            "ogg" in lowerMime || "opus" in lowerMime ||
            "aac" in lowerMime || "mp4" in lowerMime || "flac" in lowerMime
        if (isCompressedFormat) return audioBytes

        val sampleRate = Regex("""rate=(\d+)""").find(lowerMime)
            ?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(8000, 96000) ?: 24000
        val channels = Regex("""channels=(\d+)""").find(lowerMime)
            ?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 2) ?: 1

        val bitsPerSample = 16
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val dataSize = audioBytes.size
        val chunkSize = 36 + dataSize

        return ByteArray(44 + dataSize).apply {
            this[0] = 'R'.code.toByte()
            this[1] = 'I'.code.toByte()
            this[2] = 'F'.code.toByte()
            this[3] = 'F'.code.toByte()
            writeIntLe(4, chunkSize)
            this[8] = 'W'.code.toByte()
            this[9] = 'A'.code.toByte()
            this[10] = 'V'.code.toByte()
            this[11] = 'E'.code.toByte()
            this[12] = 'f'.code.toByte()
            this[13] = 'm'.code.toByte()
            this[14] = 't'.code.toByte()
            this[15] = ' '.code.toByte()
            writeIntLe(16, 16)
            writeShortLe(20, 1)
            writeShortLe(22, channels)
            writeIntLe(24, sampleRate)
            writeIntLe(28, byteRate)
            writeShortLe(32, blockAlign)
            writeShortLe(34, bitsPerSample)
            this[36] = 'd'.code.toByte()
            this[37] = 'a'.code.toByte()
            this[38] = 't'.code.toByte()
            this[39] = 'a'.code.toByte()
            writeIntLe(40, dataSize)
            System.arraycopy(audioBytes, 0, this, 44, dataSize)
        }
    }

    private fun ByteArray.writeIntLe(offset: Int, value: Int) {
        this[offset] = (value and 0xFF).toByte()
        this[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        this[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        this[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun ByteArray.writeShortLe(offset: Int, value: Int) {
        this[offset] = (value and 0xFF).toByte()
        this[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }

    private suspend fun callCustomRestGenerate(
        apiKey: String,
        modelId: String,
        promptText: String,
        images: List<Bitmap>,
        inlineAudio: Pair<ByteArray, String>? = null,
        inlinePdfs: List<ByteArray> = emptyList(),
        systemInstructionText: String = JudicialPrompts.SYSTEM_INSTRUCTION,
        history: List<RefinementMessage> = emptyList()
    ): String = callCustomRestGenerateDetailed(
        apiKey = apiKey,
        modelId = modelId,
        promptText = promptText,
        images = images,
        inlineAudio = inlineAudio,
        inlinePdfs = inlinePdfs,
        enableGoogleSearch = false,
        systemInstructionText = systemInstructionText,
        history = history
    ).text

    private suspend fun callCustomRestGenerateDetailed(
        apiKey: String,
        modelId: String,
        promptText: String,
        images: List<Bitmap>,
        inlineAudio: Pair<ByteArray, String>? = null,
        inlinePdfs: List<ByteArray> = emptyList(),
        enableGoogleSearch: Boolean = false,
        systemInstructionText: String = JudicialPrompts.SYSTEM_INSTRUCTION,
        history: List<RefinementMessage> = emptyList()
    ): CompanionChatReply = withContext(Dispatchers.IO) {
        val parts = JSONArray().apply {
            put(JSONObject().put("text", promptText))
            if (inlineAudio != null) {
                val (audioBytes, audioMime) = inlineAudio
                val base64Audio = android.util.Base64.encodeToString(
                    audioBytes,
                    android.util.Base64.NO_WRAP
                )
                put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", audioMime)
                            .put("data", base64Audio)
                    )
                )
            }
            inlinePdfs.forEach { pdfBytes ->
                val base64Pdf = android.util.Base64.encodeToString(
                    pdfBytes,
                    android.util.Base64.NO_WRAP
                )
                put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", "application/pdf")
                            .put("data", base64Pdf)
                    )
                )
            }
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

        val contentsArray = JSONArray().apply {
            history.forEach { msg ->
                put(
                    JSONObject()
                        .put("role", if (msg.role == "model") "model" else "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", msg.content)))
                )
            }
            put(JSONObject().put("role", "user").put("parts", parts))
        }

        val normalizedPrimary = normalizeModelId(modelId)
        val modelCandidates = listOf(
            normalizedPrimary,
            AiModelOption.HYDROGEN.modelId,
            AiModelOption.FLASH_38.modelId,
            AiModelOption.FLASH_LITE_35.modelId
        ).distinct()

        val attempts = buildList {
            modelCandidates.forEach { candidateId ->
                add(candidateId to enableGoogleSearch)
            }
            if (enableGoogleSearch) {
                add(AiModelOption.FLASH_LITE_35.modelId to false)
            }
        }

        var lastException: Exception? = null

        for ((candidateId, useSearchTool) in attempts) {
            var includeThinkingConfig = true
            for (attempt in 0 until MAX_SAME_MODEL_ATTEMPTS) {
                currentCoroutineContext().ensureActive()
                val bodyJson = JSONObject().apply {
                    put(
                        "system_instruction",
                        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstructionText)))
                    )
                    put("contents", contentsArray)
                    if (useSearchTool) {
                        put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
                    }
                    put(
                        "generationConfig",
                        JSONObject().apply {
                            put("maxOutputTokens", 16384)
                            if (includeThinkingConfig) {
                                put(
                                    "thinkingConfig",
                                    JSONObject().put("thinkingLevel", restThinkingLevelName(candidateId))
                                )
                            }
                        }
                    )
                }

                val url = "https://generativelanguage.googleapis.com/v1beta/models/$candidateId:generateContent?key=$apiKey"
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
                            val firstCandidate = candidates?.optJSONObject(0)
                            val contentObj = firstCandidate?.optJSONObject("content")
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
                            val gm = firstCandidate?.optJSONObject("groundingMetadata")
                            val chunks = gm?.optJSONArray("groundingChunks")
                            val sources = buildList {
                                if (chunks != null) {
                                    for (i in 0 until chunks.length()) {
                                        val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
                                        val uri = web.optString("uri", "")
                                        if (uri.isNotBlank()) {
                                            add(
                                                GroundedSource(
                                                    title = web.optString("title", uri).ifBlank { uri },
                                                    uri = uri
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            val suggestionHtml = gm?.optJSONObject("searchEntryPoint")
                                ?.optString("renderedContent", "")
                                .orEmpty()
                            return@withContext CompanionChatReply(
                                text = textOut,
                                sources = sources,
                                searchSuggestionHtml = suggestionHtml
                            )
                        }

                        val code = response.code
                        val errMsg = extractRestErrorMessage(rawBody)
                        if (code == 400 && "thinking" in errMsg.lowercase() && includeThinkingConfig) {
                            includeThinkingConfig = false
                            continue
                        }
                        if (isInvalidApiKeyError(errMsg) || code == 401) {
                            throw IllegalStateException("የAPI ስህተት ($code): $errMsg")
                        }
                        lastException = IllegalStateException("የAPI ስህተት ($code): $errMsg")
                        if ((code == 429 || code == 503 || code == 504) && attempt < MAX_SAME_MODEL_ATTEMPTS - 1) {
                            delay(900L * (attempt + 1))
                            continue
                        }
                        // 404/403/400/exhausted 429 -> advance to next candidate model
                        break
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastException = e
                    if (isNetworkOfflineError(e) || isInvalidApiKeyError(e.message.orEmpty())) {
                        throw e
                    }
                    if (attempt < MAX_SAME_MODEL_ATTEMPTS - 1 && isTransientRetryable(e)) {
                        delay(900L * (attempt + 1))
                    } else {
                        break
                    }
                }
            }
        }
        throw lastException ?: IllegalStateException("ያልታወቀ የግንኙነት ስህተት ተከስቷል።")
    }

    private fun stripMarkdownJsonFence(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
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
            "app check" in lower || "appcheck" in lower ->
                "የFirebase App Check ማረጋገጫ ችግር ተከስቷል። እባክዎ የራስዎን API Key ይጠቀሙ ወይም መተግበሪያውን ዘግተው ይክፈቱ።"
            "429" in lower || "quota" in lower || "resource_exhausted" in lower || "rate limit" in lower ->
                "የአገልግሎት ኮታ (429) ለጊዜው ሞልቷል። የግል API Key እየተጠቀሙ ከሆነ ወደ ነባሪ Firebase AI መልሰው ይሞክሩ።"
            "503" in lower || "overloaded" in lower || "unavailable" in lower ->
                "የGemini አገልጋይ ለጊዜው ተጨናንቋል (503)። እባክዎ እንደገና ይሞክሩ።"
            "401" in lower || "403" in lower || "api key" in lower || "api_key_invalid" in lower || "permission" in lower ->
                "የማረጋገጫ ወይም የAPI Key ችግር ተከስቷል ($msg)።"
            "unknownhost" in lower || "connect" in lower || "network" in lower ->
                "የኢንተርኔት ግንኙነት የለም። መረጃዎ በስልኩ ላይ ተቀምጧል፤ መስመር ሲኖር ይሞክሩ።"
            msg.isNotBlank() -> "ስህተት ተከስቷል፡ $msg"
            else -> "ያልታወቀ ስህተት ተከስቷል። እባክዎ እንደገና ይሞክሩ።"
        }
    }
}
