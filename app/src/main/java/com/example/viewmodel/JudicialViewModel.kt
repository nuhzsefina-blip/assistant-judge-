package com.example.viewmodel

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.JudicialAiEngine
import com.example.data.AiModelOption
import com.example.data.CaseEntity
import com.example.data.CaseType
import com.example.data.DraftGrade
import com.example.data.JudicialDatabase
import com.example.data.JudicialRepository
import com.example.data.JudicialSettings
import com.example.data.RefinementMessage
import com.example.data.SettingsRepository
import com.example.data.ThemeMode
import com.example.sync.DriveAuthOutcome
import com.example.sync.GoogleDriveSyncService
import com.example.util.ConnectivityObserver
import com.example.util.DocumentImporter
import com.example.util.EthiopianCalendarHelper
import com.example.util.ImageProcessor
import com.example.util.ImportedDocumentResult
import com.example.util.JudicialNotificationHelper
import com.example.util.JudicialPdfExporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "JudicialViewModel"

enum class NavTab {
    WORKSPACE,
    ARCHIVES
}

sealed interface GenerationStatus {
    data object Idle : GenerationStatus
    data class RunningStep1(val progressLabel: String, val liveText: String = "") : GenerationStatus
    data class RunningStep2(val progressLabel: String, val liveText: String = "") : GenerationStatus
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
    val plaintiffImagePaths: List<String> = emptyList(),
    val defendantImagePaths: List<String> = emptyList(),
    val judgeDirection: String = "",
    val step1Extraction: String = "",
    val draftText: String = "",
    val grade: DraftGrade = DraftGrade.NONE,
    val chatMessages: List<RefinementMessage> = emptyList(),
    val isSavedToArchive: Boolean = false
)

class JudicialViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val db = JudicialDatabase.getInstance(appContext)
    private val repository = JudicialRepository(db.caseDao())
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

    private var activeGenerationJob: Job? = null
    private var onCloudUpsert: ((CaseEntity) -> Unit)? = null
    private var onCloudDelete: ((String) -> Unit)? = null

    init {
        JudicialNotificationHelper.ensureChannel(appContext)
        viewModelScope.launch {
            val loadedSettings = settingsRepository.settingsFlow.first()
            if (loadedSettings.lockEnabled) {
                _isLocked.value = true
            }
            _isArchiveUnlocked.value = !loadedSettings.archiveLockEnabled

            if (loadedSettings.activeCaseId.isNotBlank()) {
                val existing = repository.getCaseById(loadedSettings.activeCaseId)
                if (existing != null && !existing.isArchived) {
                    loadWorkspaceFromEntity(existing)
                }
            }
        }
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
        persistWorkspace(fresh)
    }

    fun updateFileNumber(value: String) {
        updateWorkspace { it.copy(fileNumber = value) }
    }

    fun updateEthiopianDate(value: String) {
        updateWorkspace { it.copy(ethiopianDate = value) }
    }

    fun selectCaseType(type: CaseType) {
        updateWorkspace { current ->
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
        updateWorkspace { current ->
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

    fun updateDraftGrade(grade: DraftGrade) {
        updateWorkspace { it.copy(grade = grade) }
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
            onCloudUpsert?.invoke(savedArchive)
            updateWorkspace { it.copy(isSavedToArchive = true) }
            _toastMessage.value = "መዝገቡ በማህደር (Archives) እና በFirestore ተቀምጧል።"
        }
    }

    fun generateTwoStepJudgment() {
        val state = _workspace.value
        if (state.plaintiffImagePaths.isEmpty() &&
            state.defendantImagePaths.isEmpty() &&
            state.plaintiffNotes.isBlank() &&
            state.defendantNotes.isBlank()
        ) {
            _generationStatus.value = GenerationStatus.Error(
                "እባክዎ ቢያንስ የከሳሽ ወይም የተከሳሽ የክስ ፎቶዎችን (ወይም ማስታወሻ) ያስገቡ።"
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
                _generationStatus.value = GenerationStatus.RunningStep1(
                    progressLabel = "ደረጃ 1/2፡ ፎቶዎችን ማንበብ፣ ፍሬ ነገር ማውጣት እና ጭብጥ መቅረጽ..."
                )

                val pBitmaps = ImageProcessor.loadBitmaps(state.plaintiffImagePaths)
                val dBitmaps = ImageProcessor.loadBitmaps(state.defendantImagePaths)

                val step1Result = try {
                    aiEngine.runStep1Extraction(
                        caseType = state.caseType,
                        fileNumber = state.fileNumber,
                        ethiopianDate = state.ethiopianDate,
                        judgesText = state.judgesText,
                        plaintiffLabel = state.plaintiffNotes,
                        defendantLabel = state.defendantNotes,
                        judgeDirection = state.judgeDirection,
                        plaintiffBitmaps = pBitmaps,
                        defendantBitmaps = dBitmaps,
                        customApiKey = customKey,
                        useCustomKey = useCustomKey,
                        modelOption = modelOption,
                        onStreamProgress = { partial ->
                            _generationStatus.value = GenerationStatus.RunningStep1(
                                progressLabel = "ደረጃ 1/2፡ ፍሬ ነገርና ጭብጦች እየተቀረጹ ነው...",
                                liveText = partial
                            )
                        }
                    )
                } finally {
                    pBitmaps.forEach { it.recycle() }
                    dBitmaps.forEach { it.recycle() }
                }

                if (step1Result.isBlank()) {
                    _generationStatus.value = GenerationStatus.Error("ደረጃ 1 ባዶ ምላሽ ሰጥቷል። እባክዎ እንደገና ይሞክሩ።")
                    return@launch
                }

                updateWorkspace { it.copy(step1Extraction = step1Result) }

                _generationStatus.value = GenerationStatus.RunningStep2(
                    progressLabel = "ደረጃ 2/2፡ ከማህደር ስልት በመማር ጥልቅ የሕግ ትንተናና ውሳኔ በማዘጋጀት ላይ..."
                )

                val styleRefs = repository.getStyleReferencesFor(state.caseType)

                val step2Result = aiEngine.runStep2JudgmentDrafting(
                    caseType = state.caseType,
                    fileNumber = state.fileNumber,
                    ethiopianDate = state.ethiopianDate,
                    judgesText = state.judgesText,
                    plaintiffLabel = state.plaintiffNotes,
                    defendantLabel = state.defendantNotes,
                    judgeDirection = state.judgeDirection,
                    step1Extraction = step1Result,
                    styleReferences = styleRefs,
                    customApiKey = customKey,
                    useCustomKey = useCustomKey,
                    modelOption = modelOption,
                    onStreamProgress = { partial ->
                        _generationStatus.value = GenerationStatus.RunningStep2(
                            progressLabel = "ደረጃ 2/2፡ የፍርድ/ብይን ረቂቅ እየተጻፈ ነው...",
                            liveText = partial
                        )
                        _workspace.update { it.copy(draftText = partial) }
                    }
                )

                if (step2Result.isBlank()) {
                    _generationStatus.value = GenerationStatus.Error("የፍርድ ረቂቅ ማመንጨት አልተሳካም።")
                    return@launch
                }

                updateWorkspace {
                    it.copy(
                        step1Extraction = step1Result,
                        draftText = step2Result,
                        isSavedToArchive = false
                    )
                }
                _generationStatus.value = GenerationStatus.Idle
                _toastMessage.value = "የውሳኔ/ብይን ረቂቅ በጥልቀት ተዘጋጅቷል።"
                JudicialNotificationHelper.notifyJudgmentReady(
                    context = appContext,
                    fileNumber = state.fileNumber,
                    caseTypeLabel = state.caseType.amharicLabel
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Two-step generation failed", e)
                _generationStatus.value = GenerationStatus.Error(aiEngine.toAmharicErrorMessage(e))
            }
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
                val revised = aiEngine.refineDraftWithChat(
                    caseType = state.caseType,
                    currentDraft = state.draftText,
                    step1Extraction = state.step1Extraction,
                    history = state.chatMessages,
                    userInstruction = trimmed,
                    customApiKey = currentSettings.customApiKey,
                    useCustomKey = currentSettings.useCustomApiKey,
                    modelOption = modelOption,
                    onStreamProgress = { partial ->
                        _workspace.update { it.copy(draftText = partial) }
                    }
                )
                if (revised.isNotBlank()) {
                    val replyMsg = RefinementMessage(
                        role = "model",
                        content = "የጠየቁት ማሻሻያ በረቂቁ ላይ ተካቷል።"
                    )
                    updateWorkspace {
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
                when (val outcome = driveSyncService.authorizeDriveAccess(activity)) {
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
                _driveSyncStatus.value = "የDrive ፈቃድ ስህተት፡ ${e.localizedMessage}"
                _isSyncingDrive.value = false
            }
        }
    }

    fun clearPendingDriveConsent() {
        _pendingDriveConsentIntent.value = null
    }

    fun onDriveConsentResult(resultOk: Boolean, data: Intent?) {
        _pendingDriveConsentIntent.value = null
        if (!resultOk || data == null) {
            _isSyncingDrive.value = false
            _driveSyncStatus.value = "የGoogle Drive ፈቃድ ተሰርዟል።"
            return
        }
        viewModelScope.launch {
            try {
                val token = driveSyncService.extractTokenFromConsentResult(data)
                if (token.isNullOrBlank()) {
                    _driveSyncStatus.value = "የGoogle Drive Token ማግኘት አልተቻለም።"
                    _isSyncingDrive.value = false
                } else {
                    performDriveSyncWithToken(token)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed extracting Drive consent token", e)
                _driveSyncStatus.value = "የDrive ስህተት፡ ${e.localizedMessage}"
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
            _driveSyncStatus.value = "የDrive ማመሳሰል አልተሳካም፡ ${e.localizedMessage}"
            _toastMessage.value = "የDrive ማመሳሰል አልተሳካም።"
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
            onCloudDelete?.invoke(id)
            _toastMessage.value = "ከማህደር ተሰርዟል።"
        }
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
            judgeDirection = entity.judgeDirection,
            step1Extraction = entity.step1ExtractionText,
            draftText = entity.draftText,
            grade = DraftGrade.fromName(entity.grade),
            chatMessages = JudicialRepository.decodeChatHistory(entity.chatHistoryJson),
            isSavedToArchive = true
        )
        _workspace.value = fresh
        _activeTab.value = NavTab.WORKSPACE
        persistWorkspace(fresh)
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
        onCloudUpsert?.invoke(saved)
    }

    private fun extractFileNumberHeuristic(text: String): String {
        val regex = Regex("""(?:የመ/ቁ|መ/ቁ|መዝገብ\s*ቁጥር)[:፡\s]*([0-9A-Za-z/\-እና\s]{2,24})""")
        val match = regex.find(text.take(600))
        return match?.groupValues?.getOrNull(1)?.trim()?.take(24).orEmpty()
    }

    private fun updateWorkspace(transform: (WorkspaceUiState) -> WorkspaceUiState) {
        val updated = transform(_workspace.value)
        _workspace.value = updated
        persistWorkspace(updated)
    }

    private fun persistWorkspace(state: WorkspaceUiState) {
        viewModelScope.launch {
            val saved = toEntity(state).copy(updatedAt = System.currentTimeMillis())
            repository.saveCase(saved)
            onCloudUpsert?.invoke(saved)
            settingsRepository.setActiveCaseId(state.caseId)
        }
    }

    private fun loadWorkspaceFromEntity(entity: CaseEntity) {
        _workspace.value = WorkspaceUiState(
            caseId = entity.id,
            fileNumber = entity.fileNumber,
            ethiopianDate = entity.ethiopianDate.ifBlank { EthiopianCalendarHelper.todayNumeric() },
            caseType = CaseType.fromName(entity.caseType),
            judgesText = entity.judgesText.ifBlank { "ኑህ መሀመድ" },
            plaintiffNotes = entity.plaintiffLabel,
            defendantNotes = entity.defendantLabel,
            plaintiffImagePaths = JudicialRepository.decodeStringList(entity.plaintiffImagePathsJson),
            defendantImagePaths = JudicialRepository.decodeStringList(entity.defendantImagePathsJson),
            judgeDirection = entity.judgeDirection,
            step1Extraction = entity.step1ExtractionText,
            draftText = entity.draftText,
            grade = DraftGrade.fromName(entity.grade),
            chatMessages = JudicialRepository.decodeChatHistory(entity.chatHistoryJson),
            isSavedToArchive = entity.isArchived
        )
    }

    private fun toEntity(state: WorkspaceUiState): CaseEntity = CaseEntity(
        id = state.caseId,
        fileNumber = state.fileNumber,
        ethiopianDate = state.ethiopianDate,
        caseType = state.caseType.name,
        judgesText = state.judgesText,
        plaintiffLabel = state.plaintiffNotes,
        defendantLabel = state.defendantNotes,
        plaintiffImagePathsJson = JudicialRepository.encodeStringList(state.plaintiffImagePaths),
        defendantImagePathsJson = JudicialRepository.encodeStringList(state.defendantImagePaths),
        judgeDirection = state.judgeDirection,
        step1ExtractionText = state.step1Extraction,
        draftText = state.draftText,
        grade = state.grade.name,
        chatHistoryJson = JudicialRepository.encodeChatHistory(state.chatMessages),
        isArchived = false,
        isStyleReference = false,
        sourceFormat = "WORKSPACE"
    )
}
