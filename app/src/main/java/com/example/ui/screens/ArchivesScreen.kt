package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.CaseEntity
import com.example.data.CaseType
import com.example.data.DraftGrade
import com.example.data.SemanticArchiveMatch
import com.example.ui.theme.ChamberInputBg
import com.example.ui.theme.ChamberMidnight
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.CoralDangerTint
import com.example.ui.theme.DefendantBlue
import com.example.ui.theme.DefendantBlueTint
import com.example.ui.theme.EmeraldTeal
import com.example.ui.theme.EmeraldTealTint
import com.example.ui.theme.JudicialGold
import com.example.ui.theme.JudicialGoldTint
import com.example.ui.theme.NotoSerifEthiopicFamily
import com.example.viewmodel.VoiceRecordingTarget

@Composable
fun ArchivesScreen(
    archivedCases: List<CaseEntity>,
    searchQuery: String,
    isImporting: Boolean,
    importStatus: String?,
    isSmartSearching: Boolean,
    semanticMatches: Map<String, SemanticArchiveMatch>,
    semanticSearchActive: Boolean,
    ftsMatchedIds: Set<String> = emptySet(),
    isRecordingAudio: Boolean,
    recordingDurationSec: Int,
    recordingTarget: VoiceRecordingTarget?,
    isTranscribingAudio: Boolean,
    archiveLockEnabled: Boolean,
    isArchiveUnlocked: Boolean,
    hasPasscodeConfigured: Boolean,
    onVerifyArchivePin: (String) -> Boolean,
    onArchiveBiometricSuccess: () -> Unit,
    onDisableArchiveLockFallback: () -> Unit,
    onLockArchiveNow: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onStartVoiceSearch: () -> Unit,
    onStopVoiceSearch: () -> Unit,
    onImportFiles: (List<Uri>, CaseType) -> Unit,
    onAddPastedCase: (String, String, String, CaseType, String, Boolean) -> Unit,
    onRunSemanticSearch: (String) -> Unit,
    onMatchWithActiveCase: () -> Unit,
    onClearSemanticSearch: () -> Unit,
    onToggleStyleReference: (CaseEntity) -> Unit,
    onDeleteArchiveItem: (String) -> Unit,
    onLoadIntoWorkspace: (CaseEntity) -> Unit,
    onExportPdf: (CaseEntity) -> Unit,
    onExportWord: (CaseEntity) -> Unit = {},
    onOpenDocViewer: (DocViewerPayload) -> Unit,
    onOpenLegalSearchModal: () -> Unit
) {
    if (archiveLockEnabled && !isArchiveUnlocked) {
        ArchiveBiometricGate(
            hasPasscodeConfigured = hasPasscodeConfigured,
            onVerifyPasscode = onVerifyArchivePin,
            onBiometricSuccess = onArchiveBiometricSuccess,
            onDisableArchiveLockFallback = onDisableArchiveLockFallback
        )
        return
    }

    var selectedUploadTag by remember { mutableStateOf(CaseType.DIRECT) }
    var filterType by remember { mutableStateOf<CaseType?>(null) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var selectedCase by remember { mutableStateOf<CaseEntity?>(null) }
    val isRecordingArchiveVoice = isRecordingAudio && recordingTarget == VoiceRecordingTarget.ARCHIVE_SEARCH_DICTATION

    val multiFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportFiles(uris, selectedUploadTag)
        }
    }

    val styleLearnedCount = remember(archivedCases) {
        archivedCases.count { it.isStyleReference || it.grade == DraftGrade.EXCELLENT.name }
    }

    val filteredCases = remember(
        archivedCases,
        searchQuery,
        filterType,
        semanticSearchActive,
        semanticMatches,
        ftsMatchedIds
    ) {
        val base = archivedCases.filter { item ->
            val matchesFilter = filterType == null || item.caseType == filterType?.name
            if (semanticSearchActive) {
                matchesFilter && semanticMatches.containsKey(item.id)
            } else {
                val q = searchQuery.trim()
                val matchesQuery = q.isBlank() ||
                    (q.length >= 2 && ftsMatchedIds.contains(item.id)) ||
                    item.fileNumber.contains(q, ignoreCase = true) ||
                    item.judgesText.contains(q, ignoreCase = true) ||
                    item.draftText.contains(q, ignoreCase = true)
                matchesFilter && matchesQuery
            }
        }
        if (semanticSearchActive) {
            base.sortedByDescending { semanticMatches[it.id]?.relevanceScore ?: 0 }
        } else {
            base
        }
    }

    val activeDetail = selectedCase?.let { sel ->
        archivedCases.firstOrNull { it.id == sel.id }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isSplitScreen = maxWidth >= 680.dp

        if (isSplitScreen) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ArchivesListPane(
                        archivedCases = archivedCases,
                        filteredCases = filteredCases,
                        styleLearnedCount = styleLearnedCount,
                        selectedUploadTag = selectedUploadTag,
                        searchQuery = searchQuery,
                        filterType = filterType,
                        isImporting = isImporting,
                        importStatus = importStatus,
                        isSmartSearching = isSmartSearching,
                        semanticMatches = semanticMatches,
                        semanticSearchActive = semanticSearchActive,
                        isRecordingVoiceSearch = isRecordingArchiveVoice,
                        recordingDurationSec = recordingDurationSec,
                        isTranscribingAudio = isTranscribingAudio,
                        archiveLockEnabled = archiveLockEnabled,
                        selectedCaseId = activeDetail?.id,
                        onLockArchiveNow = onLockArchiveNow,
                        onSelectUploadTag = { selectedUploadTag = it },
                        onLaunchMultiFilePicker = {
                            multiFilePicker.launch(
                                arrayOf(
                                    "text/plain",
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                )
                            )
                        },
                        onOpenPasteDialog = { showPasteDialog = true },
                        onSearchQueryChange = {
                            onSearchQueryChange(it)
                            if (semanticSearchActive) onClearSemanticSearch()
                        },
                        onStartVoiceSearch = onStartVoiceSearch,
                        onStopVoiceSearch = onStopVoiceSearch,
                        onRunSmartSearch = { onRunSemanticSearch(searchQuery) },
                        onMatchActiveCase = onMatchWithActiveCase,
                        onClearSmartSearch = {
                            onSearchQueryChange("")
                            onClearSemanticSearch()
                        },
                        onFilterTypeSelect = { filterType = it },
                        onOpenLegalSearchModal = onOpenLegalSearchModal,
                        onSelectCase = { selectedCase = it },
                        onDeleteCase = onDeleteArchiveItem
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    val detailItem = activeDetail ?: filteredCases.firstOrNull()
                    ArchiveDetailPane(
                        item = detailItem,
                        semanticMatch = detailItem?.let { semanticMatches[it.id] },
                        onToggleStyleReference = onToggleStyleReference,
                        onLoadIntoWorkspace = onLoadIntoWorkspace,
                        onExportPdf = onExportPdf,
                        onExportWord = onExportWord,
                        onOpenDocViewer = onOpenDocViewer
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ArchivesListPane(
                    archivedCases = archivedCases,
                    filteredCases = filteredCases,
                    styleLearnedCount = styleLearnedCount,
                    selectedUploadTag = selectedUploadTag,
                    searchQuery = searchQuery,
                    filterType = filterType,
                    isImporting = isImporting,
                    importStatus = importStatus,
                    isSmartSearching = isSmartSearching,
                    semanticMatches = semanticMatches,
                    semanticSearchActive = semanticSearchActive,
                    isRecordingVoiceSearch = isRecordingArchiveVoice,
                    recordingDurationSec = recordingDurationSec,
                    isTranscribingAudio = isTranscribingAudio,
                    archiveLockEnabled = archiveLockEnabled,
                    selectedCaseId = activeDetail?.id,
                    onLockArchiveNow = onLockArchiveNow,
                    onSelectUploadTag = { selectedUploadTag = it },
                    onLaunchMultiFilePicker = {
                        multiFilePicker.launch(
                            arrayOf(
                                "text/plain",
                                "application/pdf",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                            )
                        )
                    },
                    onOpenPasteDialog = { showPasteDialog = true },
                    onSearchQueryChange = {
                        onSearchQueryChange(it)
                        if (semanticSearchActive) onClearSemanticSearch()
                    },
                    onStartVoiceSearch = onStartVoiceSearch,
                    onStopVoiceSearch = onStopVoiceSearch,
                    onRunSmartSearch = { onRunSemanticSearch(searchQuery) },
                    onMatchActiveCase = onMatchWithActiveCase,
                    onClearSmartSearch = {
                        onSearchQueryChange("")
                        onClearSemanticSearch()
                    },
                    onFilterTypeSelect = { filterType = it },
                    onOpenLegalSearchModal = onOpenLegalSearchModal,
                    onSelectCase = { selectedCase = it },
                    onDeleteCase = onDeleteArchiveItem
                )
            }

            if (activeDetail != null) {
                BackHandler { selectedCase = null }
                Dialog(
                    onDismissRequest = { selectedCase = null },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth(0.95f)
                            .widthIn(max = 620.dp)
                            .padding(vertical = 20.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(16.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(onClick = { selectedCase = null }) {
                                    Icon(Icons.Default.Close, contentDescription = "ዝጋ", tint = CoralDanger)
                                }
                            }
                            ArchiveDetailPane(
                                item = activeDetail,
                                semanticMatch = semanticMatches[activeDetail.id],
                                onToggleStyleReference = onToggleStyleReference,
                                onLoadIntoWorkspace = {
                                    selectedCase = null
                                    onLoadIntoWorkspace(it)
                                },
                                onExportPdf = onExportPdf,
                                onExportWord = onExportWord,
                                onOpenDocViewer = { payload ->
                                    selectedCase = null
                                    onOpenDocViewer(payload)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPasteDialog) {
        PasteArchiveDialog(
            initialCaseType = selectedUploadTag,
            onSave = onAddPastedCase,
            onDismiss = { showPasteDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArchivesListPane(
    archivedCases: List<CaseEntity>,
    filteredCases: List<CaseEntity>,
    styleLearnedCount: Int,
    selectedUploadTag: CaseType,
    searchQuery: String,
    filterType: CaseType?,
    isImporting: Boolean,
    importStatus: String?,
    isSmartSearching: Boolean,
    semanticMatches: Map<String, SemanticArchiveMatch>,
    semanticSearchActive: Boolean,
    isRecordingVoiceSearch: Boolean,
    recordingDurationSec: Int,
    isTranscribingAudio: Boolean,
    archiveLockEnabled: Boolean,
    selectedCaseId: String?,
    onLockArchiveNow: () -> Unit,
    onSelectUploadTag: (CaseType) -> Unit,
    onLaunchMultiFilePicker: () -> Unit,
    onOpenPasteDialog: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onStartVoiceSearch: () -> Unit,
    onStopVoiceSearch: () -> Unit,
    onRunSmartSearch: () -> Unit,
    onMatchActiveCase: () -> Unit,
    onClearSmartSearch: () -> Unit,
    onFilterTypeSelect: (CaseType?) -> Unit,
    onOpenLegalSearchModal: () -> Unit,
    onSelectCase: (CaseEntity) -> Unit,
    onDeleteCase: (String) -> Unit
) {
    // 1. Live Style Learning Status Banner + Re-Lock Pill
    val learningBorder = Brush.horizontalGradient(listOf(EmeraldTeal, JudicialGold))
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, learningBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = EmeraldTeal,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "እስከ አሁን ከ $styleLearnedCount የተጫኑ እና ከፍተኛ ደረጃ የተሰጣቸው መዝገቦች የአጻጻፍ ስልት እየተማረ ነው",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "በመሥሪያ ቦታ ላይ አዲስ ረቂቅ ሲዘጋጅ ተመሳሳይ የዳኛ ኑህ ናሙናዎችን በራስ-ሰር ይመርጣል።",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (archiveLockEnabled) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = JudicialGoldTint,
                    border = BorderStroke(1.dp, JudicialGold.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onLockArchiveNow)
                        .testTag("lock_archive_now_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "ማህደርን ቆልፍ",
                            tint = JudicialGold,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "ቆልፍ",
                            style = MaterialTheme.typography.labelSmall,
                            color = JudicialGold
                        )
                    }
                }
            }
        }
    }

    // 2. Upload Past Decisions Card
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "የቀድሞ ውሳኔዎችን/ብይኖችን ጫን (Upload Past Decisions)",
                style = MaterialTheme.typography.titleMedium,
                color = JudicialGold
            )
            Text(
                text = ".txt, .docx እና .pdf ፋይሎችን በብዛት በመምረጥ ወይም በጽሁፍ በመለጠፍ መተግበሪያው የአጻጻፍ ስልትዎን እንዲማር ያድርጉ።",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "የሚጫነው መዝገብ ዓይነት መለያ (Tag):",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CaseType.entries.forEach { type ->
                    val selected = selectedUploadTag == type
                    val label = if (type == CaseType.DECREE) {
                        "ብይን (የመጀመሪያ ደረጃ መቃወሚያ)"
                    } else {
                        type.amharicLabel
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) JudicialGoldTint else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (selected) JudicialGold else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectUploadTag(type) }
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) JudicialGold else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onLaunchMultiFilePicker,
                    enabled = !isImporting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldTeal,
                        contentColor = ChamberMidnight
                    ),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("upload_multi_file_button")
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ፋይሎችን ጫን (Multi-File)", fontWeight = FontWeight.Bold, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onOpenPasteDialog,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(0.85f)
                        .testTag("paste_archive_button")
                ) {
                    Icon(
                        Icons.Default.ContentPaste,
                        contentDescription = null,
                        tint = JudicialGold,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("በጽሁፍ ለጥፍ (Paste)", maxLines = 1)
                }
            }

            if (isImporting) {
                LinearProgressIndicator(
                    color = EmeraldTeal,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }
            if (!importStatus.isNullOrBlank()) {
                Text(
                    text = importStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = EmeraldTeal
                )
            }
        }
    }

    // 3. Search (with Voice-to-Text Mic), Semantic Smart Search & Case Type Filter Row
    OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchQueryChange,
        placeholder = { Text("በመዝገብ ቁጥር፣ በዳኛ ወይም በሕግ ሀሳብ ፈልግ (ወይም በ🎤 ይናገሩ)...") },
        leadingIcon = {
            Icon(Icons.Default.Search, contentDescription = "ፈልግ", tint = JudicialGold)
        },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (searchQuery.isNotEmpty() && !isRecordingVoiceSearch) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "አጽዳ", tint = CoralDanger)
                    }
                }
                IconButton(
                    onClick = {
                        if (isRecordingVoiceSearch) onStopVoiceSearch() else onStartVoiceSearch()
                    },
                    enabled = !isTranscribingAudio,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("archive_search_voice_mic_btn")
                ) {
                    when {
                        isTranscribingAudio -> CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = JudicialGold
                        )
                        isRecordingVoiceSearch -> Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "የድምፅ ፍለጋ አቁም",
                            tint = CoralDanger
                        )
                        else -> Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "በድምጽ በማህደር ፈልግ (Voice-to-Text)",
                            tint = EmeraldTeal
                        )
                    }
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = if (isRecordingVoiceSearch) CoralDanger else JudicialGold,
            unfocusedBorderColor = if (isRecordingVoiceSearch) CoralDanger else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("archive_search_input")
    )

    AnimatedVisibility(visible = isRecordingVoiceSearch || isTranscribingAudio) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isRecordingVoiceSearch) CoralDangerTint else DefendantBlueTint,
            border = BorderStroke(
                1.dp,
                if (isRecordingVoiceSearch) CoralDanger.copy(alpha = 0.7f) else DefendantBlue.copy(alpha = 0.7f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (isRecordingVoiceSearch) {
                    "🔴 በማህደር የሚፈለገውን ይናገሩ (${recordingDurationSec}s) — ሲጨርሱ ⏹ ይንኩ"
                } else {
                    "🎙️ ድምፁን ወደ የማህደር ፍለጋ ጽሁፍ በመቀየር ላይ..."
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (isRecordingVoiceSearch) CoralDanger else DefendantBlue,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onRunSmartSearch,
            enabled = !isSmartSearching && searchQuery.isNotBlank() && archivedCases.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(
                containerColor = DefendantBlueTint,
                contentColor = DefendantBlue
            ),
            border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.testTag("archive_smart_search_button")
        ) {
            if (isSmartSearching) {
                CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    strokeWidth = 2.dp,
                    color = DefendantBlue
                )
            } else {
                Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text("በትርጉም ፈልግ (Smart Search)", style = MaterialTheme.typography.labelMedium)
        }

        OutlinedButton(
            onClick = onMatchActiveCase,
            enabled = !isSmartSearching && archivedCases.isNotEmpty(),
            border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.testTag("archive_match_active_case_button")
        ) {
            Icon(
                imageVector = Icons.Default.CompareArrows,
                contentDescription = null,
                tint = EmeraldTeal,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("ከአሁኑ መዝገብ ጋር አዛምድ", color = EmeraldTeal, style = MaterialTheme.typography.labelMedium)
        }

        OutlinedButton(
            onClick = onOpenLegalSearchModal,
            border = BorderStroke(1.dp, JudicialGold.copy(alpha = 0.7f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.testTag("archive_open_legal_search_button")
        ) {
            Icon(
                imageVector = Icons.Default.Balance,
                contentDescription = null,
                tint = JudicialGold,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("ሰበር/ሕግ እና ኦንላይን ፍለጋ", color = JudicialGold, style = MaterialTheme.typography.labelMedium)
        }

        if (semanticSearchActive) {
            OutlinedButton(
                onClick = onClearSmartSearch,
                border = BorderStroke(1.dp, CoralDanger.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("archive_clear_smart_search_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = null,
                    tint = CoralDanger,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("ዝርዝር አጽዳ", color = CoralDanger, style = MaterialTheme.typography.labelMedium)
            }
        }
    }

    if (isSmartSearching) {
        LinearProgressIndicator(
            color = DefendantBlue,
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(3.dp))
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChipPill(
            label = "ሁሉም (${archivedCases.size})",
            selected = filterType == null,
            onClick = { onFilterTypeSelect(null) }
        )
        FilterChipPill(
            label = "ይግባኝ",
            selected = filterType == CaseType.APPEAL,
            onClick = { onFilterTypeSelect(CaseType.APPEAL) }
        )
        FilterChipPill(
            label = "ቀጥታ ክስ",
            selected = filterType == CaseType.DIRECT,
            onClick = { onFilterTypeSelect(CaseType.DIRECT) }
        )
        FilterChipPill(
            label = "ብይን",
            selected = filterType == CaseType.DECREE,
            onClick = { onFilterTypeSelect(CaseType.DECREE) }
        )
    }

    // 4. Archived Cases List
    if (filteredCases.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = if (semanticSearchActive) {
                        "ከጥያቄው ጋር ተዛማጅ መዝገብ አልተገኘም"
                    } else {
                        "በማህደር ውስጥ የተቀመጠ መዝገብ የለም"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (semanticSearchActive) {
                        "«ዝርዝር አጽዳ»ን በመጫን ወደ ሙሉ የማህደር ዝርዝር መመለስ ይችላሉ።"
                    } else {
                        "የቀድሞ ውሳኔዎችን (.txt, .docx, .pdf) ይጫኑ ወይም አዲስ ረቂቅ ወደ ማህደር ያስቀምጡ።"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = 560.dp)
                .testTag("archives_lazy_list"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(
                items = filteredCases,
                key = { it.id },
                contentType = { "archive_card" }
            ) { item ->
                val type = CaseType.fromName(item.caseType)
                val isSelected = item.id == selectedCaseId
                val match = if (semanticSearchActive) semanticMatches[item.id] else null
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) JudicialGoldTint else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = when {
                            isSelected -> JudicialGold
                            match != null -> DefendantBlue
                            else -> MaterialTheme.colorScheme.outline
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelectCase(item) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "የመ/ቁ ${item.fileNumber.ifBlank { "---" }} • ${type.amharicLabel}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = JudicialGold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (match != null) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = DefendantBlueTint,
                                        border = BorderStroke(1.dp, DefendantBlue)
                                    ) {
                                        Text(
                                            text = "${match.relevanceScore}% ተዛማጅ",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = DefendantBlue,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "${item.ethiopianDate} • ዳኞች: ${item.judgesText}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (match != null) {
                                Text(
                                    text = match.reasonAmharic,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                if (match.matchedConcepts.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        match.matchedConcepts.forEach { concept ->
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = EmeraldTealTint,
                                                border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.45f))
                                            ) {
                                                Text(
                                                    text = concept,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = EmeraldTeal,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (item.isStyleReference || item.grade == DraftGrade.EXCELLENT.name) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = EmeraldTealTint,
                                    border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = "የአጻጻፍ ስልት ናሙና (Style Reference)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldTeal,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        IconButton(onClick = { onDeleteCase(item.id) }) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "ሰርዝ",
                                tint = CoralDanger
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) JudicialGoldTint else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, if (selected) JudicialGold else MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) JudicialGold else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun ArchiveDetailPane(
    item: CaseEntity?,
    semanticMatch: SemanticArchiveMatch?,
    onToggleStyleReference: (CaseEntity) -> Unit,
    onLoadIntoWorkspace: (CaseEntity) -> Unit,
    onExportPdf: (CaseEntity) -> Unit,
    onExportWord: (CaseEntity) -> Unit,
    onOpenDocViewer: (DocViewerPayload) -> Unit
) {
    if (item == null) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier.padding(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "ለማንበብ ወይም ወደ PDF ለመቀየር ከግራ ዝርዝር ውስጥ አንድ መዝገብ ይምረጡ።",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val type = CaseType.fromName(item.caseType)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "የመ/ቁ ${item.fileNumber} • ${type.amharicLabel}",
                style = MaterialTheme.typography.titleLarge,
                color = JudicialGold
            )
            Text(
                text = "${item.ethiopianDate} • ዳኞች: ${item.judgesText} • (${item.sourceFormat})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (semanticMatch != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DefendantBlueTint,
                    border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "🧠 የAI ተዛማጅነት፡ ${semanticMatch.relevanceScore}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = DefendantBlue
                        )
                        Text(
                            text = semanticMatch.reasonAmharic,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onExportPdf(item) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = JudicialGold,
                        contentColor = ChamberMidnight
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("archive_export_pdf_button")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ወደ PDF ቀይር (Export Locked PDF)", fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { onExportWord(item) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DefendantBlueTint,
                        contentColor = DefendantBlue
                    ),
                    border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("archive_export_word_button")
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ወደ Word (.docx)", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = { onToggleStyleReference(item) },
                    border = BorderStroke(
                        1.dp,
                        if (item.isStyleReference) EmeraldTeal else MaterialTheme.colorScheme.outline
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = if (item.isStyleReference) Icons.Default.Star else Icons.Default.StarOutline,
                        contentDescription = null,
                        tint = if (item.isStyleReference) EmeraldTeal else JudicialGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (item.isStyleReference) "የስልት ናሙና ነው" else "የስልት ናሙና አድርግ")
                }

                OutlinedButton(
                    onClick = {
                        onOpenDocViewer(
                            DocViewerPayload(
                                title = "መ/ቁ ${item.fileNumber.ifBlank { "---" }} • ${type.amharicLabel} (${item.sourceFormat})",
                                subtitle = "${item.ethiopianDate} • ዳኞች: ${item.judgesText}",
                                bodyText = item.draftText,
                                caseEntity = item
                            )
                        )
                    },
                    border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MenuBook,
                        contentDescription = null,
                        tint = DefendantBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("በማንበቢያ ክፈት", color = DefendantBlue)
                }

                OutlinedButton(
                    onClick = { onLoadIntoWorkspace(item) },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("ወደ መሥሪያ ቦታ ክፈት")
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ChamberInputBg,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                SelectionContainer {
                    Text(
                        text = item.draftText,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = NotoSerifEthiopicFamily
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    }
}
