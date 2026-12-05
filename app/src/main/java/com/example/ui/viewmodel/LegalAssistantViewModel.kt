package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.drive.DriveSyncLog
import com.example.data.drive.GoogleAccountProfile
import com.example.data.local.ArchivedCaseEntity
import com.example.data.local.PendingSyncTaskEntity
import com.example.data.local.QualityReward
import com.example.data.model.BenchMode
import com.example.data.model.ChatMessage
import com.example.data.model.ImportedArchiveCandidate
import com.example.data.model.JudgmentType
import com.example.data.model.LegalAttachment
import com.example.data.model.RefinementTurn
import com.example.data.model.SyncStatus
import com.example.data.repository.LegalAssistantRepository
import com.example.data.repository.StyleLearningEngine
import com.example.data.service.GeminiLegalService
import com.example.ui.components.VoiceActionType
import com.example.util.AudioRecorderHelper
import com.example.util.DeviceIntegrationHelper
import com.example.util.DocumentUtils
import com.example.util.EthiopianCalendarUtils
import com.example.util.TextToSpeechHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LegalAssistantViewModel(
    private val repository: LegalAssistantRepository
) : ViewModel() {

    private val offlineSyncMutex = Mutex()
    private val geminiService = GeminiLegalService(
        apiKeyProvider = { repository.getEffectiveApiKey() },
        appContext = repository.appContext,
        preferredModelProvider = { repository.getSelectedGeminiModel() }
    )
    private val audioRecorder = AudioRecorderHelper(repository.appContext)
    private val ttsHelper = TextToSpeechHelper(repository.appContext)

    // Voice conversation & Speech-to-text States
    val isRecordingVoice: StateFlow<Boolean> = audioRecorder.isRecording
    val voiceAmplitude: StateFlow<Float> = audioRecorder.amplitude

    private val _isVoiceProcessing = MutableStateFlow(false)
    val isVoiceProcessing: StateFlow<Boolean> = _isVoiceProcessing.asStateFlow()

    private val _showVoiceModal = MutableStateFlow(false)
    val showVoiceModal: StateFlow<Boolean> = _showVoiceModal.asStateFlow()

    private val _voiceModalTarget = MutableStateFlow("CHAT_INPUT")
    val voiceModalTarget: StateFlow<String> = _voiceModalTarget.asStateFlow()

    private val _voiceActionType = MutableStateFlow(VoiceActionType.TRANSCRIPTION_TO_TEXT)
    val voiceActionType: StateFlow<VoiceActionType> = _voiceActionType.asStateFlow()

    val isTtsSpeaking: StateFlow<Boolean> = ttsHelper.isSpeaking
    val currentSpeakingUtteranceId: StateFlow<String?> = ttsHelper.currentUtteranceId

    private var amplitudeJob: Job? = null

    // Primary Menus:
    // 0 = መዝገብ እና ውይይት (Case Workspace & Discussion)
    // 1 = ፍለጋ (Online Search - Cassation & Laws)
    // 2 = Archives (Historical Uploads, Style Learning & Tamper-Proof PDF)
    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    // API Key & Gemini Model Version
    private val _apiKeyInput = MutableStateFlow(repository.customApiKey.value)
    val apiKeyInput: StateFlow<String> = _apiKeyInput.asStateFlow()

    val selectedGeminiModel: StateFlow<String> = repository.selectedGeminiModel

    private val _isApiKeyVisible = MutableStateFlow(false)
    val isApiKeyVisible: StateFlow<Boolean> = _isApiKeyVisible.asStateFlow()

    // Status message / toast
    private val _userFeedbackMessage = MutableStateFlow<String?>(null)
    val userFeedbackMessage: StateFlow<String?> = _userFeedbackMessage.asStateFlow()

    // Offline-First Sync Status
    val isOnline: StateFlow<Boolean> = repository.isOnline
    private val _isBackgroundSyncing = MutableStateFlow(false)
    val syncStatus: StateFlow<SyncStatus> = combine(
        repository.isOnline,
        repository.pendingSyncCount,
        _isBackgroundSyncing
    ) { online, pendingCount, syncing ->
        when {
            syncing -> SyncStatus.Syncing("በመመሳከር ላይ...")
            pendingCount > 0 || !online -> SyncStatus.PendingSync(pendingCount, online)
            else -> SyncStatus.Synced
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SyncStatus.Synced
    )

    // Google Drive & Account Sync State
    val googleAccountProfile: StateFlow<GoogleAccountProfile> = repository.googleAccountProfile
    val isDriveSyncing: StateFlow<Boolean> = repository.isDriveSyncing
    val driveSyncProgress: StateFlow<String> = repository.driveSyncProgress
    val driveSyncLogs: StateFlow<List<DriveSyncLog>> = repository.driveSyncLogs
    val autoSyncToDrive: StateFlow<Boolean> = repository.autoSync

    private val _showDriveSyncDialog = MutableStateFlow(false)
    val showDriveSyncDialog: StateFlow<Boolean> = _showDriveSyncDialog.asStateFlow()

    // ==========================================
    // 1. ውይይትና ማጠቃለያ (Discussion Sub-Tab) State
    // ==========================================
    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(
        listOf(
            ChatMessage(
                text = "ሰላም ክቡር ዳኛ ኑህ መሀመድ / ረዳት ዳኛ። የሐረሪ ክልል ከፍተኛ ፍርድ ቤት የህግ ረዳት አሲስታንት ነኝ። በማንኛውም የህግ ጥያቄ፣ የሰበር ውሳኔ ማጣቀሻ፣ የክስ ሰነድ፣ ውል ወይም ፍሬ ነገር ላይ መወያየትና ማንኛውንም ሰነድ ማጠቃለል ይችላሉ።",
                isUser = false
            )
        )
    )
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _chatInput = MutableStateFlow("")
    val chatInput: StateFlow<String> = _chatInput.asStateFlow()

    private val _chatAttachments = MutableStateFlow<List<LegalAttachment>>(emptyList())
    val chatAttachments: StateFlow<List<LegalAttachment>> = _chatAttachments.asStateFlow()

    private val _isChatProcessing = MutableStateFlow(false)
    val isChatProcessing: StateFlow<Boolean> = _isChatProcessing.asStateFlow()

    private val _currentSummary = MutableStateFlow<String?>(null)
    val currentSummary: StateFlow<String?> = _currentSummary.asStateFlow()

    // ==========================================
    // 2. መዝገብ እና ውይይት (Case Workspace) State
    // ==========================================
    private val _caseNumber = MutableStateFlow("")
    val caseNumber: StateFlow<String> = _caseNumber.asStateFlow()

    private val _caseDateEth = MutableStateFlow(EthiopianCalendarUtils.todayFormatted())
    val caseDateEth: StateFlow<String> = _caseDateEth.asStateFlow()

    private val _scheduledDateEth = MutableStateFlow("")
    val scheduledDateEth: StateFlow<String> = _scheduledDateEth.asStateFlow()

    private val _benchMode = MutableStateFlow(BenchMode.SINGLE)
    val benchMode: StateFlow<BenchMode> = _benchMode.asStateFlow()

    private val _selectedJudges = MutableStateFlow(listOf("ኑህ መሀመድ"))
    val selectedJudges: StateFlow<List<String>> = _selectedJudges.asStateFlow()

    private val _customNotes = MutableStateFlow("")
    val customNotes: StateFlow<String> = _customNotes.asStateFlow()

    private val _plaintiffAttachments = MutableStateFlow<List<LegalAttachment>>(emptyList())
    val plaintiffAttachments: StateFlow<List<LegalAttachment>> = _plaintiffAttachments.asStateFlow()

    private val _defendantAttachments = MutableStateFlow<List<LegalAttachment>>(emptyList())
    val defendantAttachments: StateFlow<List<LegalAttachment>> = _defendantAttachments.asStateFlow()

    private val _isDraftProcessing = MutableStateFlow(false)
    val isDraftProcessing: StateFlow<Boolean> = _isDraftProcessing.asStateFlow()

    private val _draftProcessingStage = MutableStateFlow("")
    val draftProcessingStage: StateFlow<String> = _draftProcessingStage.asStateFlow()

    private val _selectedJudgmentType = MutableStateFlow(JudgmentType.APPEAL)
    val selectedJudgmentType: StateFlow<JudgmentType> = _selectedJudgmentType.asStateFlow()

    private val _currentDraft = MutableStateFlow<String?>(null)
    val currentDraft: StateFlow<String?> = _currentDraft.asStateFlow()

    private val _draftArchivedSuccess = MutableStateFlow(false)
    val draftArchivedSuccess: StateFlow<Boolean> = _draftArchivedSuccess.asStateFlow()

    private val _caseRecordSubTab = MutableStateFlow(0)
    val caseRecordSubTab: StateFlow<Int> = _caseRecordSubTab.asStateFlow()

    private val _draftQualityReward = MutableStateFlow(QualityReward.UNRATED)
    val draftQualityReward: StateFlow<QualityReward> = _draftQualityReward.asStateFlow()

    private val _isRefiningDraft = MutableStateFlow(false)
    val isRefiningDraft: StateFlow<Boolean> = _isRefiningDraft.asStateFlow()

    private val _refinementInput = MutableStateFlow("")
    val refinementInput: StateFlow<String> = _refinementInput.asStateFlow()

    private val _refinementTurns = MutableStateFlow<List<RefinementTurn>>(emptyList())
    val refinementTurns: StateFlow<List<RefinementTurn>> = _refinementTurns.asStateFlow()

    private val _matchedStyleSummary = MutableStateFlow<String?>(null)
    val matchedStyleSummary: StateFlow<String?> = _matchedStyleSummary.asStateFlow()

    private var lastSavedDraftEntityId: Long? = null

    // ==========================================
    // 3. Online Search Bar State
    // ==========================================
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResult = MutableStateFlow<String?>(null)
    val searchResult: StateFlow<String?> = _searchResult.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    // ==========================================
    // 4. Archives & Dynamic Style Learning State
    // ==========================================
    private val _archiveSearchFilter = MutableStateFlow("")
    val archiveSearchFilter: StateFlow<String> = _archiveSearchFilter.asStateFlow()

    private val _archiveTypeFilter = MutableStateFlow("ALL")
    val archiveTypeFilter: StateFlow<String> = _archiveTypeFilter.asStateFlow()

    // Strict Archives folder separation: 0 = አዲስ የተዘጋጁ መዝገቦች (Worked), 1 = ለመማሪያ የተጫኑ ናሙናዎች (Uploaded Training Samples)
    private val _archiveSourceTab = MutableStateFlow(0)
    val archiveSourceTab: StateFlow<Int> = _archiveSourceTab.asStateFlow()

    val styleLearningCount: StateFlow<Int> = repository.styleLearningCount
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    private val _isImportingFiles = MutableStateFlow(false)
    val isImportingFiles: StateFlow<Boolean> = _isImportingFiles.asStateFlow()

    private val _pendingImportCandidates = MutableStateFlow<List<ImportedArchiveCandidate>>(emptyList())
    val pendingImportCandidates: StateFlow<List<ImportedArchiveCandidate>> = _pendingImportCandidates.asStateFlow()

    // Archives Biometric Lock State
    val isArchivesBiometricLockEnabled: StateFlow<Boolean> = repository.workspaceStore.archivesBiometricLockFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = true
        )

    private val _isArchivesUnlocked = MutableStateFlow(false)
    val isArchivesUnlocked: StateFlow<Boolean> = _isArchivesUnlocked.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val archivedCases: StateFlow<List<ArchivedCaseEntity>> = combine(
        _archiveSearchFilter.flatMapLatest { query ->
            if (query.isBlank()) repository.archivedCases
            else repository.searchArchived(query)
        },
        _archiveTypeFilter
    ) { list, typeFilter ->
        when (typeFilter) {
            "ALL" -> list
            "STYLE_REF" -> list.filter { it.isStyleReference }
            else -> list.filter {
                it.category == typeFilter || JudgmentType.fromLabel(it.category).labelAmharic == typeFilter
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repository.customApiKey.collect { key ->
                if (_apiKeyInput.value != key) {
                    _apiKeyInput.value = key
                }
            }
        }
        // Restore offline-first persisted workspace state
        viewModelScope.launch {
            val saved = repository.workspaceStore.getSnapshot()
            if (saved.caseNumber.isNotBlank() || !saved.currentDraft.isNullOrBlank() || saved.customNotes.isNotBlank()) {
                _caseNumber.value = saved.caseNumber
                _caseDateEth.value = saved.caseDateEth
                _scheduledDateEth.value = ""
                _selectedJudgmentType.value = saved.judgmentType
                _benchMode.value = saved.benchMode
                _selectedJudges.value = saved.selectedJudges
                _customNotes.value = saved.customNotes
                _currentDraft.value = saved.currentDraft
                _draftQualityReward.value = saved.qualityReward
            }
        }
        // Automatically flush queued offline tasks when network connectivity returns
        viewModelScope.launch {
            repository.isOnline.collect { online ->
                if (online) {
                    processPendingOfflineQueue()
                }
            }
        }
    }

    private fun persistWorkspaceLocally() {
        viewModelScope.launch {
            repository.workspaceStore.saveWorkspaceState(
                caseNumber = _caseNumber.value,
                caseDateEth = _caseDateEth.value,
                scheduledDateEth = _scheduledDateEth.value,
                judgmentType = _selectedJudgmentType.value,
                benchMode = _benchMode.value,
                selectedJudges = _selectedJudges.value,
                customNotes = _customNotes.value,
                currentDraft = _currentDraft.value,
                qualityReward = _draftQualityReward.value
            )
        }
    }

    private suspend fun processPendingOfflineQueue() {
        offlineSyncMutex.withLock {
            val pendingTasks = repository.getPendingTasksSnapshot()
            if (pendingTasks.isEmpty()) return

            _isBackgroundSyncing.value = true
            try {
                for (task in pendingTasks) {
                    repository.updatePendingTaskStatus(task.id, "PROCESSING")
                    val type = JudgmentType.entries.firstOrNull { it.name == task.judgmentTypeName } ?: JudgmentType.APPEAL
                    val judges = task.judgesCsv.split("|").map { it.trim() }.filter { it.isNotBlank() }

                    val plaintiffImages = mutableListOf<String>()
                    val plaintiffDocs = mutableListOf<String>()
                    val pArr = JSONArray(task.plaintiffUrisJson)
                    for (i in 0 until pArr.length()) {
                        val uri = pArr.getString(i).toUri()
                        val p = DocumentUtils.processDocumentUri(repository.appContext, uri)
                        if (p.extractedText != null) plaintiffDocs.add(p.extractedText)
                        plaintiffImages.addAll(p.renderedPagesBase64)
                    }

                    val defendantImages = mutableListOf<String>()
                    val defendantDocs = mutableListOf<String>()
                    val dArr = JSONArray(task.defendantUrisJson)
                    for (i in 0 until dArr.length()) {
                        val uri = dArr.getString(i).toUri()
                        val p = DocumentUtils.processDocumentUri(repository.appContext, uri)
                        if (p.extractedText != null) defendantDocs.add(p.extractedText)
                        defendantImages.addAll(p.renderedPagesBase64)
                    }

                    val allStored = repository.getAllArchivedCasesSnapshot()
                    val styleContext = StyleLearningEngine.buildStyleLearningContext(
                        allCases = allStored,
                        targetType = type,
                        caseNumber = task.caseNumber,
                        customNotes = task.customNotes,
                        judges = judges,
                        documentTexts = plaintiffDocs + defendantDocs
                    )

                    val result = geminiService.analyzeCaseAndDraftDecision(
                        plaintiffImageBase64List = plaintiffImages,
                        defendantImageBase64List = defendantImages,
                        plaintiffDocTexts = plaintiffDocs,
                        defendantDocTexts = defendantDocs,
                        caseNumber = task.caseNumber,
                        caseDateEth = task.caseDateEth,
                        scheduledDateEth = task.scheduledDateEth,
                        judges = judges,
                        customInstructions = task.customNotes,
                        judgmentType = type,
                        styleLearningPrompt = styleContext.promptInjectionBlock
                    )

                    if (result.isSuccess) {
                        val draftText = result.getOrNull().orEmpty()
                        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                        val savedId = repository.saveToArchive(
                            ArchivedCaseEntity(
                                caseNumber = task.caseNumber.ifBlank { "ያልተጠቀሰ" },
                                caseDateEth = task.caseDateEth,
                                scheduledDateEth = "",
                                judges = judges.joinToString("፣ "),
                                title = "${type.labelAmharic} ረቂቅ (ከመስመር ውጭ የተመሳከረ)",
                                category = type.labelAmharic,
                                judgmentText = draftText,
                                isStyleReference = false,
                                dateCreated = dateFormat.format(Date()),
                                syncStatus = "SYNCED"
                            )
                        )
                        if (_caseNumber.value == task.caseNumber && _currentDraft.value == null) {
                            lastSavedDraftEntityId = savedId
                            _currentDraft.value = draftText
                            persistWorkspaceLocally()
                        }
                        repository.deletePendingTask(task.id)
                        _userFeedbackMessage.value = "ከመስመር ውጭ የቆየው መዝገብ ${task.caseNumber} ተመሳክሮ ረቂቁ ተዘጋጅቷል!"
                        DeviceIntegrationHelper.showLegalNotification(
                            context = repository.appContext,
                            title = "የመዝገብ ረቂቅ ተዘጋጅቷል",
                            message = "ከመስመር ውጭ የቆየው መዝገብ ${task.caseNumber.ifBlank { "" }} (${type.labelAmharic}) ተመሳክሮ በArchives ተቀምጧል።",
                            notificationId = 201
                        )
                    } else {
                        repository.updatePendingTaskStatus(task.id, "PENDING")
                    }
                }
            } catch (_: Exception) {
            } finally {
                _isBackgroundSyncing.value = false
            }
        }
    }

    fun triggerManualSync() {
        viewModelScope.launch {
            if (!repository.isOnline.value) {
                _userFeedbackMessage.value = "ኢንተርኔት አልተገኘም። መረጃዎች በስልክዎ ተቀምጠዋል፤ ኔትወርክ ሲመለስ ይመሳከራሉ።"
                return@launch
            }
            processPendingOfflineQueue()
            if (repository.driveService.hasOAuthToken()) {
                val count = repository.syncAllCasesToDrive()
                if (count > 0) {
                    _userFeedbackMessage.value = "$count መዛግብት ከ Google Drive ጋር ተመሳክረዋል።"
                }
            } else {
                _userFeedbackMessage.value = "የስልክ መረጃዎች ተመሳክረዋል (ቀጥታ Drive OAuth ፈቃድ ስለሌለ ለDrive 'Drive አጋራ' ይጠቀሙ)።"
            }
        }
    }

    fun setSelectedTab(tab: Int) {
        _selectedTab.value = tab
    }

    fun updateApiKeyInput(key: String) {
        _apiKeyInput.value = key
        repository.saveApiKey(key)
    }

    fun selectGeminiModel(modelId: String) {
        repository.saveSelectedGeminiModel(modelId)
    }

    fun clearFeedbackMessage() {
        _userFeedbackMessage.value = null
    }

    fun clearError() {
        _errorMessage.value = null
    }

    // ==========================================
    // 1. ውይይትና ማጠቃለያ Actions
    // ==========================================
    fun updateChatInput(text: String) {
        _chatInput.value = text
    }

    fun addChatAttachments(context: Context, uris: List<Uri>) {
        viewModelScope.launch {
            val current = _chatAttachments.value.toMutableList()
            for (uri in uris) {
                if (current.none { it.uri == uri }) {
                    val processed = DocumentUtils.processDocumentUri(context, uri)
                    current.add(
                        LegalAttachment(
                            uri = uri,
                            name = processed.displayName,
                            mimeType = processed.mimeType,
                            isPdf = processed.isPdf,
                            isImage = processed.isImage,
                            isText = processed.isText,
                            isDocx = processed.isDocx,
                            extractedText = processed.extractedText
                        )
                    )
                }
            }
            _chatAttachments.value = current
        }
    }

    fun removeChatAttachment(attachment: LegalAttachment) {
        _chatAttachments.value = _chatAttachments.value.filter { it.id != attachment.id }
    }

    fun sendChatMessage(context: Context) {
        val messageText = _chatInput.value.trim()
        val attachments = _chatAttachments.value

        if (messageText.isBlank() && attachments.isEmpty()) return

        val userMsg = ChatMessage(
            text = messageText,
            isUser = true,
            attachedFiles = attachments
        )

        _chatMessages.value = _chatMessages.value + userMsg
        _chatInput.value = ""
        _chatAttachments.value = emptyList()
        _isChatProcessing.value = true

        viewModelScope.launch {
            try {
                val imageBase64List = mutableListOf<String>()
                val documentTexts = mutableListOf<String>()

                for (att in attachments) {
                    val processed = DocumentUtils.processDocumentUri(context, att.uri)
                    if (processed.extractedText != null) {
                        documentTexts.add("${processed.displayName}:\n${processed.extractedText}")
                    }
                    imageBase64List.addAll(processed.renderedPagesBase64)
                }

                val recentHistory = _chatMessages.value.takeLast(4)
                    .joinToString("\n") { (if (it.isUser) "ዳኛ: " else "ረዳት ዳኛ: ") + it.text }

                val botMsgId = java.util.UUID.randomUUID().toString()
                var accumulatedText = ""
                var addedPlaceholder = false

                val result = geminiService.chatDiscussionStream(
                    userMessage = messageText,
                    imageBase64List = imageBase64List,
                    documentTexts = documentTexts,
                    historyContext = recentHistory
                ) { chunk ->
                    accumulatedText += chunk
                    if (!addedPlaceholder) {
                        val botMsg = ChatMessage(id = botMsgId, text = accumulatedText, isUser = false)
                        _chatMessages.value = _chatMessages.value + botMsg
                        addedPlaceholder = true
                    } else {
                        _chatMessages.value = _chatMessages.value.map { msg ->
                            if (msg.id == botMsgId) msg.copy(text = accumulatedText) else msg
                        }
                    }
                }

                result.onSuccess { finalReply ->
                    if (!addedPlaceholder && finalReply.isNotBlank()) {
                        val botMsg = ChatMessage(id = botMsgId, text = finalReply, isUser = false)
                        _chatMessages.value = _chatMessages.value + botMsg
                    }
                }.onFailure { err ->
                    _errorMessage.value = "የውይይት መልስ አልተገኘም: ${err.message}"
                }
            } catch (e: Exception) {
                _errorMessage.value = "ስህተት: ${e.localizedMessage}"
            } finally {
                _isChatProcessing.value = false
            }
        }
    }

    fun executeQuickSummarizeFromChat(context: Context) {
        val text = _chatInput.value.trim()
        val attachments = _chatAttachments.value

        if (text.isBlank() && attachments.isEmpty()) {
            _errorMessage.value = "እባክዎ የሚጠቃለል ጽሑፍ ይጻፉ ወይም ሰነዶችን/ፎቶዎችን ያያይዙ።"
            return
        }

        _isChatProcessing.value = true

        viewModelScope.launch {
            try {
                val imageBase64List = mutableListOf<String>()
                val docTexts = mutableListOf<String>()

                for (att in attachments) {
                    val processed = DocumentUtils.processDocumentUri(context, att.uri)
                    if (processed.extractedText != null) {
                        docTexts.add(processed.extractedText)
                    }
                    imageBase64List.addAll(processed.renderedPagesBase64)
                }

                val result = geminiService.summarizeLegalDocument(
                    textInput = text,
                    imageBase64List = imageBase64List,
                    documentTexts = docTexts
                )

                result.onSuccess { summaryText ->
                    _currentSummary.value = summaryText
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        text = "📋 [የተደራጀ የህግ ሰነድ ማጠቃለያ]:\n\n$summaryText",
                        isUser = false
                    )
                    _chatInput.value = ""
                    _chatAttachments.value = emptyList()

                    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                    val archiveRecord = ArchivedCaseEntity(
                        caseNumber = "ማጠቃለያ",
                        caseDateEth = _caseDateEth.value,
                        judges = _selectedJudges.value.joinToString("፣ "),
                        title = "የህግ ሰነድ ማጠቃለያ",
                        category = "ማጠቃለያ",
                        judgmentText = summaryText,
                        isStyleReference = false,
                        dateCreated = dateFormat.format(Date())
                    )
                    repository.saveToArchive(archiveRecord)
                    _userFeedbackMessage.value = "ማጠቃለያው ተዘጋጅቶ በArchives በቋሚነት ተቀምጧል!"
                }.onFailure { ex ->
                    _errorMessage.value = "ማጠቃለል አልተሳካም: ${ex.message}"
                }
            } catch (e: Exception) {
                _errorMessage.value = e.localizedMessage
            } finally {
                _isChatProcessing.value = false
            }
        }
    }

    fun saveCurrentDiscussionToArchive() {
        val msgs = _chatMessages.value
        if (msgs.size <= 1) return

        val fullConversation = msgs.joinToString("\n\n") {
            (if (it.isUser) "ዳኛ: " else "ረዳት ዳኛ: ") + it.text
        }
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

        viewModelScope.launch {
            val entity = ArchivedCaseEntity(
                caseNumber = "ውይይት #${System.currentTimeMillis() % 10000}",
                caseDateEth = _caseDateEth.value,
                judges = _selectedJudges.value.joinToString("፣ "),
                title = "የዳኝነት እና የህግ ውይይት ምክክር",
                category = "ውይይት",
                judgmentText = fullConversation,
                isStyleReference = false,
                dateCreated = dateFormat.format(Date())
            )
            repository.saveToArchive(entity)
            _userFeedbackMessage.value = "ውይይቱ በሙሉ በ Archives ውስጥ ተቀምጧል!"
        }
    }

    fun resetChat() {
        _chatMessages.value = listOf(
            ChatMessage(
                text = "ሰላም ክቡር ዳኛ / ረዳት ዳኛ። አዲስ ውይይት ተጀምሯል። የሚፈልጉትን ጥያቄ፣ ማብራሪያ፣ ፎቶዎች ወይም ፋይሎች በማያያዝ መወያየት ይችላሉ።",
                isUser = false
            )
        )
        _chatInput.value = ""
        _chatAttachments.value = emptyList()
        _currentSummary.value = null
    }

    // ==========================================
    // 2. መዝገብ (Case Workspace & Drafting) Actions
    // ==========================================
    fun updateCaseNumber(number: String) {
        _caseNumber.value = number
        persistWorkspaceLocally()
    }

    fun updateCaseDateEth(dateEth: String) {
        _caseDateEth.value = dateEth
        persistWorkspaceLocally()
    }

    fun resetDateToTodayEth() {
        _caseDateEth.value = EthiopianCalendarUtils.todayFormatted()
        persistWorkspaceLocally()
    }

    fun updateScheduledDateEth(dateEth: String) {
        _scheduledDateEth.value = dateEth
        persistWorkspaceLocally()
    }

    fun fillScheduledDateTodayEth() {
        _scheduledDateEth.value = EthiopianCalendarUtils.todayFormatted()
        persistWorkspaceLocally()
    }

    fun setBenchMode(mode: BenchMode) {
        _benchMode.value = mode
        val current = _selectedJudges.value
        _selectedJudges.value = when (mode) {
            BenchMode.SINGLE -> {
                val primary = if (current.contains("ኑህ መሀመድ")) "ኑህ መሀመድ" else (current.firstOrNull() ?: "ኑህ መሀመድ")
                listOf(primary)
            }
            BenchMode.THREE_JUDGES -> {
                val standard = listOf("አብራሂም ረሺድ", "ኑህ መሀመድ", "ቲማጅ አብዱልቃድር")
                val merged = (current + standard).distinct()
                merged.take(3)
            }
        }
        persistWorkspaceLocally()
    }

    fun toggleJudge(name: String) {
        if (_benchMode.value == BenchMode.SINGLE) {
            _selectedJudges.value = listOf(name)
            persistWorkspaceLocally()
            return
        }
        val current = _selectedJudges.value.toMutableList()
        if (current.contains(name)) {
            if (current.size > 1) {
                current.remove(name)
            }
        } else {
            current.add(name)
        }
        _selectedJudges.value = current
        persistWorkspaceLocally()
    }

    fun addCustomJudge(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        if (_benchMode.value == BenchMode.SINGLE) {
            _selectedJudges.value = listOf(clean)
        } else {
            val current = _selectedJudges.value.toMutableList()
            if (!current.contains(clean)) {
                current.add(clean)
                _selectedJudges.value = current
            }
        }
        persistWorkspaceLocally()
    }

    fun updateCustomNotes(notes: String) {
        _customNotes.value = notes
        persistWorkspaceLocally()
    }

    fun setJudgmentType(type: JudgmentType) {
        _selectedJudgmentType.value = type
        persistWorkspaceLocally()
    }

    fun addPlaintiffAttachments(context: Context, uris: List<Uri>) {
        viewModelScope.launch {
            val current = _plaintiffAttachments.value.toMutableList()
            for (uri in uris) {
                if (current.none { it.uri == uri }) {
                    val p = DocumentUtils.processDocumentUri(context, uri)
                    current.add(
                        LegalAttachment(
                            uri = uri,
                            name = p.displayName,
                            mimeType = p.mimeType,
                            isPdf = p.isPdf,
                            isImage = p.isImage,
                            isText = p.isText,
                            isDocx = p.isDocx,
                            extractedText = p.extractedText
                        )
                    )
                }
            }
            _plaintiffAttachments.value = current
        }
    }

    fun removePlaintiffAttachment(attachment: LegalAttachment) {
        _plaintiffAttachments.value = _plaintiffAttachments.value.filter { it.id != attachment.id }
    }

    fun clearPlaintiffAttachments() {
        _plaintiffAttachments.value = emptyList()
    }

    fun addDefendantAttachments(context: Context, uris: List<Uri>) {
        viewModelScope.launch {
            val current = _defendantAttachments.value.toMutableList()
            for (uri in uris) {
                if (current.none { it.uri == uri }) {
                    val p = DocumentUtils.processDocumentUri(context, uri)
                    current.add(
                        LegalAttachment(
                            uri = uri,
                            name = p.displayName,
                            mimeType = p.mimeType,
                            isPdf = p.isPdf,
                            isImage = p.isImage,
                            isText = p.isText,
                            isDocx = p.isDocx,
                            extractedText = p.extractedText
                        )
                    )
                }
            }
            _defendantAttachments.value = current
        }
    }

    fun removeDefendantAttachment(attachment: LegalAttachment) {
        _defendantAttachments.value = _defendantAttachments.value.filter { it.id != attachment.id }
    }

    fun clearDefendantAttachments() {
        _defendantAttachments.value = emptyList()
    }

    fun updateRefinementInput(text: String) {
        _refinementInput.value = text
    }

    fun generateDecisionDraft(context: Context) {
        val plaintiffList = _plaintiffAttachments.value
        val defendantList = _defendantAttachments.value

        if (plaintiffList.isEmpty() && defendantList.isEmpty() && _customNotes.value.isBlank()) {
            _errorMessage.value = "እባክዎ የከሳሽ/ይግባኝ ባይ ወይም የተከሳሽ/መልስ ሰጪ ሰነዶችን (ፎቶ ወይም ፋይል) ይምረጡ።"
            return
        }

        persistWorkspaceLocally()

        // Offline-First Check: Save locally & queue if offline
        if (!repository.isOnline.value) {
            viewModelScope.launch {
                val pJson = JSONArray().apply { plaintiffList.forEach { put(it.uri.toString()) } }.toString()
                val dJson = JSONArray().apply { defendantList.forEach { put(it.uri.toString()) } }.toString()
                repository.queuePendingTask(
                    PendingSyncTaskEntity(
                        caseNumber = _caseNumber.value,
                        caseDateEth = _caseDateEth.value,
                        scheduledDateEth = _scheduledDateEth.value,
                        judgmentTypeName = _selectedJudgmentType.value.name,
                        judgesCsv = _selectedJudges.value.joinToString("|"),
                        customNotes = _customNotes.value,
                        plaintiffUrisJson = pJson,
                        defendantUrisJson = dJson
                    )
                )
                _userFeedbackMessage.value = "ከመስመር ውጭ ነዎት። መዝገቡ በስልክዎ ተቀምጧል፤ ኢንተርኔት ሲገኝ ረቂቁ በራስ-ሰር ይዘጋጃል።"
            }
            return
        }

        viewModelScope.launch {
            _isDraftProcessing.value = true
            _draftArchivedSuccess.value = false
            _errorMessage.value = null
            _refinementTurns.value = emptyList()
            _draftProcessingStage.value = "1/4 • ከArchives ተዛማጅ ናሙናዎችን እና የዳኛ ኑህ የአጻጻፍ ስልትን በመፈለግ ላይ..."

            try {
                val plaintiffImages = mutableListOf<String>()
                val plaintiffDocs = mutableListOf<String>()
                for (att in plaintiffList) {
                    val processed = DocumentUtils.processDocumentUri(context, att.uri)
                    if (processed.extractedText != null) {
                        plaintiffDocs.add(processed.extractedText)
                    }
                    plaintiffImages.addAll(processed.renderedPagesBase64)
                }

                _draftProcessingStage.value = "2/4 • የከሳሽ / ይግባኝ ባይ እና የተከሳሽ / መልስ ሰጪ ሰነዶችን በማንበብ ላይ..."
                val defendantImages = mutableListOf<String>()
                val defendantDocs = mutableListOf<String>()
                for (att in defendantList) {
                    val processed = DocumentUtils.processDocumentUri(context, att.uri)
                    if (processed.extractedText != null) {
                        defendantDocs.add(processed.extractedText)
                    }
                    defendantImages.addAll(processed.renderedPagesBase64)
                }

                // Semantic pre-processing search on stored historical cases & Excellent drafts
                val allStoredCases = repository.getAllArchivedCasesSnapshot()
                val styleContext = StyleLearningEngine.buildStyleLearningContext(
                    allCases = allStoredCases,
                    targetType = _selectedJudgmentType.value,
                    caseNumber = _caseNumber.value,
                    customNotes = _customNotes.value,
                    judges = _selectedJudges.value,
                    documentTexts = plaintiffDocs + defendantDocs
                )
                _matchedStyleSummary.value = if (styleContext.matchedExamples.isNotEmpty()) {
                    "ከ${styleContext.matchedExamples.size} የ${_selectedJudgmentType.value.labelAmharic} ናሙናዎች (ጠቅላላ ${styleContext.totalStyleLearnedCount} የተማሩ መዝገቦች) ስልት ተወስዷል"
                } else null

                _draftProcessingStage.value = "3/4 • በ${_selectedJudgmentType.value.labelAmharic} ቅጽ መሰረት ጭብጥና የህግ ትንተና በማዘጋጀት ላይ..."

                var accumulatedDraft = ""
                _currentDraft.value = ""

                val result = geminiService.analyzeCaseAndDraftDecisionStream(
                    plaintiffImageBase64List = plaintiffImages,
                    defendantImageBase64List = defendantImages,
                    plaintiffDocTexts = plaintiffDocs,
                    defendantDocTexts = defendantDocs,
                    caseNumber = _caseNumber.value,
                    caseDateEth = _caseDateEth.value,
                    scheduledDateEth = _scheduledDateEth.value,
                    judges = _selectedJudges.value,
                    customInstructions = _customNotes.value,
                    judgmentType = _selectedJudgmentType.value,
                    styleLearningPrompt = styleContext.promptInjectionBlock
                ) { chunk ->
                    accumulatedDraft += chunk
                    _currentDraft.value = accumulatedDraft
                }

                result.onSuccess { draftText ->
                    _currentDraft.value = draftText
                    _draftProcessingStage.value = "4/4 • የውሳኔ/ብይን ረቂቁ ተጠናቋል!"
                    _draftQualityReward.value = QualityReward.UNRATED
                    persistWorkspaceLocally()

                    val caseNum = _caseNumber.value.ifBlank { "ያልተጠቀሰ" }
                    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                    val entity = ArchivedCaseEntity(
                        caseNumber = caseNum,
                        caseDateEth = _caseDateEth.value,
                        scheduledDateEth = "",
                        judges = _selectedJudges.value.joinToString("፣ "),
                        title = "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት ${_selectedJudgmentType.value.labelAmharic}",
                        category = _selectedJudgmentType.value.labelAmharic,
                        judgmentText = draftText,
                        isStyleReference = false,
                        dateCreated = dateFormat.format(Date()),
                        qualityReward = _draftQualityReward.value.code,
                        syncStatus = "SYNCED"
                    )
                    lastSavedDraftEntityId = repository.saveToArchive(entity)
                    _archiveSourceTab.value = 0
                    _draftArchivedSuccess.value = true
                    _userFeedbackMessage.value = "${_selectedJudgmentType.value.labelAmharic} ረቂቁ ተዘጋጅቶ በ 'አዲስ የተዘጋጁ መዝገቦች' Archives ክፍል ተቀምጧል!"
                    DeviceIntegrationHelper.showLegalNotification(
                        context = repository.appContext,
                        title = "${_selectedJudgmentType.value.labelAmharic} ረቂቅ ተጠናቋል",
                        message = "የመዝገብ ቁጥር $caseNum ረቂቅ ተዘጋጅቶ በArchives ተቀምጧል።",
                        notificationId = 202
                    )
                }.onFailure { ex ->
                    _errorMessage.value = ex.message ?: "ስህተት ተከስቷል"
                }
            } catch (e: Exception) {
                _errorMessage.value = "ስህተት: ${e.localizedMessage}"
            } finally {
                _isDraftProcessing.value = false
            }
        }
    }

    fun setCaseRecordSubTab(tab: Int) {
        _caseRecordSubTab.value = tab
    }

    fun setDraftQualityReward(reward: QualityReward) {
        _draftQualityReward.value = reward
        persistWorkspaceLocally()
        lastSavedDraftEntityId?.let { id ->
            viewModelScope.launch {
                repository.updateQualityReward(id, reward.code)
            }
        }
        val msg = when (reward) {
            QualityReward.EXCELLENT -> "የስራ ጥራት 'እጅግ በጣም ጥሩ (Excellent)' ተብሎ ተመዝግቧል! ⭐"
            QualityReward.GOOD -> "የስራ ጥራት 'ጥሩ (Good)' ተብሎ ተመዝግቧል! 👍"
            QualityReward.BAD -> "የስራ ጥራት 'ዝቅተኛ (Bad)' ተብሎ ተመዝግቧል! 👎"
            else -> ""
        }
        if (msg.isNotEmpty()) _userFeedbackMessage.value = msg
    }

    fun updateArchivedCaseReward(caseId: Long, reward: QualityReward) {
        viewModelScope.launch {
            repository.updateQualityReward(caseId, reward.code)
            val msg = when (reward) {
                QualityReward.EXCELLENT -> "የመዝገቡ ጥራት 'እጅግ በጣም ጥሩ (Excellent)' ተብሎ ተመዝግቧል! ⭐"
                QualityReward.GOOD -> "የመዝገቡ ጥራት 'ጥሩ (Good)' ተብሎ ተመዝግቧል! 👍"
                QualityReward.BAD -> "የመዝገቡ ጥራት 'ዝቅተኛ (Bad)' ተብሎ ተመዝግቧል! 👎"
                else -> ""
            }
            if (msg.isNotEmpty()) _userFeedbackMessage.value = msg
        }
    }

    fun refineCurrentDraft(instruction: String) {
        val draft = _currentDraft.value
        if (draft.isNullOrBlank()) {
            _errorMessage.value = "የሚሻሻል ረቂቅ የለም።"
            return
        }
        if (instruction.isBlank()) {
            _errorMessage.value = "እባክዎ የማሻሻያ ሃሳብ ወይም መመሪያ ይጻፉ።"
            return
        }

        viewModelScope.launch {
            _isRefiningDraft.value = true
            _refinementInput.value = ""
            _draftProcessingStage.value = "በዳኛው መመሪያ መሰረት ረቂቁን በማሻሻል ላይ..."
            try {
                val allStoredCases = repository.getAllArchivedCasesSnapshot()
                val styleContext = StyleLearningEngine.buildStyleLearningContext(
                    allCases = allStoredCases,
                    targetType = _selectedJudgmentType.value,
                    caseNumber = _caseNumber.value,
                    customNotes = instruction,
                    judges = _selectedJudges.value,
                    documentTexts = listOf(draft)
                )

                var accumulated = ""
                val result = geminiService.refineDraftStream(
                    existingDraft = draft,
                    judgeInstruction = instruction,
                    caseNumber = _caseNumber.value,
                    caseDateEth = _caseDateEth.value,
                    scheduledDateEth = _scheduledDateEth.value,
                    judges = _selectedJudges.value,
                    judgmentType = _selectedJudgmentType.value,
                    styleLearningPrompt = styleContext.promptInjectionBlock
                ) { chunk ->
                    accumulated += chunk
                    _currentDraft.value = accumulated
                }

                result.onSuccess { updatedDraft ->
                    _currentDraft.value = updatedDraft
                    _refinementTurns.value = _refinementTurns.value + RefinementTurn(
                        instruction = instruction,
                        summaryReply = "ረቂቁ በተሰጠው መመሪያ መሰረት የዳኛ ኑህን የአጻጻፍ ስልት ሳይለቅ ተሻሽሏል።"
                    )
                    _draftProcessingStage.value = "የተሻሻለው ረቂቅ ተጠናቋል!"
                    _userFeedbackMessage.value = "የውሳኔው ረቂቅ በተሰጠው መመሪያ መሰረት ተሻሽሏል!"
                    persistWorkspaceLocally()

                    lastSavedDraftEntityId?.let { id ->
                        val caseNum = _caseNumber.value.ifBlank { "ያልተጠቀሰ" }
                        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                        val entity = ArchivedCaseEntity(
                            id = id,
                            caseNumber = caseNum,
                            caseDateEth = _caseDateEth.value,
                            scheduledDateEth = "",
                            judges = _selectedJudges.value.joinToString("፣ "),
                            title = "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት ${_selectedJudgmentType.value.labelAmharic} (የተሻሻለ)",
                            category = _selectedJudgmentType.value.labelAmharic,
                            judgmentText = updatedDraft,
                            isStyleReference = false,
                            dateCreated = dateFormat.format(Date()),
                            qualityReward = _draftQualityReward.value.code
                        )
                        repository.saveToArchive(entity)
                    }
                }.onFailure { ex ->
                    _errorMessage.value = "ረቂቁን ማሻሻል አልተቻለም: ${ex.message}"
                }
            } catch (e: Exception) {
                _errorMessage.value = "ስህተት: ${e.localizedMessage}"
            } finally {
                _isRefiningDraft.value = false
            }
        }
    }

    fun forwardDraftToDiscussionChat() {
        val draft = _currentDraft.value ?: return
        val caseNum = _caseNumber.value.ifBlank { "ያልተጠቀሰ" }

        _chatMessages.value = _chatMessages.value + ChatMessage(
            text = "ክቡር ዳኛ፤ የመ/ቁ $caseNum (${_selectedJudgmentType.value.labelAmharic}) ረቂቅ ለውይይት ተዘጋጅቷል። በረቂቁ ላይ ምን እንዲጨመር፣ እንዲቀነስ ወይም እንዲሻሻል ይፈልጋሉ?\n\n[የተዘጋጀው ረቂቅ ይዘት በአጭሩ]:\n${draft.take(1200)}...",
            isUser = false
        )
        _chatInput.value = "በረቂቁ ላይ የሚከተለው ሃሳብ እንዲጨመር/እንዲስተካከል፦ "
        _selectedTab.value = 0
        _caseRecordSubTab.value = 1
        _userFeedbackMessage.value = "መዝገቡ ወደ ውይይት ተላልፏል!"
    }

    fun exportCurrentDraftToPdf(context: Context, andShare: Boolean = false) {
        val draft = _currentDraft.value
        if (draft.isNullOrBlank()) {
            _errorMessage.value = "የሚቀየር ረቂቅ የለም። እባክዎ መጀመሪያ ረቂቅ ያዘጋጁ።"
            return
        }

        val caseNum = _caseNumber.value
        val caseDate = _caseDateEth.value
        val schedDate = _scheduledDateEth.value
        val judges = _selectedJudges.value
        val typeLabel = _selectedJudgmentType.value.labelAmharic
        val rewardCode = _draftQualityReward.value.code

        viewModelScope.launch {
            val pdfFile = withContext(Dispatchers.IO) {
                com.example.util.PdfExporter.exportDraftToPdf(
                    context = context,
                    caseNumber = caseNum,
                    caseDateEth = caseDate,
                    scheduledDateEth = schedDate,
                    judges = judges,
                    judgmentType = typeLabel,
                    draftText = draft,
                    qualityReward = rewardCode
                )
            }

            if (pdfFile != null && pdfFile.exists()) {
                _userFeedbackMessage.value = "ይፋዊ የማይበረዝ PDF ሰነድ ተዘጋጅቷል!"
                if (andShare) {
                    com.example.util.PdfExporter.sharePdf(context, pdfFile, "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት $typeLabel ይፋዊ ሰነድ")
                } else {
                    com.example.util.PdfExporter.openPdf(context, pdfFile)
                }
            } else {
                _errorMessage.value = "PDF ሰነድ ማመንጨት አልተቻለም።"
            }
        }
    }

    fun exportArchivedCaseToPdf(context: Context, case: ArchivedCaseEntity, andShare: Boolean = false) {
        viewModelScope.launch {
            val pdfFile = withContext(Dispatchers.IO) {
                com.example.util.PdfExporter.exportCaseToPdf(context, case)
            }
            if (pdfFile != null && pdfFile.exists()) {
                _userFeedbackMessage.value = "የመ/ቁ ${case.caseNumber} ይፋዊ PDF ተዘጋጅቷል!"
                if (andShare) {
                    com.example.util.PdfExporter.sharePdf(context, pdfFile, "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት መ/ቁ ${case.caseNumber} ይፋዊ ሰነድ")
                } else {
                    com.example.util.PdfExporter.openPdf(context, pdfFile)
                }
            } else {
                _errorMessage.value = "PDF ሰነድ ማመንጨት አልተቻለም።"
            }
        }
    }

    fun saveMessageToArchive(title: String, text: String, category: String = "ማጠቃለያ") {
        if (text.isBlank()) return
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        viewModelScope.launch {
            val entity = ArchivedCaseEntity(
                caseNumber = "ማጣቀሻ #${System.currentTimeMillis() % 10000}",
                caseDateEth = _caseDateEth.value,
                judges = _selectedJudges.value.joinToString("፣ "),
                title = if (title.isNotBlank()) title else "የህግ ትንተና እና ማጠቃለያ",
                category = category,
                judgmentText = text,
                isStyleReference = false,
                dateCreated = dateFormat.format(Date())
            )
            repository.saveToArchive(entity)
            _userFeedbackMessage.value = "ጽሑፉ በ 'አዲስ የተዘጋጁ መዝገቦች' Archives ክፍል በቋሚነት ተቀምጧል!"
        }
    }

    fun updateDraftText(newText: String) {
        _currentDraft.value = newText
        persistWorkspaceLocally()
    }

    fun savePendingCaseToArchive() {
        val caseNum = _caseNumber.value.ifBlank { "ያልተጠናቀቀ መዝገብ" }
        val notes = _customNotes.value
        val pCount = _plaintiffAttachments.value.size
        val dCount = _defendantAttachments.value.size
        val text = buildString {
            appendLine("የመ/ቁ:- $caseNum")
            appendLine("የውሳኔው/የብይኑ ቀን:- ${_caseDateEth.value}")
            appendLine("ዳኛ / ዳኞች:- ${_selectedJudges.value.joinToString("፣ ")}")
            if (notes.isNotBlank()) {
                appendLine("የዳኛ ማስታወሻ: $notes")
            }
            appendLine("የተያያዙ ሰነዶች: የከሳሽ ($pCount)፣ የተከሳሽ ($dCount)")
        }
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        viewModelScope.launch {
            val entity = ArchivedCaseEntity(
                caseNumber = caseNum,
                caseDateEth = _caseDateEth.value,
                scheduledDateEth = "",
                judges = _selectedJudges.value.joinToString("፣ "),
                title = "የተመዘገበ የክስ መዝገብ (${_selectedJudgmentType.value.labelAmharic})",
                category = _selectedJudgmentType.value.labelAmharic,
                judgmentText = text,
                isStyleReference = false,
                dateCreated = dateFormat.format(Date())
            )
            repository.saveToArchive(entity)
            _archiveSourceTab.value = 0
            _userFeedbackMessage.value = "መዝገብ $caseNum በ 'አዲስ የተዘጋጁ መዝገቦች' Archives ክፍል ተቀምጧል!"
        }
    }

    fun archiveCurrentDraftManually(customText: String? = null) {
        val draft = customText ?: _currentDraft.value ?: return
        _currentDraft.value = draft
        persistWorkspaceLocally()
        val caseNum = _caseNumber.value.ifBlank { "መዝገብ ቁጥር አልተጠቀሰም" }
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

        viewModelScope.launch {
            val entity = ArchivedCaseEntity(
                id = lastSavedDraftEntityId ?: 0L,
                caseNumber = caseNum,
                caseDateEth = _caseDateEth.value,
                scheduledDateEth = "",
                judges = _selectedJudges.value.joinToString("፣ "),
                title = "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት ${_selectedJudgmentType.value.labelAmharic}",
                category = _selectedJudgmentType.value.labelAmharic,
                judgmentText = draft,
                isStyleReference = false,
                dateCreated = dateFormat.format(Date()),
                qualityReward = _draftQualityReward.value.code
            )
            lastSavedDraftEntityId = repository.saveToArchive(entity)
            _archiveSourceTab.value = 0
            _draftArchivedSuccess.value = true
            _userFeedbackMessage.value = "መዝገቡ በ 'አዲስ የተዘጋጁ መዝገቦች' Archives ክፍል ተቀምጧል!"
        }
    }

    fun clearDraftScreen() {
        _plaintiffAttachments.value = emptyList()
        _defendantAttachments.value = emptyList()
        _caseNumber.value = ""
        _caseDateEth.value = EthiopianCalendarUtils.todayFormatted()
        _scheduledDateEth.value = ""
        _customNotes.value = ""
        _currentDraft.value = null
        _draftArchivedSuccess.value = false
        _refinementTurns.value = emptyList()
        _matchedStyleSummary.value = null
        _draftQualityReward.value = QualityReward.UNRATED
        lastSavedDraftEntityId = null
        viewModelScope.launch {
            repository.workspaceStore.clearWorkspace()
        }
    }

    // ==========================================
    // 3. Online Search Actions
    // ==========================================
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun executeSearch() {
        val query = _searchQuery.value.trim()
        if (query.isBlank()) return

        viewModelScope.launch {
            _isSearching.value = true
            _searchResult.value = null
            try {
                val result = geminiService.searchCassationAndStatutes(query)
                result.onSuccess {
                    _searchResult.value = it
                }.onFailure {
                    _errorMessage.value = "ፍለጋው አልተሳካም: ${it.message}"
                }
            } catch (e: Exception) {
                _errorMessage.value = e.localizedMessage
            } finally {
                _isSearching.value = false
            }
        }
    }

    fun forwardSearchResultToChat() {
        val res = _searchResult.value ?: return
        _chatMessages.value = _chatMessages.value + ChatMessage(
            text = "🔎 [የተገኘ የሰበር/የህግ ፍለጋ ውጤት]:\n$res\n\nበዚህ የሰበር ውሳኔ/ህግ ላይ እንድንወያይ እፈልጋለሁ።",
            isUser = true
        )
        _selectedTab.value = 0
        _caseRecordSubTab.value = 1
    }

    // ==========================================
    // 4. Archives Bulk Upload, Biometric Lock & Style Learning Actions
    // ==========================================
    fun unlockArchives() {
        _isArchivesUnlocked.value = true
    }

    fun lockArchives() {
        _isArchivesUnlocked.value = false
    }

    fun setArchivesBiometricLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.workspaceStore.setArchivesBiometricLockEnabled(enabled)
            if (!enabled) {
                _isArchivesUnlocked.value = true
                _userFeedbackMessage.value = "የArchives ባዮሜትሪክ መቆለፊያ ጠፍቷል።"
            } else {
                _userFeedbackMessage.value = "የArchives ባዮሜትሪክ መቆለፊያ ነቅቷል!"
            }
        }
    }

    fun updateArchiveSearchFilter(filter: String) {
        _archiveSearchFilter.value = filter
    }

    fun updateArchiveTypeFilter(typeFilter: String) {
        _archiveTypeFilter.value = typeFilter
    }

    fun updateArchiveSourceTab(tab: Int) {
        _archiveSourceTab.value = tab.coerceIn(0, 1)
    }

    fun processSelectedArchiveFiles(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isImportingFiles.value = true
            try {
                val candidates = mutableListOf<ImportedArchiveCandidate>()
                for (uri in uris) {
                    val processed = DocumentUtils.processDocumentUri(context, uri)
                    var extracted = processed.extractedText.orEmpty().trim()
                    val needsOcr = extracted.isBlank() && processed.renderedPagesBase64.isNotEmpty()
                    if (needsOcr && repository.isOnline.value) {
                        val ocrRes = geminiService.extractTextFromScannedPdfImages(processed.renderedPagesBase64)
                        if (ocrRes.isSuccess) {
                            extracted = ocrRes.getOrNull().orEmpty()
                        }
                    }

                    val detectedType = DocumentUtils.detectJudgmentTypeFromText(extracted, processed.displayName)
                    val guessedCaseNo = extractCaseNumberHint(extracted, processed.displayName)
                    val cleanTitle = processed.displayName.substringBeforeLast(".")
                    candidates.add(
                        ImportedArchiveCandidate(
                            uri = uri,
                            fileName = processed.displayName,
                            caseNumber = guessedCaseNo,
                            title = cleanTitle,
                            extractedText = extracted,
                            selectedType = detectedType,
                            needsOcrFromImages = needsOcr && extracted.isBlank(),
                            renderedPagesBase64 = processed.renderedPagesBase64
                        )
                    )
                }
                _pendingImportCandidates.value = candidates
            } catch (e: Exception) {
                _errorMessage.value = "ፋይሎቹን ማንበብ አልተቻለም: ${e.localizedMessage}"
            } finally {
                _isImportingFiles.value = false
            }
        }
    }

    private fun extractCaseNumberHint(text: String, fileName: String): String {
        val regex = Regex("(?:የመ/ቁ|መ/ቁ)[:፦\\s፣-]*([\\d\\u1369-\\u137C/\\-]+)")
        val match = regex.find(text.take(600))
        if (match != null && match.groupValues.size > 1) {
            return match.groupValues[1].trim()
        }
        val numInName = Regex("(\\d{3,6})").find(fileName)
        return numInName?.groupValues?.getOrNull(1) ?: fileName.substringBeforeLast(".").take(18)
    }

    fun updateImportCandidateType(id: String, newType: JudgmentType) {
        _pendingImportCandidates.value = _pendingImportCandidates.value.map {
            if (it.id == id) it.copy(selectedType = newType) else it
        }
    }

    fun updateImportCandidateCaseNumber(id: String, caseNumber: String) {
        _pendingImportCandidates.value = _pendingImportCandidates.value.map {
            if (it.id == id) it.copy(caseNumber = caseNumber) else it
        }
    }

    fun removeImportCandidate(id: String) {
        _pendingImportCandidates.value = _pendingImportCandidates.value.filter { it.id != id }
    }

    fun dismissImportCandidates() {
        _pendingImportCandidates.value = emptyList()
    }

    fun confirmImportCandidates() {
        val candidates = _pendingImportCandidates.value
        if (candidates.isEmpty()) return

        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        val nowStr = dateFormat.format(Date())
        val todayEth = EthiopianCalendarUtils.todayFormatted()

        viewModelScope.launch {
            val entities = candidates.filter { it.extractedText.isNotBlank() }.map { c ->
                ArchivedCaseEntity(
                    caseNumber = c.caseNumber.ifBlank { "ታሪካዊ መዝገብ" },
                    caseDateEth = todayEth,
                    judges = if (c.selectedType == JudgmentType.APPEAL) "አብራሂም ረሺድ፣ ኑህ መሀመድ፣ ቲማጅ አብዱልቃድር" else "ኑህ መሀመድ",
                    title = c.title.ifBlank { "${c.selectedType.labelAmharic} ናሙና" },
                    judgmentText = c.extractedText,
                    category = c.selectedType.labelAmharic,
                    isStyleReference = true,
                    sourceFileName = c.fileName,
                    dateCreated = nowStr,
                    qualityReward = QualityReward.EXCELLENT.code,
                    syncStatus = "SYNCED"
                )
            }

            if (entities.isNotEmpty()) {
                repository.saveBatchToArchive(entities)
                _archiveSourceTab.value = 1
                _userFeedbackMessage.value = "${entities.size} የቀድሞ ውሳኔዎች/ብይኖች ለየብቻ በ 'ለመማሪያ የተጫኑ ናሙናዎች' ክፍል ተቀምጠዋል!"
            } else {
                _errorMessage.value = "ከተመረጡት ፋይሎች ጽሑፍ ማውጣት አልተቻለም።"
            }
            _pendingImportCandidates.value = emptyList()
        }
    }

    fun deleteArchivedCase(id: Long) {
        viewModelScope.launch {
            repository.deleteArchivedCase(id)
            _userFeedbackMessage.value = "መዝገቡ ተሰርዟል"
        }
    }

    fun saveManualCaseToArchive(
        caseNumber: String,
        title: String,
        text: String,
        category: String = JudgmentType.DIRECT_SUIT.labelAmharic,
        isStyleRef: Boolean = true
    ) {
        if (text.isBlank()) return
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        viewModelScope.launch {
            val entity = ArchivedCaseEntity(
                caseNumber = caseNumber.ifBlank { "መ/ቁ አልተጠቀሰም" },
                caseDateEth = EthiopianCalendarUtils.todayFormatted(),
                judges = if (category == JudgmentType.APPEAL.labelAmharic) "አብራሂም ረሺድ፣ ኑህ መሀመድ፣ ቲማጅ አብዱልቃድር" else "ኑህ መሀመድ",
                title = title.ifBlank { "$category ናሙና" },
                category = category,
                isStyleReference = isStyleRef,
                judgmentText = text,
                dateCreated = dateFormat.format(Date()),
                qualityReward = if (isStyleRef) QualityReward.EXCELLENT.code else QualityReward.UNRATED.code
            )
            repository.saveToArchive(entity)
            _archiveSourceTab.value = if (isStyleRef) 1 else 0
            _userFeedbackMessage.value = if (isStyleRef) {
                "መዝገቡ ለየብቻ በ 'ለመማሪያ የተጫኑ ናሙናዎች' Archives ክፍል ተቀምጧል!"
            } else {
                "መዝገቡ በ 'አዲስ የተዘጋጁ መዝገቦች' Archives ክፍል ተቀምጧል!"
            }
        }
    }

    fun forwardArchivedCaseToChat(caseEntity: ArchivedCaseEntity) {
        _chatMessages.value = _chatMessages.value + ChatMessage(
            text = "📂 [ከ Archives የተወሰደ የቀደመ መዝገብ (${caseEntity.caseNumber})]:\n${caseEntity.judgmentText}\n\nእባክህ ይህን የቀደመ መዝገብ እንደ ማጣቀሻ ተጠቅመን እንወያይ።",
            isUser = true
        )
        _selectedTab.value = 0
        _caseRecordSubTab.value = 1
    }

    // ==========================================
    // 5. Google Drive & Gmail Sync Actions
    // ==========================================
    fun openDriveSyncDialog() {
        _showDriveSyncDialog.value = true
    }

    fun closeDriveSyncDialog() {
        _showDriveSyncDialog.value = false
    }

    fun syncCaseToGoogleDrive(case: ArchivedCaseEntity) {
        viewModelScope.launch {
            val result = repository.syncCaseToDrive(case)
            if (result.isSuccess) {
                _userFeedbackMessage.value = "መዝገብ ${case.caseNumber} ወደ Google Drive በተሳካ ሁኔታ ተመሳክሯል!"
                DeviceIntegrationHelper.showLegalNotification(
                    context = repository.appContext,
                    title = "Google Drive ማመሳከር ተጠናቋል",
                    message = "መዝገብ ${case.caseNumber} ወደ Google Drive ተመሳክሯል።",
                    notificationId = 203
                )
            } else {
                _userFeedbackMessage.value = "ማመሳከር አልተሳካም: ${result.exceptionOrNull()?.message}"
            }
        }
    }

    fun syncAllCasesToGoogleDrive() {
        viewModelScope.launch {
            if (!repository.driveService.hasOAuthToken()) {
                _userFeedbackMessage.value = "ቀጥታ OAuth የDrive ፈቃድ አልተገናኘም። እባክዎ ከመዝገቡ ላይ 'Drive አጋራ' ወይም 'Google Docs ክፈት' ይጠቀሙ።"
                return@launch
            }
            if (!repository.hasUnsyncedArchiveCases()) {
                _userFeedbackMessage.value = "ሁሉም መዛግብት ቀድመው ከ Google Drive ጋር ተመሳክረዋል"
                return@launch
            }
            val count = repository.syncAllCasesToDrive()
            _userFeedbackMessage.value = if (count > 0) {
                DeviceIntegrationHelper.showLegalNotification(
                    context = repository.appContext,
                    title = "Google Drive ማመሳከር ተጠናቋል",
                    message = "$count መዛግብት ወደ Google Drive ተመሳክረዋል።",
                    notificationId = 204
                )
                "$count መዛግብት ወደ Google Drive በተሳካ ሁኔታ ተመሳክረዋል!"
            } else {
                "ማመሳከር አልተሳካም፤ እባክዎ የ Drive መግቢያ ወይም ኢንተርኔት ያረጋግጡ።"
            }
        }
    }

    fun updateGoogleAccount(email: String, displayName: String = "") {
        repository.updateGoogleAccount(email, displayName)
        _userFeedbackMessage.value = "የጉግል አካውንት ($email) ተዘምኗል"
    }

    fun toggleAutoSync(enabled: Boolean) {
        repository.setAutoSync(enabled)
        _userFeedbackMessage.value = if (enabled) "የ Drive ራስ-ሰር ማመሳሰል ነቅቷል" else "የ Drive ራስ-ሰር ማመሳሰል ተዘግቷል"
    }

    fun createDriveShareIntent(case: ArchivedCaseEntity): Intent {
        return repository.createDriveShareIntent(case)
    }

    // ==========================================
    // 6. Voice & TTS
    // ==========================================
    fun openVoiceModal(
        target: String = "CHAT_INPUT",
        defaultAction: VoiceActionType = VoiceActionType.TRANSCRIPTION_TO_TEXT
    ) {
        _voiceModalTarget.value = target
        _voiceActionType.value = defaultAction
        _showVoiceModal.value = true
        _isVoiceProcessing.value = false
    }

    fun closeVoiceModal() {
        if (audioRecorder.isRecording.value) {
            audioRecorder.cancelRecording()
        }
        amplitudeJob?.cancel()
        amplitudeJob = null
        _showVoiceModal.value = false
        _isVoiceProcessing.value = false
    }

    fun setVoiceActionType(type: VoiceActionType) {
        _voiceActionType.value = type
    }

    fun startVoiceRecording() {
        val result = audioRecorder.startRecording()
        if (result.isSuccess) {
            amplitudeJob?.cancel()
            amplitudeJob = viewModelScope.launch {
                while (audioRecorder.isRecording.value) {
                    audioRecorder.getMaxAmplitude()
                    delay(80)
                }
            }
        } else {
            _errorMessage.value = "ማይክሮፎኑን መክፈት አልተቻለም። እባክዎ የፍቃድ (Permission) ቅንብሮችን ያረጋግጡ።"
        }
    }

    fun stopVoiceRecordingAndProcess(context: Context) {
        amplitudeJob?.cancel()
        amplitudeJob = null

        val recordedFile = audioRecorder.stopRecording()
        if (recordedFile == null || !recordedFile.exists() || recordedFile.length() == 0L) {
            _errorMessage.value = "ምንም የድምፅ መረጃ አልተቀዳም። እባክዎ እንደገና ይሞክሩ።"
            return
        }

        viewModelScope.launch {
            _isVoiceProcessing.value = true
            try {
                val base64 = AudioRecorderHelper.fileToBase64(recordedFile)

                if (_voiceActionType.value == VoiceActionType.TRANSCRIPTION_TO_TEXT) {
                    val transcribeResult = geminiService.transcribeAudio(base64)
                    transcribeResult.onSuccess { transcribedText ->
                        if (transcribedText.isNotBlank()) {
                            when (_voiceModalTarget.value) {
                                "CHAT_INPUT" -> {
                                    val current = _chatInput.value
                                    _chatInput.value = if (current.isBlank()) transcribedText else "$current $transcribedText"
                                    _userFeedbackMessage.value = "ንግግርዎ ወደ አማርኛ ጽሑፍ ተቀይሯል!"
                                }
                                "CASE_NOTES" -> {
                                    val current = _customNotes.value
                                    _customNotes.value = if (current.isBlank()) transcribedText else "$current $transcribedText"
                                    persistWorkspaceLocally()
                                    _userFeedbackMessage.value = "የዳኛው መመሪያ በድምፅ ተጽፏል!"
                                }
                                "REFINE_INSTRUCTION" -> {
                                    val current = _refinementInput.value
                                    _refinementInput.value = if (current.isBlank()) transcribedText else "$current $transcribedText"
                                    _userFeedbackMessage.value = "የማሻሻያ መመሪያው በድምፅ ተጽፏል!"
                                }
                                "SEARCH_QUERY" -> {
                                    _searchQuery.value = transcribedText
                                    _userFeedbackMessage.value = "የፍለጋ ቃሉ በድምፅ ተጽፏል!"
                                }
                            }
                            _showVoiceModal.value = false
                        } else {
                            _errorMessage.value = "ድምፁን ወደ ጽሑፍ መተርጎም አልተቻለም። እባክዎ እንደገና ይናገሩ።"
                        }
                    }.onFailure { ex ->
                        _errorMessage.value = "የድምፅ ቅየራ ስህተት: ${ex.localizedMessage}"
                    }
                } else {
                    val conversationResult = geminiService.processVoiceConversation(
                        audioBase64 = base64,
                        historyContext = _chatMessages.value.takeLast(4).joinToString("\n") { (if (it.isUser) "ዳኛ: " else "ረዳት ዳኛ: ") + it.text }
                    )

                    conversationResult.onSuccess { (userSpeech, assistantReply) ->
                        val userMsg = ChatMessage(text = userSpeech, isUser = true)
                        val assistantMsg = ChatMessage(text = assistantReply, isUser = false)
                        _chatMessages.value = _chatMessages.value + userMsg + assistantMsg

                        _showVoiceModal.value = false
                        _selectedTab.value = 0
                        _caseRecordSubTab.value = 1

                        ttsHelper.speak(assistantReply, "voice_chat_${assistantMsg.id}")
                        _userFeedbackMessage.value = "ረዳት ዳኛው በድምፅ መልስ እየሰጠ ነው..."
                    }.onFailure { ex ->
                        _errorMessage.value = "የድምፅ ውይይት ስህተት: ${ex.localizedMessage}"
                    }
                }
            } catch (e: Exception) {
                _errorMessage.value = "የድምፅ ስህተት: ${e.localizedMessage}"
            } finally {
                _isVoiceProcessing.value = false
                try { recordedFile.delete() } catch (_: Exception) {}
            }
        }
    }

    fun toggleSpeaking(text: String, utteranceId: String) {
        if (ttsHelper.isSpeaking.value && ttsHelper.currentUtteranceId.value == utteranceId) {
            ttsHelper.stop()
        } else {
            ttsHelper.speak(text, utteranceId)
        }
    }

    fun handleIncomingSharedUris(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        addPlaintiffAttachments(context, uris)
        _selectedTab.value = 0
        _caseRecordSubTab.value = 0
        _userFeedbackMessage.value = "${uris.size} የተላኩ ሰነዶች ወደ ክስ ማስረጃ ገብተዋል!"
    }

    override fun onCleared() {
        super.onCleared()
        repository.networkMonitor.unregister()
        audioRecorder.cancelRecording()
        amplitudeJob?.cancel()
        ttsHelper.shutdown()
    }
}
