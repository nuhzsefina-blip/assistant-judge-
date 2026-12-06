package com.example

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.data.CaseType
import com.example.data.ThemeMode
import com.example.ui.components.DualNavigationMenuRow
import com.example.ui.components.ExpandableApiKeyCard
import com.example.ui.components.JudicialHeroHeader
import com.example.ui.screens.ArchivesScreen
import com.example.ui.screens.JudicialLockOverlay
import com.example.ui.screens.SecuritySetupDialog
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.JudicialAssistantTheme
import com.example.ui.theme.JudicialGold
import com.example.viewmodel.JudicialViewModel
import com.example.viewmodel.NavTab
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val viewModel: JudicialViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            val useDarkTheme = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> true // Default to dark judicial chamber aesthetic unless user toggles light
            }

            JudicialAssistantTheme(darkTheme = useDarkTheme) {
                JudicialAssistantApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun JudicialAssistantApp(viewModel: JudicialViewModel) {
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
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    var isApiKeyPanelExpanded by rememberSaveable { mutableStateOf(false) }
    var showSecuritySetupDialog by remember { mutableStateOf(false) }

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

    if (activeTab == NavTab.ARCHIVES) {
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
                        settings = settings,
                        isOnline = isOnline,
                        isApiKeyPanelExpanded = isApiKeyPanelExpanded,
                        onToggleApiKeyPanel = { isApiKeyPanelExpanded = !isApiKeyPanelExpanded },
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
                        lockEnabled = settings.lockEnabled,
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
                                onGenerateClick = viewModel::generateTwoStepJudgment,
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

                        NavTab.ARCHIVES -> {
                            ArchivesScreen(
                                archivedCases = archivedCases,
                                isImporting = isImporting,
                                importStatus = importStatus,
                                onImportFiles = viewModel::importArchiveFiles,
                                onAddPastedCase = viewModel::addPastedArchiveCase,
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

                    // Bottom Navigation & Scroll-to-Top Footer (matching Screenshot 2)
                    DualNavigationMenuRow(
                        activeTab = activeTab,
                        archiveCount = archivedCases.size,
                        lockEnabled = settings.lockEnabled,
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
            isLockEnabled = settings.lockEnabled,
            onEnableLock = viewModel::enableLockWithPasscode,
            onDisableLock = viewModel::disableLockAndUnlock,
            onDismiss = { showSecuritySetupDialog = false }
        )
    }
}
