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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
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
import com.example.data.JudicialRepository
import com.example.data.SettingsRepository
import com.example.data.ThemeMode
import com.example.ui.components.DualNavigationMenuRow
import com.example.ui.components.ExpandableApiKeyCard
import com.example.ui.components.JudicialHeroHeader
import com.example.ui.screens.ArchivesScreen
import com.example.ui.screens.CompanionChatScreen
import com.example.ui.screens.GoogleDriveSyncDialog
import com.example.ui.screens.JudicialAuthScreen
import com.example.ui.screens.JudicialLockOverlay
import com.example.ui.screens.SecuritySetupDialog
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.screens.signOutFirebaseAndCredentials
import com.example.ui.theme.JudicialAssistantTheme
import com.example.ui.theme.JudicialGold
import com.example.util.JudicialNotificationHelper
import com.example.viewmodel.CloudUiState
import com.example.viewmodel.FirestoreSyncViewModel
import com.example.viewmodel.JudicialViewModel
import com.example.viewmodel.NavTab
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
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
                FirestoreSyncViewModel(
                    cloudRepo = FirestoreJudicialRepository(db),
                    localRepo = JudicialRepository(JudicialDatabase.getInstance(app).caseDao()),
                    settingsRepo = SettingsRepository(app),
                    currentUserId = currentUserId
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

    val isTriagingCase by viewModel.isTriagingCase.collectAsStateWithLifecycle()
    val companionAttachedDocs by viewModel.companionAttachedDocs.collectAsStateWithLifecycle()
    val isSmartSearchingArchives by viewModel.isSmartSearchingArchives.collectAsStateWithLifecycle()
    val semanticMatches by viewModel.semanticMatches.collectAsStateWithLifecycle()
    val semanticSearchActive by viewModel.semanticSearchActive.collectAsStateWithLifecycle()
    val liveSessionState by viewModel.liveSessionState.collectAsStateWithLifecycle()
    val liveInputTranscript by viewModel.liveInputTranscript.collectAsStateWithLifecycle()
    val liveOutputTranscript by viewModel.liveOutputTranscript.collectAsStateWithLifecycle()

    val cloudCasesState by firestoreViewModel.cloudCasesState.collectAsStateWithLifecycle()
    val isSyncingFirestore by firestoreViewModel.isSyncing.collectAsStateWithLifecycle()
    val firestoreStatus by firestoreViewModel.lastSyncStatus.collectAsStateWithLifecycle()

    val firestoreSyncedCount = (cloudCasesState as? CloudUiState.Success)?.data?.size
    val firestoreError = (cloudCasesState as? CloudUiState.Error)?.message

    var isApiKeyPanelExpanded by rememberSaveable { mutableStateOf(false) }
    var showSecuritySetupDialog by remember { mutableStateOf(false) }
    var showDriveSyncDialog by remember { mutableStateOf(false) }
    var notificationsEnabled by remember {
        mutableStateOf(JudicialNotificationHelper.hasNotificationPermission(context))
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !JudicialNotificationHelper.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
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

    val scrollState = rememberScrollState()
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
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 1180.dp)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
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
                        onSelectModel = { viewModel.selectPreferredModel(it) }
                    )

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

                    DualNavigationMenuRow(
                        activeTab = activeTab,
                        archiveCount = archivedCases.size,
                        archiveLockEnabled = settings.archiveLockEnabled,
                        companionMessageCount = companionMessages.size,
                        onSelectTab = { tab ->
                            viewModel.selectTab(tab)
                        }
                    )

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
                                onJudgeDirectionChange = viewModel::updateJudgeDirection,
                                onAddPlaintiffImages = viewModel::addPlaintiffImages,
                                onRemovePlaintiffImage = viewModel::removePlaintiffImage,
                                onAddDefendantImages = viewModel::addDefendantImages,
                                onRemoveDefendantImage = viewModel::removeDefendantImage,
                                onAddPlaintiffDocs = viewModel::addPlaintiffDocuments,
                                onRemovePlaintiffDoc = viewModel::removePlaintiffDocument,
                                onAddDefendantDocs = viewModel::addDefendantDocuments,
                                onRemoveDefendantDoc = viewModel::removeDefendantDocument,
                                isTriagingCase = isTriagingCase,
                                onRunTriageClick = viewModel::runCaseTriageEvaluation,
                                onApplyTriageCaseType = viewModel::applyTriageRecommendedCaseType,
                                onRunStep1Click = viewModel::runStep1ExtractionOnly,
                                onStep1ExtractionChange = viewModel::updateStep1Extraction,
                                onStartDraftingClick = viewModel::proceedToStep2Drafting,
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
                                onSendRefinement = viewModel::sendRefinementMessage,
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
                                liveSessionState = liveSessionState,
                                liveInputTranscript = liveInputTranscript,
                                liveOutputTranscript = liveOutputTranscript,
                                activeCase = workspace,
                                archiveCount = archivedCases.size,
                                useCustomApiKey = settings.useCustomApiKey,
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
                                onStopPlayback = viewModel::stopVoicePlayback,
                                onStartLiveSession = viewModel::startLiveJudicialSession,
                                onStopLiveSession = viewModel::stopLiveJudicialSession,
                                onClearChat = viewModel::clearCompanionChat,
                                onApplyInsightToDirection = viewModel::applyInsightToJudgeDirection,
                                onNotify = viewModel::showToast
                            )
                        }

                        NavTab.ARCHIVES -> {
                            ArchivesScreen(
                                archivedCases = archivedCases,
                                isImporting = isImporting,
                                importStatus = importStatus,
                                isSmartSearching = isSmartSearchingArchives,
                                semanticMatches = semanticMatches,
                                semanticSearchActive = semanticSearchActive,
                                archiveLockEnabled = settings.archiveLockEnabled,
                                isArchiveUnlocked = isArchiveUnlocked,
                                hasPasscodeConfigured = settings.passcodeHash.isNotBlank(),
                                onVerifyArchivePin = viewModel::unlockArchiveWithPasscode,
                                onArchiveBiometricSuccess = viewModel::unlockArchiveWithBiometric,
                                onDisableArchiveLockFallback = viewModel::disableArchiveLockFallback,
                                onLockArchiveNow = viewModel::lockArchiveNow,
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
                                }
                            )
                        }
                    }

                    // Bottom Navigation & Scroll-to-Top Footer
                    DualNavigationMenuRow(
                        activeTab = activeTab,
                        archiveCount = archivedCases.size,
                        archiveLockEnabled = settings.archiveLockEnabled,
                        companionMessageCount = companionMessages.size,
                        onSelectTab = { tab ->
                            viewModel.selectTab(tab)
                            scope.launch { scrollState.animateScrollTo(0) }
                        }
                    )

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
                                    scope.launch { scrollState.animateScrollTo(0) }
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
}
