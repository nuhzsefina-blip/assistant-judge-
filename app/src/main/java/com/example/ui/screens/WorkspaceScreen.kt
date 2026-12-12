package com.example.ui.screens

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ai.NuhVoiceQueueState
import com.example.ai.NuhVoiceStatus
import com.example.data.AttachedDocumentFile
import com.example.data.CaseTriageResult
import com.example.data.CaseType
import com.example.data.DraftGrade
import com.example.ui.components.RedatDagnaVoicePanel
import com.example.ui.theme.ChamberInputBg
import com.example.ui.theme.ChamberMidnight
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.DefendantBlue
import com.example.ui.theme.DefendantBlueTint
import com.example.ui.theme.EmeraldTeal
import com.example.ui.theme.EmeraldTealTint
import com.example.ui.theme.JudicialGold
import com.example.ui.theme.JudicialGoldTint
import com.example.ui.theme.NotoSerifEthiopicFamily
import com.example.util.AudioPermissionHelper
import com.example.viewmodel.GenerationStatus
import com.example.viewmodel.VoiceRecordingTarget
import com.example.viewmodel.WorkspaceUiState
import java.io.File
import java.util.Locale

private val QUICK_CO_JUDGES = listOf(
    "ኑህ መሀመድ",
    "አብራሂም ረሺድ",
    "ቲማጅ አብዱልቃድር"
)

@Composable
fun WorkspaceScreen(
    state: WorkspaceUiState,
    generationStatus: GenerationStatus,
    archiveCount: Int,
    onNewCase: () -> Unit,
    onFileNumberChange: (String) -> Unit,
    onDateChange: (String) -> Unit,
    onCaseTypeSelect: (CaseType) -> Unit,
    onJudgesChange: (String) -> Unit,
    onToggleQuickJudge: (String) -> Unit,
    onPlaintiffNotesChange: (String) -> Unit,
    onDefendantNotesChange: (String) -> Unit,
    onJudgeDirectionChange: (String) -> Unit,
    onAddPlaintiffImages: (List<Uri>) -> Unit,
    onRemovePlaintiffImage: (String) -> Unit,
    onAddDefendantImages: (List<Uri>) -> Unit,
    onRemoveDefendantImage: (String) -> Unit,
    onAddPlaintiffDocs: (List<Uri>) -> Unit,
    onRemovePlaintiffDoc: (String) -> Unit,
    onAddDefendantDocs: (List<Uri>) -> Unit,
    onRemoveDefendantDoc: (String) -> Unit,
    isTriagingCase: Boolean,
    onRunTriageClick: () -> Unit,
    onApplyTriageCaseType: () -> Unit,
    onRunStep1Click: () -> Unit,
    onStep1ExtractionChange: (String) -> Unit,
    onStartDraftingClick: () -> Unit,
    onDiscussWithCompanionClick: () -> Unit,
    isRecordingAudio: Boolean,
    recordingDurationSec: Int,
    isTranscribingAudio: Boolean,
    onStartVoiceRecording: (VoiceRecordingTarget) -> Unit,
    onStopVoiceRecording: () -> Unit,
    onPickAudioToTranscribe: (Uri, VoiceRecordingTarget) -> Unit,
    onGradeSelect: (DraftGrade) -> Unit,
    onSaveToArchive: () -> Unit,
    onExportPdf: () -> Unit,
    onSendRefinement: (String) -> Unit,
    onOpenDocViewer: (DocViewerPayload) -> Unit,
    voiceStatus: NuhVoiceStatus = NuhVoiceStatus.IDLE,
    voiceQueueState: NuhVoiceQueueState = NuhVoiceQueueState(),
    voiceEngineError: String? = null,
    onStartVoiceReader: (text: String, sourceId: String, sourceTitle: String, startIndex: Int) -> Unit = { _, _, _, _ -> },
    onPauseVoiceReader: () -> Unit = {},
    onResumeVoiceReader: () -> Unit = {},
    onPreviousVoiceChunk: () -> Unit = {},
    onNextVoiceChunk: () -> Unit = {},
    onStopVoiceReader: () -> Unit = {},
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var zoomImagePath by remember { mutableStateOf<Pair<String, String>?>(null) }
    var selectedAudioTarget by remember { mutableStateOf(VoiceRecordingTarget.WORKSPACE_JUDGE_DIRECTION) }
    var pendingAudioPermissionTarget by remember { mutableStateOf<VoiceRecordingTarget?>(null) }

    val recordPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val tgt = pendingAudioPermissionTarget
        pendingAudioPermissionTarget = null
        if (granted && tgt != null) {
            onStartVoiceRecording(tgt)
        } else {
            onNotify("የማይክሮፎን ፈቃድ አልተሰጠም፤ ከስልኩ ቅንብር መፍቀድ ይችላሉ።")
        }
    }

    val audioFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onPickAudioToTranscribe(uri, selectedAudioTarget)
        }
    }

    fun launchVoiceDictation(target: VoiceRecordingTarget) {
        if (AudioPermissionHelper.hasRecordAudioPermission(context)) {
            onStartVoiceRecording(target)
        } else {
            pendingAudioPermissionTarget = target
            recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val plaintiffPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) onAddPlaintiffImages(uris)
    }

    val defendantPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) onAddDefendantImages(uris)
    }

    val plaintiffDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onAddPlaintiffDocs(uris)
    }

    val defendantDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onAddDefendantDocs(uris)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isSplitScreen = maxWidth >= 680.dp

        if (isSplitScreen) {
            // Samsung Galaxy Z Fold 7 Unfolded / Tablet Two-Pane Split Layout
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    WorkspaceInputColumn(
                        state = state,
                        generationStatus = generationStatus,
                        selectedAudioTarget = selectedAudioTarget,
                        isRecordingAudio = isRecordingAudio,
                        recordingDurationSec = recordingDurationSec,
                        isTranscribingAudio = isTranscribingAudio,
                        onSelectAudioTarget = { selectedAudioTarget = it },
                        onToggleRecording = {
                            if (isRecordingAudio) {
                                onStopVoiceRecording()
                            } else {
                                launchVoiceDictation(selectedAudioTarget)
                            }
                        },
                        onPickAudioFile = { audioFileLauncher.launch(arrayOf("audio/*")) },
                        onNewCase = onNewCase,
                        onFileNumberChange = onFileNumberChange,
                        onDateChange = onDateChange,
                        onCaseTypeSelect = onCaseTypeSelect,
                        onJudgesChange = onJudgesChange,
                        onToggleQuickJudge = onToggleQuickJudge,
                        onPlaintiffNotesChange = onPlaintiffNotesChange,
                        onDefendantNotesChange = onDefendantNotesChange,
                        onJudgeDirectionChange = onJudgeDirectionChange,
                        onPickPlaintiffPhotos = {
                            plaintiffPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRemovePlaintiffImage = onRemovePlaintiffImage,
                        onPickPlaintiffDocs = {
                            plaintiffDocPicker.launch(
                                arrayOf(
                                    "application/pdf",
                                    "text/plain",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                )
                            )
                        },
                        onRemovePlaintiffDoc = onRemovePlaintiffDoc,
                        onPickDefendantPhotos = {
                            defendantPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRemoveDefendantImage = onRemoveDefendantImage,
                        onPickDefendantDocs = {
                            defendantDocPicker.launch(
                                arrayOf(
                                    "application/pdf",
                                    "text/plain",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                )
                            )
                        },
                        onRemoveDefendantDoc = onRemoveDefendantDoc,
                        isTriagingCase = isTriagingCase,
                        onRunTriageClick = onRunTriageClick,
                        onApplyTriageCaseType = onApplyTriageCaseType,
                        onZoomImage = { path, title -> zoomImagePath = path to title },
                        onOpenDocViewer = onOpenDocViewer,
                        onRunStep1Click = onRunStep1Click,
                        onStartDraftingClick = onStartDraftingClick
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    WorkspaceOutputColumn(
                        state = state,
                        generationStatus = generationStatus,
                        archiveCount = archiveCount,
                        onStep1ExtractionChange = onStep1ExtractionChange,
                        onStartDraftingClick = onStartDraftingClick,
                        onDiscussWithCompanionClick = onDiscussWithCompanionClick,
                        onGradeSelect = onGradeSelect,
                        onSaveToArchive = onSaveToArchive,
                        onExportPdf = onExportPdf,
                        onSendRefinement = onSendRefinement,
                        voiceStatus = voiceStatus,
                        voiceQueueState = voiceQueueState,
                        voiceEngineError = voiceEngineError,
                        onStartVoiceReader = onStartVoiceReader,
                        onPauseVoiceReader = onPauseVoiceReader,
                        onResumeVoiceReader = onResumeVoiceReader,
                        onPreviousVoiceChunk = onPreviousVoiceChunk,
                        onNextVoiceChunk = onNextVoiceChunk,
                        onStopVoiceReader = onStopVoiceReader,
                        onNotify = onNotify
                    )
                }
            }
        } else {
            // Single-Screen / Folded Cover Screen Vertical Flow
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                WorkspaceInputColumn(
                    state = state,
                    generationStatus = generationStatus,
                    selectedAudioTarget = selectedAudioTarget,
                    isRecordingAudio = isRecordingAudio,
                    recordingDurationSec = recordingDurationSec,
                    isTranscribingAudio = isTranscribingAudio,
                    onSelectAudioTarget = { selectedAudioTarget = it },
                    onToggleRecording = {
                        if (isRecordingAudio) {
                            onStopVoiceRecording()
                        } else {
                            launchVoiceDictation(selectedAudioTarget)
                        }
                    },
                    onPickAudioFile = { audioFileLauncher.launch(arrayOf("audio/*")) },
                    onNewCase = onNewCase,
                    onFileNumberChange = onFileNumberChange,
                    onDateChange = onDateChange,
                    onCaseTypeSelect = onCaseTypeSelect,
                    onJudgesChange = onJudgesChange,
                    onToggleQuickJudge = onToggleQuickJudge,
                    onPlaintiffNotesChange = onPlaintiffNotesChange,
                    onDefendantNotesChange = onDefendantNotesChange,
                    onJudgeDirectionChange = onJudgeDirectionChange,
                    onPickPlaintiffPhotos = {
                        plaintiffPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onRemovePlaintiffImage = onRemovePlaintiffImage,
                    onPickPlaintiffDocs = {
                        plaintiffDocPicker.launch(
                            arrayOf(
                                "application/pdf",
                                "text/plain",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                            )
                        )
                    },
                    onRemovePlaintiffDoc = onRemovePlaintiffDoc,
                    onPickDefendantPhotos = {
                        defendantPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onRemoveDefendantImage = onRemoveDefendantImage,
                    onPickDefendantDocs = {
                        defendantDocPicker.launch(
                            arrayOf(
                                "application/pdf",
                                "text/plain",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                            )
                        )
                    },
                    onRemoveDefendantDoc = onRemoveDefendantDoc,
                    isTriagingCase = isTriagingCase,
                    onRunTriageClick = onRunTriageClick,
                    onApplyTriageCaseType = onApplyTriageCaseType,
                    onZoomImage = { path, title -> zoomImagePath = path to title },
                    onOpenDocViewer = onOpenDocViewer,
                    onRunStep1Click = onRunStep1Click,
                    onStartDraftingClick = onStartDraftingClick
                )

                WorkspaceOutputColumn(
                    state = state,
                    generationStatus = generationStatus,
                    archiveCount = archiveCount,
                    onStep1ExtractionChange = onStep1ExtractionChange,
                    onStartDraftingClick = onStartDraftingClick,
                    onDiscussWithCompanionClick = onDiscussWithCompanionClick,
                    onGradeSelect = onGradeSelect,
                    onSaveToArchive = onSaveToArchive,
                    onExportPdf = onExportPdf,
                    onSendRefinement = onSendRefinement,
                    voiceStatus = voiceStatus,
                    voiceQueueState = voiceQueueState,
                    voiceEngineError = voiceEngineError,
                    onStartVoiceReader = onStartVoiceReader,
                    onPauseVoiceReader = onPauseVoiceReader,
                    onResumeVoiceReader = onResumeVoiceReader,
                    onPreviousVoiceChunk = onPreviousVoiceChunk,
                    onNextVoiceChunk = onNextVoiceChunk,
                    onStopVoiceReader = onStopVoiceReader,
                    onNotify = onNotify
                )
            }
        }
    }

    zoomImagePath?.let { (path, title) ->
        ImagePreviewDialog(
            imagePath = path,
            title = title,
            onDismiss = { zoomImagePath = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkspaceInputColumn(
    state: WorkspaceUiState,
    generationStatus: GenerationStatus,
    selectedAudioTarget: VoiceRecordingTarget,
    isRecordingAudio: Boolean,
    recordingDurationSec: Int,
    isTranscribingAudio: Boolean,
    onSelectAudioTarget: (VoiceRecordingTarget) -> Unit,
    onToggleRecording: () -> Unit,
    onPickAudioFile: () -> Unit,
    onNewCase: () -> Unit,
    onFileNumberChange: (String) -> Unit,
    onDateChange: (String) -> Unit,
    onCaseTypeSelect: (CaseType) -> Unit,
    onJudgesChange: (String) -> Unit,
    onToggleQuickJudge: (String) -> Unit,
    onPlaintiffNotesChange: (String) -> Unit,
    onDefendantNotesChange: (String) -> Unit,
    onJudgeDirectionChange: (String) -> Unit,
    onPickPlaintiffPhotos: () -> Unit,
    onRemovePlaintiffImage: (String) -> Unit,
    onPickPlaintiffDocs: () -> Unit,
    onRemovePlaintiffDoc: (String) -> Unit,
    onPickDefendantPhotos: () -> Unit,
    onRemoveDefendantImage: (String) -> Unit,
    onPickDefendantDocs: () -> Unit,
    onRemoveDefendantDoc: (String) -> Unit,
    isTriagingCase: Boolean,
    onRunTriageClick: () -> Unit,
    onApplyTriageCaseType: () -> Unit,
    onZoomImage: (String, String) -> Unit,
    onOpenDocViewer: (DocViewerPayload) -> Unit,
    onRunStep1Click: () -> Unit,
    onStartDraftingClick: () -> Unit
) {
    val isBusy = generationStatus is GenerationStatus.RunningStep1 ||
        generationStatus is GenerationStatus.RunningStep2

    // 1. Metadata Card (የመዝገብ መረጃዎች)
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "የመዝገብ መረጃዎች",
                    style = MaterialTheme.typography.titleLarge,
                    color = JudicialGold
                )

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(onClick = onNewCase)
                        .testTag("new_case_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NoteAdd,
                            contentDescription = null,
                            tint = EmeraldTeal,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "አዲስ መዝገብ",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldTeal
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = state.fileNumber,
                    onValueChange = onFileNumberChange,
                    label = { Text("የመዝገብ ቁጥር (ለምሳሌ 31513)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = JudicialGold,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("file_number_input")
                )

                OutlinedTextField(
                    value = state.ethiopianDate,
                    onValueChange = onDateChange,
                    label = { Text("ቀን (በኢ.አ)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = JudicialGold,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ethiopian_date_input")
                )
            }

            Text(
                text = "የመዝገቡ ዓይነት (የግዴታ ምርጫ)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CaseType.entries.forEach { type ->
                    val selected = state.caseType == type
                    val label = if (type == CaseType.DECREE) {
                        "ብይን (የመጀመሪያ ደረጃ መቃወሚያ)"
                    } else {
                        type.amharicLabel
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) JudicialGoldTint else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) JudicialGold else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onCaseTypeSelect(type) }
                            .testTag("case_type_${type.name.lowercase()}")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) JudicialGold else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = state.judgesText,
                onValueChange = onJudgesChange,
                label = { Text("ዳኛ / ዳኞች") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = JudicialGold,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("judges_input")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "ተጨማሪ ዳኞች:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .padding(end = 2.dp)
                )
                QUICK_CO_JUDGES.forEach { judge ->
                    val active = state.judgesText.contains(judge)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) EmeraldTealTint else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (active) EmeraldTeal else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onToggleQuickJudge(judge) }
                    ) {
                        Text(
                            text = judge,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) EmeraldTeal else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = state.judgeDirection,
                onValueChange = onJudgeDirectionChange,
                label = { Text("የዳኛው የግል የዳኝነት አቋም / ማስታወሻ (አማራጭ)") },
                placeholder = { Text("ለምሳሌ፡ የውሉ ሕጋዊነት ላይ አተኩር፣ የ244 መቃወሚያውን መጀመሪያ መርምር...") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = JudicialGold,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("judge_direction_input")
            )

            // Compact Voice Dictation & Audio-to-Text Bar inside Metadata Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ChamberInputBg,
                border = BorderStroke(
                    1.dp,
                    if (isRecordingAudio) CoralDanger else EmeraldTeal.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "🎙️ ድምፅ ወደ ጽሁፍ (Voice Dictation / Audio → Text):",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldTeal
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            VoiceRecordingTarget.WORKSPACE_JUDGE_DIRECTION to "ለዳኛው መመሪያ",
                            VoiceRecordingTarget.WORKSPACE_PLAINTIFF_NOTES to "ለከሳሽ ማስታወሻ",
                            VoiceRecordingTarget.WORKSPACE_DEFENDANT_NOTES to "ለተከሳሽ ማስታወሻ"
                        ).forEach { (tgt, label) ->
                            val selected = selectedAudioTarget == tgt
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) JudicialGoldTint else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) JudicialGold else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectAudioTarget(tgt) }
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) JudicialGold else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onToggleRecording,
                            enabled = !isTranscribingAudio,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isRecordingAudio) CoralDanger else DefendantBlueTint,
                                contentColor = if (isRecordingAudio) ChamberMidnight else DefendantBlue
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (isRecordingAudio) CoralDanger else DefendantBlue.copy(alpha = 0.6f)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("workspace_voice_dictate_button")
                        ) {
                            Icon(
                                imageVector = if (isRecordingAudio) Icons.Default.Stop else Icons.Default.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            val timer = String.format(
                                Locale.US,
                                "%02d:%02d",
                                recordingDurationSec / 60,
                                recordingDurationSec % 60
                            )
                            Text(
                                text = when {
                                    isRecordingAudio -> "አቁምና ገልብጥ ($timer)"
                                    isTranscribingAudio -> "እየተገለበጠ ነው..."
                                    else -> "በድምፅ ተናገር"
                                },
                                style = MaterialTheme.typography.labelMedium
                            )
                        }

                        OutlinedButton(
                            onClick = onPickAudioFile,
                            enabled = !isRecordingAudio && !isTranscribingAudio,
                            border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("workspace_pick_audio_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AudioFile,
                                contentDescription = null,
                                tint = EmeraldTeal,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ድምፅ ፋይል ቀይር",
                                color = EmeraldTeal,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    if (isTranscribingAudio) {
                        LinearProgressIndicator(
                            color = EmeraldTeal,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    // 2. Plaintiff / Appellant Photos & Documents Card
    PartyEvidenceCard(
        title = if (state.caseType == CaseType.APPEAL) {
            "1. የይግባኝ ባይ ቅሬታ/ክስ ፎቶዎች እና ሰነዶች"
        } else {
            "1. የከሳሽ / ይግባኝ ባይ ክስ ፎቶዎች እና ሰነዶች"
        },
        subtitle = "Photos & Files (PDF / DOCX / TXT)",
        accentColor = EmeraldTeal,
        buttonContainerColor = EmeraldTealTint,
        imagePaths = state.plaintiffImagePaths,
        attachedDocs = state.plaintiffDocs,
        notesValue = state.plaintiffNotes,
        notesPlaceholder = "አማራጭ የከሳሽ ክስ ማስታወሻ ወይም ማጠቃለያ...",
        testTagPrefix = "plaintiff",
        onPickPhotos = onPickPlaintiffPhotos,
        onRemovePhoto = onRemovePlaintiffImage,
        onPickDocs = onPickPlaintiffDocs,
        onRemoveDoc = onRemovePlaintiffDoc,
        onNotesChange = onPlaintiffNotesChange,
        onZoomPhoto = { path -> onZoomImage(path, "የከሳሽ / ይግባኝ ባይ ሰነድ") },
        onOpenDoc = { doc ->
            onOpenDocViewer(
                DocViewerPayload(
                    title = doc.fileName,
                    subtitle = "የከሳሽ / ይግባኝ ባይ ሰነድ",
                    bodyText = doc.extractedText
                )
            )
        }
    )

    // 3. Defendant / Respondent Photos & Documents Card
    PartyEvidenceCard(
        title = if (state.caseType == CaseType.APPEAL) {
            "2. የመልስ ሰጪ መልስ ፎቶዎች እና ሰነዶች"
        } else {
            "2. የተከሳሽ / መልስ ሰጪ መልስ ፎቶዎች እና ሰነዶች"
        },
        subtitle = "Photos & Files (PDF / DOCX / TXT)",
        accentColor = DefendantBlue,
        buttonContainerColor = DefendantBlueTint,
        imagePaths = state.defendantImagePaths,
        attachedDocs = state.defendantDocs,
        notesValue = state.defendantNotes,
        notesPlaceholder = "አማራጭ የተከሳሽ መልስ ወይም መቃወሚያ ማስታወሻ...",
        testTagPrefix = "defendant",
        onPickPhotos = onPickDefendantPhotos,
        onRemovePhoto = onRemoveDefendantImage,
        onPickDocs = onPickDefendantDocs,
        onRemoveDoc = onRemoveDefendantDoc,
        onNotesChange = onDefendantNotesChange,
        onZoomPhoto = { path -> onZoomImage(path, "የተከሳሽ / መልስ ሰጪ ሰነድ") },
        onOpenDoc = { doc ->
            onOpenDocViewer(
                DocViewerPayload(
                    title = doc.fileName,
                    subtitle = "የተከሳሽ / መልስ ሰጪ ሰነድ",
                    bodyText = doc.extractedText
                )
            )
        }
    )

    // 3.5 Calibrated Case Triage & Decision Readiness Card (Sort, Score & Decide)
    CaseTriageSection(
        currentCaseType = state.caseType,
        triageResult = state.triageResult,
        isTriaging = isTriagingCase,
        onRunTriage = onRunTriageClick,
        onApplyRecommendedType = onApplyTriageCaseType
    )

    // 4. Primary Gold Action Button (Step 1 Extraction & Issue Framing First)
    Button(
        onClick = onRunStep1Click,
        enabled = !isBusy,
        colors = ButtonDefaults.buttonColors(
            containerColor = JudicialGold,
            contentColor = ChamberMidnight,
            disabledContainerColor = JudicialGold.copy(alpha = 0.55f),
            disabledContentColor = ChamberMidnight
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag("generate_judgment_button")
    ) {
        if (isBusy) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.5.dp,
                color = ChamberMidnight
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (generationStatus is GenerationStatus.RunningStep1) {
                    "ደረጃ 1/2፡ ጭብጥና ማጠቃለያ እየተዘጋጀ ነው..."
                } else {
                    "ደረጃ 2/2፡ ጥልቅ ውሳኔ/ብይን እየተጻፈ ነው..."
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        } else {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (state.step1Extraction.isNotBlank()) {
                    "1. ጭብጥና ማጠቃለያውን እንደገና አውጣ"
                } else {
                    "1. የክርክሩን ጭብጥና ማጠቃለያ (Summary) አውጣ"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }

    // Two-step live progress, awaiting-approval notice, or error card
    when (generationStatus) {
        is GenerationStatus.RunningStep1 -> {
            StepProgressBanner(
                stepLabel = generationStatus.progressLabel,
                accent = EmeraldTeal
            )
        }

        GenerationStatus.AwaitingApproval -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = EmeraldTealTint,
                border = BorderStroke(1.dp, EmeraldTeal),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "✓ የክርክሩ ጭብጥና ማጠቃለያ ተዘጋጅቷል። መርምረው ካረጋገጡ በኋላ «ውሳኔ ወይም ብይኑን ጀምር» የሚለውን ቁልፍ ይጫኑ።",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmeraldTeal,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        is GenerationStatus.RunningStep2 -> {
            StepProgressBanner(
                stepLabel = generationStatus.progressLabel,
                accent = JudicialGold
            )
        }

        is GenerationStatus.Refining -> {
            StepProgressBanner(
                stepLabel = generationStatus.progressLabel,
                accent = DefendantBlue
            )
        }

        is GenerationStatus.Error -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CoralDanger.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, CoralDanger),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = generationStatus.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoralDanger,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            if (state.step1Extraction.isBlank()) {
                                onRunStep1Click()
                            } else {
                                onStartDraftingClick()
                            }
                        },
                        border = BorderStroke(1.dp, CoralDanger)
                    ) {
                        Text("ድገም", color = CoralDanger)
                    }
                }
            }
        }

        GenerationStatus.Idle -> Unit
    }
}

@Composable
private fun StepProgressBanner(stepLabel: String, accent: Color) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stepLabel,
                style = MaterialTheme.typography.labelLarge,
                color = accent
            )
            LinearProgressIndicator(
                color = accent,
                trackColor = accent.copy(alpha = 0.2f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CaseTriageSection(
    currentCaseType: CaseType,
    triageResult: CaseTriageResult?,
    isTriaging: Boolean,
    onRunTriage: () -> Unit,
    onApplyRecommendedType: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.FactCheck,
                        contentDescription = null,
                        tint = DefendantBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "የመዝገብ ፍተሻ፣ ምደባና ዝግጁነት (Sort, Score & Decide)",
                            style = MaterialTheme.typography.titleSmall,
                            color = DefendantBlue
                        )
                        Text(
                            text = "መዝገቡን ከ0-100 ይመዝናል፣ ተገቢውን ዓይነት ይጠቁማል፣ የጎደሉ ሰነዶችን ያሳያል።",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onRunTriage,
                enabled = !isTriaging,
                border = BorderStroke(1.dp, DefendantBlue),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("run_case_triage_button")
            ) {
                if (isTriaging) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = DefendantBlue
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("መዝገቡ እየተፈተሸና ደረጃ እየተሰጠው ነው...", color = DefendantBlue)
                } else {
                    Icon(Icons.Default.FactCheck, contentDescription = null, tint = DefendantBlue, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (triageResult == null) "መዝገቡን መዝንና ፍተሻ አድርግ" else "መዝገቡን እንደገና መዝን",
                        color = DefendantBlue,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (triageResult != null) {
                val scoreColor = when {
                    triageResult.readinessScore >= 75 -> EmeraldTeal
                    triageResult.readinessScore >= 50 -> JudicialGold
                    else -> CoralDanger
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ChamberInputBg,
                    border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("case_triage_result_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = scoreColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, scoreColor)
                            ) {
                                Text(
                                    text = "ዝግጁነት: ${triageResult.readinessScore}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = scoreColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = JudicialGoldTint,
                                border = BorderStroke(1.dp, JudicialGold.copy(alpha = 0.6f))
                            ) {
                                Text(
                                    text = "${triageResult.legalDomain} • ${triageResult.urgencyLevel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = JudicialGold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Text(
                            text = "${triageResult.decisionLabel} — ${triageResult.summaryReason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        if (triageResult.recommendedCaseType != currentCaseType) {
                            OutlinedButton(
                                onClick = onApplyRecommendedType,
                                border = BorderStroke(1.dp, JudicialGold),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("apply_triage_case_type_button")
                            ) {
                                Text(
                                    text = "የሚመከር ዓይነት፡ ${triageResult.recommendedCaseType.amharicLabel} (ቀይር)",
                                    color = JudicialGold,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        triageResult.checklist.forEach { item ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (item.passed) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = if (item.passed) EmeraldTeal else JudicialGold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    if (item.note.isNotBlank()) {
                                        Text(
                                            text = item.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (triageResult.missingItems.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                            Text(
                                text = "ትኩረት / የጎደሉ መረጃዎች:",
                                style = MaterialTheme.typography.labelMedium,
                                color = CoralDanger
                            )
                            triageResult.missingItems.forEach { missing ->
                                Text(
                                    text = "• $missing",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CoralDanger
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartyEvidenceCard(
    title: String,
    subtitle: String,
    accentColor: Color,
    buttonContainerColor: Color,
    imagePaths: List<String>,
    attachedDocs: List<AttachedDocumentFile>,
    notesValue: String,
    notesPlaceholder: String,
    testTagPrefix: String,
    onPickPhotos: () -> Unit,
    onRemovePhoto: (String) -> Unit,
    onPickDocs: () -> Unit,
    onRemoveDoc: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onZoomPhoto: (String) -> Unit,
    onOpenDoc: (AttachedDocumentFile) -> Unit
) {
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = accentColor
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = buttonContainerColor,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(onClick = onPickPhotos)
                            .testTag("${testTagPrefix}_pick_photos_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = "ፎቶ ምረጥ",
                                tint = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "ፎቶዎች (${imagePaths.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = accentColor
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(onClick = onPickDocs)
                            .testTag("${testTagPrefix}_pick_docs_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AttachFile,
                                contentDescription = "ሰነድ/PDF ጫን",
                                tint = accentColor,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "ሰነድ/PDF (${attachedDocs.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = accentColor
                            )
                        }
                    }
                }
            }

            if (imagePaths.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    imagePaths.forEachIndexed { index, path ->
                        Box(
                            modifier = Modifier
                                .size(width = 88.dp, height = 108.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                .clickable { onZoomPhoto(path) }
                        ) {
                            AsyncImage(
                                model = File(path),
                                contentDescription = "ገጽ ${index + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = ChamberMidnight.copy(alpha = 0.78f),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(4.dp)
                            ) {
                                Text(
                                    text = "ገጽ ${index + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = ChamberMidnight.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(24.dp)
                                    .clickable { onRemovePhoto(path) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "ፎቶ አስወግድ",
                                        tint = CoralDanger,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (attachedDocs.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    attachedDocs.forEach { doc ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ChamberInputBg,
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onOpenDoc(doc) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (doc.isPdf) Icons.Default.PictureAsPdf else Icons.Default.Description,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = buildString {
                                        append(doc.fileName)
                                        if (doc.isPdf && doc.pageCountEstimate > 0) {
                                            append(" (${doc.pageCountEstimate}ገ)")
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "ሰነድ አስወግድ",
                                    tint = CoralDanger,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onRemoveDoc(doc.id) }
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notesValue,
                onValueChange = onNotesChange,
                placeholder = { Text(notesPlaceholder) },
                minLines = 2,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_notes_input")
            )
        }
    }
}

@Composable
private fun WorkspaceOutputColumn(
    state: WorkspaceUiState,
    generationStatus: GenerationStatus,
    archiveCount: Int,
    onStep1ExtractionChange: (String) -> Unit,
    onStartDraftingClick: () -> Unit,
    onDiscussWithCompanionClick: () -> Unit,
    onGradeSelect: (DraftGrade) -> Unit,
    onSaveToArchive: () -> Unit,
    onExportPdf: () -> Unit,
    onSendRefinement: (String) -> Unit,
    voiceStatus: NuhVoiceStatus,
    voiceQueueState: NuhVoiceQueueState,
    voiceEngineError: String?,
    onStartVoiceReader: (text: String, sourceId: String, sourceTitle: String, startIndex: Int) -> Unit,
    onPauseVoiceReader: () -> Unit,
    onResumeVoiceReader: () -> Unit,
    onPreviousVoiceChunk: () -> Unit,
    onNextVoiceChunk: () -> Unit,
    onStopVoiceReader: () -> Unit,
    onNotify: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var isEditingStep1 by remember { mutableStateOf(false) }
    var showStep1VoiceReader by remember { mutableStateOf(false) }
    var showDraftVoiceReader by remember { mutableStateOf(false) }
    var chatExpanded by remember { mutableStateOf(state.chatMessages.isNotEmpty()) }
    var chatInput by remember { mutableStateOf("") }

    val step1VoiceSourceId = "workspace_step1_${state.caseId}"
    val draftVoiceSourceId = "workspace_draft_${state.caseId}"
    val isStep1VoiceActive = voiceQueueState.sourceId == step1VoiceSourceId && voiceQueueState.totalChunks > 0
    val isDraftVoiceActive = voiceQueueState.sourceId == draftVoiceSourceId && voiceQueueState.totalChunks > 0

    val isBusy = generationStatus is GenerationStatus.RunningStep1 ||
        generationStatus is GenerationStatus.RunningStep2

    val showStep1Card = generationStatus is GenerationStatus.RunningStep1 ||
        generationStatus is GenerationStatus.AwaitingApproval ||
        state.step1Extraction.isNotBlank()

    // Step 1 Summary & Framed Issues Approval Card
    if (showStep1Card) {
        val awaitingJudgeDecision = generationStatus is GenerationStatus.AwaitingApproval ||
            (state.step1Extraction.isNotBlank() && state.draftText.isBlank() && !isBusy)

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = if (awaitingJudgeDecision) 1.6.dp else 1.dp,
                color = if (awaitingJudgeDecision) EmeraldTeal else MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("step1_summary_review_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "1. የክርክሩ ጭብጥና ማጠቃለያ (Summary)",
                            style = MaterialTheme.typography.titleMedium,
                            color = EmeraldTeal
                        )
                        Text(
                            text = when {
                                generationStatus is GenerationStatus.RunningStep1 ->
                                    "ከፎቶዎቹ ላይ ጭብጦችና ፍሬ ነገር እየተለዩ ነው..."
                                awaitingJudgeDecision ->
                                    "የዳኛው ፈቃድ ይጠበቃል — መርምረው ውሳኔ/ብይኑን ያስጀምሩ"
                                else ->
                                    "የጸደቀ የመዝገብ ማጠቃለያና ጭብጦች"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (awaitingJudgeDecision) JudicialGold else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (state.step1Extraction.isNotBlank() && generationStatus !is GenerationStatus.RunningStep1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (showStep1VoiceReader || isStep1VoiceActive) DefendantBlueTint else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (showStep1VoiceReader || isStep1VoiceActive) DefendantBlue else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showStep1VoiceReader = !showStep1VoiceReader }
                                    .testTag("toggle_step1_voice_reader_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.RecordVoiceOver,
                                        contentDescription = "በድምፅ አንብብ",
                                        tint = if (showStep1VoiceReader || isStep1VoiceActive) DefendantBlue else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "አንብብ",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (showStep1VoiceReader || isStep1VoiceActive) DefendantBlue else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isEditingStep1) JudicialGoldTint else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (isEditingStep1) JudicialGold else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { isEditingStep1 = !isEditingStep1 }
                                    .testTag("toggle_edit_step1_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isEditingStep1) Icons.Default.Visibility else Icons.Default.Edit,
                                        contentDescription = null,
                                        tint = if (isEditingStep1) JudicialGold else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (isEditingStep1) "ንባብ" else "አስተካክል",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isEditingStep1) JudicialGold else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                val step1TextToShow = if (generationStatus is GenerationStatus.RunningStep1) {
                    generationStatus.liveText
                } else {
                    state.step1Extraction
                }

                if (isEditingStep1 && generationStatus !is GenerationStatus.RunningStep1) {
                    OutlinedTextField(
                        value = state.step1Extraction,
                        onValueChange = onStep1ExtractionChange,
                        label = { Text("ጭብጦችንና ማጠቃለያውን እዚህ ማስተካከል ይችላሉ") },
                        minLines = 6,
                        maxLines = 16,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldTeal,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("step1_extraction_editor")
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ChamberInputBg,
                        border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (step1TextToShow.isBlank()) {
                            Text(
                                text = "ከቀረቡት ሰነዶች ፍሬ ነገርና ጭብጦች እየተነበቡ ነው...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        } else {
                            SelectionContainer {
                                Text(
                                    text = step1TextToShow,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = NotoSerifEthiopicFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }
                }

                if (state.step1Extraction.isNotBlank() && generationStatus !is GenerationStatus.RunningStep1) {
                    Button(
                        onClick = {
                            isEditingStep1 = false
                            onStartDraftingClick()
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialGold,
                            contentColor = ChamberMidnight,
                            disabledContainerColor = JudicialGold.copy(alpha = 0.55f),
                            disabledContentColor = ChamberMidnight
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("start_drafting_step2_button")
                    ) {
                        if (generationStatus is GenerationStatus.RunningStep2) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.5.dp,
                                color = ChamberMidnight
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "ደረጃ 2/2፡ ውሳኔ/ብይኑ እየተጻፈ ነው...",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Gavel,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "ውሳኔ ወይም ብይኑን ጀምር",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onDiscussWithCompanionClick,
                        border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("discuss_step1_with_companion_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Forum,
                            contentDescription = null,
                            tint = DefendantBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "በዚህ ጭብጥ ከወዳጄ Gemini ጋር ተወያይ",
                            color = DefendantBlue,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    AnimatedVisibility(visible = showStep1VoiceReader || isStep1VoiceActive) {
                        RedatDagnaVoicePanel(
                            sourceId = step1VoiceSourceId,
                            text = state.step1Extraction,
                            voiceStatus = voiceStatus,
                            queueState = voiceQueueState,
                            errorMessage = voiceEngineError,
                            onPlayFromChunk = { chunkIdx ->
                                onStartVoiceReader(
                                    state.step1Extraction,
                                    step1VoiceSourceId,
                                    "1. የክርክሩ ጭብጥና ማጠቃለያ (Charon)",
                                    chunkIdx
                                )
                            },
                            onPause = onPauseVoiceReader,
                            onResume = onResumeVoiceReader,
                            onPrevious = onPreviousVoiceChunk,
                            onNext = onNextVoiceChunk,
                            onStop = onStopVoiceReader,
                            title = "የክርክሩ ማጠቃለያ አንባቢ (Charon)",
                            testTagPrefix = "step1_voice_panel"
                        )
                    }
                }
            }
        }
    }

    // Draft Output Card (የተዘጋጀ ውሳኔ / ብይን ረቂቅ)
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "የተዘጋጀ ውሳኔ / ብይን ረቂቅ",
                        style = MaterialTheme.typography.titleLarge,
                        color = JudicialGold
                    )
                    Text(
                        text = "${state.caseType.amharicLabel} • መ/ቁ ${state.fileNumber.ifBlank { "---" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val displayText = if (generationStatus is GenerationStatus.RunningStep2 && generationStatus.liveText.isNotBlank()) {
                generationStatus.liveText
            } else {
                state.draftText
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ChamberInputBg,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (displayText.isBlank()) {
                    Text(
                        text = if (state.step1Extraction.isBlank()) {
                            "የከሳሽና የተከሳሽ ፎቶዎችን ከመረጡ በኋላ መጀመሪያ «1. የክርክሩን ጭብጥና ማጠቃለያ አውጣ» ይጫኑ። ከዚያም ጭብጡን መርምረው ሲፈቅዱ («ውሳኔ ወይም ብይኑን ጀምር») ረቂቁ ይዘጋጃል።"
                        } else {
                            "ከላይ የቀረበውን የክርክሩን ጭብጥና ማጠቃለያ ከመረመሩ በኋላ «ውሳኔ ወይም ብይኑን ጀምር» የሚለውን ቁልፍ ሲጫኑ ጥልቅ የውሳኔ/ብይን ረቂቅ እዚህ ይቀርባል።"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                } else {
                    SelectionContainer {
                        Text(
                            text = displayText,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = NotoSerifEthiopicFamily
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            if (state.draftText.isNotBlank()) {
                // Action Buttons Row: Voice Reader, Copy, Save to Archive, Export PDF
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showDraftVoiceReader = !showDraftVoiceReader },
                        border = BorderStroke(
                            1.dp,
                            if (showDraftVoiceReader || isDraftVoiceActive) DefendantBlue else DefendantBlue.copy(alpha = 0.55f)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("toggle_draft_voice_reader_button")
                    ) {
                        Icon(
                            Icons.Default.RecordVoiceOver,
                            contentDescription = "ረቂቁን በድምፅ አንብብ",
                            tint = DefendantBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (showDraftVoiceReader || isDraftVoiceActive) "አንባቢ ክፍት ነው" else "በድምፅ አንብብ",
                            color = DefendantBlue
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(state.draftText))
                            onNotify("ረቂቁ ወደ Clipboard ተቀድቷል።")
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ቅዳ")
                    }

                    Button(
                        onClick = onSaveToArchive,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldTealTint,
                            contentColor = EmeraldTeal
                        ),
                        border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("save_to_archive_button")
                    ) {
                        Icon(
                            imageVector = if (state.isSavedToArchive) Icons.Default.Check else Icons.Default.Archive,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (state.isSavedToArchive) "ተቀምጧል" else "ወደ ማህደር አስቀምጥ")
                    }

                    Button(
                        onClick = onExportPdf,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialGoldTint,
                            contentColor = JudicialGold
                        ),
                        border = BorderStroke(1.dp, JudicialGold.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("export_draft_pdf_button")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ወደ PDF ቀይር")
                    }
                }

                AnimatedVisibility(visible = showDraftVoiceReader || isDraftVoiceActive) {
                    RedatDagnaVoicePanel(
                        sourceId = draftVoiceSourceId,
                        text = state.draftText,
                        voiceStatus = voiceStatus,
                        queueState = voiceQueueState,
                        errorMessage = voiceEngineError,
                        onPlayFromChunk = { chunkIdx ->
                            onStartVoiceReader(
                                state.draftText,
                                draftVoiceSourceId,
                                "ረዳት ዳኛ — የረቂቅ አንባቢ (Charon)",
                                chunkIdx
                            )
                        },
                        onPause = onPauseVoiceReader,
                        onResume = onResumeVoiceReader,
                        onPrevious = onPreviousVoiceChunk,
                        onNext = onNextVoiceChunk,
                        onStop = onStopVoiceReader,
                        title = "ረዳት ዳኛ — የትንታኔና የረቂቅ አንባቢ (Charon)",
                        testTagPrefix = "draft_voice_panel"
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                // 3-Tier Grading Bar
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "የረቂቅ ጥራት መመዘኛ (ለማህደር ስልት መማሪያ):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GradeChip(
                            label = "ዝቅተኛ",
                            selected = state.grade == DraftGrade.BAD,
                            accent = CoralDanger,
                            icon = Icons.Default.ThumbDown,
                            modifier = Modifier.weight(1f),
                            onClick = { onGradeSelect(DraftGrade.BAD) }
                        )
                        GradeChip(
                            label = "ጥሩ",
                            selected = state.grade == DraftGrade.GOOD,
                            accent = DefendantBlue,
                            icon = Icons.Default.ThumbUp,
                            modifier = Modifier.weight(1f),
                            onClick = { onGradeSelect(DraftGrade.GOOD) }
                        )
                        GradeChip(
                            label = "እጅግ በጣም ጥሩ",
                            selected = state.grade == DraftGrade.EXCELLENT,
                            accent = EmeraldTeal,
                            icon = Icons.Default.WorkspacePremium,
                            modifier = Modifier.weight(1.3f),
                            onClick = { onGradeSelect(DraftGrade.EXCELLENT) }
                        )
                    }
                }
            }
        }
    }

    // Companion & Refinement Chat Card (ወዳጅ እና ረዳት ዳኛዬ Gemini)
    val gradientBorder = Brush.horizontalGradient(
        colors = listOf(DefendantBlue, EmeraldTeal, JudicialGold)
    )
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, gradientBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { chatExpanded = !chatExpanded }
                    .testTag("refinement_chat_header"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = DefendantBlue,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ወዳጅ እና ረዳት ዳኛዬ Gemini",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "ከ $archiveCount የፍርድ ቤት መዝገቦችና የሕግ ውይይቶች ጋር",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldTeal
                    )
                }
                Icon(
                    imageVector = if (chatExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = "ክፈት / ዝጋ",
                    tint = JudicialGold
                )
            }

            AnimatedVisibility(visible = chatExpanded) {
                Column(
                    modifier = Modifier.padding(top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "የውይይት ማሻሻያ — አንድ አንቀጽ፣ የሕግ አንቀጽ ወይም የውሳኔ ትዕዛዝ ለማስተካከል ይጠይቁ፡",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "የሕግ ትንተናውን አጥልቅ",
                            "የሰበር አስገዳጅ ውሳኔ ጨምር",
                            "የወጪና ኪሳራ ትዕዛዙን አስተካክል"
                        ).forEach { suggestion ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSendRefinement(suggestion) }
                            ) {
                                Text(
                                    text = suggestion,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    state.chatMessages.forEach { msg ->
                        val isUser = msg.role == "user"
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isUser) JudicialGoldTint else EmeraldTealTint,
                            border = BorderStroke(
                                1.dp,
                                if (isUser) JudicialGold.copy(alpha = 0.4f) else EmeraldTeal.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = (if (isUser) "ዳኛ: " else "ረዳት: ") + msg.content,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = chatInput,
                            onValueChange = { chatInput = it },
                            placeholder = { Text("ማሻሻያ ይጻፉ (ለምሳሌ፡ አንቀጽ 3 ላይ...") },
                            singleLine = false,
                            maxLines = 3,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("refinement_chat_input")
                        )

                        IconButton(
                            onClick = {
                                if (chatInput.isNotBlank()) {
                                    onSendRefinement(chatInput)
                                    chatInput = ""
                                }
                            },
                            enabled = generationStatus !is GenerationStatus.Refining && chatInput.isNotBlank(),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(JudicialGold)
                                .testTag("refinement_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "ላክ",
                                tint = ChamberMidnight
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeChip(
    label: String,
    selected: Boolean,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outline),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
