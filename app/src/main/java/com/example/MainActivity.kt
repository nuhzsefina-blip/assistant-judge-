package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.SyncStatus
import com.example.data.repository.LegalAssistantRepository
import com.example.data.service.GeminiLegalService
import com.example.ui.components.GoogleDriveSyncDialog
import com.example.ui.components.VoiceActionType
import com.example.ui.components.VoiceRecordingModal
import com.example.ui.screens.ArchivesScreen
import com.example.ui.screens.CaseRecordScreen
import com.example.ui.screens.OnlineSearchScreen
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.NavigationRailItemDefaults
import com.example.ui.theme.JudicialEmeraldPrimary
import com.example.ui.theme.JudicialGoldSecondary
import com.example.ui.theme.JudicialSlateTertiary
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.LegalAssistantViewModel
import com.example.util.BiometricLockHelper
import com.example.util.DeviceIntegrationHelper
import com.example.util.GoogleDocsExporter
import com.example.util.configureAppCheck

class MainActivity : FragmentActivity() {

    private lateinit var viewModel: LegalAssistantViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureAppCheck(this, intent)
        DeviceIntegrationHelper.setupNotificationChannel(this)
        DeviceIntegrationHelper.setupDynamicShortcuts(this)

        val repository = LegalAssistantRepository(applicationContext)
        viewModel = ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return LegalAssistantViewModel(repository) as T
                }
            }
        )[LegalAssistantViewModel::class.java]

        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            MyApplicationTheme {
                HarariLegalApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val targetTab = intent.getIntExtra("target_tab", -1)
        if (targetTab in 0..2) {
            viewModel.setSelectedTab(targetTab)
        }
        val sharedUris = DeviceIntegrationHelper.extractUrisFromIntent(intent)
        if (sharedUris.isNotEmpty()) {
            viewModel.handleIncomingSharedUris(this, sharedUris)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HarariLegalApp(viewModel: LegalAssistantViewModel) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    val selectedTab by viewModel.selectedTab.collectAsState()
    val apiKey by viewModel.apiKeyInput.collectAsState()
    val selectedGeminiModel by viewModel.selectedGeminiModel.collectAsState()
    var showApiKeyDialog by remember { mutableStateOf(false) }

    // Scroll behavior for both TopAppBar and Bottom NavigationBar ("even the upper and lower menus to be scrollable")
    val topAppBarScrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    var isBottomBarVisible by remember { mutableStateOf(true) }
    LaunchedEffect(selectedTab) {
        isBottomBarVisible = true
    }

    val bottomBarScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -8f) {
                    isBottomBarVisible = false
                } else if (available.y > 8f) {
                    isBottomBarVisible = true
                }
                return Offset.Zero
            }
        }
    }

    // Notification permission state & runtime flow (Android 13+)
    fun checkNotificationPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }

    var hasNotificationPermission by remember { mutableStateOf(checkNotificationPermission()) }
    var hasPromptedNotificationOnce by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted || checkNotificationPermission()
        if (hasNotificationPermission) {
            Toast.makeText(context, "የማሳወቂያ ፈቃድ (Notification Access) ተፈቅዷል!", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(
                context,
                "ማሳወቂያ ለመፍቀድ የስልክ ቅንብር (Settings) ውስጥ 'Allow notifications' ያብሩ።",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun openAppNotificationSettings() {
        val settingsIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        try {
            context.startActivity(settingsIntent)
        } catch (_: Exception) {
            Toast.makeText(context, "የስልክ ቅንብር መክፈት አልተቻለም", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        if (!hasNotificationPermission && !hasPromptedNotificationOnce && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPromptedNotificationOnce = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Feedback Toast & Readable Error Banner
    val userFeedback by viewModel.userFeedbackMessage.collectAsState()
    LaunchedEffect(userFeedback) {
        userFeedback?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearFeedbackMessage()
        }
    }

    val errorMessage by viewModel.errorMessage.collectAsState()
    var activeErrorBanner by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(errorMessage) {
        errorMessage?.let { err ->
            activeErrorBanner = err
            Toast.makeText(context, err.lineSequence().firstOrNull() ?: err, Toast.LENGTH_LONG).show()
            viewModel.clearError()
        }
    }

    // Offline-First Sync Status
    val syncStatus by viewModel.syncStatus.collectAsState()

    // 1. ውይይትና ማጠቃለያ States
    val chatMessages by viewModel.chatMessages.collectAsState()
    val chatInput by viewModel.chatInput.collectAsState()
    val chatAttachments by viewModel.chatAttachments.collectAsState()
    val isChatProcessing by viewModel.isChatProcessing.collectAsState()

    // 2. መዝገብ እና ውይይት States
    val caseNumber by viewModel.caseNumber.collectAsState()
    val caseDateEth by viewModel.caseDateEth.collectAsState()
    val benchMode by viewModel.benchMode.collectAsState()
    val selectedJudges by viewModel.selectedJudges.collectAsState()
    val customNotes by viewModel.customNotes.collectAsState()
    val selectedJudgmentType by viewModel.selectedJudgmentType.collectAsState()
    val plaintiffAttachments by viewModel.plaintiffAttachments.collectAsState()
    val defendantAttachments by viewModel.defendantAttachments.collectAsState()
    val isDraftProcessing by viewModel.isDraftProcessing.collectAsState()
    val draftProcessingStage by viewModel.draftProcessingStage.collectAsState()
    val currentDraft by viewModel.currentDraft.collectAsState()
    val matchedStyleSummary by viewModel.matchedStyleSummary.collectAsState()
    val refinementInput by viewModel.refinementInput.collectAsState()
    val refinementTurns by viewModel.refinementTurns.collectAsState()

    // 3. Online Search States
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchResult by viewModel.searchResult.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()

    LaunchedEffect(isDraftProcessing, isSearching, isChatProcessing) {
        if (isDraftProcessing || isSearching || isChatProcessing) {
            activeErrorBanner = null
        }
    }

    // 4. Archives & Style Learning States
    val archiveFilter by viewModel.archiveSearchFilter.collectAsState()
    val archiveTypeFilter by viewModel.archiveTypeFilter.collectAsState()
    val archiveSourceTab by viewModel.archiveSourceTab.collectAsState()
    val styleLearningCount by viewModel.styleLearningCount.collectAsState()
    val isImportingFiles by viewModel.isImportingFiles.collectAsState()
    val pendingImportCandidates by viewModel.pendingImportCandidates.collectAsState()
    val archivedCases by viewModel.archivedCases.collectAsState()
    val isArchivesBiometricLockEnabled by viewModel.isArchivesBiometricLockEnabled.collectAsState()
    val isArchivesUnlocked by viewModel.isArchivesUnlocked.collectAsState()
    var biometricErrorMessage by remember { mutableStateOf<String?>(null) }

    // Auto-lock Archives when leaving foreground & refresh notification permission on resume
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, isArchivesBiometricLockEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (isArchivesBiometricLockEnabled && activity?.isChangingConfigurations != true) {
                        viewModel.lockArchives()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    hasNotificationPermission = checkNotificationPermission()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Google Drive & Account Sync States
    val googleProfile by viewModel.googleAccountProfile.collectAsState()
    val isDriveSyncing by viewModel.isDriveSyncing.collectAsState()
    val driveSyncProgress by viewModel.driveSyncProgress.collectAsState()
    val driveSyncLogs by viewModel.driveSyncLogs.collectAsState()
    val autoSyncToDrive by viewModel.autoSyncToDrive.collectAsState()
    val showDriveSyncDialog by viewModel.showDriveSyncDialog.collectAsState()

    // Voice Conversation & Speech-to-Text States
    val showVoiceModal by viewModel.showVoiceModal.collectAsState()
    val voiceActionType by viewModel.voiceActionType.collectAsState()
    val isRecordingVoice by viewModel.isRecordingVoice.collectAsState()
    val isVoiceProcessing by viewModel.isVoiceProcessing.collectAsState()
    val voiceAmplitude by viewModel.voiceAmplitude.collectAsState()
    val voiceModalTarget by viewModel.voiceModalTarget.collectAsState()
    val isTtsSpeaking by viewModel.isTtsSpeaking.collectAsState()
    val currentSpeakingUtteranceId by viewModel.currentSpeakingUtteranceId.collectAsState()

    // Sub-tab, Quality Reward & Refinement States in መዝገብ
    val caseRecordSubTab by viewModel.caseRecordSubTab.collectAsState()
    val draftQualityReward by viewModel.draftQualityReward.collectAsState()
    val isRefiningDraft by viewModel.isRefiningDraft.collectAsState()

    BackHandler(enabled = selectedTab != 0) {
        viewModel.setSelectedTab(0)
    }

    val navItems = remember {
        listOf(
            NavigationItem(
                label = "መዝገብ",
                icon = Icons.Default.Gavel,
                tag = "tab_case_draft",
                lightAccent = JudicialEmeraldPrimary,
                darkAccent = Color(0xFF34D399)
            ),
            NavigationItem(
                label = "ፍለጋ",
                icon = Icons.Default.Search,
                tag = "tab_online_search",
                lightAccent = JudicialSlateTertiary,
                darkAccent = Color(0xFF60A5FA)
            ),
            NavigationItem(
                label = "Archives",
                icon = Icons.Default.Archive,
                tag = "tab_archives",
                lightAccent = JudicialGoldSecondary,
                darkAccent = Color(0xFFFBBF24)
            )
        )
    }
    val isDarkTheme = isSystemInDarkTheme()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 600.dp
        val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
        val isKeyboardOpen = imeBottom > 0.dp

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection)
                .nestedScroll(bottomBarScrollConnection),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    scrollBehavior = topAppBarScrollBehavior,
                    title = {
                        Column {
                            Text(
                                text = "ረዳት ዳኛ",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት (ዳኛ ኑህ መሀመድ)",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        SyncStatusPill(
                            syncStatus = syncStatus,
                            onClick = { viewModel.triggerManualSync() }
                        )
                        IconButton(
                            onClick = {
                                if (hasNotificationPermission) {
                                    openAppNotificationSettings()
                                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val shouldShowRationale = activity?.shouldShowRequestPermissionRationale(
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) == true
                                    if (!hasPromptedNotificationOnce || shouldShowRationale) {
                                        hasPromptedNotificationOnce = true
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        openAppNotificationSettings()
                                    }
                                } else {
                                    openAppNotificationSettings()
                                }
                            },
                            modifier = Modifier.testTag("notification_permission_button")
                        ) {
                            Icon(
                                imageVector = if (hasNotificationPermission) {
                                    Icons.Default.NotificationsActive
                                } else {
                                    Icons.Default.NotificationsOff
                                },
                                contentDescription = if (hasNotificationPermission) {
                                    "ማሳወቂያዎች ነቅተዋል"
                                } else {
                                    "የማሳወቂያ ፈቃድ ይስጡ"
                                },
                                tint = if (hasNotificationPermission) {
                                    if (isDarkTheme) Color(0xFF34D399) else JudicialEmeraldPrimary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }
                        IconButton(
                            onClick = { viewModel.openDriveSyncDialog() },
                            modifier = Modifier.testTag("open_drive_sync_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudSync,
                                contentDescription = "Google Drive Sync",
                                tint = if (isDarkTheme) Color(0xFF60A5FA) else JudicialSlateTertiary
                            )
                        }
                        IconButton(
                            onClick = { showApiKeyDialog = true },
                            modifier = Modifier.testTag("open_api_key_dialog_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Key,
                                contentDescription = "API ቁልፍ",
                                tint = if (apiKey.isNotBlank() && apiKey != "MY_GEMINI_API_KEY")
                                    MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            bottomBar = {
                AnimatedVisibility(
                    visible = !isExpanded && !isKeyboardOpen && isBottomBarVisible,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut()
                ) {
                    Column {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 6.dp
                        ) {
                            navItems.forEachIndexed { index, item ->
                                val itemAccent = if (isDarkTheme) item.darkAccent else item.lightAccent
                                val isSelected = selectedTab == index
                                NavigationBarItem(
                                    selected = isSelected,
                                    onClick = { viewModel.setSelectedTab(index) },
                                    icon = {
                                        Icon(imageVector = item.icon, contentDescription = item.label)
                                    },
                                    label = {
                                        Text(
                                            text = item.label,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color.White,
                                        selectedTextColor = itemAccent,
                                        indicatorColor = item.lightAccent,
                                        unselectedIconColor = itemAccent,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier.testTag(item.tag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isExpanded) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        header = {
                            Icon(
                                imageVector = Icons.Default.Gavel,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    ) {
                        navItems.forEachIndexed { index, item ->
                            val itemAccent = if (isDarkTheme) item.darkAccent else item.lightAccent
                            val isSelected = selectedTab == index
                            NavigationRailItem(
                                selected = isSelected,
                                onClick = { viewModel.setSelectedTab(index) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = {
                                    Text(
                                        text = item.label,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = itemAccent,
                                    indicatorColor = item.lightAccent,
                                    unselectedIconColor = itemAccent,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.testTag(item.tag)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                ) {
                    AnimatedVisibility(visible = !activeErrorBanner.isNullOrBlank()) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("error_banner_card")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = activeErrorBanner.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    horizontalArrangement = Arrangement.End,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (activeErrorBanner.orEmpty().contains("API", ignoreCase = true)) {
                                        TextButton(
                                            onClick = {
                                                activeErrorBanner = null
                                                showApiKeyDialog = true
                                            }
                                        ) {
                                            Text("API Key አስገባ", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    TextButton(onClick = { activeErrorBanner = null }) {
                                        Text("ዝጋ", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        when (selectedTab) {
                        // 1. መዝገብ እና ውይይት (Case Workspace & Discussion)
                        0 -> CaseRecordScreen(
                            currentSubTab = caseRecordSubTab,
                            onSubTabChange = { viewModel.setCaseRecordSubTab(it) },
                            caseNumber = caseNumber,
                            onCaseNumberChange = { viewModel.updateCaseNumber(it) },
                            caseDateEth = caseDateEth,
                            onCaseDateEthChange = { viewModel.updateCaseDateEth(it) },
                            onResetDateToToday = { viewModel.resetDateToTodayEth() },
                            benchMode = benchMode,
                            onBenchModeChange = { viewModel.setBenchMode(it) },
                            selectedJudges = selectedJudges,
                            onToggleJudge = { viewModel.toggleJudge(it) },
                            onAddCustomJudge = { viewModel.addCustomJudge(it) },
                            customNotes = customNotes,
                            onCustomNotesChange = { viewModel.updateCustomNotes(it) },
                            judgmentType = selectedJudgmentType,
                            onJudgmentTypeChange = { viewModel.setJudgmentType(it) },
                            plaintiffAttachments = plaintiffAttachments,
                            onAddPlaintiffUris = { viewModel.addPlaintiffAttachments(context, it) },
                            onRemovePlaintiffAttachment = { viewModel.removePlaintiffAttachment(it) },
                            onClearPlaintiffAttachments = { viewModel.clearPlaintiffAttachments() },
                            defendantAttachments = defendantAttachments,
                            onAddDefendantUris = { viewModel.addDefendantAttachments(context, it) },
                            onRemoveDefendantAttachment = { viewModel.removeDefendantAttachment(it) },
                            onClearDefendantAttachments = { viewModel.clearDefendantAttachments() },
                            isProcessing = isDraftProcessing,
                            processingStage = draftProcessingStage,
                            currentDraft = currentDraft,
                            onDraftChange = { viewModel.updateDraftText(it) },
                            matchedStyleSummary = matchedStyleSummary,
                            onGenerateDecision = { viewModel.generateDecisionDraft(context) },
                            onArchiveDraft = { customDraftText -> viewModel.archiveCurrentDraftManually(customDraftText) },
                            onSavePendingCase = { viewModel.savePendingCaseToArchive() },
                            onClearAll = { viewModel.clearDraftScreen() },
                            onOpenVoiceModal = { target -> viewModel.openVoiceModal(target, VoiceActionType.TRANSCRIPTION_TO_TEXT) },
                            onToggleSpeakDraft = { text -> viewModel.toggleSpeaking(text, "draft_speech") },
                            isTtsSpeaking = isTtsSpeaking,
                            isRefiningDraft = isRefiningDraft,
                            refinementInput = refinementInput,
                            onRefinementInputChange = { viewModel.updateRefinementInput(it) },
                            refinementTurns = refinementTurns,
                            onRefineDraft = { viewModel.refineCurrentDraft(it) },
                            onForwardDraftToChat = { viewModel.forwardDraftToDiscussionChat() },
                            draftQualityReward = draftQualityReward,
                            onSetQualityReward = { viewModel.setDraftQualityReward(it) },
                            onExportDraftPdf = { andShare -> viewModel.exportCurrentDraftToPdf(context, andShare) },
                            chatMessages = chatMessages,
                            chatInput = chatInput,
                            onChatInputChange = { viewModel.updateChatInput(it) },
                            chatAttachments = chatAttachments,
                            onAddChatAttachments = { viewModel.addChatAttachments(context, it) },
                            onRemoveChatAttachment = { viewModel.removeChatAttachment(it) },
                            isChatProcessing = isChatProcessing,
                            onSendChatMessage = { viewModel.sendChatMessage(context) },
                            onSummarizeAttachment = { viewModel.executeQuickSummarizeFromChat(context) },
                            onSaveDiscussionToArchive = { viewModel.saveCurrentDiscussionToArchive() },
                            onSaveMessageToArchive = { title, text, cat ->
                                viewModel.saveMessageToArchive(title, text, cat)
                            },
                            onResetChat = { viewModel.resetChat() },
                            onOpenChatVoiceModal = { actionType -> viewModel.openVoiceModal("CHAT_INPUT", actionType) },
                            onToggleSpeakChatText = { text, id -> viewModel.toggleSpeaking(text, id) },
                            currentSpeakingChatId = currentSpeakingUtteranceId
                        )

                        // 2. ፍለጋ (Online Search)
                        1 -> OnlineSearchScreen(
                            query = searchQuery,
                            onQueryChange = { viewModel.updateSearchQuery(it) },
                            searchResult = searchResult,
                            isSearching = isSearching,
                            onExecuteSearch = { viewModel.executeSearch() },
                            onDiscussInChat = { viewModel.forwardSearchResultToChat() },
                            onOpenVoiceModal = { viewModel.openVoiceModal("SEARCH_QUERY", VoiceActionType.TRANSCRIPTION_TO_TEXT) }
                        )

                        // 3. Archives (Historical Bulk Upload, Style Learning & Tamper-Proof PDF)
                        2 -> ArchivesScreen(
                            archivedCases = archivedCases,
                            searchFilter = archiveFilter,
                            archiveTypeFilter = archiveTypeFilter,
                            archiveSourceTab = archiveSourceTab,
                            onArchiveSourceTabChange = { viewModel.updateArchiveSourceTab(it) },
                            styleLearningCount = styleLearningCount,
                            isImportingFiles = isImportingFiles,
                            pendingImportCandidates = pendingImportCandidates,
                            googleProfile = googleProfile,
                            isSyncing = isDriveSyncing,
                            onSearchFilterChange = { viewModel.updateArchiveSearchFilter(it) },
                            onTypeFilterChange = { viewModel.updateArchiveTypeFilter(it) },
                            onImportMultipleFiles = { uris -> viewModel.processSelectedArchiveFiles(context, uris) },
                            onUpdateImportCandidateType = { id, newType -> viewModel.updateImportCandidateType(id, newType) },
                            onUpdateImportCandidateCaseNumber = { id, cNo -> viewModel.updateImportCandidateCaseNumber(id, cNo) },
                            onRemoveImportCandidate = { id -> viewModel.removeImportCandidate(id) },
                            onConfirmImportCandidates = { viewModel.confirmImportCandidates() },
                            onDismissImportCandidates = { viewModel.dismissImportCandidates() },
                            onDeleteCase = { viewModel.deleteArchivedCase(it) },
                            onManualSaveCase = { cNum, cTitle, cText, cCat ->
                                viewModel.saveManualCaseToArchive(cNum, cTitle, cText, cCat, isStyleRef = true)
                            },
                            onDiscussInChat = { viewModel.forwardArchivedCaseToChat(it) },
                            onOpenDriveSyncDialog = { viewModel.openDriveSyncDialog() },
                            onSyncAllToDrive = { viewModel.syncAllCasesToGoogleDrive() },
                            onSyncCaseToDrive = { viewModel.syncCaseToGoogleDrive(it) },
                            onShareToDrive = { caseEntity ->
                                val shareIntent = viewModel.createDriveShareIntent(caseEntity)
                                try {
                                    context.startActivity(android.content.Intent.createChooser(shareIntent, "በ Google Drive አስቀምጥ"))
                                } catch (e: Exception) {
                                    Toast.makeText(context, "የ Drive መተግበሪያ አልተገኘም", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onUpdateQualityReward = { id, reward ->
                                viewModel.updateArchivedCaseReward(id, reward)
                            },
                            onExportCasePdf = { caseEntity, andShare ->
                                viewModel.exportArchivedCaseToPdf(context, caseEntity, andShare)
                            },
                            isBiometricLockEnabled = isArchivesBiometricLockEnabled,
                            isUnlocked = isArchivesUnlocked,
                            biometricErrorMessage = biometricErrorMessage,
                            onRequestBiometricUnlock = {
                                if (activity != null) {
                                    biometricErrorMessage = null
                                    BiometricLockHelper.authenticateForArchives(
                                        activity = activity,
                                        onSuccess = {
                                            biometricErrorMessage = null
                                            viewModel.unlockArchives()
                                        },
                                        onError = { err ->
                                            biometricErrorMessage = err
                                        },
                                        onFailedAttempt = {
                                            biometricErrorMessage = "የጣት አሻራ/ማንነት አልተዛመደም፤ እባክዎ እንደገና ይሞክሩ።"
                                        }
                                    )
                                } else {
                                    biometricErrorMessage = "የባዮሜትሪክ ማረጋገጫ መስኮት አልተገኘም።"
                                }
                            },
                            onToggleBiometricLock = { enabled ->
                                biometricErrorMessage = null
                                viewModel.setArchivesBiometricLockEnabled(enabled)
                            },
                            onLockArchivesNow = {
                                biometricErrorMessage = null
                                viewModel.lockArchives()
                            },
                            onFallbackUnlockWhenNoHardware = {
                                biometricErrorMessage = null
                                viewModel.unlockArchives()
                            }
                        )
                    }
                    }
                }
            }
        }
    }

    // Google Drive Sync Dialog
    if (showDriveSyncDialog) {
        GoogleDriveSyncDialog(
            profile = googleProfile,
            isSyncing = isDriveSyncing,
            syncProgressMessage = driveSyncProgress,
            autoSyncEnabled = autoSyncToDrive,
            syncLogs = driveSyncLogs,
            totalArchivedCount = archivedCases.size,
            onDismiss = { viewModel.closeDriveSyncDialog() },
            onSyncAll = { viewModel.syncAllCasesToGoogleDrive() },
            onToggleAutoSync = { viewModel.toggleAutoSync(it) },
            onUpdateAccount = { email, name ->
                viewModel.updateGoogleAccount(email, name)
            },
            onOpenWebGoogleDocs = {
                val latestCase = archivedCases.firstOrNull()
                if (latestCase != null) {
                    GoogleDocsExporter.openInGoogleDocs(
                        context = context,
                        caseNumber = latestCase.caseNumber,
                        judgmentType = latestCase.category,
                        documentText = latestCase.judgmentText,
                        qualityReward = latestCase.qualityReward
                    )
                } else {
                    GoogleDocsExporter.openWebGoogleDocs(context)
                }
            }
        )
    }

    // Gemini Model Version & API Key Dialog
    if (showApiKeyDialog) {
        var tempKey by remember(apiKey) { mutableStateOf(apiKey) }
        var tempModel by remember(selectedGeminiModel) { mutableStateOf(selectedGeminiModel) }
        val modelOptions = remember {
            listOf(
                Triple(
                    GeminiLegalService.MODEL_GEMINI_4_HYDROGEN,
                    "Gemini 4 Hydrogen",
                    "ነባሪ — ፈጣን እና የቅርብ ጊዜ AI ሞዴል"
                ),
                Triple(
                    GeminiLegalService.MODEL_GEMINI_3_8_FLASH,
                    "Gemini 3.8 Flash",
                    "Flash 3.8 — ለሰነድ ትንተናና ፈጣን ውይይት"
                )
            )
        }
        Dialog(onDismissRequest = { showApiKeyDialog = false }) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = JudicialEmeraldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Gemini ሞዴል እና API Key",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "የ AI ሞዴል ይምረጡ (አንዱ ካልተገኘ ወደ ሌላው በራሱ ይሸጋገራል):",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    modelOptions.forEach { (modelId, label, subtitle) ->
                        val isSelected = tempModel == modelId
                        val accentColor = if (modelId == GeminiLegalService.MODEL_GEMINI_4_HYDROGEN) {
                            JudicialEmeraldPrimary
                        } else {
                            JudicialSlateTertiary
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) accentColor.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .heightIn(min = 48.dp)
                                .clickable { tempModel = modelId }
                                .testTag("model_option_${modelId.replace('.', '_').replace('-', '_')}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "ተመርጧል",
                                        tint = accentColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "የግል Gemini API Key (አማራጭ):",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = tempKey,
                        onValueChange = { tempKey = it },
                        singleLine = true,
                        placeholder = { Text("AIzaSy... ያስገቡ") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_api_key_input"),
                        shape = RoundedCornerShape(10.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (tempKey.isNotBlank() || tempModel != GeminiLegalService.MODEL_GEMINI_4_HYDROGEN) {
                            TextButton(
                                onClick = {
                                    viewModel.updateApiKeyInput("")
                                    viewModel.selectGeminiModel(GeminiLegalService.MODEL_GEMINI_4_HYDROGEN)
                                    showApiKeyDialog = false
                                    Toast.makeText(context, "ወደ ነባሪ ቅንብር ተመልሷል", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Text("ነባሪ መልስ")
                            }
                        }
                        TextButton(onClick = { showApiKeyDialog = false }) {
                            Text("ዝጋ")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                viewModel.selectGeminiModel(tempModel)
                                viewModel.updateApiKeyInput(tempKey)
                                showApiKeyDialog = false
                                val modelDisplay = if (tempModel == GeminiLegalService.MODEL_GEMINI_3_8_FLASH) {
                                    "Gemini 3.8 Flash"
                                } else {
                                    "Gemini 4 Hydrogen"
                                }
                                Toast.makeText(context, "$modelDisplay ተመርጦ ተቀምጧል", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = JudicialEmeraldPrimary),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("dialog_save_settings_button")
                        ) {
                            Text("አስቀምጥ")
                        }
                    }
                }
            }
        }
    }

    // Voice Conversation & Speech-to-Text Modal
    if (showVoiceModal) {
        VoiceRecordingModal(
            actionType = voiceActionType,
            onActionTypeChange = { viewModel.setVoiceActionType(it) },
            isRecording = isRecordingVoice,
            isProcessing = isVoiceProcessing,
            amplitude = voiceAmplitude,
            targetName = voiceModalTarget,
            onStartRecording = { viewModel.startVoiceRecording() },
            onStopAndProcess = { viewModel.stopVoiceRecordingAndProcess(context) },
            onDismiss = { viewModel.closeVoiceModal() }
        )
    }
}

@Composable
private fun SyncStatusPill(
    syncStatus: SyncStatus,
    onClick: () -> Unit
) {
    val (label, icon, tintColor, bgColor) = when (syncStatus) {
        is SyncStatus.Synced -> Quad(
            "ተመሳክሯል",
            Icons.Default.CloudDone,
            Color(0xFF15803D),
            Color(0xFFDCFCE7)
        )
        is SyncStatus.Syncing -> Quad(
            "በመመሳከር ላይ",
            Icons.Default.Sync,
            Color(0xFF1D4ED8),
            Color(0xFFDBEAFE)
        )
        is SyncStatus.PendingSync -> {
            val txt = if (!syncStatus.isOnline) "ከመስመር ውጭ" else "በመጠባበቅ (${syncStatus.pendingCount})"
            Quad(
                txt,
                Icons.Default.CloudOff,
                Color(0xFFB45309),
                Color(0xFFFEF3C7)
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(1.dp, tintColor.copy(alpha = 0.25f)),
        modifier = Modifier
            .padding(end = 2.dp)
            .clickable { onClick() }
            .testTag("sync_status_pill")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "የማመሳከሪያ ሁኔታ",
                tint = tintColor,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = label,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = tintColor,
                maxLines = 1
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

data class NavigationItem(
    val label: String,
    val icon: ImageVector,
    val tag: String,
    val lightAccent: Color,
    val darkAccent: Color
)
