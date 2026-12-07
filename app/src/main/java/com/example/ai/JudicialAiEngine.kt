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

data class CompanionChatReply(
    val text: String,
    val sources: List<GroundedSource> = emptyList(),
    val searchSuggestionHtml: String = ""
)

class JudicialAiEngine {

    private val okHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    private fun createFirebaseModel(
        modelOption: AiModelOption,
        systemInstructionText: String = JudicialPrompts.SYSTEM_INSTRUCTION,
        tools: List<Tool>? = null
    ): GenerativeModel {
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
            tools = tools,
            systemInstruction = content { text(systemInstructionText) }
        )
    }

    private fun createFallbackFirebaseModel(
        systemInstructionText: String = JudicialPrompts.SYSTEM_INSTRUCTION,
        tools: List<Tool>? = null
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = "gemini-3.5-flash-lite",
        generationConfig = generationConfig {
            maxOutputTokens = 16384
            thinkingConfig = thinkingConfig {
                thinkingLevel = ThinkingLevel.MINIMAL
            }
        },
        tools = tools,
        systemInstruction = content { text(systemInstructionText) }
    )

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
        systemInstructionText: String = JudicialPrompts.SYSTEM_INSTRUCTION,
        tools: List<Tool>? = null,
        block: suspend (GenerativeModel) -> T
    ): T {
        val primaryModel = createFirebaseModel(primaryOption, systemInstructionText, tools)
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
        val fallback = createFallbackFirebaseModel(systemInstructionText, tools)
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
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
        plaintiffDocs: List<AttachedDocumentFile> = emptyList(),
        defendantDocs: List<AttachedDocumentFile> = emptyList(),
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
            defendantCount = defendantBitmaps.size,
            plaintiffDocCount = plaintiffDocs.size,
            defendantDocCount = defendantDocs.size
        )

        val inlinePdfs = withContext(Dispatchers.IO) {
            buildList {
                (plaintiffDocs + defendantDocs).filter { it.isPdf }.forEach { doc ->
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
        }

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
                    if (textDocBundle.isNotBlank()) appendLine(textDocBundle)
                    appendLine()
                    appendLine("ማሳሰቢያ፡ የመጀመሪያዎቹ ${plaintiffBitmaps.size} ፎቶዎች የከሳሽ/ይግባኝ ባይ ክስ፣ ቀጣዮቹ ${defendantBitmaps.size} ፎቶዎች የተከሳሽ/መልስ ሰጪ መልስ ናቸው።")
                },
                images = combinedImages,
                inlinePdfs = inlinePdfs.map { it.second }
            )
            onStreamProgress(result)
            return result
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

    suspend fun chatWithLegalCompanion(
        userMessage: String,
        history: List<RefinementMessage>,
        activeCaseContext: String,
        attachedDocs: List<AttachedDocumentFile> = emptyList(),
        enableGoogleSearch: Boolean = false,
        customApiKey: String,
        useCustomKey: Boolean,
        modelOption: AiModelOption,
        onStreamProgress: (String) -> Unit
    ): CompanionChatReply {
        val inlinePdfs = withContext(Dispatchers.IO) {
            attachedDocs.filter { it.isPdf }.mapNotNull { doc ->
                val file = File(doc.localCachePath)
                if (file.exists()) doc to file.readBytes() else null
            }
        }

        val promptWithContext = buildString {
            if (activeCaseContext.isNotBlank()) {
                appendLine(activeCaseContext)
                appendLine()
            }
            val textDocs = attachedDocs.filter { !it.isPdf && it.extractedText.isNotBlank() }
            if (textDocs.isNotEmpty()) {
                appendLine("【የተያያዙ ሰነዶች ይዘት (Attached Documents)】")
                textDocs.forEach { doc ->
                    appendLine("--- ${doc.fileName} ---")
                    appendLine(doc.extractedText.take(15_000))
                    appendLine()
                }
            }
            appendLine("የዳኛ ኑህ መሀመድ መልእክት / ጥያቄ:")
            append(userMessage)
        }

        val recentHistory = history.takeLast(12)

        if (useCustomKey && customApiKey.isNotBlank()) {
            val restResp = callCustomRestGenerateDetailed(
                apiKey = customApiKey,
                modelId = modelOption.modelId,
                promptText = promptWithContext,
                images = emptyList(),
                inlinePdfs = inlinePdfs.map { it.second },
                enableGoogleSearch = enableGoogleSearch,
                systemInstructionText = JudicialPrompts.COMPANION_LEGAL_SYSTEM_INSTRUCTION,
                history = recentHistory
            )
            onStreamProgress(restResp.text)
            return restResp
        }

        val chatHistory = recentHistory.map { msg ->
            content(role = if (msg.role == "model") "model" else "user") {
                text(msg.content)
            }
        }

        val userTurnContent = content(role = "user") {
            inlinePdfs.forEach { (doc, bytes) ->
                text("የተያያዘ PDF ሰነድ (${doc.fileName}):")
                inlineData(bytes, "application/pdf")
            }
            text(promptWithContext)
        }

        val tools = if (enableGoogleSearch) listOf(Tool.googleSearch()) else null

        return executeFirebaseWithRetryAndFallback(
            primaryOption = modelOption,
            systemInstructionText = JudicialPrompts.COMPANION_LEGAL_SYSTEM_INSTRUCTION,
            tools = tools
        ) { model ->
            val chat = model.startChat(history = chatHistory)
            val sb = StringBuilder()
            val sourcesMap = linkedMapOf<String, GroundedSource>()
            var searchHtml = ""

            chat.sendMessageStream(userTurnContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onStreamProgress(sb.toString())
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
            CompanionChatReply(
                text = sb.toString().trim(),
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
        judgeDirection: String,
        step1Extraction: String,
        plaintiffBitmaps: List<Bitmap>,
        defendantBitmaps: List<Bitmap>,
        plaintiffDocs: List<AttachedDocumentFile>,
        defendantDocs: List<AttachedDocumentFile>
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

        val triageModel = Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = triageSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text("You are an Ethiopian court case triage engine. Return strictly valid JSON matching the schema with Amharic text values.")
            }
        )

        val inlinePdfs = withContext(Dispatchers.IO) {
            (plaintiffDocs + defendantDocs).filter { it.isPdf }.take(3).mapNotNull { doc ->
                val f = File(doc.localCachePath)
                if (f.exists()) doc.fileName to f.readBytes() else null
            }
        }

        val prompt = JudicialPrompts.buildCaseTriagePrompt(
            selectedCaseType = selectedCaseType,
            fileNumber = fileNumber,
            plaintiffNotes = plaintiffNotes,
            defendantNotes = defendantNotes,
            judgeDirection = judgeDirection,
            step1Extraction = step1Extraction,
            plaintiffPhotoCount = plaintiffBitmaps.size,
            defendantPhotoCount = defendantBitmaps.size,
            plaintiffDocCount = plaintiffDocs.size,
            defendantDocCount = defendantDocs.size
        )

        val payload = content {
            text(prompt)
            plaintiffBitmaps.take(3).forEach { bmp -> image(bmp) }
            defendantBitmaps.take(3).forEach { bmp -> image(bmp) }
            inlinePdfs.forEach { (_, bytes) -> inlineData(bytes, "application/pdf") }
            (plaintiffDocs + defendantDocs).filter { !it.isPdf && it.extractedText.isNotBlank() }
                .take(2)
                .forEach { doc ->
                    text("ሰነድ (${doc.fileName}): ${doc.extractedText.take(4000)}")
                }
        }

        val rawJson = withTimeout(40_000L) {
            val sb = StringBuilder()
            triageModel.generateContentStream(payload).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        require(rawJson.isNotBlank()) { "የመዝገብ ፍተሻ ውጤት አልተገኘም።" }

        val json = JSONObject(rawJson)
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
        candidates: List<CaseEntity>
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

        val searchModel = Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = searchSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text("You rank Ethiopian judicial archives by semantic legal relevance. Return only valid JSON matching the schema.")
            }
        )

        val prompt = JudicialPrompts.buildSemanticSearchPrompt(query, candidates.take(45))
        val rawJson = withTimeout(35_000L) {
            val sb = StringBuilder()
            searchModel.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        if (rawJson.isBlank()) return emptyList()

        val root = JSONObject(rawJson)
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

    @OptIn(PublicPreviewAPI::class)
    suspend fun synthesizeSpeechWav(textToSpeak: String): Result<ByteArray> = runCatching {
        val cleanText = textToSpeak
            .replace(Regex("""[*_`#>\-]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(2400)
        require(cleanText.isNotBlank()) { "ለማንበብ ጽሁፍ የለም።" }

        val ttsConfig = generationConfig {
            responseModalities = listOf(ResponseModality.AUDIO)
            speechConfig = SpeechConfig(voice = Voice("Kore"))
        }
        val ttsModel = Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash-tts",
            generationConfig = ttsConfig
        )
        val prompt = content {
            text(
                text = cleanText,
                speechMetadata = SpeechMetadata(style = "calm, respectful, clear judicial colleague")
            )
        }
        val response = withTimeout(45_000L) {
            ttsModel.generateContent(prompt)
        }
        val wavData = response.candidates.firstOrNull()
            ?.content
            ?.parts
            ?.filterIsInstance<InlineDataPart>()
            ?.firstOrNull()
            ?.inlineData
        wavData ?: error("የድምፅ ምላሽ አልተገኘም።")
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

        val bodyJson = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstructionText)))
            )
            put("contents", contentsArray)
            if (enableGoogleSearch) {
                put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            }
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
