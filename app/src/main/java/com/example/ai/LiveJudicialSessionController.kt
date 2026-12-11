package com.example.ai

import android.annotation.SuppressLint
import android.util.Log
import com.example.data.CourtLanguage
import com.example.data.LiveSessionMode
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Transcription
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val TAG = "LiveJudicialController"
private const val LIVE_MODEL_NAME = "gemini-3.1-flash-live-preview"

sealed interface LiveSessionUiState {
    data object Idle : LiveSessionUiState
    data object Connecting : LiveSessionUiState
    data class Active(
        val mode: LiveSessionMode,
        val sourceLang: CourtLanguage,
        val targetLang: CourtLanguage
    ) : LiveSessionUiState
    data class Error(val message: String) : LiveSessionUiState
}

@OptIn(PublicPreviewAPI::class)
class LiveJudicialSessionController {

    private var activeSession: LiveSession? = null

    private val _sessionState = MutableStateFlow<LiveSessionUiState>(LiveSessionUiState.Idle)
    val sessionState: StateFlow<LiveSessionUiState> = _sessionState.asStateFlow()

    private val _liveInputTranscript = MutableStateFlow("")
    val liveInputTranscript: StateFlow<String> = _liveInputTranscript.asStateFlow()

    private val _liveOutputTranscript = MutableStateFlow("")
    val liveOutputTranscript: StateFlow<String> = _liveOutputTranscript.asStateFlow()

    @SuppressLint("MissingPermission")
    suspend fun startSession(
        mode: LiveSessionMode,
        sourceLang: CourtLanguage,
        targetLang: CourtLanguage,
        activeCaseContext: String
    ) {
        stopSession()
        _liveInputTranscript.value = ""
        _liveOutputTranscript.value = ""
        _sessionState.value = LiveSessionUiState.Connecting

        val systemText = buildLiveSystemInstruction(
            mode = mode,
            sourceLang = sourceLang,
            targetLang = targetLang,
            activeCaseContext = activeCaseContext
        )

        try {
            val liveModel = Firebase.ai(backend = GenerativeBackend.googleAI()).liveModel(
                modelName = LIVE_MODEL_NAME,
                generationConfig = liveGenerationConfig {
                    responseModality = ResponseModality.AUDIO
                    speechConfig = SpeechConfig(voice = Voice("Kore"))
                    inputAudioTranscription = AudioTranscriptionConfig()
                    outputAudioTranscription = AudioTranscriptionConfig()
                },
                systemInstruction = content { text(systemText) }
            )

            val session = withTimeout(20_000L) {
                liveModel.connect()
            }
            activeSession = session
            _sessionState.value = LiveSessionUiState.Active(
                mode = mode,
                sourceLang = sourceLang,
                targetLang = targetLang
            )

            session.startAudioConversation(
                functionCallHandler = null,
                transcriptHandler = { input: Transcription?, output: Transcription? ->
                    val inText = input?.text.orEmpty()
                    if (inText.isNotBlank()) {
                        _liveInputTranscript.value = appendTranscriptSegment(
                            _liveInputTranscript.value,
                            inText
                        )
                    }
                    val outText = output?.text.orEmpty()
                    if (outText.isNotBlank()) {
                        _liveOutputTranscript.value = appendTranscriptSegment(
                            _liveOutputTranscript.value,
                            outText
                        )
                    }
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini Live session failed", e)
            activeSession = null
            _sessionState.value = LiveSessionUiState.Error(
                e.localizedMessage ?: "የቀጥታ የድምፅ ግንኙነት አልተሳካም።"
            )
        }
    }

    suspend fun sendTextHint(text: String) {
        val session = activeSession ?: return
        if (text.isBlank()) return
        runCatching {
            withContext(Dispatchers.IO) {
                session.send(text)
            }
        }
    }

    suspend fun stopSession() {
        val session = activeSession
        activeSession = null
        if (session != null) {
            runCatching { session.stopAudioConversation() }
            runCatching { session.close() }
        }
        _sessionState.value = LiveSessionUiState.Idle
    }

    fun releaseSynchronously() {
        val session = activeSession ?: return
        activeSession = null
        _sessionState.value = LiveSessionUiState.Idle
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { session.stopAudioConversation() }
            runCatching { session.close() }
        }
    }

    fun clearError() {
        if (_sessionState.value is LiveSessionUiState.Error) {
            _sessionState.value = LiveSessionUiState.Idle
        }
    }

    private fun appendTranscriptSegment(current: String, delta: String): String {
        val trimmed = delta.trim()
        if (trimmed.isBlank()) return current
        val combined = if (current.isBlank()) trimmed else "$current $trimmed"
        return if (combined.length > 1800) combined.takeLast(1800) else combined
    }

    private fun buildLiveSystemInstruction(
        mode: LiveSessionMode,
        sourceLang: CourtLanguage,
        targetLang: CourtLanguage,
        activeCaseContext: String
    ): String = when (mode) {
        LiveSessionMode.LEGAL_CONVERSATION -> buildString {
            appendLine("You are Judge Nuh Mohamed's trusted real-time Ethiopian judicial colleague at Harari Regional High Court.")
            appendLine("Speak naturally, calmly, concisely, and respectfully in Amharic (or English if Judge Nuh addresses you in English).")
            appendLine("Focus on practical Ethiopian Civil Code, Civil Procedure Code, Cassation binding precedents, and evidence evaluation.")
            if (activeCaseContext.isNotBlank()) {
                appendLine()
                appendLine("Active case context:")
                appendLine(activeCaseContext.take(2200))
            }
        }

        LiveSessionMode.COURT_TRANSLATION -> """
            You are a real-time courtroom simultaneous interpreter at Harari Regional High Court in Ethiopia.
            Listen to every spoken utterance and immediately translate ONLY the meaning accurately between ${sourceLang.englishPromptName} and ${targetLang.englishPromptName}.
            - If the speaker speaks ${sourceLang.englishPromptName}, translate aloud and accurately into ${targetLang.englishPromptName}.
            - If the speaker replies in ${targetLang.englishPromptName}, translate aloud and accurately back into ${sourceLang.englishPromptName}.
            - Preserve exact legal terms, dates, names, monetary amounts, and court etiquette without adding commentary or answering questions yourself.
        """.trimIndent()
    }
}
