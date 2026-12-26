package com.example.viewmodel

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.JudicialAiEngine
import com.example.ai.JudicialPrompts
import com.example.ai.LiveJudicialSessionController
import com.example.ai.LiveSessionUiState
import com.example.ai.MatchedArchivePrecedent
import com.example.ai.NuhVoiceQueueState
import com.example.ai.NuhVoiceStatus
import com.example.ai.splitRedatDagnaChunks
import com.example.data.AiModelOption
import com.example.data.AttachedDocumentFile
import com.example.data.CaseEntity
import com.example.data.CaseTriageResult
import com.example.data.CaseType
import com.example.data.CourtLanguage
import com.example.data.CourtReminderEntity
import com.example.data.DraftGrade
import com.example.data.DraftVersionEntity
import com.example.data.JudicialDatabase
import com.example.data.JudicialExtrasRepository
import com.example.data.JudicialRepository
import com.example.data.JudicialSettings
import com.example.data.LiveSessionMode
import com.example.data.RefinementMessage
import com.example.data.SemanticArchiveMatch
import com.example.data.SettingsRepository
import com.example.data.ThemeMode
import com.example.data.VoiceCommandAction
import com.example.data.VoiceCommandResult
import com.example.sync.DriveAuthOutcome
import com.example.sync.GoogleDriveSyncService
import com.example.util.AudioFileReader
import com.example.util.AudioPlaybackController
import com.example.util.CitationAuditReport
import com.example.util.CitationChecker
import com.example.util.ConnectivityObserver
import com.example.util.DocumentImporter
import com.example.util.EthiopianCalendarHelper
import com.example.util.ImageProcessor
import com.example.util.ImportedDocumentResult
import com.example.util.JudicialDocxExporter
import com.example.util.JudicialNotificationHelper
import com.example.util.JudicialPdfExporter
import com.example.util.VoiceRecorderController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "JudicialViewModel"

enum class NavTab {
    WORKSPACE,
    COMPANION_CHAT,
    ARCHIVES
}

enum class VoiceRecordingTarget {
    COMPANION_VOICE_CHAT,
    COMPANION_TRANSCRIBE_ONLY,
    WORKSPACE_JUDGE_DIRECTION,
    WORKSPACE_PLAINTIFF_NOTES,
    WORKSPACE_DEFENDANT_NOTES,
    WORKSPACE_WITNESS_NOTES,
    LEGAL_SEARCH_DICTATION,
    ARCHIVE_SEARCH_DICTATION,
    GLOBAL_VOICE_COMMAND
}

sealed interface GenerationStatus {
    data object Idle : GenerationStatus
    data class Generating(val progressLabel: String, val liveText: String = "") : GenerationStatus
    data class Refining(val progressLabel: String) : GenerationStatus
    data class Error(val message: String) : GenerationStatus
}

data class WorkspaceUiState(
    val caseId: String = UUID.randomUUID().toString(),
    val fileNumber: String = "",
    val ethiopianDate: String = EthiopianCalendarHelper.todayNumeric(),
    val caseType: CaseType = CaseType.DIRECT,
    val judgesText: String = "ኑህ መሀመድ",
    val plaintiffNotes: String = "",
    val defendantNotes: String = "",
    val witnessNotes: String = "",
    val plaintiffImagePaths: List<String> = emptyList(),
    val defendantImagePaths: List<String> = emptyList(),
    val witnessImagePaths: List<String> = emptyList(),
    val plaintiffDocs: List<AttachedDocumentFile> = emptyList(),
    val defendantDocs: List<AttachedDocumentFile> = emptyList(),
    val witnessDocs: List<AttachedDocumentFile> = emptyList(),
    val judgeDirection: String = "",
    val step1Extraction: String = "",
    val draftText: String = "",
    val grade: DraftGrade = DraftGrade.NONE,
    val chatMessages: List<RefinementMessage> = emptyList(),
    val triageResult: CaseTriageResult? = null,
    val isSavedToArchive: Boolean = false
)

class JudicialViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val db = JudicialDatabase.getInstance(appContext)
    private val repository = JudicialRepository(db.caseDao())
    val extrasRepository = JudicialExtrasRepository(db.extrasDao())
    private val settingsRepository = SettingsRepository(appContext)
    private val aiEngine = JudicialAiEngine()
    private val driveSyncService = GoogleDriveSyncService(appContext)

    val settings: StateFlow<JudicialSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, JudicialSettings())

    val isOnline: StateFlow<Boolean> = ConnectivityObserver.observeOnlineStatus(appContext)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val archivedCases: StateFlow<List<CaseEntity>> = repository.archivedCases
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeTab = MutableStateFlow(NavTab.WORKSPACE)
    val activeTab: StateFlow<NavTab> = _activeTab.asStateFlow()

    private val _workspace = MutableStateFlow(WorkspaceUiState())
    val workspace: StateFlow<WorkspaceUiState> = _workspace.asStateFlow()

    private val _generationStatus = MutableStateFlow<GenerationStatus>(GenerationStatus.Idle)
    val generationStatus: StateFlow<GenerationStatus> = _generationStatus.asStateFlow()

    private val _apiTestStatus = MutableStateFlow<String?>(null)
    val apiTestStatus: StateFlow<String?> = _apiTestStatus.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    private val _archiveUploadStatus = MutableStateFlow<String?>(null)
    val archiveUploadStatus: StateFlow<String?> = _archiveUploadStatus.asStateFlow()

    private val _isImportingArchive = MutableStateFlow(false)
    val isImportingArchive: StateFlow<Boolean> = _isImportingArchive.asStateFlow()

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _isArchiveUnlocked = MutableStateFlow(false)
    val isArchiveUnlocked: StateFlow<Boolean> = _isArchiveUnlocked.asStateFlow()

    private val _isSigningInGoogle = MutableStateFlow(false)
    val isSigningInGoogle: StateFlow<Boolean> = _isSigningInGoogle.asStateFlow()

    private val _isSyncingDrive = MutableStateFlow(false)
    val isSyncingDrive: StateFlow<Boolean> = _isSyncingDrive.asStateFlow()

    private val _driveSyncStatus = MutableStateFlow<String?>(null)
    val driveSyncStatus: StateFlow<String?> = _driveSyncStatus.asStateFlow()

    private val _pendingDriveConsentIntent = MutableStateFlow<PendingIntent?>(null)
    val pendingDriveConsentIntent: StateFlow<PendingIntent?> = _pendingDriveConsentIntent.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _companionMessages = MutableStateFlow<List<RefinementMessage>>(emptyList())
    val companionMessages: StateFlow<List<RefinementMessage>> = _companionMessages.asStateFlow()

    private val _isCompanionThinking = MutableStateFlow(false)
    val isCompanionThinking: StateFlow<Boolean> = _isCompanionThinking.asStateFlow()

    private val _companionStreamingText = MutableStateFlow("")
    val companionStreamingText: StateFlow<String> = _companionStreamingText.asStateFlow()

    private val _companionError = MutableStateFlow<String?>(null)
    val companionError: StateFlow<String?> = _companionError.asStateFlow()

    private val _isRecordingAudio = MutableStateFlow(false)
    val isRecordingAudio: StateFlow<Boolean> = _isRecordingAudio.asStateFlow()

    private val _recordingDurationSec = MutableStateFlow(0)
    val recordingDurationSec: StateFlow<Int> = _recordingDurationSec.asStateFlow()

    private val _recordingTarget = MutableStateFlow<VoiceRecordingTarget?>(null)
    val recordingTarget: StateFlow<VoiceRecordingTarget?> = _recordingTarget.asStateFlow()

    private val _isTranscribingAudio = MutableStateFlow(false)
    val isTranscribingAudio: StateFlow<Boolean> = _isTranscribingAudio.asStateFlow()

    private val _transcribedDraftPreview = MutableStateFlow("")
    val transcribedDraftPreview: StateFlow<String> = _transcribedDraftPreview.asStateFlow()

    private val _isSynthesizingSpeech = MutableStateFlow(false)
    val isSynthesizingSpeech: StateFlow<Boolean> = _isSynthesizingSpeech.asStateFlow()

    private val _isPlayingSpeech = MutableStateFlow(false)
    val isPlayingSpeech: StateFlow<Boolean> = _isPlayingSpeech.asStateFlow()

    private val _speakingMsgTimestamp = MutableStateFlow<Long?>(null)
    val speakingMsgTimestamp: StateFlow<Long?> = _speakingMsgTimestamp.asStateFlow()

    private val _voiceStatus = MutableStateFlow(NuhVoiceStatus.IDLE)
    val voiceStatus: StateFlow<NuhVoiceStatus> = _voiceStatus.asStateFlow()

    private val _voiceQueueState = MutableStateFlow(NuhVoiceQueueState())
    val voiceQueueState: StateFlow<NuhVoiceQueueState> = _voiceQueueState.asStateFlow()

    private val _voiceEngineError = MutableStateFlow<String?>(null)
    val voiceEngineError: StateFlow<String?> = _voiceEngineError.asStateFlow()

    private var voiceSessionToken: Long = 0L
    private val prefetchedAudioCache = ConcurrentHashMap<Int, ByteArray>()
    private var prefetchInFlight: Pair<Int, Deferred<Result<ByteArray>>>? = null

    private val _isTriagingCase = MutableStateFlow(false)
    val isTriagingCase: StateFlow<Boolean> = _isTriagingCase.asStateFlow()

    private val _companionAttachedDocs = MutableStateFlow<List<AttachedDocumentFile>>(emptyList())
    val companionAttachedDocs: StateFlow<List<AttachedDocumentFile>> = _companionAttachedDocs.asStateFlow()

    private val _isSmartSearchingArchives = MutableStateFlow(false)
    val isSmartSearchingArchives: StateFlow<Boolean> = _isSmartSearchingArchives.asStateFlow()

    private val _semanticMatches = MutableStateFlow<Map<String, SemanticArchiveMatch>>(emptyMap())
    val semanticMatches: StateFlow<Map<String, SemanticArchiveMatch>> = _semanticMatches.asStateFlow()

    private val _semanticSearchActive = MutableStateFlow(false)
    val semanticSearchActive: StateFlow<Boolean> = _semanticSearchActive.asStateFlow()

    private val _showLegalSearchModal = MutableStateFlow(false)
    val showLegalSearchModal: StateFlow<Boolean> = _showLegalSearchModal.asStateFlow()

    private val _legalSearchQuery = MutableStateFlow("")
    val legalSearchQuery: StateFlow<String> = _legalSearchQuery.asStateFlow()

    private val _legalSearchScopeName = MutableStateFlow("ALL")
    val legalSearchScopeName: StateFlow<String> = _legalSearchScopeName.asStateFlow()

    private val _legalSearchSiteFilter = MutableStateFlow("")
    val legalSearchSiteFilter: StateFlow<String> = _legalSearchSiteFilter.asStateFlow()

    private val _archiveSearchQuery = MutableStateFlow("")
    val archiveSearchQuery: StateFlow<String> = _archiveSearchQuery.asStateFlow()

    val courtReminders: StateFlow<List<CourtReminderEntity>> = extrasRepository.allReminders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _ftsSearchMatchedIds = MutableStateFlow<Set<String>>(emptySet())
    val ftsSearchMatchedIds: StateFlow<Set<String>> = _ftsSearchMatchedIds.asStateFlow()

    private val _currentDraftVersions = MutableStateFlow<List<DraftVersionEntity>>(emptyList())
    val currentDraftVersions: StateFlow<List<DraftVersionEntity>> = _currentDraftVersions.asStateFlow()

    private val _evidenceCacheHit = MutableStateFlow(false)
    val evidenceCacheHit: StateFlow<Boolean> = _evidenceCacheHit.asStateFlow()

    private val _showCitationAuditDialog = MutableStateFlow(false)
    val showCitationAuditDialog: StateFlow<Boolean> = _showCitationAuditDialog.asStateFlow()

    private val _citationAuditReport = MutableStateFlow<CitationAuditReport?>(null)
    val citationAuditReport: StateFlow<CitationAuditReport?> = _citationAuditReport.asStateFlow()

    private val _showVersionHistoryDialog = MutableStateFlow(false)
    val showVersionHistoryDialog: StateFlow<Boolean> = _showVersionHistoryDialog.asStateFlow()

    private val _showRemindersDialog = MutableStateFlow(false)
    val showRemindersDialog: StateFlow<Boolean> = _showRemindersDialog.asStateFlow()

    private var ftsSearchJob: Job? = null
    private var versionsObserveJob: Job? = null
    private var observedVersionsCaseId: String = ""

    private val _showVoiceCommandModal = MutableStateFlow(false)
    val showVoiceCommandModal: StateFlow<Boolean> = _showVoiceCommandModal.asStateFlow()

    private val _isProcessingVoiceCommand = MutableStateFlow(false)
    val isProcessingVoiceCommand: StateFlow<Boolean> = _isProcessingVoiceCommand.asStateFlow()

    private val _lastVoiceCommandResult = MutableStateFlow<VoiceCommandResult?>(null)
    val lastVoiceCommandResult: StateFlow<VoiceCommandResult?> = _lastVoiceCommandResult.asStateFlow()

    private val _voiceCommandError = MutableStateFlow<String?>(null)
    val voiceCommandError: StateFlow<String?> = _voiceCommandError.asStateFlow()

    private val _pendingWebSearchUrl = MutableStateFlow<String?>(null)
    val pendingWebSearchUrl: StateFlow<String?> = _pendingWebSearchUrl.asStateFlow()

    private val _pendingVoiceOpenReader = MutableStateFlow(false)
    val pendingVoiceOpenReader: StateFlow<Boolean> = _pendingVoiceOpenReader.asStateFlow()

    private val _pendingVoiceOpenDriveSync = MutableStateFlow(false)
    val pendingVoiceOpenDriveSync: StateFlow<Boolean> = _pendingVoiceOpenDriveSync.asStateFlow()

    private val liveController = LiveJudicialSessionController()
    val liveSessionState: StateFlow<LiveSessionUiState> = liveController.sessionState
    val liveInputTranscript: StateFlow<String> = liveController.liveInputTranscript
    val liveOutputTranscript: StateFlow<String> = liveController.liveOutputTranscript

    private val voiceRecorder = VoiceRecorderController()
    private val audioPlayback = AudioPlaybackController()
    private var recordingTimerJob: Job? = null
    private var activeAudioJob: Job? = null
    private var activeSpeechJob: Job? = null
    private var activeLiveJob: Job? = null
    private var activeGenerationJob: Job? = null
    private var activeCompanionJob: Job? = null
    private var persistWorkspaceJob: Job? = null
    private var cloudSyncJob: Job? = null
    private var onCloudUpsert: ((CaseEntity) -> Unit)? = null
    private var onCloudDelete: ((String) -> Unit)? = null

    init {
        JudicialNotificationHelper.ensureChannel(appContext)
        viewModelScope.launch {
            val loadedSettings = settingsRepository.settingsFlow.first()
            if (loadedSettings.preferredModelId == "gemini-4-argon") {
                settingsRepository.setPreferredModel(AiModelOption.CARBON.modelId)
            }
            if (loadedSettings.lockEnabled) {
                _isLocked.value = true
            }
            _isArchiveUnlocked.value = !loadedSettings.archiveLockEnabled
            if (loadedSettings.companionChatJson.isNotBlank()) {
                _companionMessages.value = withContext(Dispatchers.Default) {
                    JudicialRepository.decodeChatHistory(loadedSettings.companionChatJson)
                }
            }

            if (loadedSettings.activeCaseId.isNotBlank()) {
                val existing = withContext(Dispatchers.IO) {
                    repository.getCaseById(loadedSettings.activeCaseId)
                }
                if (existing != null && !existing.isArchived) {
                    val decoded = withContext(Dispatchers.Default) {
                        toWorkspaceUiState(existing)
                    }
                    _workspace.value = decoded
                }
            }
            observeVersionsForCase(_workspace.value.caseId)
        }
    }

    private fun observeVersionsForCase(caseId: String) {
        if (caseId == observedVersionsCaseId && versionsObserveJob?.isActive == true) return
        observedVersionsCaseId = caseId
        versionsObserveJob?.cancel()
        versionsObserveJob = viewModelScope.launch {
            extrasRepository.observeDraftVersions(caseId).collect { list ->
                _currentDraftVersions.value = list
            }
        }
    }

    private fun rebuildFtsAsync() {
        viewModelScope.launch(Dispatchers.IO) {
            extrasRepository.rebuildFtsIndex()
        }
    }

    private fun computeEvidenceHash(state: WorkspaceUiState): String {
        val raw = buildString {
            append(state.caseType.name).append('|')
            append(state.plaintiffImagePaths.joinToString(",") { p ->
                val f = File(p)
                "$p:${if (f.exists()) f.length() else 0L}"
            }).append('|')
            append(state.defendantImagePaths.joinToString(",") { p ->
                val f = File(p)
                "$p:${if (f.exists()) f.length() else 0L}"
            }).append('|')
            append(state.witnessImagePaths.joinToString(",") { p ->
                val f = File(p)
                "$p:${if (f.exists()) f.length() else 0L}"
            }).append('|')
            append(state.plaintiffDocs.joinToString(",") { it.id }).append('|')
            append(state.defendantDocs.joinToString(",") { it.id }).append('|')
            append(state.witnessDocs.joinToString(",") { it.id }).append('|')
            append(state.plaintiffNotes.trim()).append('|')
            append(state.defendantNotes.trim()).append('|')
            append(state.witnessNotes.trim())
        }
        return raw.hashCode().toString(16) + "_" + raw.length.toString(16)
    }

    fun updateDraftTextInline(newText: String) {
        updateWorkspace { it.copy(draftText = newText, isSavedToArchive = false) }
    }

    fun saveCurrentDraftSnapshot(label: String = "በእጅ የተቀመጠ እትም") {
        val current = _workspace.value
        if (current.draftText.isBlank()) {
            _toastMessage.value = "ለማስቀመጥ መጀመሪያ ረቂቅ ሊኖር ይገባል።"
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            extrasRepository.saveDraftSnapshot(current.caseId, current.draftText, label)
            withContext(Dispatchers.Main) {
                _toastMessage.value = "የረቂቅ እትም በታሪክ ውስጥ ተቀምጧል።"
            }
        }
    }

    fun restoreDraftVersion(version: DraftVersionEntity) {
        val current = _workspace.value
        viewModelScope.launch {
            if (current.draftText.isNotBlank() && current.draftText != version.draftText) {
                withContext(Dispatchers.IO) {
                    extrasRepository.saveDraftSnapshot(
                        current.caseId,
                        current.draftText,
                        "ከመመለሱ በፊት"
                    )
                }
            }
            updateWorkspace(immediate = true) {
                it.copy(draftText = version.draftText, isSavedToArchive = false)
            }
            _showVersionHistoryDialog.value = false
            _toastMessage.value = "«${version.label}» ወደ ረቂቁ ተመልሷል።"
        }
    }

    fun deleteDraftVersion(versionId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            extrasRepository.deleteDraftVersion(versionId)
        }
    }

    fun openVersionHistoryDialog() {
        observeVersionsForCase(_workspace.value.caseId)
        _showVersionHistoryDialog.value = true
    }

    fun dismissVersionHistoryDialog() {
        _showVersionHistoryDialog.value = false
    }

    fun addScannedImagePath(target: String, absolutePath: String) {
        if (absolutePath.isBlank()) return
        updateWorkspace(immediate = true) { current ->
            when (target) {
                "PLAINTIFF" -> current.copy(plaintiffImagePaths = current.plaintiffImagePaths + absolutePath)
                "DEFENDANT" -> current.copy(defendantImagePaths = current.defendantImagePaths + absolutePath)
                else -> current.copy(witnessImagePaths = current.witnessImagePaths + absolutePath)
            }
        }
        _evidenceCacheHit.value = false
        _toastMessage.value = "ስካን የተደረገው ሰነድ ተጨምሯል።"
    }

    fun runCitationAudit() {
        val draft = _workspace.value.draftText
        if (draft.isBlank()) {
            _toastMessage.value = "ለመፈተሽ መጀመሪያ የውሳኔ/ብይን ረቂቅ ያዘጋጁ።"
            return
        }
        viewModelScope.launch {
            val archived = archivedCases.value
            val report = withContext(Dispatchers.Default) {
                CitationChecker.analyze(draft, archived)
            }
            _citationAuditReport.value = report
            _showCitationAuditDialog.value = true
        }
    }

    fun dismissCitationAuditDialog() {
        _showCitationAuditDialog.value = false
    }

    fun openRemindersDialog() {
        _showRemindersDialog.value = true
    }

    fun dismissRemindersDialog() {
        _showRemindersDialog.value = false
    }

    fun addCourtReminder(
        title: String,
        fileNum: String,
        caseType: CaseType,
        ethDate: String,
        type: String,
        notes: String,
        linkActive: Boolean
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val activeId = if (linkActive) _workspace.value.caseId else ""
            extrasRepository.saveReminder(
                CourtReminderEntity(
                    caseId = activeId,
                    fileNumber = fileNum,
                    caseType = caseType.name,
                    title = title,
                    ethiopianDate = ethDate,
                    reminderType = type,
                    notes = notes
                )
            )
            withContext(Dispatchers.Main) {
                _toastMessage.value = "የችሎት ቀጠሮ ተመዝግቧል።"
            }
        }
    }

    fun toggleCourtReminderCompleted(id: String, completed: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            extrasRepository.toggleReminderCompleted(id, completed)
        }
    }

    fun deleteCourtReminder(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            extrasRepository.deleteReminder(id)
        }
    }

    fun jumpToArchiveFileNumber(fileNumber: String) {
        _showRemindersDialog.value = false
        updateArchiveSearchQuery(fileNumber)
        selectTab(NavTab.ARCHIVES)
    }

    fun attachCloudSyncHooks(
        onUpsert: ((CaseEntity) -> Unit)?,
        onDelete: ((String) -> Unit)?
    ) {
        onCloudUpsert = onUpsert
        onCloudDelete = onDelete
    }

    fun syncSignedInAccount(email: String, displayName: String) {
        viewModelScope.launch {
            settingsRepository.setGoogleAccount(email, displayName)
        }
    }

    fun onSignedOutLocally() {
        viewModelScope.launch {
            settingsRepository.setGoogleAccount("", "")
            _driveSyncStatus.value = "ከGoogle መለያ ወጥተዋል።"
        }
    }

    fun selectTab(tab: NavTab) {
        _activeTab.value = tab
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun startNewCase() {
        val fresh = WorkspaceUiState(
            caseId = UUID.randomUUID().toString(),
            ethiopianDate = EthiopianCalendarHelper.todayNumeric(),
            caseType = _workspace.value.caseType,
            judgesText = _workspace.value.caseType.defaultJudges
        )
        _workspace.value = fresh
        _generationStatus.value = GenerationStatus.Idle
        _evidenceCacheHit.value = false
        observeVersionsForCase(fresh.caseId)
        persistWorkspace(fresh, immediate = true)
    }

    fun updateFileNumber(value: String) {
        updateWorkspace { it.copy(fileNumber = value) }
    }

    fun updateEthiopianDate(value: String) {
        updateWorkspace { it.copy(ethiopianDate = value) }
    }

    fun selectCaseType(type: CaseType) {
        updateWorkspace(immediate = true) { current ->
            val updatedJudges = when {
                type == CaseType.APPEAL && current.judgesText.trim() == "ኑህ መሀመድ" ->
                    type.defaultJudges
                type != CaseType.APPEAL && current.judgesText == CaseType.APPEAL.defaultJudges ->
                    type.defaultJudges
                else -> current.judgesText
            }
            current.copy(caseType = type, judgesText = updatedJudges)
        }
    }

    fun updateJudgesText(value: String) {
        updateWorkspace { it.copy(judgesText = value) }
    }

    fun toggleQuickJudge(judgeName: String) {
        updateWorkspace(immediate = true) { current ->
            val currentList = current.judgesText
                .split("፣", ",", "\n")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toMutableList()

            if (currentList.contains(judgeName)) {
                if (currentList.size > 1) {
                    currentList.remove(judgeName)
                }
            } else {
                currentList.add(judgeName)
            }
            current.copy(judgesText = currentList.joinToString("፣ "))
        }
    }

    fun updatePlaintiffNotes(value: String) {
        updateWorkspace { it.copy(plaintiffNotes = value) }
    }

    fun updateDefendantNotes(value: String) {
        updateWorkspace { it.copy(defendantNotes = value) }
    }

    fun updateWitnessNotes(value: String) {
        updateWorkspace { it.copy(witnessNotes = value) }
    }

    fun updateJudgeDirection(value: String) {
        updateWorkspace { it.copy(judgeDirection = value) }
    }

    fun addPlaintiffImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val saved = ImageProcessor.compressAndSaveImages(appContext, uris)
            if (saved.isNotEmpty()) {
                updateWorkspace { current ->
                    current.copy(plaintiffImagePaths = current.plaintiffImagePaths + saved)
                }
                _toastMessage.value = "${saved.size} የከሳሽ ፎቶ(ዎች) ተጨምረዋል"
            }
        }
    }

    fun removePlaintiffImage(path: String) {
        ImageProcessor.deleteImageFile(path)
        updateWorkspace { current ->
            current.copy(plaintiffImagePaths = current.plaintiffImagePaths.filterNot { it == path })
        }
    }

    fun addDefendantImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val saved = ImageProcessor.compressAndSaveImages(appContext, uris)
            if (saved.isNotEmpty()) {
                updateWorkspace { current ->
                    current.copy(defendantImagePaths = current.defendantImagePaths + saved)
                }
                _toastMessage.value = "${saved.size} የተከሳሽ ፎቶ(ዎች) ተጨምረዋል"
            }
        }
    }

    fun removeDefendantImage(path: String) {
        ImageProcessor.deleteImageFile(path)
        updateWorkspace { current ->
            current.copy(defendantImagePaths = current.defendantImagePaths.filterNot { it == path })
        }
    }

    fun addPlaintiffDocuments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = mutableListOf<AttachedDocumentFile>()
            uris.forEach { uri ->
                DocumentImporter.prepareDocumentForAi(appContext, uri).fold(
                    onSuccess = { added.add(it) },
                    onFailure = { err -> _toastMessage.value = err.message ?: "ሰነዱን መጫን አልተቻለም።" }
                )
            }
            if (added.isNotEmpty()) {
                updateWorkspace { current ->
                    current.copy(plaintiffDocs = current.plaintiffDocs + added)
                }
                _toastMessage.value = "${added.size} የከሳሽ ሰነድ(ዶች) ተጨምረዋል"
            }
        }
    }

    fun removePlaintiffDocument(docId: String) {
        val target = _workspace.value.plaintiffDocs.firstOrNull { it.id == docId }
        if (target != null) DocumentImporter.deleteCachedDocument(target)
        updateWorkspace { current ->
            current.copy(plaintiffDocs = current.plaintiffDocs.filterNot { it.id == docId })
        }
    }

    fun addDefendantDocuments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = mutableListOf<AttachedDocumentFile>()
            uris.forEach { uri ->
                DocumentImporter.prepareDocumentForAi(appContext, uri).fold(
                    onSuccess = { added.add(it) },
                    onFailure = { err -> _toastMessage.value = err.message ?: "ሰነዱን መጫን አልተቻለም።" }
                )
            }
            if (added.isNotEmpty()) {
                updateWorkspace { current ->
                    current.copy(defendantDocs = current.defendantDocs + added)
                }
                _toastMessage.value = "${added.size} የተከሳሽ ሰነድ(ዶች) ተጨምረዋል"
            }
        }
    }

    fun removeDefendantDocument(docId: String) {
        val target = _workspace.value.defendantDocs.firstOrNull { it.id == docId }
        if (target != null) DocumentImporter.deleteCachedDocument(target)
        updateWorkspace { current ->
            current.copy(defendantDocs = current.defendantDocs.filterNot { it.id == docId })
        }
    }

    fun addWitnessImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val saved = ImageProcessor.compressAndSaveImages(appContext, uris)
            if (saved.isNotEmpty()) {
                updateWorkspace { current ->
                    current.copy(witnessImagePaths = current.witnessImagePaths + saved)
                }
                _toastMessage.value = "${saved.size} የምስክር/ችሎት ሰነድ ፎቶ(ዎች) ተጨምረዋል"
            }
        }
    }

    fun removeWitnessImage(path: String) {
        ImageProcessor.deleteImageFile(path)
        updateWorkspace { current ->
            current.copy(witnessImagePaths = current.witnessImagePaths.filterNot { it == path })
        }
    }

    fun addWitnessDocuments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = mutableListOf<AttachedDocumentFile>()
            uris.forEach { uri ->
                DocumentImporter.prepareDocumentForAi(appContext, uri).fold(
                    onSuccess = { added.add(it) },
                    onFailure = { err -> _toastMessage.value = err.message ?: "ሰነዱን መጫን አልተቻለም።" }
                )
            }
            if (added.isNotEmpty()) {
                updateWorkspace { current ->
                    current.copy(witnessDocs = current.witnessDocs + added)
                }
                _toastMessage.value = "${added.size} የምስክር/ችሎት ሰነድ(ዶች) ተጨምረዋል"
            }
        }
    }

    fun removeWitnessDocument(docId: String) {
        val target = _workspace.value.witnessDocs.firstOrNull { it.id == docId }
        if (target != null) DocumentImporter.deleteCachedDocument(target)
        updateWorkspace { current ->
            current.copy(witnessDocs = current.witnessDocs.filterNot { it.id == docId })
        }
    }

    fun runCaseTriageEvaluation() {
        val state = _workspace.value
        if (state.plaintiffImagePaths.isEmpty() &&
            state.defendantImagePaths.isEmpty() &&
            state.witnessImagePaths.isEmpty() &&
            state.plaintiffDocs.isEmpty() &&
            state.defendantDocs.isEmpty() &&
            state.witnessDocs.isEmpty() &&
            state.plaintiffNotes.isBlank() &&
            state.defendantNotes.isBlank() &&
            state.witnessNotes.isBlank() &&
            state.step1Extraction.isBlank()
        ) {
            _toastMessage.value = "የመዝገብ ፍተሻ ለማድረግ መጀመሪያ ፎቶ፣ ሰነድ ወይም ማስታወሻ ያስገቡ።"
            return
        }
        if (_isTriagingCase.value) return

        viewModelScope.launch {
            _isTriagingCase.value = true
            val currentSettings = settings.value
            val pBitmaps = ImageProcessor.loadBitmaps(state.plaintiffImagePaths.take(3))
            val dBitmaps = ImageProcessor.loadBitmaps(state.defendantImagePaths.take(3))
            val wBitmaps = ImageProcessor.loadBitmaps(state.witnessImagePaths.take(3))
            try {
                val result = aiEngine.evaluateCaseTriage(
                    selectedCaseType = state.caseType,
                    fileNumber = state.fileNumber,
                    plaintiffNotes = state.plaintiffNotes,
                    defendantNotes = state.defendantNotes,
                    witnessNotes = state.witnessNotes,
                    judgeDirection = state.judgeDirection,
                    step1Extraction = state.step1Extraction,
                    plaintiffBitmaps = pBitmaps,
                    defendantBitmaps = dBitmaps,
                    witnessBitmaps = wBitmaps,
                    plaintiffDocs = state.plaintiffDocs,
                    defendantDocs = state.defendantDocs,
                    witnessDocs = state.witnessDocs,
                    customApiKey = currentSettings.customApiKey,
                    useCustomKey = currentSettings.useCustomApiKey,
                    modelOption = AiModelOption.fromModelId(currentSettings.preferredModelId)
                )
                updateWorkspace(immediate = true) { it.copy(triageResult = result) }
                _toastMessage.value = "የመዝገብ ፍተሻና ዝግጁነት ደረጃ ተጠናቋል (${result.readinessScore}%)።"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Case triage failed", e)
                _toastMessage.value = aiEngine.toAmharicErrorMessage(e)
            } finally {
                pBitmaps.forEach { it.recycle() }
                dBitmaps.forEach { it.recycle() }
                wBitmaps.forEach { it.recycle() }
                _isTriagingCase.value = false
            }
        }
    }

    fun applyTriageRecommendedCaseType() {
        val rec = _workspace.value.triageResult?.recommendedCaseType ?: return
        selectCaseType(rec)
        _toastMessage.value = "የመዝገቡ ዓይነት ወደ «${rec.amharicLabel}» ተቀይሯል።"
    }

    fun updateDraftGrade(grade: DraftGrade) {
        updateWorkspace(immediate = true) { it.copy(grade = grade) }
        _toastMessage.value = "ደረጃ ተመዝግቧል፡ ${grade.amharicLabel}"
    }

    fun saveCurrentDraftToArchive() {
        val current = _workspace.value
        if (current.draftText.isBlank()) {
            _toastMessage.value = "መጀመሪያ የውሳኔ/ብይን ረቂቅ ያዘጋጁ።"
            return
        }
        viewModelScope.launch {
            val archiveEntity = toEntity(current).copy(
                id = UUID.randomUUID().toString(),
                isArchived = true,
                isStyleReference = current.grade == DraftGrade.EXCELLENT,
                sourceFormat = "WORKSPACE"
            )
            val savedArchive = archiveEntity.copy(updatedAt = System.currentTimeMillis())
            repository.saveCase(savedArchive)
            rebuildFtsAsync()
            onCloudUpsert?.invoke(savedArchive)
            updateWorkspace { it.copy(isSavedToArchive = true) }
            _toastMessage.value = "መዝገቡ በማህደር (Archives) እና በFirestore ተቀምጧል።"
        }
    }

    fun generateJudgmentDirectly() {
        val state = _workspace.value
        if (state.plaintiffImagePaths.isEmpty() &&
            state.defendantImagePaths.isEmpty() &&
            state.witnessImagePaths.isEmpty() &&
            state.plaintiffDocs.isEmpty() &&
            state.defendantDocs.isEmpty() &&
            state.witnessDocs.isEmpty() &&
            state.plaintiffNotes.isBlank() &&
            state.defendantNotes.isBlank() &&
            state.witnessNotes.isBlank() &&
            state.judgeDirection.isBlank()
        ) {
            _generationStatus.value = GenerationStatus.Error(
                "እባክዎ ቢያንስ የከሳሽ፣ የተከሳሽ ወይም የምስክር/ችሎት ፎቶዎች፣ ሰነድ (PDF/DOCX) ወይም ማስታወሻ ያስገቡ።"
            )
            return
        }

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            val currentSettings = settings.value
            val modelOption = AiModelOption.fromModelId(currentSettings.preferredModelId)
            val customKey = currentSettings.customApiKey
            val useCustomKey = currentSettings.useCustomApiKey

            try {
                lateinit var pBitmaps: List<Bitmap>
                lateinit var dBitmaps: List<Bitmap>
                lateinit var wBitmaps: List<Bitmap>
                lateinit var allArchived: List<CaseEntity>
                lateinit var styleRefs: List<CaseEntity>

                coroutineScope {
                    val pDef = async(Dispatchers.IO) { ImageProcessor.loadBitmaps(state.plaintiffImagePaths, 1280) }
                    val dDef = async(Dispatchers.IO) { ImageProcessor.loadBitmaps(state.defendantImagePaths, 1280) }
                    val wDef = async(Dispatchers.IO) { ImageProcessor.loadBitmaps(state.witnessImagePaths, 1280) }
                    val archivedDef = async(Dispatchers.IO) { repository.getAllArchivedCasesWithDraftOnce() }
                    val styleDef = async(Dispatchers.IO) { repository.getStyleReferencesFor(state.caseType) }
                    pBitmaps = pDef.await()
                    dBitmaps = dDef.await()
                    wBitmaps = wDef.await()
                    allArchived = archivedDef.await()
                    styleRefs = styleDef.await()
                }

                var matchedPrecedentLabels: List<String> = emptyList()

                val directDraft = try {
                    val matchedPrecedents = if (allArchived.isNotEmpty()) {
                        _generationStatus.value = GenerationStatus.Generating(
                            progressLabel = "ከመዝገብ ቤት (${allArchived.size} መዝገቦች) ተመሳሳይ ጉዳይ እና የዳኛ ኑህ የአጻጻፍ ስልት ናሙናዎች እየተፈለጉ ነው..."
                        )
                        val docClues = (state.plaintiffDocs + state.defendantDocs + state.witnessDocs)
                            .filter { !it.isPdf && it.extractedText.isNotBlank() }
                            .joinToString(" ") { it.extractedText.take(1500) }
                        val clueText = listOf(
                            state.judgeDirection,
                            state.plaintiffNotes,
                            state.defendantNotes,
                            state.witnessNotes,
                            docClues
                        ).joinToString(" ")

                        val candidates = withContext(Dispatchers.Default) {
                            repository.rankCandidatePrecedents(
                                queryText = clueText,
                                preferredCaseType = state.caseType,
                                allArchived = allArchived,
                                maxCandidates = 60
                            )
                        }
                        aiEngine.findMatchingArchivePrecedents(
                            caseType = state.caseType,
                            fileNumber = state.fileNumber,
                            plaintiffNotes = state.plaintiffNotes,
                            defendantNotes = state.defendantNotes,
                            witnessNotes = state.witnessNotes,
                            judgeDirection = state.judgeDirection,
                            plaintiffBitmaps = pBitmaps.take(2),
                            defendantBitmaps = dBitmaps.take(2),
                            witnessBitmaps = wBitmaps.take(1),
                            plaintiffDocs = state.plaintiffDocs,
                            defendantDocs = state.defendantDocs,
                            witnessDocs = state.witnessDocs,
                            candidates = candidates,
                            customApiKey = customKey,
                            useCustomKey = useCustomKey
                        )
                    } else {
                        emptyList()
                    }

                    matchedPrecedentLabels = matchedPrecedents.map {
                        "መ/ቁ " + it.case.fileNumber.ifBlank { "---" }
                    }

                    val activeDraftLabel = if (matchedPrecedentLabels.isNotEmpty()) {
                        "ተመሳሳይ መዝገቦች (${matchedPrecedentLabels.joinToString("፣ ")}) ተገኝተዋል — በዳኛ ኑህ ስልትና የሕግ ትንታኔ ረቂቅ እየተዘጋጀ ነው..."
                    } else {
                        "በዳኛ ኑህ የአጻጻፍ ስልት ከፎቶዎቹ ጭብጥ ይዞ የሕግ ትንታኔና ውሳኔ/ብይን እየተዘጋጀ ነው..."
                    }
                    _generationStatus.value = GenerationStatus.Generating(progressLabel = activeDraftLabel)

                    aiEngine.runDirectJudgmentFromEvidence(
                        caseType = state.caseType,
                        fileNumber = state.fileNumber,
                        ethiopianDate = state.ethiopianDate,
                        judgesText = state.judgesText,
                        plaintiffLabel = state.plaintiffNotes,
                        defendantLabel = state.defendantNotes,
                        witnessLabel = state.witnessNotes,
                        judgeDirection = state.judgeDirection,
                        plaintiffBitmaps = pBitmaps,
                        defendantBitmaps = dBitmaps,
                        witnessBitmaps = wBitmaps,
                        plaintiffDocs = state.plaintiffDocs,
                        defendantDocs = state.defendantDocs,
                        witnessDocs = state.witnessDocs,
                        matchedPrecedents = matchedPrecedents,
                        styleReferences = styleRefs,
                        customApiKey = customKey,
                        useCustomKey = useCustomKey,
                        modelOption = modelOption,
                        onStreamProgress = { partial ->
                            _generationStatus.value = GenerationStatus.Generating(
                                progressLabel = activeDraftLabel,
                                liveText = partial
                            )
                            _workspace.update { it.copy(draftText = partial) }
                        }
                    )
                } finally {
                    pBitmaps.forEach { it.recycle() }
                    dBitmaps.forEach { it.recycle() }
                    wBitmaps.forEach { it.recycle() }
                }

                if (directDraft.isBlank()) {
                    _generationStatus.value = GenerationStatus.Error("የፍርድ/ብይን ረቂቅ ማመንጨት አልተሳካም። እባክዎ እንደገና ይሞክሩ።")
                    return@launch
                }

                if (state.draftText.isNotBlank() && state.draftText != directDraft) {
                    withContext(Dispatchers.IO) {
                        extrasRepository.saveDraftSnapshot(
                            caseId = state.caseId,
                            draftText = state.draftText,
                            label = "ከአዲስ ረቂቅ በፊት"
                        )
                    }
                }
                val evHash = computeEvidenceHash(state)
                withContext(Dispatchers.IO) {
                    extrasRepository.saveEvidenceCache(
                        caseId = state.caseId,
                        evidenceHash = evHash,
                        summaryText = directDraft.take(2600),
                        photoCount = state.plaintiffImagePaths.size +
                            state.defendantImagePaths.size +
                            state.witnessImagePaths.size,
                        docCount = state.plaintiffDocs.size +
                            state.defendantDocs.size +
                            state.witnessDocs.size
                    )
                }
                _evidenceCacheHit.value = true

                updateWorkspace(immediate = true) {
                    it.copy(
                        draftText = directDraft,
                        isSavedToArchive = false
                    )
                }
                _generationStatus.value = GenerationStatus.Idle
                _toastMessage.value = if (matchedPrecedentLabels.isNotEmpty()) {
                    "በዳኛ ኑህ ስልት እና ከተመሳሳይ መዝገቦች (${matchedPrecedentLabels.joinToString("፣ ")}) የሕግ ትንታኔ ተዘጋጅቷል።"
                } else {
                    "በዳኛ ኑህ የአጻጻፍ ስልት ከፎቶዎቹና ከስልት ናሙናዎች በቀጥታ ተዘጋጅቷል።"
                }
                JudicialNotificationHelper.notifyJudgmentReady(
                    context = appContext,
                    fileNumber = state.fileNumber,
                    caseTypeLabel = state.caseType.amharicLabel
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Direct judgment generation failed", e)
                _generationStatus.value = GenerationStatus.Error(aiEngine.toAmharicErrorMessage(e))
            }
        }
    }

    fun openCompanionWithActiveCase() {
        viewModelScope.launch {
            settingsRepository.setAttachCaseToCompanion(true)
            _activeTab.value = NavTab.COMPANION_CHAT
            val state = _workspace.value
            val totalPhotos = state.plaintiffImagePaths.size +
                state.defendantImagePaths.size +
                state.witnessImagePaths.size
            val totalDocs = state.plaintiffDocs.size +
                state.defendantDocs.size +
                state.witnessDocs.size
            if (totalPhotos > 0 || totalDocs > 0 || state.draftText.isNotBlank()) {
                _toastMessage.value = "የመዝገብና ረቂቅ መረጃ ($totalPhotos ፎቶዎች፣ $totalDocs ሰነዶች) ከወዳጄ Gemini ጋር ተገናኝቷል።"
            }
        }
    }

    fun sendLegalSearchToCompanion(builtQuery: String, rawQuery: String) {
        val cleanRaw = rawQuery.trim()
        if (cleanRaw.isBlank()) return
        viewModelScope.launch {
            if (!settings.value.googleSearchEnabled) {
                settingsRepository.setGoogleSearchEnabled(true)
            }
            _activeTab.value = NavTab.COMPANION_CHAT
            val prompt = buildString {
                appendLine("የሰበርና የሕግ ፍለጋ ጥያቄ፡ $cleanRaw")
                if (builtQuery.isNotBlank() && builtQuery != cleanRaw) {
                    appendLine("የተዋቀረ ፍለጋ (Search Context)፡ $builtQuery")
                }
                append("እባክዎ የሚመለከታቸውን የኢትዮጵያ ሕግ አንቀጾች፣ የሰበር ሰሚ ችሎት ውሳኔዎችን እና የፍርድ ቤት አተገባበር በጥልቀት አብራራልኝ።")
            }.trim()
            sendCompanionMessage(prompt)
        }
    }

    fun sendDocumentExcerptToCompanion(title: String, bodyText: String) {
        val snippet = bodyText.trim().take(2800)
        if (snippet.isBlank()) return
        viewModelScope.launch {
            _activeTab.value = NavTab.COMPANION_CHAT
            val prompt = buildString {
                appendLine("ከመዝገብ ማንበቢያ የተላከ ሰነድ፡ «$title»")
                appendLine("---")
                appendLine(snippet)
                appendLine("---")
                append("እባክዎ የዚህን ሰነድ ዋና የሕግ ጭብጥ፣ የሚመለከታቸውን አንቀጾችና የዳኝነት አንድምታ እንወያይ።")
            }.trim()
            sendCompanionMessage(prompt)
        }
    }

    fun toggleAttachCaseToCompanion() {
        viewModelScope.launch {
            settingsRepository.setAttachCaseToCompanion(!settings.value.attachCaseToCompanion)
        }
    }

    fun toggleGoogleSearchGrounding() {
        viewModelScope.launch {
            val next = !settings.value.googleSearchEnabled
            settingsRepository.setGoogleSearchEnabled(next)
            _toastMessage.value = if (next) {
                "Google Search (የቀጥታ መረጃ ማጣቀሻ) በርቷል።"
            } else {
                "Google Search ጠፍቷል።"
            }
        }
    }

    fun attachCompanionDocuments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = mutableListOf<AttachedDocumentFile>()
            uris.forEach { uri ->
                DocumentImporter.prepareDocumentForAi(appContext, uri).fold(
                    onSuccess = { added.add(it) },
                    onFailure = { err -> _toastMessage.value = err.message ?: "ፋይሉን መጫን አልተቻለም።" }
                )
            }
            if (added.isNotEmpty()) {
                _companionAttachedDocs.update { (it + added).take(4) }
                _toastMessage.value = "${added.size} ሰነድ(ዶች) ለውይይት ተያይዘዋል"
            }
        }
    }

    fun removeCompanionDocument(docId: String) {
        val target = _companionAttachedDocs.value.firstOrNull { it.id == docId }
        if (target != null) DocumentImporter.deleteCachedDocument(target)
        _companionAttachedDocs.update { list -> list.filterNot { it.id == docId } }
    }

    fun startLiveJudicialSession(
        mode: LiveSessionMode,
        sourceLang: CourtLanguage,
        targetLang: CourtLanguage
    ) {
        stopVoicePlayback()
        cancelVoiceRecording()
        activeLiveJob?.cancel()
        activeLiveJob = viewModelScope.launch {
            val currentSettings = settings.value
            val state = _workspace.value
            val activeContext = if (currentSettings.attachCaseToCompanion && mode == LiveSessionMode.LEGAL_CONVERSATION) {
                val styleRefs = repository.getStyleReferencesFor(state.caseType)
                JudicialPrompts.buildCompanionContextBlock(
                    fileNumber = state.fileNumber,
                    caseType = state.caseType,
                    ethiopianDate = state.ethiopianDate,
                    plaintiffNotes = state.plaintiffNotes,
                    defendantNotes = state.defendantNotes,
                    witnessNotes = state.witnessNotes,
                    judgeDirection = state.judgeDirection,
                    step1Extraction = state.step1Extraction,
                    draftExcerpt = state.draftText,
                    plaintiffPhotoCount = state.plaintiffImagePaths.size,
                    defendantPhotoCount = state.defendantImagePaths.size,
                    witnessPhotoCount = state.witnessImagePaths.size,
                    plaintiffDocNames = state.plaintiffDocs.map { it.fileName },
                    defendantDocNames = state.defendantDocs.map { it.fileName },
                    witnessDocNames = state.witnessDocs.map { it.fileName },
                    styleReferences = styleRefs
                )
            } else {
                ""
            }
            liveController.startSession(
                mode = mode,
                sourceLang = sourceLang,
                targetLang = targetLang,
                activeCaseContext = activeContext
            )
        }
    }

    fun stopLiveJudicialSession() {
        viewModelScope.launch {
            val inputSummary = liveController.liveInputTranscript.value.trim()
            val outputSummary = liveController.liveOutputTranscript.value.trim()
            liveController.stopSession()
            activeLiveJob?.cancel()

            if (inputSummary.isNotBlank() || outputSummary.isNotBlank()) {
                val newEntries = buildList {
                    if (inputSummary.isNotBlank()) {
                        add(RefinementMessage(role = "user", content = "🔴 Live: $inputSummary"))
                    }
                    if (outputSummary.isNotBlank()) {
                        add(RefinementMessage(role = "model", content = outputSummary))
                    }
                }
                val updated = (_companionMessages.value + newEntries).takeLast(40)
                _companionMessages.value = updated
                settingsRepository.saveCompanionChatJson(
                    JudicialRepository.encodeChatHistory(updated)
                )
            }
        }
    }

    fun retryLastCompanionMessage(forceUseFirebase: Boolean = false) {
        if (_isCompanionThinking.value) return
        val currentMessages = _companionMessages.value
        val lastUserIdx = currentMessages.indexOfLast { it.role == "user" }
        if (lastUserIdx < 0) return

        val lastUserMsg = currentMessages[lastUserIdx]
        val effectiveQuery = lastUserMsg.content.removePrefix("🎤 ").trim()
        if (effectiveQuery.isBlank()) return

        val fromVoice = lastUserMsg.content.startsWith("🎤 ")
        val priorHistory = currentMessages.take(lastUserIdx)
        val pendingDocs = _companionAttachedDocs.value

        stopVoicePlayback()
        _companionError.value = null
        _companionStreamingText.value = ""
        _isCompanionThinking.value = true

        executeCompanionTurn(
            effectiveQuery = effectiveQuery,
            priorHistory = priorHistory,
            historyWithUserMsg = currentMessages,
            pendingDocs = pendingDocs,
            fromVoice = fromVoice,
            forceUseFirebase = forceUseFirebase
        )
    }

    fun sendCompanionMessage(userText: String, fromVoice: Boolean = false) {
        val trimmed = userText.trim()
        val pendingDocs = _companionAttachedDocs.value
        if ((trimmed.isBlank() && pendingDocs.isEmpty()) || _isCompanionThinking.value) return

        val effectiveQuery = trimmed.ifBlank { "የተያያዙትን ሰነዶች ዋና ፍሬ ነገር፣ አንቀጾችና የሕግ አንድምታ ተንትን።" }
        stopVoicePlayback()

        val docSummaryLabel = if (pendingDocs.isNotEmpty()) {
            pendingDocs.joinToString(", ") { it.fileName }
        } else {
            ""
        }

        val priorHistory = _companionMessages.value
        val displayContent = if (fromVoice) "🎤 $effectiveQuery" else effectiveQuery
        val userMsg = RefinementMessage(
            role = "user",
            content = displayContent,
            attachmentLabel = docSummaryLabel
        )
        val withUserMsg = (priorHistory + userMsg).takeLast(40)
        _companionMessages.value = withUserMsg
        _companionError.value = null
        _companionStreamingText.value = ""
        _isCompanionThinking.value = true

        viewModelScope.launch {
            settingsRepository.saveCompanionChatJson(
                JudicialRepository.encodeChatHistory(withUserMsg)
            )
        }

        executeCompanionTurn(
            effectiveQuery = effectiveQuery,
            priorHistory = priorHistory,
            historyWithUserMsg = withUserMsg,
            pendingDocs = pendingDocs,
            fromVoice = fromVoice
        )
    }

    private fun executeCompanionTurn(
        effectiveQuery: String,
        priorHistory: List<RefinementMessage>,
        historyWithUserMsg: List<RefinementMessage>,
        pendingDocs: List<AttachedDocumentFile>,
        fromVoice: Boolean,
        forceUseFirebase: Boolean = false
    ) {
        activeCompanionJob?.cancel()
        activeCompanionJob = viewModelScope.launch {
            val currentSettings = settings.value
            val modelOption = AiModelOption.fromModelId(currentSettings.preferredModelId)
            val state = _workspace.value

            var pBitmaps: List<Bitmap> = emptyList()
            var dBitmaps: List<Bitmap> = emptyList()
            var wBitmaps: List<Bitmap> = emptyList()

            try {
                val activeContext = if (currentSettings.attachCaseToCompanion) {
                    coroutineScope {
                        val pDef = async(Dispatchers.IO) {
                            ImageProcessor.loadBitmaps(state.plaintiffImagePaths.take(4), maxDimension = 896)
                        }
                        val dDef = async(Dispatchers.IO) {
                            ImageProcessor.loadBitmaps(state.defendantImagePaths.take(4), maxDimension = 896)
                        }
                        val wDef = async(Dispatchers.IO) {
                            ImageProcessor.loadBitmaps(state.witnessImagePaths.take(3), maxDimension = 896)
                        }
                        val styleDef = async(Dispatchers.IO) {
                            repository.getStyleReferencesFor(state.caseType)
                        }
                        val archivedDef = async(Dispatchers.IO) {
                            repository.getAllArchivedCasesWithDraftOnce()
                        }

                        pBitmaps = pDef.await()
                        dBitmaps = dDef.await()
                        wBitmaps = wDef.await()
                        val styleRefs = styleDef.await()
                        val allArchived = archivedDef.await()

                        val matchedPrecedents = if (allArchived.isNotEmpty()) {
                            val clueQuery = buildString {
                                append(effectiveQuery).append(' ')
                                append(state.judgeDirection).append(' ')
                                append(state.plaintiffNotes).append(' ')
                                append(state.defendantNotes)
                            }
                            withContext(Dispatchers.Default) {
                                repository.rankCandidatePrecedents(
                                    queryText = clueQuery,
                                    preferredCaseType = state.caseType,
                                    allArchived = allArchived,
                                    maxCandidates = 2
                                ).map { archived ->
                                    MatchedArchivePrecedent(
                                        case = archived,
                                        relevanceScore = if (archived.caseType == state.caseType.name) 85 else 72,
                                        reasonAmharic = "ከማህደር የተገኘ ተመሳሳይ ጉዳይ (${CaseType.fromName(archived.caseType).amharicLabel})"
                                    )
                                }
                            }
                        } else {
                            emptyList()
                        }

                        val evHash = computeEvidenceHash(state)
                        val cachedEv = withContext(Dispatchers.IO) {
                            extrasRepository.getEvidenceCache(state.caseId)
                        }
                        val validCachedSummary = if (cachedEv != null && cachedEv.evidenceHash == evHash) {
                            _evidenceCacheHit.value = true
                            cachedEv.summaryText
                        } else {
                            _evidenceCacheHit.value = false
                            ""
                        }

                        val baseBlock = JudicialPrompts.buildCompanionContextBlock(
                            fileNumber = state.fileNumber,
                            caseType = state.caseType,
                            ethiopianDate = state.ethiopianDate,
                            plaintiffNotes = state.plaintiffNotes,
                            defendantNotes = state.defendantNotes,
                            witnessNotes = state.witnessNotes,
                            judgeDirection = state.judgeDirection,
                            step1Extraction = state.step1Extraction,
                            draftExcerpt = state.draftText,
                            plaintiffPhotoCount = state.plaintiffImagePaths.size,
                            defendantPhotoCount = state.defendantImagePaths.size,
                            witnessPhotoCount = state.witnessImagePaths.size,
                            plaintiffDocNames = state.plaintiffDocs.map { it.fileName },
                            defendantDocNames = state.defendantDocs.map { it.fileName },
                            witnessDocNames = state.witnessDocs.map { it.fileName },
                            matchedPrecedents = matchedPrecedents,
                            styleReferences = styleRefs
                        )
                        if (validCachedSummary.isNotBlank()) {
                            "$baseBlock\n\n[ከማስታወሻ የተነበበ የማስረጃ ማጠቃለያ (Cached)]:\n$validCachedSummary"
                        } else {
                            baseBlock
                        }
                    }
                } else {
                    _evidenceCacheHit.value = false
                    ""
                }

                val reply = aiEngine.chatWithLegalCompanion(
                    userMessage = effectiveQuery,
                    history = priorHistory,
                    activeCaseContext = activeContext,
                    attachedDocs = pendingDocs,
                    workspacePlaintiffBitmaps = pBitmaps,
                    workspaceDefendantBitmaps = dBitmaps,
                    workspaceWitnessBitmaps = wBitmaps,
                    workspacePlaintiffDocs = if (currentSettings.attachCaseToCompanion) state.plaintiffDocs else emptyList(),
                    workspaceDefendantDocs = if (currentSettings.attachCaseToCompanion) state.defendantDocs else emptyList(),
                    workspaceWitnessDocs = if (currentSettings.attachCaseToCompanion) state.witnessDocs else emptyList(),
                    enableGoogleSearch = currentSettings.googleSearchEnabled,
                    customApiKey = if (forceUseFirebase) "" else currentSettings.customApiKey,
                    useCustomKey = !forceUseFirebase && currentSettings.useCustomApiKey,
                    modelOption = modelOption,
                    onStreamProgress = { partial ->
                        _companionStreamingText.value = partial
                    }
                )

                if (reply.text.isBlank()) {
                    _companionError.value = "ወዳጅዎ Gemini ባዶ ምላሽ መልሷል። እባክዎ እንደገና ይሞክሩ።"
                } else {
                    val assistantMsg = RefinementMessage(
                        role = "model",
                        content = reply.text,
                        sources = reply.sources,
                        searchSuggestionHtml = reply.searchSuggestionHtml
                    )
                    val updatedHistory = (historyWithUserMsg + assistantMsg).takeLast(40)
                    _companionMessages.value = updatedHistory
                    settingsRepository.saveCompanionChatJson(
                        JudicialRepository.encodeChatHistory(updatedHistory)
                    )
                    // Clear attached docs after one-shot grounding on that turn
                    pendingDocs.forEach { DocumentImporter.deleteCachedDocument(it) }
                    _companionAttachedDocs.value = emptyList()

                    if (fromVoice && currentSettings.voiceAutoReplyEnabled) {
                        speakCompanionText(reply.text, assistantMsg.timestamp)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Companion legal chat failed", e)
                _companionError.value = aiEngine.toAmharicErrorMessage(e)
            } finally {
                pBitmaps.forEach { it.recycle() }
                dBitmaps.forEach { it.recycle() }
                wBitmaps.forEach { it.recycle() }
                _companionStreamingText.value = ""
                _isCompanionThinking.value = false
            }
        }
    }

    fun toggleVoiceAutoReply() {
        viewModelScope.launch {
            val next = !settings.value.voiceAutoReplyEnabled
            settingsRepository.setVoiceAutoReplyEnabled(next)
            if (!next) stopVoicePlayback()
        }
    }

    fun startVoiceRecording(target: VoiceRecordingTarget) {
        if (_isRecordingAudio.value || _isTranscribingAudio.value) return
        stopVoicePlayback()
        val started = voiceRecorder.startRecording(appContext)
        started.fold(
            onSuccess = {
                _recordingTarget.value = target
                _recordingDurationSec.value = 0
                _isRecordingAudio.value = true
                recordingTimerJob?.cancel()
                recordingTimerJob = viewModelScope.launch {
                    while (_isRecordingAudio.value) {
                        delay(1000L)
                        _recordingDurationSec.update { it + 1 }
                    }
                }
            },
            onFailure = { err ->
                _toastMessage.value = "የድምፅ ቀረጻ መጀመር አልተቻለም፡ ${err.message}"
            }
        )
    }

    fun stopVoiceRecordingAndProcess() {
        val target = _recordingTarget.value ?: VoiceRecordingTarget.COMPANION_VOICE_CHAT
        recordingTimerJob?.cancel()
        _isRecordingAudio.value = false
        _recordingTarget.value = null
        val file: File? = voiceRecorder.stopRecording()
        if (file == null || !file.exists()) {
            _toastMessage.value = "የተቀዳው ድምፅ በጣም አጭር ወይም ባዶ ነው፤ እባክዎ እንደገና ይሞክሩ።"
            return
        }

        activeAudioJob?.cancel()
        activeAudioJob = viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    val data = file.readBytes()
                    runCatching { file.delete() }
                    data
                }
                if (bytes.isEmpty()) {
                    _toastMessage.value = "የተቀዳው ድምፅ ባዶ ነው።"
                    return@launch
                }
                processAudioTranscription(
                    audioBytes = bytes,
                    mimeType = "audio/mp4",
                    target = target,
                    contextHint = buildAudioContextHint(target)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Processing recorded audio failed", e)
                _toastMessage.value = aiEngine.toAmharicErrorMessage(e)
            }
        }
    }

    fun cancelVoiceRecording() {
        recordingTimerJob?.cancel()
        _isRecordingAudio.value = false
        _recordingDurationSec.value = 0
        _recordingTarget.value = null
        voiceRecorder.stopSilently()
    }

    fun transcribeSelectedAudioUri(uri: Uri, target: VoiceRecordingTarget) {
        if (_isTranscribingAudio.value) return
        stopVoicePlayback()
        activeAudioJob?.cancel()
        activeAudioJob = viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                AudioFileReader.readFromUri(appContext, uri)
            }
            loaded.fold(
                onSuccess = { audio ->
                    processAudioTranscription(
                        audioBytes = audio.bytes,
                        mimeType = audio.mimeType,
                        target = target,
                        contextHint = buildAudioContextHint(target, audio.displayName)
                    )
                },
                onFailure = { err ->
                    _toastMessage.value = err.message ?: "የድምፅ ፋይሉን ማንበብ አልተቻለም።"
                }
            )
        }
    }

    fun clearTranscribedDraftPreview() {
        _transcribedDraftPreview.value = ""
    }

    fun speakCompanionText(text: String, messageTimestamp: Long) {
        if (text.isBlank()) return
        val companionSourceId = "companion_$messageTimestamp"
        if (_speakingMsgTimestamp.value == messageTimestamp &&
            (_voiceStatus.value == NuhVoiceStatus.LOADING ||
                _voiceStatus.value == NuhVoiceStatus.PLAYING ||
                _voiceStatus.value == NuhVoiceStatus.PAUSED)
        ) {
            stopVoicePlayback()
            return
        }
        startVoiceReader(
            text = text,
            sourceId = companionSourceId,
            sourceTitle = "ወዳጅዎ Gemini (Charon)",
            startIndex = 0
        )
        _speakingMsgTimestamp.value = messageTimestamp
    }

    fun startVoiceReader(
        text: String,
        sourceId: String,
        sourceTitle: String,
        startIndex: Int = 0,
        maxChunkLength: Int = 450
    ) {
        val chunks = splitRedatDagnaChunks(text, maxChunkLength)
        if (chunks.isEmpty()) {
            _voiceStatus.value = NuhVoiceStatus.ERROR
            _voiceEngineError.value = "ለማንበብ የሚሆን ጽሁፍ የለም።"
            _toastMessage.value = "ለማንበብ የሚሆን ጽሁፍ የለም።"
            return
        }

        val token = ++voiceSessionToken
        activeSpeechJob?.cancel()
        clearVoicePrefetchCache()
        audioPlayback.stop()
        _speakingMsgTimestamp.value = sourceId.removePrefix("companion_").toLongOrNull()

        val safeIndex = startIndex.coerceIn(0, chunks.lastIndex)
        _voiceQueueState.value = NuhVoiceQueueState(
            chunks = chunks,
            currentIndex = safeIndex,
            totalChunks = chunks.size,
            currentChunkText = chunks[safeIndex],
            sourceId = sourceId,
            sourceTitle = sourceTitle
        )
        playVoiceChunkAt(safeIndex, token)
    }

    private fun clearVoicePrefetchCache(exceptIndex: Int? = null) {
        val currentInFlight = prefetchInFlight
        if (currentInFlight != null && currentInFlight.first != exceptIndex) {
            currentInFlight.second.cancel()
            prefetchInFlight = null
        }
        val keys = prefetchedAudioCache.keys.toList()
        for (idx in keys) {
            if (idx != exceptIndex) {
                prefetchedAudioCache.remove(idx)
            }
        }
    }

    private fun prefetchNextVoiceChunk(currentIndex: Int, token: Long) {
        if (token != voiceSessionToken) return
        val queue = _voiceQueueState.value
        val nextIndex = currentIndex + 1
        if (nextIndex !in queue.chunks.indices) return
        if (prefetchedAudioCache.containsKey(nextIndex) || prefetchInFlight?.first == nextIndex) return

        prefetchInFlight?.second?.cancel()
        val nextText = queue.chunks[nextIndex]
        val currentSettings = settings.value
        val deferred = viewModelScope.async {
            aiEngine.synthesizeSpeechWav(
                textToSpeak = nextText,
                voiceName = "Charon",
                customApiKey = currentSettings.customApiKey,
                useCustomKey = currentSettings.useCustomApiKey
            )
        }
        prefetchInFlight = nextIndex to deferred
        viewModelScope.launch {
            val res = runCatching { deferred.await() }.getOrNull()
            if (prefetchInFlight?.second === deferred) {
                prefetchInFlight = null
            }
            if (token == voiceSessionToken && res != null && res.isSuccess) {
                res.getOrNull()?.let { wav ->
                    prefetchedAudioCache[nextIndex] = wav
                }
            }
        }
    }

    private fun playVoiceChunkAt(index: Int, token: Long) {
        if (token != voiceSessionToken) return
        val queue = _voiceQueueState.value
        if (index !in queue.chunks.indices) {
            clearVoicePrefetchCache()
            _voiceStatus.value = NuhVoiceStatus.IDLE
            _isSynthesizingSpeech.value = false
            _isPlayingSpeech.value = false
            _speakingMsgTimestamp.value = null
            _voiceEngineError.value = null
            _voiceQueueState.value = queue.copy(
                currentIndex = -1,
                currentChunkText = ""
            )
            return
        }

        val chunkText = queue.chunks[index]
        _voiceQueueState.value = queue.copy(
            currentIndex = index,
            currentChunkText = chunkText
        )
        _voiceEngineError.value = null
        _isPlayingSpeech.value = false

        val cachedWav = prefetchedAudioCache.remove(index)
        if (cachedWav == null) {
            _voiceStatus.value = NuhVoiceStatus.LOADING
            _isSynthesizingSpeech.value = true
        }

        activeSpeechJob?.cancel()
        activeSpeechJob = viewModelScope.launch {
            val result: Result<ByteArray> = if (cachedWav != null) {
                Result.success(cachedWav)
            } else {
                val matchingInFlight = prefetchInFlight?.takeIf { it.first == index }?.second
                if (matchingInFlight != null) {
                    val res = matchingInFlight.await()
                    if (prefetchInFlight?.second === matchingInFlight) {
                        prefetchInFlight = null
                    }
                    res
                } else {
                    val currentSettings = settings.value
                    aiEngine.synthesizeSpeechWav(
                        textToSpeak = chunkText,
                        voiceName = "Charon",
                        customApiKey = currentSettings.customApiKey,
                        useCustomKey = currentSettings.useCustomApiKey
                    )
                }
            }
            if (token != voiceSessionToken) return@launch
            _isSynthesizingSpeech.value = false

            result.fold(
                onSuccess = { wavBytes ->
                    if (token != voiceSessionToken) return@fold
                    audioPlayback.playWavBytes(
                        context = appContext,
                        wavBytes = wavBytes,
                        onStarted = {
                            if (token == voiceSessionToken) {
                                _voiceStatus.value = NuhVoiceStatus.PLAYING
                                _isPlayingSpeech.value = true
                                prefetchNextVoiceChunk(index, token)
                            }
                        },
                        onCompleted = {
                            if (token == voiceSessionToken) {
                                _isPlayingSpeech.value = false
                                playVoiceChunkAt(index + 1, token)
                            }
                        },
                        onError = { errMsg ->
                            if (token == voiceSessionToken) {
                                _voiceStatus.value = NuhVoiceStatus.ERROR
                                _voiceEngineError.value = errMsg
                                _isPlayingSpeech.value = false
                                _speakingMsgTimestamp.value = null
                                _toastMessage.value = errMsg
                            }
                        }
                    )
                },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    if (token != voiceSessionToken) return@fold
                    Log.w(TAG, "Charon TTS synthesis failed on chunk ${index + 1}", err)
                    val friendlyErr = aiEngine.toAmharicErrorMessage(err)
                    _voiceStatus.value = NuhVoiceStatus.ERROR
                    _voiceEngineError.value = friendlyErr
                    _isPlayingSpeech.value = false
                    _speakingMsgTimestamp.value = null
                    _toastMessage.value = friendlyErr
                }
            )
        }
    }

    fun pauseVoiceReader() {
        if (audioPlayback.pause()) {
            _voiceStatus.value = NuhVoiceStatus.PAUSED
            _isPlayingSpeech.value = false
        }
    }

    fun resumeVoiceReader() {
        if (audioPlayback.resume()) {
            _voiceStatus.value = NuhVoiceStatus.PLAYING
            _isPlayingSpeech.value = true
            return
        }
        val queue = _voiceQueueState.value
        if (queue.totalChunks > 0 &&
            (_voiceStatus.value == NuhVoiceStatus.PAUSED ||
                _voiceStatus.value == NuhVoiceStatus.STOPPED ||
                _voiceStatus.value == NuhVoiceStatus.ERROR)
        ) {
            val idx = queue.currentIndex.coerceIn(0, queue.chunks.lastIndex)
            val token = ++voiceSessionToken
            playVoiceChunkAt(idx, token)
        }
    }

    fun nextVoiceChunk() {
        val queue = _voiceQueueState.value
        val nextIndex = queue.currentIndex + 1
        if (nextIndex in queue.chunks.indices) {
            jumpToVoiceChunk(nextIndex)
        }
    }

    fun previousVoiceChunk() {
        val queue = _voiceQueueState.value
        val prevIndex = queue.currentIndex - 1
        if (prevIndex in queue.chunks.indices) {
            jumpToVoiceChunk(prevIndex)
        }
    }

    fun jumpToVoiceChunk(index: Int) {
        val queue = _voiceQueueState.value
        if (index !in queue.chunks.indices) return
        val token = ++voiceSessionToken
        activeSpeechJob?.cancel()
        clearVoicePrefetchCache(exceptIndex = index)
        audioPlayback.stop()
        playVoiceChunkAt(index, token)
    }

    fun stopVoicePlayback() {
        voiceSessionToken++
        activeSpeechJob?.cancel()
        clearVoicePrefetchCache()
        audioPlayback.stop()
        _isSynthesizingSpeech.value = false
        _isPlayingSpeech.value = false
        _speakingMsgTimestamp.value = null
        _voiceEngineError.value = null
        val queue = _voiceQueueState.value
        _voiceStatus.value = if (queue.totalChunks > 0) NuhVoiceStatus.STOPPED else NuhVoiceStatus.IDLE
        _voiceQueueState.value = queue.copy(
            currentIndex = -1,
            currentChunkText = ""
        )
    }

    fun openLegalSearchModal(initialQuery: String? = null, initialScope: String? = null) {
        if (initialQuery != null) _legalSearchQuery.value = initialQuery
        if (initialScope != null) _legalSearchScopeName.value = initialScope
        _showLegalSearchModal.value = true
    }

    fun dismissLegalSearchModal() {
        if (_recordingTarget.value == VoiceRecordingTarget.LEGAL_SEARCH_DICTATION) {
            cancelVoiceRecording()
        }
        _showLegalSearchModal.value = false
    }

    fun updateLegalSearchQuery(value: String) {
        _legalSearchQuery.value = value
    }

    fun updateLegalSearchScopeName(scopeName: String) {
        _legalSearchScopeName.value = scopeName
    }

    fun updateLegalSearchSiteFilter(site: String) {
        _legalSearchSiteFilter.value = site
    }

    fun updateArchiveSearchQuery(value: String) {
        _archiveSearchQuery.value = value
        ftsSearchJob?.cancel()
        val trimmed = value.trim()
        if (trimmed.length < 2) {
            _ftsSearchMatchedIds.value = emptySet()
            return
        }
        ftsSearchJob = viewModelScope.launch(Dispatchers.IO) {
            delay(140L)
            val hits = extrasRepository.searchArchivedFts(trimmed, limit = 120)
            _ftsSearchMatchedIds.value = hits.map { it.id }.toSet()
        }
    }

    fun openVoiceCommandModal() {
        _voiceCommandError.value = null
        _showVoiceCommandModal.value = true
    }

    fun dismissVoiceCommandModal() {
        if (_recordingTarget.value == VoiceRecordingTarget.GLOBAL_VOICE_COMMAND) {
            cancelVoiceRecording()
        }
        _showVoiceCommandModal.value = false
    }

    fun clearPendingWebSearchUrl() {
        _pendingWebSearchUrl.value = null
    }

    fun clearPendingVoiceOpenReader() {
        _pendingVoiceOpenReader.value = false
    }

    fun clearPendingVoiceOpenDriveSync() {
        _pendingVoiceOpenDriveSync.value = false
    }

    fun executeVoiceCommandText(commandText: String) {
        val clean = commandText.trim()
        if (clean.isBlank()) return
        _voiceCommandError.value = null
        val parsed = aiEngine.inferVoiceCommandFromText(clean)
        _lastVoiceCommandResult.value = parsed
        executeVoiceCommand(parsed)
    }

    private fun buildAudioContextHint(
        target: VoiceRecordingTarget,
        fileName: String = ""
    ): String {
        val state = _workspace.value
        val roleHint = when (target) {
            VoiceRecordingTarget.COMPANION_VOICE_CHAT -> "የዳኛ ኑህ የሕግ ውይይት ጥያቄ"
            VoiceRecordingTarget.COMPANION_TRANSCRIBE_ONLY -> "የችሎት ወይም የሕግ ድምፅ ቅጂ ወደ ጽሁፍ"
            VoiceRecordingTarget.WORKSPACE_JUDGE_DIRECTION -> "የዳኛው የዳኝነት አቋም/መመሪያ ንግግር"
            VoiceRecordingTarget.WORKSPACE_PLAINTIFF_NOTES -> "የከሳሽ / ይግባኝ ባይ ክስ ማስታወሻ"
            VoiceRecordingTarget.WORKSPACE_DEFENDANT_NOTES -> "የተከሳሽ / መልስ ሰጪ መልስ ማስታወሻ"
            VoiceRecordingTarget.WORKSPACE_WITNESS_NOTES -> "የምስክሮች ቃል ወይም ከችሎት የቀረበ ሰነድ ማስታወሻ"
            VoiceRecordingTarget.LEGAL_SEARCH_DICTATION -> "የሰበር ውሳኔ፣ የኢትዮጵያ ሕግ አንቀጽ ወይም የመዝገብ ቁጥር ፍለጋ ቃል"
            VoiceRecordingTarget.ARCHIVE_SEARCH_DICTATION -> "በማህደር ውስጥ መዝገብ ቁጥር፣ የዳኛ ስም ወይም የሕግ ጭብጥ ፍለጋ"
            VoiceRecordingTarget.GLOBAL_VOICE_COMMAND -> "የዳኛ ኑህ የድምፅ ትዕዛዝ (መዝገብ መክፈት፣ መፈለግ፣ ወደ ገጽ መግባት)"
        }
        return buildString {
            append(roleHint)
            if (state.fileNumber.isNotBlank()) append(" • መ/ቁ ${state.fileNumber}")
            if (fileName.isNotBlank()) append(" • ፋይል፡ $fileName")
        }
    }

    private suspend fun processAudioTranscription(
        audioBytes: ByteArray,
        mimeType: String,
        target: VoiceRecordingTarget,
        contextHint: String
    ) {
        if (target == VoiceRecordingTarget.GLOBAL_VOICE_COMMAND) {
            _isProcessingVoiceCommand.value = true
            _voiceCommandError.value = null
            val currentSettings = settings.value
            try {
                val cmdResult = aiEngine.parseVoiceCommandFromAudio(
                    audioBytes = audioBytes,
                    mimeType = mimeType,
                    activeTabName = _activeTab.value.name,
                    activeFileNumber = _workspace.value.fileNumber,
                    archiveCount = archivedCases.value.size,
                    customApiKey = currentSettings.customApiKey,
                    useCustomKey = currentSettings.useCustomApiKey
                )
                if (cmdResult.transcript.isBlank()) {
                    _voiceCommandError.value = "በድምፁ ውስጥ ሊታወቅ የሚችል ትዕዛዝ አልተገኘም። እባክዎ እንደገና ይሞክሩ።"
                    return
                }
                _lastVoiceCommandResult.value = cmdResult
                executeVoiceCommand(cmdResult)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice command parsing failed", e)
                val err = aiEngine.toAmharicErrorMessage(e)
                _voiceCommandError.value = err
                _toastMessage.value = err
            } finally {
                _isProcessingVoiceCommand.value = false
            }
            return
        }

        _isTranscribingAudio.value = true
        _transcribedDraftPreview.value = ""
        val currentSettings = settings.value
        val modelOption = AiModelOption.fromModelId(currentSettings.preferredModelId)

        try {
            val transcript = aiEngine.transcribeAudioToText(
                audioBytes = audioBytes,
                mimeType = mimeType,
                contextHint = contextHint,
                customApiKey = currentSettings.customApiKey,
                useCustomKey = currentSettings.useCustomApiKey,
                modelOption = modelOption,
                onStreamProgress = { partial ->
                    _transcribedDraftPreview.value = partial
                }
            )

            if (transcript.isBlank()) {
                _toastMessage.value = "በድምፁ ውስጥ ሊገለበጥ የሚችል ንግግር አልተገኘም።"
                return
            }

            when (target) {
                VoiceRecordingTarget.COMPANION_VOICE_CHAT -> {
                    _transcribedDraftPreview.value = ""
                    sendCompanionMessage(transcript, fromVoice = true)
                }

                VoiceRecordingTarget.COMPANION_TRANSCRIBE_ONLY -> {
                    _transcribedDraftPreview.value = transcript
                    _toastMessage.value = "ድምፁ ወደ ጽሁፍ ተቀይሯል።"
                }

                VoiceRecordingTarget.WORKSPACE_JUDGE_DIRECTION -> {
                    _transcribedDraftPreview.value = transcript
                    updateWorkspace { current ->
                        val next = if (current.judgeDirection.isBlank()) transcript else "${current.judgeDirection.trim()}\n$transcript"
                        current.copy(judgeDirection = next)
                    }
                    _toastMessage.value = "ድምፁ ወደ «የዳኛው መመሪያ» ተገልብጧል።"
                }

                VoiceRecordingTarget.WORKSPACE_PLAINTIFF_NOTES -> {
                    _transcribedDraftPreview.value = transcript
                    updateWorkspace { current ->
                        val next = if (current.plaintiffNotes.isBlank()) transcript else "${current.plaintiffNotes.trim()}\n$transcript"
                        current.copy(plaintiffNotes = next)
                    }
                    _toastMessage.value = "ድምፁ ወደ «የከሳሽ ማስታወሻ» ተገልብጧል።"
                }

                VoiceRecordingTarget.WORKSPACE_DEFENDANT_NOTES -> {
                    _transcribedDraftPreview.value = transcript
                    updateWorkspace { current ->
                        val next = if (current.defendantNotes.isBlank()) transcript else "${current.defendantNotes.trim()}\n$transcript"
                        current.copy(defendantNotes = next)
                    }
                    _toastMessage.value = "ድምፁ ወደ «የተከሳሽ ማስታወሻ» ተገልብጧል።"
                }

                VoiceRecordingTarget.WORKSPACE_WITNESS_NOTES -> {
                    _transcribedDraftPreview.value = transcript
                    updateWorkspace { current ->
                        val next = if (current.witnessNotes.isBlank()) transcript else "${current.witnessNotes.trim()}\n$transcript"
                        current.copy(witnessNotes = next)
                    }
                    _toastMessage.value = "ድምፁ ወደ «የምስክሮች ቃል / የችሎት ሰነድ ማስታወሻ» ተገልብጧል።"
                }

                VoiceRecordingTarget.LEGAL_SEARCH_DICTATION -> {
                    _transcribedDraftPreview.value = ""
                    val inferred = aiEngine.inferVoiceCommandFromText(transcript)
                    val cleanSearch = inferred.query.ifBlank { transcript.trim() }
                    _legalSearchQuery.value = cleanSearch
                    if (inferred.legalScope != "ALL") {
                        _legalSearchScopeName.value = inferred.legalScope
                    }
                    _toastMessage.value = "የድምፅ ፍለጋ፦ «$cleanSearch»"
                }

                VoiceRecordingTarget.ARCHIVE_SEARCH_DICTATION -> {
                    _transcribedDraftPreview.value = ""
                    val inferred = aiEngine.inferVoiceCommandFromText(transcript)
                    val cleanSearch = inferred.fileNumber.ifBlank { inferred.query.ifBlank { transcript.trim() } }
                    _archiveSearchQuery.value = cleanSearch
                    clearSemanticSearch()
                    if (inferred.useSmartSearch && cleanSearch.isNotBlank()) {
                        runSemanticArchiveSearch(cleanSearch)
                    } else {
                        _toastMessage.value = "በማህደር ውስጥ «$cleanSearch» ተፈልጓል።"
                    }
                }

                VoiceRecordingTarget.GLOBAL_VOICE_COMMAND -> Unit
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Audio transcription failed", e)
            val err = aiEngine.toAmharicErrorMessage(e)
            if (target == VoiceRecordingTarget.COMPANION_VOICE_CHAT || target == VoiceRecordingTarget.COMPANION_TRANSCRIBE_ONLY) {
                _companionError.value = err
            }
            _toastMessage.value = err
        } finally {
            _isTranscribingAudio.value = false
        }
    }

    private fun executeVoiceCommand(cmd: VoiceCommandResult) {
        val cleanQuery = cmd.query.ifBlank { cmd.transcript }.trim()
        val feedback = cmd.feedbackAmharic.takeIf { it.isNotBlank() }

        when (cmd.action) {
            VoiceCommandAction.SEARCH_LEGAL_MODAL -> {
                _legalSearchQuery.value = cleanQuery
                _legalSearchScopeName.value = cmd.legalScope
                _showLegalSearchModal.value = true
                _showVoiceCommandModal.value = false
                _toastMessage.value = feedback ?: "የሰበርና የሕግ ፍለጋ ተከፍቷል፦ «$cleanQuery»"
            }

            VoiceCommandAction.SEARCH_GOOGLE_WEB -> {
                val scopeSuffix = when (cmd.legalScope) {
                    "CASSATION" -> " የፌዴራል ጠቅላይ ፍርድ ቤት ሰበር ሰሚ ችሎት ውሳኔ Federal Supreme Court Cassation"
                    "LAW" -> " የኢትዮጵያ ሕግ አዋጅ Proclamation Federal Negarit Gazeta"
                    else -> " የኢትዮጵያ ሕግ OR ሰበር ውሳኔ"
                }
                val encoded = Uri.encode("$cleanQuery$scopeSuffix".trim())
                _legalSearchQuery.value = cleanQuery
                _legalSearchScopeName.value = cmd.legalScope
                _pendingWebSearchUrl.value = "https://www.google.com/search?q=$encoded"
                _showVoiceCommandModal.value = false
                _toastMessage.value = feedback ?: "በ Google ድረ-ገጽ ላይ «$cleanQuery» በመፈለግ ላይ..."
            }

            VoiceCommandAction.SEARCH_ARCHIVES -> {
                val archiveQ = cmd.fileNumber.ifBlank { cleanQuery }
                _archiveSearchQuery.value = archiveQ
                clearSemanticSearch()
                _activeTab.value = NavTab.ARCHIVES
                _showVoiceCommandModal.value = false
                if (cmd.useSmartSearch && archiveQ.isNotBlank()) {
                    runSemanticArchiveSearch(archiveQ)
                } else {
                    _toastMessage.value = feedback ?: "በማህደር ውስጥ «$archiveQ» ተፈልጓል።"
                }
            }

            VoiceCommandAction.OPEN_ARCHIVE_CASE -> {
                val needle = cmd.fileNumber.ifBlank { cmd.query }.trim()
                val cases = archivedCases.value
                val normalizedNeedle = needle.lowercase().replace(Regex("""[\s\-/]"""), "")
                val found = if (needle.isNotBlank()) {
                    cases.firstOrNull { item ->
                        val fn = item.fileNumber.lowercase()
                        val fnNorm = fn.replace(Regex("""[\s\-/]"""), "")
                        fn.contains(needle.lowercase()) ||
                            (normalizedNeedle.isNotBlank() && fnNorm.contains(normalizedNeedle))
                    } ?: cases.firstOrNull { item ->
                        item.judgesText.contains(needle, ignoreCase = true) ||
                            item.draftText.contains(needle, ignoreCase = true)
                    }
                } else {
                    cases.firstOrNull()
                }
                _showVoiceCommandModal.value = false
                if (found != null) {
                    loadArchiveIntoWorkspace(found)
                    _toastMessage.value = "መ/ቁ ${found.fileNumber.ifBlank { "---" }} ወደ መሥሪያ ቦታ ተከፍቷል።"
                } else {
                    _archiveSearchQuery.value = needle
                    _activeTab.value = NavTab.ARCHIVES
                    _toastMessage.value = "መ/ቁ «$needle» አልተገኘም፤ በማህደር ፍለጋ ተሞልቷል።"
                }
            }

            VoiceCommandAction.OPEN_NEXT_ARCHIVE_CASE -> {
                navigateArchivedCaseByStep(step = +1)
            }

            VoiceCommandAction.OPEN_PREVIOUS_ARCHIVE_CASE -> {
                navigateArchivedCaseByStep(step = -1)
            }

            VoiceCommandAction.NEW_CASE -> {
                startNewCase()
                _activeTab.value = NavTab.WORKSPACE
                _showVoiceCommandModal.value = false
                _toastMessage.value = feedback ?: "አዲስ መዝገብ ተከፍቷል።"
            }

            VoiceCommandAction.OPEN_TAB_WORKSPACE -> {
                _activeTab.value = NavTab.WORKSPACE
                _showVoiceCommandModal.value = false
                _toastMessage.value = feedback ?: "ወደ መሥሪያ ቦታ ተሸጋግሯል።"
            }

            VoiceCommandAction.OPEN_TAB_COMPANION -> {
                _activeTab.value = NavTab.COMPANION_CHAT
                _showVoiceCommandModal.value = false
                _toastMessage.value = feedback ?: "ወደ ወዳጄ Gemini ውይይት ተሸጋግሯል።"
            }

            VoiceCommandAction.OPEN_TAB_ARCHIVES -> {
                _activeTab.value = NavTab.ARCHIVES
                _showVoiceCommandModal.value = false
                _toastMessage.value = feedback ?: "ወደ ማህደር ገጽ ተሸጋግሯል።"
            }

            VoiceCommandAction.RUN_TRIAGE -> {
                _activeTab.value = NavTab.WORKSPACE
                _showVoiceCommandModal.value = false
                runCaseTriageEvaluation()
            }

            VoiceCommandAction.RUN_STEP1_SUMMARY,
            VoiceCommandAction.RUN_STEP2_DRAFT -> {
                _activeTab.value = NavTab.WORKSPACE
                _showVoiceCommandModal.value = false
                generateJudgmentDirectly()
            }

            VoiceCommandAction.SAVE_TO_ARCHIVE -> {
                saveCurrentDraftToArchive()
                _showVoiceCommandModal.value = false
            }

            VoiceCommandAction.EXPORT_PDF -> {
                val state = _workspace.value
                val textToExport = state.draftText.ifBlank { state.step1Extraction }
                _showVoiceCommandModal.value = false
                exportPdf(state.fileNumber, state.caseType, textToExport)
            }

            VoiceCommandAction.OPEN_DOC_READER -> {
                _showVoiceCommandModal.value = false
                _pendingVoiceOpenReader.value = true
            }

            VoiceCommandAction.OPEN_DRIVE_SYNC -> {
                _showVoiceCommandModal.value = false
                _pendingVoiceOpenDriveSync.value = true
            }

            VoiceCommandAction.ASK_COMPANION,
            VoiceCommandAction.UNKNOWN -> {
                val spoken = cmd.query.ifBlank { cmd.transcript }.trim()
                if (spoken.isNotBlank()) {
                    _activeTab.value = NavTab.COMPANION_CHAT
                    _showVoiceCommandModal.value = false
                    sendCompanionMessage(spoken, fromVoice = true)
                    _toastMessage.value = feedback ?: "ጥያቄው ወደ ወዳጄ Gemini ተልኳል።"
                } else {
                    _voiceCommandError.value = "ትዕዛዙን መረዳት አልተቻለም፤ እባክዎ ግልጽ አድርገው ይድገሙ።"
                }
            }
        }
    }

    private fun navigateArchivedCaseByStep(step: Int) {
        val cases = archivedCases.value
        _showVoiceCommandModal.value = false
        if (cases.isEmpty()) {
            _toastMessage.value = "በማህደር ውስጥ የተቀመጠ መዝገብ የለም።"
            return
        }
        val activeNum = _workspace.value.fileNumber.trim()
        val currentIdx = if (activeNum.isNotBlank()) {
            cases.indexOfFirst { it.fileNumber.trim().equals(activeNum, ignoreCase = true) }
        } else {
            -1
        }
        val targetIdx = when {
            currentIdx < 0 && step >= 0 -> 0
            currentIdx < 0 -> cases.lastIndex
            else -> ((currentIdx + step) % cases.size + cases.size) % cases.size
        }
        val targetCase = cases[targetIdx]
        loadArchiveIntoWorkspace(targetCase)
        _toastMessage.value = "መ/ቁ ${targetCase.fileNumber.ifBlank { "---" }} (${targetIdx + 1}/${cases.size}) ተከፍቷል።"
    }

    fun clearCompanionChat() {
        activeCompanionJob?.cancel()
        stopVoicePlayback()
        _isCompanionThinking.value = false
        _companionStreamingText.value = ""
        _companionError.value = null
        _companionMessages.value = emptyList()
        viewModelScope.launch {
            settingsRepository.saveCompanionChatJson("")
            _toastMessage.value = "አዲስ የሕግ ውይይት ተከፍቷል።"
        }
    }

    fun applyInsightToJudgeDirection(insightText: String) {
        val snippet = insightText.trim().take(2200)
        if (snippet.isBlank()) return
        updateWorkspace(immediate = true) { current ->
            val combined = if (current.judgeDirection.isBlank()) {
                snippet
            } else {
                "${current.judgeDirection.trim()}\n\n$snippet"
            }
            current.copy(judgeDirection = combined)
        }
        _toastMessage.value = "የውይይቱ ሀሳብ ወደ ዳኛው መመሪያ ተጨምሯል።"
    }

    fun applyCompanionInsightToDraft(insightText: String) {
        val snippet = insightText.trim().take(2500)
        if (snippet.isBlank()) return
        stopVoicePlayback()
        _activeTab.value = NavTab.WORKSPACE
        val current = _workspace.value
        if (current.draftText.isNotBlank()) {
            sendRefinementMessage(
                "ከወዳጄ Gemini ጋር በተደረገው የሕግ ውይይት የተገኘውን የሚከተለውን ሀሳብ፣ የሕግ ትንታኔና አንቀጽ በረቂቁ ላይ አዋህድና አሻሽል፡\n\n$snippet"
            )
            _toastMessage.value = "የውይይቱ ሀሳብ ወደ መዝገብና ረቂቅ ተልኮ ረቂቁ እየተሻሻለ ነው።"
        } else {
            updateWorkspace(immediate = true) { state ->
                val combined = if (state.judgeDirection.isBlank()) {
                    snippet
                } else {
                    "${state.judgeDirection.trim()}\n\n$snippet"
                }
                state.copy(judgeDirection = combined)
            }
            generateJudgmentDirectly()
        }
    }

    fun sendRefinementMessage(userText: String) {
        val trimmed = userText.trim()
        if (trimmed.isBlank()) return
        val state = _workspace.value
        if (state.draftText.isBlank()) {
            _toastMessage.value = "ማሻሻያ ከመጠየቅዎ በፊት መጀመሪያ ረቂቅ ያዘጋጁ።"
            return
        }

        viewModelScope.launch {
            val currentSettings = settings.value
            val modelOption = AiModelOption.fromModelId(currentSettings.preferredModelId)
            val userMsg = RefinementMessage(role = "user", content = trimmed)
            val updatedChat = state.chatMessages + userMsg
            updateWorkspace { it.copy(chatMessages = updatedChat) }
            _generationStatus.value = GenerationStatus.Refining("ረቂቁ በውይይቱ መሰረት እየተሻሻለ ነው...")

            try {
                val styleRefs = repository.getStyleReferencesFor(state.caseType)
                val revised = aiEngine.refineDraftWithChat(
                    caseType = state.caseType,
                    currentDraft = state.draftText,
                    step1Extraction = state.step1Extraction,
                    history = state.chatMessages,
                    userInstruction = trimmed,
                    styleReferences = styleRefs,
                    customApiKey = currentSettings.customApiKey,
                    useCustomKey = currentSettings.useCustomApiKey,
                    modelOption = modelOption,
                    onStreamProgress = { partial ->
                        _workspace.update { it.copy(draftText = partial) }
                    }
                )
                if (revised.isNotBlank()) {
                    if (state.draftText.isNotBlank() && state.draftText != revised) {
                        withContext(Dispatchers.IO) {
                            extrasRepository.saveDraftSnapshot(
                                caseId = state.caseId,
                                draftText = state.draftText,
                                label = "ከውይይት ማሻሻያ በፊት"
                            )
                        }
                    }
                    val replyMsg = RefinementMessage(
                        role = "model",
                        content = "የጠየቁት ማሻሻያ በረቂቁ ላይ ተካቷል።"
                    )
                    updateWorkspace(immediate = true) {
                        it.copy(
                            draftText = revised,
                            chatMessages = updatedChat + replyMsg,
                            isSavedToArchive = false
                        )
                    }
                }
                _generationStatus.value = GenerationStatus.Idle
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Refinement failed", e)
                _generationStatus.value = GenerationStatus.Error(aiEngine.toAmharicErrorMessage(e))
            }
        }
    }

    fun saveAndTestApiKey(apiKey: String, useCustomKey: Boolean) {
        viewModelScope.launch {
            _isTestingConnection.value = true
            _apiTestStatus.value = "ግንኙነት እየተሞከረ ነው..."
            val cleaned = apiKey.trim()
            val effectiveCustom = useCustomKey && cleaned.isNotEmpty()
            settingsRepository.saveApiKeyConfig(cleaned, effectiveCustom)

            val modelOption = AiModelOption.fromModelId(settings.value.preferredModelId)
            val result = aiEngine.testConnection(cleaned, effectiveCustom, modelOption)
            _apiTestStatus.value = result.fold(
                onSuccess = { "ሁኔታ: $it" },
                onFailure = { "ሁኔታ: ስህተት — ${it.message}" }
            )
            _isTestingConnection.value = false
        }
    }

    fun clearCustomApiKey() {
        viewModelScope.launch {
            settingsRepository.saveApiKeyConfig("", false)
            _apiTestStatus.value = "ሁኔታ: ወደ ነባሪ Firebase AI Logic ተመልሷል።"
            _toastMessage.value = "ወደ ነባሪ Firebase AI Logic ተመልሷል።"
        }
    }

    fun switchToFirebaseAiAndRetryCompanion() {
        viewModelScope.launch {
            settingsRepository.saveApiKeyConfig("", false)
            _apiTestStatus.value = "ሁኔታ: ወደ ነባሪ Firebase AI Logic ተመልሷል።"
            retryLastCompanionMessage(forceUseFirebase = true)
        }
    }

    fun selectPreferredModel(option: AiModelOption) {
        viewModelScope.launch {
            settingsRepository.setPreferredModel(option.modelId)
            _toastMessage.value = "ሞዴል ተመርጧል፡ ${option.displayLabel}"
        }
    }

    fun toggleThemeMode() {
        viewModelScope.launch {
            val current = settings.value.themeMode
            val next = when (current) {
                ThemeMode.SYSTEM, ThemeMode.DARK -> ThemeMode.LIGHT
                ThemeMode.LIGHT -> ThemeMode.DARK
            }
            settingsRepository.setThemeMode(next)
        }
    }

    // Google Account & Google Drive Sync Actions
    fun signInWithGoogle(activity: Activity) {
        viewModelScope.launch {
            _isSigningInGoogle.value = true
            val result = driveSyncService.signInInteractive(activity)
            result.fold(
                onSuccess = { user ->
                    settingsRepository.setGoogleAccount(user.email, user.displayName)
                    _driveSyncStatus.value = "በ ${user.email} ገብተዋል"
                    _toastMessage.value = "በGoogle መለያ (${user.email}) ገብተዋል።"
                    _isSigningInGoogle.value = false
                    syncWithGoogleDrive(activity)
                },
                onFailure = { err ->
                    _driveSyncStatus.value = err.message
                    _toastMessage.value = err.message ?: "በGoogle መግባት አልተቻለም።"
                    _isSigningInGoogle.value = false
                }
            )
        }
    }

    fun signOutGoogle() {
        viewModelScope.launch {
            driveSyncService.signOut()
            settingsRepository.setGoogleAccount("", "")
            _driveSyncStatus.value = "ከGoogle መለያ ወጥተዋል።"
            _toastMessage.value = "ከGoogle መለያ ወጥተዋል።"
        }
    }

    fun syncWithGoogleDrive(activity: Activity) {
        viewModelScope.launch {
            _isSyncingDrive.value = true
            _driveSyncStatus.value = "Google Drive ፈቃድ እየተረጋገጠ ነው..."
            try {
                when (val outcome = driveSyncService.authorizeDriveAccess(activity, settings.value.googleEmail)) {
                    is DriveAuthOutcome.Authorized -> {
                        performDriveSyncWithToken(outcome.accessToken)
                    }
                    is DriveAuthOutcome.NeedsUserConsent -> {
                        _pendingDriveConsentIntent.value = outcome.pendingIntent
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Drive authorization failed", e)
                val msg = driveSyncService.toAmharicDriveErrorMessage(e)
                _driveSyncStatus.value = "የDrive ፈቃድ ስህተት፡ $msg"
                _toastMessage.value = msg
                _isSyncingDrive.value = false
            }
        }
    }

    fun clearPendingDriveConsent() {
        _pendingDriveConsentIntent.value = null
    }

    fun onDriveConsentResult(activity: Activity?, resultOk: Boolean, data: Intent?) {
        _pendingDriveConsentIntent.value = null
        if (!resultOk || data == null) {
            _isSyncingDrive.value = false
            _driveSyncStatus.value = "የGoogle Drive ፈቃድ ተሰርዟል።"
            return
        }
        viewModelScope.launch {
            try {
                val token = driveSyncService.extractTokenFromConsentResult(activity, data)
                if (token.isNullOrBlank()) {
                    _driveSyncStatus.value = "የGoogle Drive Token ማግኘት አልተቻለም።"
                    _isSyncingDrive.value = false
                } else {
                    performDriveSyncWithToken(token)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed extracting Drive consent token", e)
                val msg = driveSyncService.toAmharicDriveErrorMessage(e)
                _driveSyncStatus.value = msg
                _toastMessage.value = msg
                _isSyncingDrive.value = false
            }
        }
    }

    private suspend fun performDriveSyncWithToken(accessToken: String) {
        try {
            _driveSyncStatus.value = "መዝገቦች ከGoogle Drive ጋር እየተመሳሰሉ ነው..."
            val localCases = repository.getAllCasesOnce()
            val report = driveSyncService.syncCasesWithDrive(accessToken, localCases)
            repository.upsertCases(report.mergedCases)
            settingsRepository.setLastDriveSyncTime(System.currentTimeMillis())

            val summary = "ተመሳስሏል • ${report.uploadedCount} መዝገቦች በDrive ተቀምጠዋል" +
                if (report.downloadedCount > 0) " (${report.downloadedCount} አዲስ ከDrive ወርደዋል)" else ""
            _driveSyncStatus.value = summary
            _toastMessage.value = summary
            JudicialNotificationHelper.notifyDriveSyncComplete(appContext, report.uploadedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Drive sync failed", e)
            val errMsg = driveSyncService.toAmharicDriveErrorMessage(e)
            _driveSyncStatus.value = "የDrive ማመሳሰል አልተሳካም፡ $errMsg"
            _toastMessage.value = "የDrive ማመሳሰል አልተሳካም፡ $errMsg"
        } finally {
            _isSyncingDrive.value = false
        }
    }

    fun setAutoDriveSync(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoDriveSync(enabled)
        }
    }

    // Archive Actions
    fun importArchiveFiles(uris: List<Uri>, tagCaseType: CaseType) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isImportingArchive.value = true
            var successCount = 0
            var failCount = 0
            val currentSettings = settings.value
            val modelOption = AiModelOption.fromModelId(currentSettings.preferredModelId)

            uris.forEachIndexed { index, uri ->
                _archiveUploadStatus.value = "ፋይል ${index + 1} / ${uris.size} እየተነበበ ነው..."
                when (val extracted = DocumentImporter.extractFromUri(appContext, uri)) {
                    is ImportedDocumentResult.TextReady -> {
                        saveImportedArchiveItem(
                            fileName = extracted.fileName,
                            format = extracted.format,
                            text = extracted.text,
                            caseType = tagCaseType
                        )
                        successCount++
                    }

                    is ImportedDocumentResult.PdfPagesForVision -> {
                        _archiveUploadStatus.value =
                            "PDF (${extracted.fileName}) በGemini ራዕይ እየተነበበ ነው..."
                        try {
                            val transcribed = aiEngine.transcribePdfPages(
                                pages = extracted.pages,
                                customApiKey = currentSettings.customApiKey,
                                useCustomKey = currentSettings.useCustomApiKey,
                                modelOption = modelOption
                            )
                            if (transcribed.isNotBlank()) {
                                saveImportedArchiveItem(
                                    fileName = extracted.fileName,
                                    format = "PDF",
                                    text = transcribed,
                                    caseType = tagCaseType
                                )
                                successCount++
                            } else {
                                failCount++
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.e(TAG, "PDF transcription failed", e)
                            failCount++
                        } finally {
                            extracted.pages.forEach { it.recycle() }
                        }
                    }

                    is ImportedDocumentResult.Error -> {
                        failCount++
                        _toastMessage.value = extracted.message
                    }
                }
            }

            _archiveUploadStatus.value = buildString {
                append("$successCount ፋይል(ሎች) በማህደር ተቀምጠዋል")
                if (failCount > 0) append(" ($failCount አልተሳኩም)")
            }
            _isImportingArchive.value = false
        }
    }

    fun addPastedArchiveCase(
        fileNumber: String,
        judgesText: String,
        ethiopianDate: String,
        caseType: CaseType,
        contentText: String,
        markAsStyleRef: Boolean
    ) {
        if (contentText.isBlank()) return
        viewModelScope.launch {
            val extractedNum = fileNumber.ifBlank { extractFileNumberHeuristic(contentText) }
            val entity = CaseEntity(
                id = UUID.randomUUID().toString(),
                fileNumber = extractedNum.ifBlank { "ያልተገለጸ" },
                ethiopianDate = ethiopianDate.ifBlank { EthiopianCalendarHelper.todayNumeric() },
                caseType = caseType.name,
                judgesText = judgesText.ifBlank { caseType.defaultJudges },
                draftText = contentText.trim(),
                grade = if (markAsStyleRef) DraftGrade.EXCELLENT.name else DraftGrade.GOOD.name,
                isArchived = true,
                isStyleReference = markAsStyleRef,
                sourceFormat = "PASTE"
            )
            val saved = entity.copy(updatedAt = System.currentTimeMillis())
            repository.saveCase(saved)
            rebuildFtsAsync()
            onCloudUpsert?.invoke(saved)
            _toastMessage.value = "ጽሁፉ በማህደር ውስጥ ተቀምጧል።"
        }
    }

    fun toggleArchiveStyleReference(entity: CaseEntity) {
        viewModelScope.launch {
            val nextRef = !entity.isStyleReference
            val updated = entity.copy(
                isStyleReference = nextRef,
                grade = if (nextRef && entity.grade == DraftGrade.NONE.name) {
                    DraftGrade.EXCELLENT.name
                } else {
                    entity.grade
                },
                updatedAt = System.currentTimeMillis()
            )
            repository.saveCase(updated)
            onCloudUpsert?.invoke(updated)
        }
    }

    fun deleteArchiveItem(id: String) {
        viewModelScope.launch {
            repository.deleteCase(id)
            rebuildFtsAsync()
            onCloudDelete?.invoke(id)
            _toastMessage.value = "ከማህደር ተሰርዟል።"
        }
    }

    fun runSemanticArchiveSearch(query: String) {
        val trimmed = query.trim()
        val allArchived = archivedCases.value
        if (trimmed.isBlank()) {
            clearSemanticSearch()
            return
        }
        if (allArchived.isEmpty()) {
            _toastMessage.value = "በማህደር ውስጥ የተቀመጠ መዝገብ የለም።"
            return
        }
        viewModelScope.launch {
            _isSmartSearchingArchives.value = true
            val currentSettings = settings.value
            try {
                val matches = aiEngine.semanticSearchArchives(
                    query = trimmed,
                    candidates = allArchived,
                    customApiKey = currentSettings.customApiKey,
                    useCustomKey = currentSettings.useCustomApiKey,
                    modelOption = AiModelOption.fromModelId(currentSettings.preferredModelId)
                )
                _semanticMatches.value = matches.associateBy { it.caseId }
                _semanticSearchActive.value = true
                _toastMessage.value = if (matches.isEmpty()) {
                    "ከፍለጋው ጋር በቀጥታ የሚዛመድ መዝገብ አልተገኘም።"
                } else {
                    "${matches.size} ተዛማጅ መዝገቦች በትርጉም ተገኝተዋል።"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Semantic archive search failed", e)
                _toastMessage.value = aiEngine.toAmharicErrorMessage(e)
            } finally {
                _isSmartSearchingArchives.value = false
            }
        }
    }

    fun matchArchivesWithActiveCase() {
        val state = _workspace.value
        val combinedConcept = buildString {
            append(state.caseType.amharicLabel)
            if (state.judgeDirection.isNotBlank()) append(" • ${state.judgeDirection.take(250)}")
            if (state.step1Extraction.isNotBlank()) append(" • ${state.step1Extraction.take(400)}")
            if (state.plaintiffNotes.isNotBlank()) append(" • ${state.plaintiffNotes.take(200)}")
            if (state.defendantNotes.isNotBlank()) append(" • ${state.defendantNotes.take(200)}")
            if (state.witnessNotes.isNotBlank()) append(" • ${state.witnessNotes.take(200)}")
        }.trim()
        if (combinedConcept.length <= state.caseType.amharicLabel.length) {
            _toastMessage.value = "ለማዛመድ መጀመሪያ በመሥሪያ ቦታ መዝገብ ወይም ጭብጥ ይኑርዎት።"
            return
        }
        runSemanticArchiveSearch(combinedConcept)
    }

    fun clearSemanticSearch() {
        _semanticSearchActive.value = false
        _semanticMatches.value = emptyMap()
    }

    fun loadArchiveIntoWorkspace(entity: CaseEntity) {
        val fresh = WorkspaceUiState(
            caseId = UUID.randomUUID().toString(),
            fileNumber = entity.fileNumber,
            ethiopianDate = entity.ethiopianDate.ifBlank { EthiopianCalendarHelper.todayNumeric() },
            caseType = CaseType.fromName(entity.caseType),
            judgesText = entity.judgesText.ifBlank { "ኑህ መሀመድ" },
            plaintiffNotes = entity.plaintiffLabel,
            defendantNotes = entity.defendantLabel,
            witnessNotes = entity.witnessNotes,
            judgeDirection = entity.judgeDirection,
            step1Extraction = entity.step1ExtractionText,
            draftText = entity.draftText,
            grade = DraftGrade.fromName(entity.grade),
            chatMessages = JudicialRepository.decodeChatHistory(entity.chatHistoryJson),
            isSavedToArchive = true
        )
        _workspace.value = fresh
        _activeTab.value = NavTab.WORKSPACE
        persistWorkspace(fresh, immediate = true)
        _toastMessage.value = "መዝገቡ ወደ መሥሪያ ቦታ ተከፍቷል።"
    }

    fun exportPdf(fileNumber: String, caseType: CaseType, text: String) {
        if (text.isBlank()) {
            _toastMessage.value = "ወደ PDF ለመቀየር መጀመሪያ ጽሁፍ መኖር አለበት።"
            return
        }
        viewModelScope.launch {
            val result = JudicialPdfExporter.exportToPdfAndShare(
                context = appContext,
                fileNumber = fileNumber,
                caseTypeLabel = caseType.amharicLabel,
                content = text
            )
            result.fold(
                onSuccess = { uri ->
                    JudicialPdfExporter.launchShareOrViewPdf(
                        context = appContext,
                        uri = uri,
                        title = "${caseType.amharicLabel} - ${fileNumber.ifBlank { "ረቂቅ" }}"
                    )
                },
                onFailure = { err ->
                    _toastMessage.value = "PDF ማዘጋጀት አልተቻለም፡ ${err.message}"
                }
            )
        }
    }

    fun exportWord(
        fileNumber: String,
        ethiopianDate: String,
        judgesText: String,
        caseType: CaseType,
        text: String,
        plaintiffNotes: String = "",
        defendantNotes: String = ""
    ) {
        if (text.isBlank()) {
            _toastMessage.value = "ወደ Word (.docx) ለመቀየር መጀመሪያ ጽሁፍ መኖር አለበት።"
            return
        }
        viewModelScope.launch {
            val decisionData = JudicialDocxExporter.parseCourtDecisionText(
                rawText = text,
                fallbackFileNumber = fileNumber,
                fallbackDate = ethiopianDate,
                fallbackJudgesText = judgesText,
                caseType = caseType,
                fallbackPlaintiffNotes = plaintiffNotes,
                fallbackDefendantNotes = defendantNotes
            )
            val result = JudicialDocxExporter.exportDecisionToWord(
                context = appContext,
                data = decisionData
            )
            result.fold(
                onSuccess = { uri ->
                    JudicialDocxExporter.launchShareOrOpenWord(
                        context = appContext,
                        uri = uri,
                        title = "${decisionData.headerType.amharicLabel} - ${decisionData.caseNumber}"
                    )
                    _toastMessage.value = "የWord ሰነድ (Power Geez Unicode1 • 12pt) ተዘጋጅቷል።"
                },
                onFailure = { err ->
                    _toastMessage.value = "Word (.docx) ማዘጋጀት አልተቻለም፡ ${err.message}"
                }
            )
        }
    }

    // App & Archive Biometric/Passcode Lock Controls
    fun lockNow() {
        _isLocked.value = true
        if (settings.value.archiveLockEnabled) {
            _isArchiveUnlocked.value = false
        }
    }

    fun lockArchiveNow() {
        _isArchiveUnlocked.value = false
        _toastMessage.value = "ማህደር (Archives) በባዮሜትሪክ ተቆልፏል።"
    }

    fun unlockWithPasscode(passcode: String): Boolean {
        val storedHash = settings.value.passcodeHash
        val ok = settingsRepository.verifyPasscode(passcode, storedHash)
        if (ok) {
            _isLocked.value = false
        }
        return ok
    }

    fun unlockArchiveWithPasscode(passcode: String): Boolean {
        val storedHash = settings.value.passcodeHash
        val ok = settingsRepository.verifyPasscode(passcode, storedHash)
        if (ok) {
            _isArchiveUnlocked.value = true
        }
        return ok
    }

    fun unlockWithBiometric() {
        _isLocked.value = false
    }

    fun unlockArchiveWithBiometric() {
        _isArchiveUnlocked.value = true
    }

    fun saveSecuritySettings(
        appLockEnabled: Boolean,
        archiveLockEnabled: Boolean,
        newPasscode: String?
    ) {
        viewModelScope.launch {
            settingsRepository.setSecurityLock(
                appLockEnabled = appLockEnabled,
                archiveLockEnabled = archiveLockEnabled,
                passcode = newPasscode
            )
            if (!archiveLockEnabled) {
                _isArchiveUnlocked.value = true
            }
            _toastMessage.value = when {
                appLockEnabled && archiveLockEnabled -> "የመተግበሪያ እና የማህደር ባዮሜትሪክ መቆለፊያ ተቀምጧል።"
                archiveLockEnabled -> "የማህደር (Archive) ባዮሜትሪክ መቆለፊያ ተከፍቷል።"
                appLockEnabled -> "የመተግበሪያ መቆለፊያ ተከፍቷል።"
                else -> "መቆለፊያዎች ተነስተዋል።"
            }
        }
    }

    fun disableLockAndUnlock() {
        viewModelScope.launch {
            settingsRepository.setSecurityLock(
                appLockEnabled = false,
                archiveLockEnabled = false,
                passcode = null
            )
            _isLocked.value = false
            _isArchiveUnlocked.value = true
            _toastMessage.value = "መቆለፊያው ተነስቷል።"
        }
    }

    fun disableArchiveLockFallback() {
        viewModelScope.launch {
            settingsRepository.setSecurityLock(
                appLockEnabled = settings.value.lockEnabled,
                archiveLockEnabled = false,
                passcode = null
            )
            _isArchiveUnlocked.value = true
            _toastMessage.value = "የማህደር መቆለፊያ ተነስቷል።"
        }
    }

    private suspend fun saveImportedArchiveItem(
        fileName: String,
        format: String,
        text: String,
        caseType: CaseType
    ) {
        val fileNum = extractFileNumberHeuristic(text).ifBlank {
            fileName.substringBeforeLast(".")
        }
        val entity = CaseEntity(
            id = UUID.randomUUID().toString(),
            fileNumber = fileNum,
            ethiopianDate = EthiopianCalendarHelper.todayNumeric(),
            caseType = caseType.name,
            judgesText = caseType.defaultJudges,
            draftText = text,
            grade = DraftGrade.EXCELLENT.name,
            isArchived = true,
            isStyleReference = true,
            sourceFormat = format
        )
        val saved = entity.copy(updatedAt = System.currentTimeMillis())
        repository.saveCase(saved)
        rebuildFtsAsync()
        onCloudUpsert?.invoke(saved)
    }

    private fun extractFileNumberHeuristic(text: String): String {
        val regex = Regex("""(?:የመ/ቁ|መ/ቁ|መዝገብ\s*ቁጥር)[:፡\s]*([0-9A-Za-z/\-እና\s]{2,24})""")
        val match = regex.find(text.take(600))
        return match?.groupValues?.getOrNull(1)?.trim()?.take(24).orEmpty()
    }

    private fun updateWorkspace(
        immediate: Boolean = false,
        transform: (WorkspaceUiState) -> WorkspaceUiState
    ) {
        val updated = transform(_workspace.value)
        _workspace.value = updated
        persistWorkspace(updated, immediate = immediate)
    }

    private fun persistWorkspace(state: WorkspaceUiState, immediate: Boolean = false) {
        persistWorkspaceJob?.cancel()
        persistWorkspaceJob = viewModelScope.launch {
            if (!immediate) {
                delay(750L)
            }
            val saved = withContext(Dispatchers.Default) {
                toEntity(state).copy(updatedAt = System.currentTimeMillis())
            }
            repository.saveCase(saved)
            settingsRepository.setActiveCaseId(state.caseId)
            scheduleCloudWorkspaceSync(saved, immediate = immediate)
        }
    }

    private fun scheduleCloudWorkspaceSync(saved: CaseEntity, immediate: Boolean) {
        cloudSyncJob?.cancel()
        cloudSyncJob = viewModelScope.launch {
            if (!immediate) {
                delay(2800L)
            }
            onCloudUpsert?.invoke(saved)
        }
    }

    private fun toWorkspaceUiState(entity: CaseEntity): WorkspaceUiState = WorkspaceUiState(
        caseId = entity.id,
        fileNumber = entity.fileNumber,
        ethiopianDate = entity.ethiopianDate.ifBlank { EthiopianCalendarHelper.todayNumeric() },
        caseType = CaseType.fromName(entity.caseType),
        judgesText = entity.judgesText.ifBlank { "ኑህ መሀመድ" },
        plaintiffNotes = entity.plaintiffLabel,
        defendantNotes = entity.defendantLabel,
        witnessNotes = entity.witnessNotes,
        plaintiffImagePaths = JudicialRepository.decodeStringList(entity.plaintiffImagePathsJson),
        defendantImagePaths = JudicialRepository.decodeStringList(entity.defendantImagePathsJson),
        witnessImagePaths = JudicialRepository.decodeStringList(entity.witnessImagePathsJson),
        judgeDirection = entity.judgeDirection,
        step1Extraction = entity.step1ExtractionText,
        draftText = entity.draftText,
        grade = DraftGrade.fromName(entity.grade),
        chatMessages = JudicialRepository.decodeChatHistory(entity.chatHistoryJson),
        isSavedToArchive = entity.isArchived
    )

    private fun toEntity(state: WorkspaceUiState): CaseEntity = CaseEntity(
        id = state.caseId,
        fileNumber = state.fileNumber,
        ethiopianDate = state.ethiopianDate,
        caseType = state.caseType.name,
        judgesText = state.judgesText,
        plaintiffLabel = state.plaintiffNotes,
        defendantLabel = state.defendantNotes,
        witnessNotes = state.witnessNotes,
        plaintiffImagePathsJson = JudicialRepository.encodeStringList(state.plaintiffImagePaths),
        defendantImagePathsJson = JudicialRepository.encodeStringList(state.defendantImagePaths),
        witnessImagePathsJson = JudicialRepository.encodeStringList(state.witnessImagePaths),
        judgeDirection = state.judgeDirection,
        step1ExtractionText = state.step1Extraction,
        draftText = state.draftText,
        grade = state.grade.name,
        chatHistoryJson = JudicialRepository.encodeChatHistory(state.chatMessages),
        isArchived = false,
        isStyleReference = false,
        sourceFormat = "WORKSPACE"
    )

    override fun onCleared() {
        super.onCleared()
        voiceSessionToken++
        activeLiveJob?.cancel()
        activeGenerationJob?.cancel()
        activeCompanionJob?.cancel()
        activeAudioJob?.cancel()
        activeSpeechJob?.cancel()
        clearVoicePrefetchCache()
        recordingTimerJob?.cancel()
        persistWorkspaceJob?.cancel()
        cloudSyncJob?.cancel()
        liveController.releaseSynchronously()
        voiceRecorder.stopSilently()
        audioPlayback.stop()
    }
}
