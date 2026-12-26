package com.example

import android.Manifest
import android.app.Activity
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.configureAppCheck
import com.example.data.CaseType
import com.example.data.FirestoreJudicialRepository
import com.example.data.JudicialDatabase
import com.example.data.JudicialExtrasRepository
import com.example.data.JudicialRepository
import com.example.data.SettingsRepository
import com.example.data.ThemeMode
import com.example.ui.components.DualNavigationMenuRow
import com.example.ui.components.ExpandableApiKeyCard
import com.example.ui.components.JudicialHeroHeader
import com.example.ui.screens.ArchivesScreen
import com.example.ui.screens.CitationAuditDialog
import com.example.ui.screens.CompanionChatScreen
import com.example.ui.screens.CourtRemindersDialog
import com.example.ui.screens.DocViewerPayload
import com.example.ui.screens.DocumentReaderModal
import com.example.ui.screens.DraftVersionHistoryDialog
import com.example.ui.screens.GoogleDriveSyncDialog
import com.example.ui.screens.JudicialAuthScreen
import com.example.ui.screens.JudicialLockOverlay
import com.example.ui.screens.LegalCassationSearchModal
import com.example.ui.screens.LegalSearchScope
import com.example.ui.screens.SecuritySetupDialog
import com.example.ui.screens.VoiceCommandModal
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.screens.signOutFirebaseAndCredentials
import com.example.ui.theme.ChamberMidnight
import com.example.ui.theme.EmeraldTeal
import com.example.ui.theme.JudicialAssistantTheme
import com.example.ui.theme.JudicialGold
import com.example.util.AudioPermissionHelper
import com.example.util.ConnectivityObserver
import com.example.util.JudicialNotificationHelper
import com.example.viewmodel.CloudUiState
import com.example.viewmodel.FirestoreSyncViewModel
import com.example.viewmodel.JudicialViewModel
import com.example.viewmodel.NavTab
import com.example.viewmodel.VoiceRecordingTarget
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            JudicialAssistantTheme(darkTheme = true) {
                AppNavigation()
            }
        }
    }
}

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        JudicialAuthScreen(
            onAuthSuccess = {
                // AuthStateListener updates currentUser reactively
            }
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedJudicialRoot(
                currentUserId = uid,
                userEmail = user.email.orEmpty(),
                userDisplayName = user.displayName.orEmpty()
            )
        }
    }
}

@Composable
private fun AuthenticatedJudicialRoot(
    currentUserId: String,
    userEmail: String,
    userDisplayName: String
) {
    val viewModel: JudicialViewModel = viewModel(key = "workspace_$currentUserId")
    val firestoreViewModel: FirestoreSyncViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val localDb = JudicialDatabase.getInstance(app)
                FirestoreSyncViewModel(
                    cloudRepo = FirestoreJudicialRepository(db),
                    localRepo = JudicialRepository(localDb.caseDao()),
                    settingsRepo = SettingsRepository(app),
                    currentUserId = currentUserId,
                    extrasRepo = JudicialExtrasRepository(localDb.extrasDao()),
                    onlineFlow = ConnectivityObserver.observeOnlineStatus(app)
                )
            }
        }
    )

    LaunchedEffect(currentUserId, userEmail, userDisplayName) {
        if (userEmail.isNotBlank()) {
            viewModel.syncSignedInAccount(userEmail, userDisplayName)
        }
    }

    DisposableEffect(firestoreViewModel) {
        viewModel.attachCloudSyncHooks(
            onUpsert = firestoreViewModel::pushCaseToFirestore,
            onDelete = firestoreViewModel::deleteCaseFromFirestore
        )
        onDispose {
            viewModel.attachCloudSyncHooks(null, null)
        }
    }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val useDarkTheme = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> true
    }

    JudicialAssistantTheme(darkTheme = useDarkTheme) {
        JudicialAssistantApp(
            viewModel = viewModel,
            firestoreViewModel = firestoreViewModel
        )
    }
}

@Composable
fun JudicialAssistantApp(
    viewModel: JudicialViewModel,
    firestoreViewModel: FirestoreSyncViewModel
) {
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val workspace by viewModel.workspace.collectAsStateWithLifecycle()
    val generationStatus by viewModel.generationStatus.collectAsStateWithLifecycle()
    val archivedCases by viewModel.archivedCases.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val isTesting by viewModel.isTestingConnection.collectAsStateWithLifecycle()
    val testStatus by viewModel.apiTestStatus.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImportingArchive.collectAsStateWithLifecycle()
    val importStatus by viewModel.archiveUploadStatus.collectAsStateWithLifecycle()
    val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
    val isArchiveUnlocked by viewModel.isArchiveUnlocked.collectAsStateWithLifecycle()
    val isSigningInGoogle by viewModel.isSigningInGoogle.collectAsStateWithLifecycle()
    val isSyncingDrive by viewModel.isSyncingDrive.collectAsStateWithLifecycle()
    val driveSyncStatus by viewModel.driveSyncStatus.collectAsStateWithLifecycle()
    val pendingDriveConsent by viewModel.pendingDriveConsentIntent.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val companionMessages by viewModel.companionMessages.collectAsStateWithLifecycle()
    val isCompanionThinking by viewModel.isCompanionThinking.collectAsStateWithLifecycle()
    val companionStreamingText by viewModel.companionStreamingText.collectAsStateWithLifecycle()
    val companionError by viewModel.companionError.collectAsStateWithLifecycle()

    val isRecordingAudio by viewModel.isRecordingAudio.collectAsStateWithLifecycle()
    val recordingDurationSec by viewModel.recordingDurationSec.collectAsStateWithLifecycle()
    val recordingTarget by viewModel.recordingTarget.collectAsStateWithLifecycle()
    val isTranscribingAudio by viewModel.isTranscribingAudio.collectAsStateWithLifecycle()
    val transcribedDraftPreview by viewModel.transcribedDraftPreview.collectAsStateWithLifecycle()
    val isSynthesizingSpeech by viewModel.isSynthesizingSpeech.collectAsStateWithLifecycle()
    val isPlayingSpeech by viewModel.isPlayingSpeech.collectAsStateWithLifecycle()
    val speakingMsgTimestamp by viewModel.speakingMsgTimestamp.collectAsStateWithLifecycle()
    val voiceStatus by viewModel.voiceStatus.collectAsStateWithLifecycle()
    val voiceQueueState by viewModel.voiceQueueState.collectAsStateWithLifecycle()
    val voiceEngineError by viewModel.voiceEngineError.collectAsStateWithLifecycle()

    val isTriagingCase by viewModel.isTriagingCase.collectAsStateWithLifecycle()
    val companionAttachedDocs by viewModel.companionAttachedDocs.collectAsStateWithLifecycle()
    val isSmartSearchingArchives by viewModel.isSmartSearchingArchives.collectAsStateWithLifecycle()
    val semanticMatches by viewModel.semanticMatches.collectAsStateWithLifecycle()
    val semanticSearchActive by viewModel.semanticSearchActive.collectAsStateWithLifecycle()
    val showLegalSearchModal by viewModel.showLegalSearchModal.collectAsStateWithLifecycle()
    val legalSearchQuery by viewModel.legalSearchQuery.collectAsStateWithLifecycle()
    val legalSearchScopeName by viewModel.legalSearchScopeName.collectAsStateWithLifecycle()
    val legalSearchSiteFilter by viewModel.legalSearchSiteFilter.collectAsStateWithLifecycle()
    val archiveSearchQuery by viewModel.archiveSearchQuery.collectAsStateWithLifecycle()
    val courtReminders by viewModel.courtReminders.collectAsStateWithLifecycle()
    val ftsSearchMatchedIds by viewModel.ftsSearchMatchedIds.collectAsStateWithLifecycle()
    val currentDraftVersions by viewModel.currentDraftVersions.collectAsStateWithLifecycle()
    val evidenceCacheHit by viewModel.evidenceCacheHit.collectAsStateWithLifecycle()
    val showCitationAuditDialog by viewModel.showCitationAuditDialog.collectAsStateWithLifecycle()
    val citationAuditReport by viewModel.citationAuditReport.collectAsStateWithLifecycle()
    val showVersionHistoryDialog by viewModel.showVersionHistoryDialog.collectAsStateWithLifecycle()
    val showRemindersDialog by viewModel.showRemindersDialog.collectAsStateWithLifecycle()
    val showVoiceCommandModal by viewModel.showVoiceCommandModal.collectAsStateWithLifecycle()
    val isProcessingVoiceCommand by viewModel.isProcessingVoiceCommand.collectAsStateWithLifecycle()
    val lastVoiceCommandResult by viewModel.lastVoiceCommandResult.collectAsStateWithLifecycle()
    val voiceCommandError by viewModel.voiceCommandError.collectAsStateWithLifecycle()
    val pendingWebSearchUrl by viewModel.pendingWebSearchUrl.collectAsStateWithLifecycle()
    val pendingVoiceOpenReader by viewModel.pendingVoiceOpenReader.collectAsStateWithLifecycle()
    val pendingVoiceOpenDriveSync by viewModel.pendingVoiceOpenDriveSync.collectAsStateWithLifecycle()
    val liveSessionState by viewModel.liveSessionState.collectAsStateWithLifecycle()
    val liveInputTranscript by viewModel.liveInputTranscript.collectAsStateWithLifecycle()
    val liveOutputTranscript by viewModel.liveOutputTranscript.collectAsStateWithLifecycle()

    val cloudCasesState by firestoreViewModel.cloudCasesState.collectAsStateWithLifecycle()
    val isSyncingFirestore by firestoreViewModel.isSyncing.collectAsStateWithLifecycle()
    val firestoreStatus by firestoreViewModel.lastSyncStatus.collectAsStateWithLifecycle()
    val offlinePendingCount by firestoreViewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val pendingRemindersCount = remember(courtReminders) { courtReminders.count { !it.isCompleted } }

    val firestoreSyncedCount = (cloudCasesState as? CloudUiState.Success)?.data?.size
    val firestoreError = (cloudCasesState as? CloudUiState.Error)?.message

    val clipboardManager = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current

    var isApiKeyPanelExpanded by rememberSaveable { mutableStateOf(false) }
    var showSecuritySetupDialog by remember { mutableStateOf(false) }
    var showDriveSyncDialog by remember { mutableStateOf(false) }
    var activeDocViewerPayload by remember { mutableStateOf<DocViewerPayload?>(null) }
    var pendingAudioPermissionTarget by remember { mutableStateOf<VoiceRecordingTarget?>(null) }
    var hasAutoPromptedNotifications by rememberSaveable { mutableStateOf(false) }
    var notificationsEnabled by remember {
        mutableStateOf(JudicialNotificationHelper.hasNotificationPermission(context))
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val tgt = pendingAudioPermissionTarget
        pendingAudioPermissionTarget = null
        if (granted && tgt != null) {
            viewModel.startVoiceRecording(tgt)
        } else {
            viewModel.showToast("የማይክሮፎን ፈቃድ አልተሰጠም፤ ከስልኩ ቅንብር መፍቀድ ይችላሉ።")
        }
    }

    fun launchVoiceWithPermission(target: VoiceRecordingTarget) {
        if (AudioPermissionHelper.hasRecordAudioPermission(context)) {
            viewModel.startVoiceRecording(target)
        } else {
            pendingAudioPermissionTarget = target
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsEnabled = granted || JudicialNotificationHelper.hasNotificationPermission(context)
        if (notificationsEnabled) {
            JudicialNotificationHelper.notifyPermissionEnabled(context)
            viewModel.showToast("ማሳወቂያዎች (Notifications) ተፈቅደዋል።")
        } else {
            viewModel.showToast("የማሳወቂያ ፈቃድ አልተሰጠም፤ ከስልኩ ቅንብር መፍቀድ ይችላሉ።")
        }
    }

    LaunchedEffect(Unit) {
        if (!hasAutoPromptedNotifications &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !JudicialNotificationHelper.hasNotificationPermission(context)
        ) {
            // Wait until the initial window frame & SurfaceSyncGroup finish cleanly before showing the system dialog
            withFrameNanos { }
            delay(1800L)
            if (!JudicialNotificationHelper.hasNotificationPermission(context)) {
                hasAutoPromptedNotifications = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(pendingWebSearchUrl) {
        val url = pendingWebSearchUrl
        if (!url.isNullOrBlank()) {
            viewModel.clearPendingWebSearchUrl()
            runCatching { uriHandler.openUri(url) }
                .onFailure { viewModel.showToast("ድረ-ገጹን መክፈት አልተቻለም።") }
        }
    }

    LaunchedEffect(pendingVoiceOpenReader) {
        if (pendingVoiceOpenReader) {
            viewModel.clearPendingVoiceOpenReader()
            val body = workspace.draftText.ifBlank { workspace.step1Extraction }.trim()
            if (body.isNotBlank()) {
                activeDocViewerPayload = DocViewerPayload(
                    title = "መ/ቁ ${workspace.fileNumber.ifBlank { "---" }} • ${workspace.caseType.amharicLabel}",
                    subtitle = "${workspace.ethiopianDate} • ዳኞች: ${workspace.judgesText}",
                    bodyText = body
                )
            } else {
                viewModel.showToast("በማንበቢያ ለመክፈት መጀመሪያ ረቂቅ ወይም ማጠቃለያ ይኑርዎት።")
            }
        }
    }

    LaunchedEffect(pendingVoiceOpenDriveSync) {
        if (pendingVoiceOpenDriveSync) {
            viewModel.clearPendingVoiceOpenDriveSync()
            showDriveSyncDialog = true
        }
    }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onDriveConsentResult(
            activity = context as? Activity,
            resultOk = result.resultCode == Activity.RESULT_OK,
            data = result.data
        )
    }

    LaunchedEffect(pendingDriveConsent) {
        val pending = pendingDriveConsent
        if (pending != null) {
            viewModel.clearPendingDriveConsent()
            driveConsentLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
        }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    if (activeTab == NavTab.ARCHIVES || activeTab == NavTab.COMPANION_CHAT) {
        BackHandler {
            viewModel.selectTab(NavTab.WORKSPACE)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                if (!isLocked) {
                    FloatingActionButton(
                        onClick = { viewModel.openVoiceCommandModal() },
                        containerColor = EmeraldTeal,
                        contentColor = ChamberMidnight,
                        modifier = Modifier.testTag("global_voice_command_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "የድምፅ ትዕዛዝ (Voice Command)"
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 1180.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "hero_header") {
                        JudicialHeroHeader(
                            archiveCount = archivedCases.size,
                            firestoreSyncedCount = firestoreSyncedCount,
                            firestoreError = firestoreError,
                            settings = settings,
                            isOnline = isOnline,
                            notificationsEnabled = notificationsEnabled,
                            isSyncingDrive = isSyncingDrive,
                            isApiKeyPanelExpanded = isApiKeyPanelExpanded,
                            onToggleApiKeyPanel = { isApiKeyPanelExpanded = !isApiKeyPanelExpanded },
                            onOpenDriveSyncDialog = { showDriveSyncDialog = true },
                            onRequestNotifications = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !JudicialNotificationHelper.hasNotificationPermission(context)
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    notificationsEnabled = JudicialNotificationHelper.hasNotificationPermission(context)
                                    JudicialNotificationHelper.notifyPermissionEnabled(context)
                                    viewModel.showToast("ማሳወቂያዎች ንቁ ናቸው።")
                                }
                            },
                            onOpenSecuritySetup = { showSecuritySetupDialog = true },
                            onLockNow = { viewModel.lockNow() },
                            onToggleTheme = { viewModel.toggleThemeMode() },
                            onSelectModel = { viewModel.selectPreferredModel(it) },
                            onOpenLegalSearchModal = { viewModel.openLegalSearchModal() },
                            onOpenVoiceCommandModal = { viewModel.openVoiceCommandModal() },
                            pendingRemindersCount = pendingRemindersCount,
                            onOpenRemindersDialog = viewModel::openRemindersDialog,
                            offlinePendingCount = offlinePendingCount,
                            onFlushOfflineSync = { firestoreViewModel.flushPendingSyncQueue(silentIfEmpty = false) }
                        )
                    }

                    item(key = "api_key_panel") {
                        ExpandableApiKeyCard(
                            visible = isApiKeyPanelExpanded,
                            settings = settings,
                            isTesting = isTesting,
                            testStatus = testStatus,
                            onSaveAndTest = { key, useCustom ->
                                viewModel.saveAndTestApiKey(key, useCustom)
                            },
                            onResetToFirebase = { viewModel.clearCustomApiKey() },
                            onDismiss = { isApiKeyPanelExpanded = false }
                        )
                    }

                    item(key = "top_nav_row") {
                        DualNavigationMenuRow(
                            activeTab = activeTab,
                            archiveCount = archivedCases.size,
                            archiveLockEnabled = settings.archiveLockEnabled,
                            companionMessageCount = companionMessages.size,
                            onSelectTab = { tab ->
                                viewModel.selectTab(tab)
                            }
                        )
                    }

                    item(key = "active_tab_${activeTab.name}") {
                        when (activeTab) {
                            NavTab.WORKSPACE -> {
                                WorkspaceScreen(
                                    state = workspace,
                                    generationStatus = generationStatus,
                                    archiveCount = archivedCases.size,
                                    onNewCase = viewModel::startNewCase,
                                    onFileNumberChange = viewModel::updateFileNumber,
                                    onDateChange = viewModel::updateEthiopianDate,
                                    onCaseTypeSelect = viewModel::selectCaseType,
                                    onJudgesChange = viewModel::updateJudgesText,
                                    onToggleQuickJudge = viewModel::toggleQuickJudge,
                                    onPlaintiffNotesChange = viewModel::updatePlaintiffNotes,
                                    onDefendantNotesChange = viewModel::updateDefendantNotes,
                                    onWitnessNotesChange = viewModel::updateWitnessNotes,
                                    onJudgeDirectionChange = viewModel::updateJudgeDirection,
                                    onAddPlaintiffImages = viewModel::addPlaintiffImages,
                                    onRemovePlaintiffImage = viewModel::removePlaintiffImage,
                                    onAddDefendantImages = viewModel::addDefendantImages,
                                    onRemoveDefendantImage = viewModel::removeDefendantImage,
                                    onAddWitnessImages = viewModel::addWitnessImages,
                                    onRemoveWitnessImage = viewModel::removeWitnessImage,
                                    onAddPlaintiffDocs = viewModel::addPlaintiffDocuments,
                                    onRemovePlaintiffDoc = viewModel::removePlaintiffDocument,
                                    onAddDefendantDocs = viewModel::addDefendantDocuments,
                                    onRemoveDefendantDoc = viewModel::removeDefendantDocument,
                                    onAddWitnessDocs = viewModel::addWitnessDocuments,
                                    onRemoveWitnessDoc = viewModel::removeWitnessDocument,
                                    isTriagingCase = isTriagingCase,
                                    onRunTriageClick = viewModel::runCaseTriageEvaluation,
                                    onApplyTriageCaseType = viewModel::applyTriageRecommendedCaseType,
                                    onGenerateJudgmentClick = viewModel::generateJudgmentDirectly,
                                    onDiscussWithCompanionClick = viewModel::openCompanionWithActiveCase,
                                    isRecordingAudio = isRecordingAudio,
                                    recordingDurationSec = recordingDurationSec,
                                    isTranscribingAudio = isTranscribingAudio,
                                    onStartVoiceRecording = viewModel::startVoiceRecording,
                                    onStopVoiceRecording = viewModel::stopVoiceRecordingAndProcess,
                                    onPickAudioToTranscribe = viewModel::transcribeSelectedAudioUri,
                                    onGradeSelect = viewModel::updateDraftGrade,
                                    onSaveToArchive = viewModel::saveCurrentDraftToArchive,
                                    onExportPdf = {
                                        viewModel.exportPdf(
                                            fileNumber = workspace.fileNumber,
                                            caseType = workspace.caseType,
                                            text = workspace.draftText
                                        )
                                    },
                                    onExportWord = {
                                        viewModel.exportWord(
                                            fileNumber = workspace.fileNumber,
                                            ethiopianDate = workspace.ethiopianDate,
                                            judgesText = workspace.judgesText,
                                            caseType = workspace.caseType,
                                            text = workspace.draftText,
                                            plaintiffNotes = workspace.plaintiffNotes,
                                            defendantNotes = workspace.defendantNotes
                                        )
                                    },
                                    onSendRefinement = viewModel::sendRefinementMessage,
                                    onOpenDocViewer = { payload -> activeDocViewerPayload = payload },
                                    voiceStatus = voiceStatus,
                                    voiceQueueState = voiceQueueState,
                                    voiceEngineError = voiceEngineError,
                                    onStartVoiceReader = { text, sourceId, title, startIdx ->
                                        viewModel.startVoiceReader(text, sourceId, title, startIdx)
                                    },
                                    onPauseVoiceReader = viewModel::pauseVoiceReader,
                                    onResumeVoiceReader = viewModel::resumeVoiceReader,
                                    onPreviousVoiceChunk = viewModel::previousVoiceChunk,
                                    onNextVoiceChunk = viewModel::nextVoiceChunk,
                                    onStopVoiceReader = viewModel::stopVoicePlayback,
                                    draftVersionsCount = currentDraftVersions.size,
                                    onDraftTextInlineChange = viewModel::updateDraftTextInline,
                                    onSaveDraftSnapshot = { viewModel.saveCurrentDraftSnapshot() },
                                    onOpenVersionHistory = viewModel::openVersionHistoryDialog,
                                    onRunCitationAudit = viewModel::runCitationAudit,
                                    onScannedImageSaved = viewModel::addScannedImagePath,
                                    onNotify = viewModel::showToast
                                )
                            }

                            NavTab.COMPANION_CHAT -> {
                                CompanionChatScreen(
                                    messages = companionMessages,
                                    streamingReply = companionStreamingText,
                                    isThinking = isCompanionThinking,
                                    errorMessage = companionError,
                                    attachActiveCase = settings.attachCaseToCompanion,
                                    googleSearchEnabled = settings.googleSearchEnabled,
                                    attachedDocs = companionAttachedDocs,
                                    voiceAutoReplyEnabled = settings.voiceAutoReplyEnabled,
                                    isRecordingAudio = isRecordingAudio,
                                    recordingDurationSec = recordingDurationSec,
                                    recordingTarget = recordingTarget,
                                    isTranscribingAudio = isTranscribingAudio,
                                    transcribedDraftPreview = transcribedDraftPreview,
                                    isSynthesizingSpeech = isSynthesizingSpeech,
                                    isPlayingSpeech = isPlayingSpeech,
                                    speakingMsgTimestamp = speakingMsgTimestamp,
                                    voiceStatus = voiceStatus,
                                    voiceQueueState = voiceQueueState,
                                    liveSessionState = liveSessionState,
                                    liveInputTranscript = liveInputTranscript,
                                    liveOutputTranscript = liveOutputTranscript,
                                    activeCase = workspace,
                                    archiveCount = archivedCases.size,
                                    useCustomApiKey = settings.useCustomApiKey,
                                    evidenceCacheHit = evidenceCacheHit,
                                    onSendMessage = { text -> viewModel.sendCompanionMessage(text) },
                                    onRetryLastMessage = { viewModel.retryLastCompanionMessage() },
                                    onSwitchToFirebaseAi = viewModel::switchToFirebaseAiAndRetryCompanion,
                                    onToggleAttachCase = viewModel::toggleAttachCaseToCompanion,
                                    onToggleGoogleSearch = viewModel::toggleGoogleSearchGrounding,
                                    onAttachDocs = viewModel::attachCompanionDocuments,
                                    onRemoveAttachedDoc = viewModel::removeCompanionDocument,
                                    onToggleVoiceAutoReply = viewModel::toggleVoiceAutoReply,
                                    onStartRecording = viewModel::startVoiceRecording,
                                    onStopRecording = viewModel::stopVoiceRecordingAndProcess,
                                    onCancelRecording = viewModel::cancelVoiceRecording,
                                    onPickAudioFile = viewModel::transcribeSelectedAudioUri,
                                    onClearTranscriptPreview = viewModel::clearTranscribedDraftPreview,
                                    onSpeakMessage = viewModel::speakCompanionText,
                                    onPausePlayback = viewModel::pauseVoiceReader,
                                    onResumePlayback = viewModel::resumeVoiceReader,
                                    onPreviousVoiceChunk = viewModel::previousVoiceChunk,
                                    onNextVoiceChunk = viewModel::nextVoiceChunk,
                                    onStopPlayback = viewModel::stopVoicePlayback,
                                    onStartLiveSession = viewModel::startLiveJudicialSession,
                                    onStopLiveSession = viewModel::stopLiveJudicialSession,
                                    onClearChat = viewModel::clearCompanionChat,
                                    onApplyInsightToDirection = viewModel::applyInsightToJudgeDirection,
                                    onApplyToDraftOrGenerate = viewModel::applyCompanionInsightToDraft,
                                    onOpenWorkspace = {
                                        viewModel.selectTab(NavTab.WORKSPACE)
                                        scope.launch { listState.animateScrollToItem(0) }
                                    },
                                    onOpenLegalSearchModal = { viewModel.openLegalSearchModal() },
                                    onOpenDocViewer = { payload -> activeDocViewerPayload = payload },
                                    onNotify = viewModel::showToast
                                )
                            }

                            NavTab.ARCHIVES -> {
                                ArchivesScreen(
                                    archivedCases = archivedCases,
                                    searchQuery = archiveSearchQuery,
                                    isImporting = isImporting,
                                    importStatus = importStatus,
                                    isSmartSearching = isSmartSearchingArchives,
                                    semanticMatches = semanticMatches,
                                    semanticSearchActive = semanticSearchActive,
                                    ftsMatchedIds = ftsSearchMatchedIds,
                                    isRecordingAudio = isRecordingAudio,
                                    recordingDurationSec = recordingDurationSec,
                                    recordingTarget = recordingTarget,
                                    isTranscribingAudio = isTranscribingAudio,
                                    archiveLockEnabled = settings.archiveLockEnabled,
                                    isArchiveUnlocked = isArchiveUnlocked,
                                    hasPasscodeConfigured = settings.passcodeHash.isNotBlank(),
                                    onVerifyArchivePin = viewModel::unlockArchiveWithPasscode,
                                    onArchiveBiometricSuccess = viewModel::unlockArchiveWithBiometric,
                                    onDisableArchiveLockFallback = viewModel::disableArchiveLockFallback,
                                    onLockArchiveNow = viewModel::lockArchiveNow,
                                    onSearchQueryChange = viewModel::updateArchiveSearchQuery,
                                    onStartVoiceSearch = {
                                        launchVoiceWithPermission(VoiceRecordingTarget.ARCHIVE_SEARCH_DICTATION)
                                    },
                                    onStopVoiceSearch = viewModel::stopVoiceRecordingAndProcess,
                                    onImportFiles = viewModel::importArchiveFiles,
                                    onAddPastedCase = viewModel::addPastedArchiveCase,
                                    onRunSemanticSearch = viewModel::runSemanticArchiveSearch,
                                    onMatchWithActiveCase = viewModel::matchArchivesWithActiveCase,
                                    onClearSemanticSearch = viewModel::clearSemanticSearch,
                                    onToggleStyleReference = viewModel::toggleArchiveStyleReference,
                                    onDeleteArchiveItem = viewModel::deleteArchiveItem,
                                    onLoadIntoWorkspace = viewModel::loadArchiveIntoWorkspace,
                                    onExportPdf = { entity ->
                                        viewModel.exportPdf(
                                            fileNumber = entity.fileNumber,
                                            caseType = CaseType.fromName(entity.caseType),
                                            text = entity.draftText
                                        )
                                    },
                                    onExportWord = { entity ->
                                        viewModel.exportWord(
                                            fileNumber = entity.fileNumber,
                                            ethiopianDate = entity.ethiopianDate,
                                            judgesText = entity.judgesText,
                                            caseType = CaseType.fromName(entity.caseType),
                                            text = entity.draftText,
                                            plaintiffNotes = entity.plaintiffLabel,
                                            defendantNotes = entity.defendantLabel
                                        )
                                    },
                                    onOpenDocViewer = { payload -> activeDocViewerPayload = payload },
                                    onOpenLegalSearchModal = { viewModel.openLegalSearchModal() }
                                )
                            }
                        }
                    }

                    item(key = "bottom_nav_row") {
                        // Bottom Navigation & Scroll-to-Top Footer
                        DualNavigationMenuRow(
                            activeTab = activeTab,
                            archiveCount = archivedCases.size,
                            archiveLockEnabled = settings.archiveLockEnabled,
                            companionMessageCount = companionMessages.size,
                            onSelectTab = { tab ->
                                viewModel.selectTab(tab)
                                scope.launch { listState.animateScrollToItem(0) }
                            }
                        )
                    }

                    item(key = "footer") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት • የዳኛ ኑህ ረዳት",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable {
                                        scope.launch { listState.animateScrollToItem(0) }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowUp,
                                        contentDescription = "ወደ ላይ",
                                        tint = JudicialGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "ወደ ላይ (Top)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isLocked) {
            JudicialLockOverlay(
                onVerifyPasscode = viewModel::unlockWithPasscode,
                onBiometricSuccess = viewModel::unlockWithBiometric,
                onDisableLockFallback = viewModel::disableLockAndUnlock
            )
        }
    }

    if (showSecuritySetupDialog) {
        SecuritySetupDialog(
            isAppLockEnabled = settings.lockEnabled,
            isArchiveLockEnabled = settings.archiveLockEnabled,
            hasExistingPin = settings.passcodeHash.isNotBlank(),
            onSaveSecurity = viewModel::saveSecuritySettings,
            onDisableAllLocks = viewModel::disableLockAndUnlock,
            onDismiss = { showSecuritySetupDialog = false }
        )
    }

    if (showDriveSyncDialog) {
        GoogleDriveSyncDialog(
            settings = settings,
            isSigningIn = isSigningInGoogle,
            isSyncing = isSyncingDrive,
            isSyncingFirestore = isSyncingFirestore,
            firestoreSyncedCount = firestoreSyncedCount,
            firestoreError = firestoreError,
            firestoreStatus = firestoreStatus,
            syncStatus = driveSyncStatus,
            onSignInClick = viewModel::signInWithGoogle,
            onSyncNowClick = viewModel::syncWithGoogleDrive,
            onSyncFirestoreNow = firestoreViewModel::syncAllNow,
            onSignOutClick = {
                showDriveSyncDialog = false
                signOutFirebaseAndCredentials(credentialManager, scope) {
                    viewModel.onSignedOutLocally()
                }
            },
            onToggleAutoSync = viewModel::setAutoDriveSync,
            onDismiss = { showDriveSyncDialog = false }
        )
    }

    if (showLegalSearchModal) {
        val parsedScope = runCatching { LegalSearchScope.valueOf(legalSearchScopeName) }
            .getOrDefault(LegalSearchScope.ALL)
        LegalCassationSearchModal(
            archivedCases = archivedCases,
            query = legalSearchQuery,
            scope = parsedScope,
            siteFilter = legalSearchSiteFilter,
            isRecordingVoice = isRecordingAudio && recordingTarget == VoiceRecordingTarget.LEGAL_SEARCH_DICTATION,
            recordingDurationSec = recordingDurationSec,
            isTranscribingVoice = isTranscribingAudio,
            onQueryChange = viewModel::updateLegalSearchQuery,
            onScopeChange = { newScope -> viewModel.updateLegalSearchScopeName(newScope.name) },
            onSiteFilterChange = viewModel::updateLegalSearchSiteFilter,
            onStartVoiceSearch = {
                launchVoiceWithPermission(VoiceRecordingTarget.LEGAL_SEARCH_DICTATION)
            },
            onStopVoiceSearch = viewModel::stopVoiceRecordingAndProcess,
            onOpenDocViewer = { payload -> activeDocViewerPayload = payload },
            onCopyText = { txt ->
                clipboardManager.setText(AnnotatedString(txt))
                viewModel.showToast("የፍለጋ ውጤቶች ወደ ቅንጥብ ሰሌዳ ተቀድተዋል።")
            },
            onSearchGoogleWeb = { builtQuery ->
                val searchUrl = "https://www.google.com/search?q=" + android.net.Uri.encode(builtQuery)
                runCatching { uriHandler.openUri(searchUrl) }
                    .onFailure { viewModel.showToast("ድረ-ገጹን መክፈት አልተቻለም።") }
            },
            onSendToCompanionChat = { builtQuery, rawQuery ->
                viewModel.dismissLegalSearchModal()
                activeDocViewerPayload = null
                viewModel.sendLegalSearchToCompanion(builtQuery, rawQuery)
                scope.launch { listState.animateScrollToItem(0) }
            },
            onDismiss = viewModel::dismissLegalSearchModal
        )
    }

    if (showVoiceCommandModal) {
        VoiceCommandModal(
            isRecording = isRecordingAudio && recordingTarget == VoiceRecordingTarget.GLOBAL_VOICE_COMMAND,
            recordingDurationSec = recordingDurationSec,
            isProcessing = isProcessingVoiceCommand,
            lastResult = lastVoiceCommandResult,
            errorText = voiceCommandError,
            onStartRecording = {
                launchVoiceWithPermission(VoiceRecordingTarget.GLOBAL_VOICE_COMMAND)
            },
            onStopRecording = viewModel::stopVoiceRecordingAndProcess,
            onCancelRecording = viewModel::cancelVoiceRecording,
            onRunQuickCommandText = viewModel::executeVoiceCommandText,
            onDismiss = viewModel::dismissVoiceCommandModal
        )
    }

    activeDocViewerPayload?.let { docPayload ->
        DocumentReaderModal(
            payload = docPayload,
            onCopyText = { txt ->
                clipboardManager.setText(AnnotatedString(txt))
                viewModel.showToast("የሰነዱ ጽሁፍ ተቀድቷል።")
            },
            onSendToCompanion = { sentPayload ->
                activeDocViewerPayload = null
                viewModel.dismissLegalSearchModal()
                viewModel.sendDocumentExcerptToCompanion(sentPayload.title, sentPayload.bodyText)
                scope.launch { listState.animateScrollToItem(0) }
            },
            onExportPdf = { entity ->
                viewModel.exportPdf(
                    fileNumber = entity.fileNumber,
                    caseType = CaseType.fromName(entity.caseType),
                    text = entity.draftText
                )
            },
            onExportWord = { entity ->
                viewModel.exportWord(
                    fileNumber = entity.fileNumber,
                    ethiopianDate = entity.ethiopianDate,
                    judgesText = entity.judgesText,
                    caseType = CaseType.fromName(entity.caseType),
                    text = entity.draftText,
                    plaintiffNotes = entity.plaintiffLabel,
                    defendantNotes = entity.defendantLabel
                )
            },
            voiceStatus = voiceStatus,
            voiceQueueState = voiceQueueState,
            voiceEngineError = voiceEngineError,
            onStartVoiceReader = { text, sourceId, title, startIdx ->
                viewModel.startVoiceReader(text, sourceId, title, startIdx)
            },
            onPauseVoiceReader = viewModel::pauseVoiceReader,
            onResumeVoiceReader = viewModel::resumeVoiceReader,
            onPreviousVoiceChunk = viewModel::previousVoiceChunk,
            onNextVoiceChunk = viewModel::nextVoiceChunk,
            onStopVoiceReader = viewModel::stopVoicePlayback,
            onDismiss = { activeDocViewerPayload = null }
        )
    }

    if (showCitationAuditDialog) {
        citationAuditReport?.let { report ->
            CitationAuditDialog(
                report = report,
                onDismiss = viewModel::dismissCitationAuditDialog
            )
        }
    }

    if (showVersionHistoryDialog) {
        DraftVersionHistoryDialog(
            versions = currentDraftVersions,
            currentDraft = workspace.draftText,
            onRestore = viewModel::restoreDraftVersion,
            onDelete = viewModel::deleteDraftVersion,
            onSaveSnapshotNow = { viewModel.saveCurrentDraftSnapshot() },
            onDismiss = viewModel::dismissVersionHistoryDialog
        )
    }

    if (showRemindersDialog) {
        CourtRemindersDialog(
            reminders = courtReminders,
            activeFileNumber = workspace.fileNumber,
            activeCaseType = workspace.caseType,
            activeCaseId = workspace.caseId,
            onAddReminder = viewModel::addCourtReminder,
            onToggleCompleted = viewModel::toggleCourtReminderCompleted,
            onDelete = viewModel::deleteCourtReminder,
            onJumpToFileNumber = { fileNum ->
                viewModel.jumpToArchiveFileNumber(fileNum)
                scope.launch { listState.animateScrollToItem(0) }
            },
            onDismiss = viewModel::dismissRemindersDialog
        )
    }
}
