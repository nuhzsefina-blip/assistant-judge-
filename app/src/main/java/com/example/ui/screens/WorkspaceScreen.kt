package com.example.ui.screens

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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.CaseType
import com.example.data.DraftGrade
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
import com.example.viewmodel.GenerationStatus
import com.example.viewmodel.WorkspaceUiState
import java.io.File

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
    onGenerateClick: () -> Unit,
    onGradeSelect: (DraftGrade) -> Unit,
    onSaveToArchive: () -> Unit,
    onExportPdf: () -> Unit,
    onSendRefinement: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    var zoomImagePath by remember { mutableStateOf<Pair<String, String>?>(null) }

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
                        onPickDefendantPhotos = {
                            defendantPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRemoveDefendantImage = onRemoveDefendantImage,
                        onZoomImage = { path, title -> zoomImagePath = path to title },
                        onGenerateClick = onGenerateClick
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
                        onGradeSelect = onGradeSelect,
                        onSaveToArchive = onSaveToArchive,
                        onExportPdf = onExportPdf,
                        onSendRefinement = onSendRefinement,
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
                    onPickDefendantPhotos = {
                        defendantPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onRemoveDefendantImage = onRemoveDefendantImage,
                    onZoomImage = { path, title -> zoomImagePath = path to title },
                    onGenerateClick = onGenerateClick
                )

                WorkspaceOutputColumn(
                    state = state,
                    generationStatus = generationStatus,
                    archiveCount = archiveCount,
                    onGradeSelect = onGradeSelect,
                    onSaveToArchive = onSaveToArchive,
                    onExportPdf = onExportPdf,
                    onSendRefinement = onSendRefinement,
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
    onPickDefendantPhotos: () -> Unit,
    onRemoveDefendantImage: (String) -> Unit,
    onZoomImage: (String, String) -> Unit,
    onGenerateClick: () -> Unit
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
        }
    }

    // 2. Plaintiff / Appellant Photos Card
    PartyEvidenceCard(
        title = if (state.caseType == CaseType.APPEAL) {
            "1. የይግባኝ ባይ ቅሬታ/ክስ ፎቶዎች"
        } else {
            "1. የከሳሽ / ይግባኝ ባይ ክስ ፎቶዎች"
        },
        subtitle = "Plaintiff / Appellant Claim Photos (Multi-Select)",
        accentColor = EmeraldTeal,
        buttonContainerColor = EmeraldTealTint,
        imagePaths = state.plaintiffImagePaths,
        notesValue = state.plaintiffNotes,
        notesPlaceholder = "አማራጭ የከሳሽ ክስ ማስታወሻ ወይም ማጠቃለያ...",
        testTagPrefix = "plaintiff",
        onPickPhotos = onPickPlaintiffPhotos,
        onRemovePhoto = onRemovePlaintiffImage,
        onNotesChange = onPlaintiffNotesChange,
        onZoomPhoto = { path -> onZoomImage(path, "የከሳሽ / ይግባኝ ባይ ሰነድ") }
    )

    // 3. Defendant / Respondent Photos Card
    PartyEvidenceCard(
        title = if (state.caseType == CaseType.APPEAL) {
            "2. የመልስ ሰጪ መልስ ፎቶዎች"
        } else {
            "2. የተከሳሽ / መልስ ሰጪ መልስ/መከላከያ ፎቶዎች"
        },
        subtitle = "Defendant / Respondent Defense Photos (Multi-Select)",
        accentColor = DefendantBlue,
        buttonContainerColor = DefendantBlueTint,
        imagePaths = state.defendantImagePaths,
        notesValue = state.defendantNotes,
        notesPlaceholder = "አማራጭ የተከሳሽ መልስ ወይም መቃወሚያ ማስታወሻ...",
        testTagPrefix = "defendant",
        onPickPhotos = onPickDefendantPhotos,
        onRemovePhoto = onRemoveDefendantImage,
        onNotesChange = onDefendantNotesChange,
        onZoomPhoto = { path -> onZoomImage(path, "የተከሳሽ / መልስ ሰጪ ሰነድ") }
    )

    // 4. Primary Gold Action Button
    Button(
        onClick = onGenerateClick,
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
                    "ደረጃ 1/2፡ ፎቶዎች እየተነበቡ ነው..."
                } else {
                    "ደረጃ 2/2፡ ጥልቅ ውሳኔ እየተጻፈ ነው..."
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
                text = "ውሳኔ/ብይን ረቂቅ እና ጭብጥ አዘጋጅ",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }

    // Two-step live progress or error card
    when (generationStatus) {
        is GenerationStatus.RunningStep1 -> {
            StepProgressBanner(
                stepLabel = generationStatus.progressLabel,
                accent = EmeraldTeal
            )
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
                        onClick = onGenerateClick,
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

@Composable
private fun PartyEvidenceCard(
    title: String,
    subtitle: String,
    accentColor: Color,
    buttonContainerColor: Color,
    imagePaths: List<String>,
    notesValue: String,
    notesPlaceholder: String,
    testTagPrefix: String,
    onPickPhotos: () -> Unit,
    onRemovePhoto: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onZoomPhoto: (String) -> Unit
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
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
                }

                Spacer(modifier = Modifier.width(8.dp))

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
    onGradeSelect: (DraftGrade) -> Unit,
    onSaveToArchive: () -> Unit,
    onExportPdf: () -> Unit,
    onSendRefinement: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var showStep1Tab by remember { mutableStateOf(false) }
    var chatExpanded by remember { mutableStateOf(state.chatMessages.isNotEmpty()) }
    var chatInput by remember { mutableStateOf("") }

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

                if (state.step1Extraction.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (!showStep1Tab) JudicialGoldTint else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (!showStep1Tab) JudicialGold else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showStep1Tab = false }
                        ) {
                            Text(
                                text = "ረቂቅ",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (!showStep1Tab) JudicialGold else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (showStep1Tab) EmeraldTealTint else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (showStep1Tab) EmeraldTeal else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showStep1Tab = true }
                        ) {
                            Text(
                                text = "ጭብጦች (ደረጃ 1)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (showStep1Tab) EmeraldTeal else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            val displayText = if (showStep1Tab) {
                state.step1Extraction
            } else if (generationStatus is GenerationStatus.RunningStep1 && state.draftText.isBlank()) {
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
                        text = "የከሳሽና የተከሳሽ ፎቶዎችን ከመረጡ በኋላ «ውሳኔ/ብይን ረቂቅ እና ጭብጥ አዘጋጅ» የሚለውን ቁልፍ ይጫኑ።",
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
                // Action Buttons Row: Copy, Save to Archive, Export PDF
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
