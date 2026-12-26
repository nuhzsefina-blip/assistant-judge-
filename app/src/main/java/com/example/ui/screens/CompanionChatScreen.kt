package com.example.ui.screens

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.LiveSessionUiState
import com.example.ai.NuhVoiceQueueState
import com.example.ai.NuhVoiceStatus
import com.example.data.AttachedDocumentFile
import com.example.data.CourtLanguage
import com.example.data.LiveSessionMode
import com.example.data.RefinementMessage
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
import com.example.viewmodel.VoiceRecordingTarget
import com.example.viewmodel.WorkspaceUiState
import java.util.Locale

private val QUICK_LEGAL_TOPICS = listOf(
    "የአሁኑን መዝገብ ጭብጦች አብረን እንመርምር",
    "በፍ/ሥ/ሥ/ሕ አንቀጽ 244 የመጀመሪያ ደረጃ መቃወሚያ ላይ እንወያይ",
    "የማስረጃ ሸክም (ፍ/ብ/ሕ 2001) እና የሰነድ ምዝገባ",
    "የፌዴራል ጠቅላይ ፍርድ ቤት ሰበር ሰሚ ችሎት አስገዳጅ ትርጉሞችን አስታውሰኝ"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompanionChatScreen(
    messages: List<RefinementMessage>,
    streamingReply: String,
    isThinking: Boolean,
    errorMessage: String?,
    attachActiveCase: Boolean,
    googleSearchEnabled: Boolean,
    attachedDocs: List<AttachedDocumentFile>,
    voiceAutoReplyEnabled: Boolean,
    isRecordingAudio: Boolean,
    recordingDurationSec: Int,
    recordingTarget: VoiceRecordingTarget?,
    isTranscribingAudio: Boolean,
    transcribedDraftPreview: String,
    isSynthesizingSpeech: Boolean,
    isPlayingSpeech: Boolean,
    speakingMsgTimestamp: Long?,
    voiceStatus: NuhVoiceStatus = NuhVoiceStatus.IDLE,
    voiceQueueState: NuhVoiceQueueState = NuhVoiceQueueState(),
    liveSessionState: LiveSessionUiState,
    liveInputTranscript: String,
    liveOutputTranscript: String,
    activeCase: WorkspaceUiState,
    archiveCount: Int,
    useCustomApiKey: Boolean = false,
    evidenceCacheHit: Boolean = false,
    onSendMessage: (String) -> Unit,
    onRetryLastMessage: () -> Unit,
    onSwitchToFirebaseAi: () -> Unit,
    onToggleAttachCase: () -> Unit,
    onToggleGoogleSearch: () -> Unit,
    onAttachDocs: (List<Uri>) -> Unit,
    onRemoveAttachedDoc: (String) -> Unit,
    onToggleVoiceAutoReply: () -> Unit,
    onStartRecording: (VoiceRecordingTarget) -> Unit,
    onStopRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onPickAudioFile: (Uri, VoiceRecordingTarget) -> Unit,
    onClearTranscriptPreview: () -> Unit,
    onSpeakMessage: (String, Long) -> Unit,
    onPausePlayback: () -> Unit = {},
    onResumePlayback: () -> Unit = {},
    onPreviousVoiceChunk: () -> Unit = {},
    onNextVoiceChunk: () -> Unit = {},
    onStopPlayback: () -> Unit,
    onStartLiveSession: (LiveSessionMode, CourtLanguage, CourtLanguage) -> Unit,
    onStopLiveSession: () -> Unit,
    onClearChat: () -> Unit,
    onApplyInsightToDirection: (String) -> Unit,
    onApplyToDraftOrGenerate: (String) -> Unit = {},
    onOpenWorkspace: () -> Unit = {},
    onOpenLegalSearchModal: () -> Unit,
    onOpenDocViewer: (DocViewerPayload) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    var inputText by remember { mutableStateOf("") }
    var pendingPermissionTarget by remember { mutableStateOf<VoiceRecordingTarget?>(null) }
    var pendingLiveRequest by remember { mutableStateOf<Triple<LiveSessionMode, CourtLanguage, CourtLanguage>?>(null) }
    var liveExpanded by remember { mutableStateOf(false) }
    var liveMode by remember { mutableStateOf(LiveSessionMode.LEGAL_CONVERSATION) }
    var liveSourceLang by remember { mutableStateOf(CourtLanguage.AMHARIC) }
    var liveTargetLang by remember { mutableStateOf(CourtLanguage.AFAAN_OROMOO) }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val target = pendingPermissionTarget
        val liveReq = pendingLiveRequest
        pendingPermissionTarget = null
        pendingLiveRequest = null
        if (granted) {
            when {
                liveReq != null -> onStartLiveSession(liveReq.first, liveReq.second, liveReq.third)
                target != null -> onStartRecording(target)
            }
        } else {
            onNotify("የማይክሮፎን ፈቃድ አልተሰጠም፤ ከስልኩ ቅንብር መፍቀድ ይችላሉ።")
        }
    }

    val audioFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onPickAudioFile(uri, VoiceRecordingTarget.COMPANION_TRANSCRIBE_ONLY)
        }
    }

    val companionDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAttachDocs(uris)
        }
    }

    fun requestMicAndStart(target: VoiceRecordingTarget) {
        if (AudioPermissionHelper.hasRecordAudioPermission(context)) {
            onStartRecording(target)
        } else {
            pendingLiveRequest = null
            pendingPermissionTarget = target
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun requestMicAndStartLive() {
        if (AudioPermissionHelper.hasRecordAudioPermission(context)) {
            onStartLiveSession(liveMode, liveSourceLang, liveTargetLang)
        } else {
            pendingPermissionTarget = null
            pendingLiveRequest = Triple(liveMode, liveSourceLang, liveTargetLang)
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val totalWorkspacePhotos = remember(
        activeCase.plaintiffImagePaths.size,
        activeCase.defendantImagePaths.size,
        activeCase.witnessImagePaths.size
    ) {
        activeCase.plaintiffImagePaths.size +
            activeCase.defendantImagePaths.size +
            activeCase.witnessImagePaths.size
    }
    val totalWorkspaceDocs = remember(
        activeCase.plaintiffDocs.size,
        activeCase.defendantDocs.size,
        activeCase.witnessDocs.size
    ) {
        activeCase.plaintiffDocs.size +
            activeCase.defendantDocs.size +
            activeCase.witnessDocs.size
    }
    val hasWorkspaceDraft = activeCase.draftText.isNotBlank()

    val headerGradient = remember {
        Brush.horizontalGradient(
            colors = listOf(DefendantBlue, EmeraldTeal, JudicialGold)
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Companion Header, Case Grounding, Voice & Audio Controls
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.2.dp, headerGradient),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(DefendantBlueTint),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Forum,
                                contentDescription = null,
                                tint = DefendantBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "ከወዳጄ Gemini ጋር የቅርብ የሕግ ውይይት",
                                style = MaterialTheme.typography.titleMedium,
                                color = JudicialGold
                            )
                            Text(
                                text = "የጽሁፍ፣ የድምፅ ውይይት (Voice Chat) እና ድምፅ ወደ ጽሁፍ ($archiveCount ማህደር)",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldTeal
                            )
                        }
                    }

                    if (messages.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onClearChat,
                            border = BorderStroke(1.dp, CoralDanger.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("companion_clear_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = null,
                                tint = CoralDanger,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("አዲስ ውይይት", color = CoralDanger, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                // Toggles & Audio Tools FlowRow
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Attach Active Case Toggle
                    val activeCaseSummary = if (activeCase.fileNumber.isNotBlank()) {
                        "መ/ቁ ${activeCase.fileNumber}"
                    } else {
                        activeCase.caseType.shortLabel
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (attachActiveCase) EmeraldTealTint else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (attachActiveCase) EmeraldTeal else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onToggleAttachCase)
                            .testTag("companion_attach_case_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = if (attachActiveCase) EmeraldTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (attachActiveCase) {
                                    "መዝገብ ($activeCaseSummary): ተያይዟል"
                                } else {
                                    "ነጻ ውይይት (ያለ መዝገብ)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (attachActiveCase) EmeraldTeal else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Voice Auto-Reply Toggle
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (voiceAutoReplyEnabled) DefendantBlueTint else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (voiceAutoReplyEnabled) DefendantBlue else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onToggleVoiceAutoReply)
                            .testTag("companion_voice_autoreply_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (voiceAutoReplyEnabled) {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                },
                                contentDescription = null,
                                tint = if (voiceAutoReplyEnabled) DefendantBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (voiceAutoReplyEnabled) "ድምፅ መልስ: ንቁ" else "ድምፅ መልስ: ዝጋ",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (voiceAutoReplyEnabled) DefendantBlue else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Dictate & Transcribe Only (Microphone -> Text)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = JudicialGoldTint,
                        border = BorderStroke(1.dp, JudicialGold.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isRecordingAudio && !isTranscribingAudio) {
                                requestMicAndStart(VoiceRecordingTarget.COMPANION_TRANSCRIBE_ONLY)
                            }
                            .testTag("companion_dictate_transcribe_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = null,
                                tint = JudicialGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "ንግግር ወደ ጽሁፍ",
                                style = MaterialTheme.typography.labelMedium,
                                color = JudicialGold
                            )
                        }
                    }

                    // Google Search Grounding Toggle
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (googleSearchEnabled) JudicialGoldTint else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (googleSearchEnabled) JudicialGold else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onToggleGoogleSearch)
                            .testTag("companion_google_search_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Public,
                                contentDescription = "Google Search Grounding",
                                tint = if (googleSearchEnabled) JudicialGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (googleSearchEnabled) "Google Search: በርቷል" else "Google Search: ጠፍቷል",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (googleSearchEnabled) JudicialGold else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Attach PDF/DOCX/TXT Document Button
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (attachedDocs.isNotEmpty()) EmeraldTealTint else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (attachedDocs.isNotEmpty()) EmeraldTeal else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isThinking) {
                                companionDocPicker.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "text/plain",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                    )
                                )
                            }
                            .testTag("companion_attach_doc_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AttachFile,
                                contentDescription = "ሰነድ አያይዝ",
                                tint = if (attachedDocs.isNotEmpty()) EmeraldTeal else JudicialGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (attachedDocs.isNotEmpty()) {
                                    "ሰነድ አያይዝ (${attachedDocs.size})"
                                } else {
                                    "ሰነድ (PDF/DOCX)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (attachedDocs.isNotEmpty()) EmeraldTeal else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Legal, Cassation & Training Records Search Modal button
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = JudicialGoldTint,
                        border = BorderStroke(1.dp, JudicialGold.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenLegalSearchModal)
                            .testTag("companion_legal_search_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Balance,
                                contentDescription = "የሰበርና ሕግ ፍለጋ",
                                tint = JudicialGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "ሰበርና ሕግ ፍለጋ",
                                style = MaterialTheme.typography.labelMedium,
                                color = JudicialGold
                            )
                        }
                    }

                    // Pick Audio File -> Transcribe to Text
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isRecordingAudio && !isTranscribingAudio) {
                                audioFilePicker.launch(arrayOf("audio/*"))
                            }
                            .testTag("companion_pick_audio_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AudioFile,
                                contentDescription = null,
                                tint = EmeraldTeal,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "ድምፅ ፋይል ቀይር",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Quick-start Legal Discussion Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QUICK_LEGAL_TOPICS.forEach { topic ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(enabled = !isThinking && !isRecordingAudio) {
                                    onSendMessage(topic)
                                }
                        ) {
                            Text(
                                text = topic,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        // 1A. Linked Workspace Photos / Docs / Draft Sync Bridge Card
        if (attachActiveCase) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = EmeraldTealTint.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("companion_workspace_bridge_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ከመዝገብና ረቂቅ ጋር የተናበበ መረጃ (${activeCase.caseType.shortLabel} • መ/ቁ ${activeCase.fileNumber.ifBlank { "---" }})",
                                style = MaterialTheme.typography.titleSmall,
                                color = EmeraldTeal
                            )
                            Text(
                                text = if (totalWorkspacePhotos > 0 || totalWorkspaceDocs > 0) {
                                    "Gemini በWorkspace የተጫኑ ፎቶዎችንና ሰነዶችን በቀጥታ ማንበብ ይችላል።"
                                } else {
                                    "በWorkspace የሚጫኑ ፎቶዎች፣ ሰነዶችና ረቂቆች በቀጥታ እዚህ ይገኛሉ።"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenWorkspace,
                            border = BorderStroke(1.dp, JudicialGold.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("companion_open_workspace_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Gavel,
                                contentDescription = "መዝገብና ረቂቅ ክፈት",
                                tint = JudicialGold,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("ወደ መዝገብ ተመለስ", color = JudicialGold, style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, JudicialGold.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, tint = JudicialGold, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "ፎቶዎች: $totalWorkspacePhotos (ከሳሽ ${activeCase.plaintiffImagePaths.size} • ተከሳሽ ${activeCase.defendantImagePaths.size} • ምስክር ${activeCase.witnessImagePaths.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, tint = DefendantBlue, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "ሰነዶች: $totalWorkspaceDocs • ረቂቅ: ${if (hasWorkspaceDraft) "አለ" else "ገና ነው"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        if (evidenceCacheHit) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = EmeraldTeal.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.6f))
                            ) {
                                Text(
                                    text = "⚡ ከማስታወሻ ተነቧል (Cached)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldTeal,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    if (totalWorkspacePhotos > 0 || totalWorkspaceDocs > 0) {
                        Button(
                            onClick = {
                                onSendMessage(
                                    "በመዝገብና ረቂቅ Workspace ውስጥ የተጫኑትን $totalWorkspacePhotos ፎቶዎች እና $totalWorkspaceDocs ሰነዶች በዝርዝር አንብበህ የከሳሽን ክስ፣ የተከሳሽን መከራከሪያ፣ የምስክር/ችሎት ማስረጃ እና ዋና የሕግ ጭብጥ ተንትንልኝ።"
                                )
                            },
                            enabled = !isThinking && !isRecordingAudio,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldTeal,
                                contentColor = ChamberMidnight
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("companion_analyze_workspace_evidence_button")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "የተያያዙትን የWorkspace ፎቶዎችና ሰነዶች አንብብና መርምር",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // 1B. Gemini Live Real-time Bidirectional Audio & Courtroom Interpreter Card
        GeminiLiveJudicialCard(
            liveSessionState = liveSessionState,
            expanded = liveExpanded || liveSessionState !is LiveSessionUiState.Idle,
            mode = liveMode,
            sourceLang = liveSourceLang,
            targetLang = liveTargetLang,
            liveInputTranscript = liveInputTranscript,
            liveOutputTranscript = liveOutputTranscript,
            onToggleExpand = { liveExpanded = !liveExpanded },
            onSelectMode = { liveMode = it },
            onSelectSourceLang = { liveSourceLang = it },
            onSelectTargetLang = { liveTargetLang = it },
            onStartLive = { requestMicAndStartLive() },
            onStopLive = onStopLiveSession
        )

        // Active Recording Banner
        if (isRecordingAudio) {
            val mins = recordingDurationSec / 60
            val secs = recordingDurationSec % 60
            val timerText = String.format(Locale.US, "%02d:%02d", mins, secs)
            val isVoiceChatMode = recordingTarget == VoiceRecordingTarget.COMPANION_VOICE_CHAT

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CoralDanger.copy(alpha = 0.14f),
                border = BorderStroke(1.5.dp, CoralDanger),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("active_recording_banner")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = CoralDanger,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = if (isVoiceChatMode) {
                                    "የድምፅ ውይይት እየተቀዳ ነው • $timerText"
                                } else {
                                    "ወደ ጽሁፍ ለመቀየር እየተቀዳ ነው • $timerText"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = CoralDanger
                            )
                        }
                        IconButton(onClick = onCancelRecording) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "ቀረጻ ሰርዝ",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Button(
                        onClick = onStopRecording,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CoralDanger,
                            contentColor = ChamberMidnight
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("stop_recording_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isVoiceChatMode) "ንግግሩን አቁምና ላክ" else "አቁምና ወደ ጽሁፍ ቀይር",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Audio Transcription Preview / Result Card
        if (isTranscribingAudio || transcribedDraftPreview.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.2.dp, EmeraldTeal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audio_transcription_card")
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
                        Text(
                            text = if (isTranscribingAudio) {
                                "ድምፅ ወደ ጽሁፍ እየተቀየረ ነው..."
                            } else {
                                "የተገለበጠ የድምፅ ጽሁፍ (Transcription)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = EmeraldTeal
                        )
                        if (!isTranscribingAudio) {
                            IconButton(
                                onClick = onClearTranscriptPreview,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "ዝጋ",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    if (isTranscribingAudio) {
                        LinearProgressIndicator(
                            color = EmeraldTeal,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (transcribedDraftPreview.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ChamberInputBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SelectionContainer {
                                Text(
                                    text = transcribedDraftPreview,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = NotoSerifEthiopicFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        if (!isTranscribingAudio) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(transcribedDraftPreview))
                                        onNotify("የተገለበጠው ጽሁፍ ተቀድቷል።")
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("ቅዳ", style = MaterialTheme.typography.labelSmall)
                                }

                                Button(
                                    onClick = {
                                        inputText = if (inputText.isBlank()) {
                                            transcribedDraftPreview
                                        } else {
                                            "$inputText\n$transcribedDraftPreview"
                                        }
                                        onClearTranscriptPreview()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = DefendantBlueTint,
                                        contentColor = DefendantBlue
                                    ),
                                    border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("ወደ ውይይት ሳጥን አስገባ", style = MaterialTheme.typography.labelSmall)
                                }

                                Button(
                                    onClick = {
                                        onApplyInsightToDirection(transcribedDraftPreview)
                                        onClearTranscriptPreview()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldTealTint,
                                        contentColor = EmeraldTeal
                                    ),
                                    border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("ወደ ዳኛው መመሪያ ጨምር", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Active Speech Playback Status Banner (Charon Multi-Chunk Queue)
        val showPlaybackBanner = isSynthesizingSpeech ||
            isPlayingSpeech ||
            voiceStatus == NuhVoiceStatus.LOADING ||
            voiceStatus == NuhVoiceStatus.PLAYING ||
            voiceStatus == NuhVoiceStatus.PAUSED
        if (showPlaybackBanner) {
            val isLoadingVoice = isSynthesizingSpeech || voiceStatus == NuhVoiceStatus.LOADING
            val isPausedVoice = voiceStatus == NuhVoiceStatus.PAUSED
            val chunkLabel = if (voiceQueueState.totalChunks > 1 && voiceQueueState.currentIndex >= 0) {
                " • ክፍል ${voiceQueueState.currentIndex + 1}/${voiceQueueState.totalChunks}"
            } else {
                ""
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = DefendantBlueTint,
                border = BorderStroke(1.dp, if (isPausedVoice) JudicialGold else DefendantBlue),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isLoadingVoice) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = DefendantBlue
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = if (isPausedVoice) JudicialGold else DefendantBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = when {
                                isLoadingVoice -> "ረዳት ዳኛ (Charon) ድምፅ እያዘጋጀ ነው$chunkLabel..."
                                isPausedVoice -> "የድምፅ ንባብ ቆሟል (Charon)$chunkLabel"
                                else -> "ረዳት ዳኛ (Charon) እያነበበ ነው$chunkLabel"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isPausedVoice) JudicialGold else DefendantBlue,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (voiceStatus == NuhVoiceStatus.PLAYING) {
                            OutlinedButton(
                                onClick = onPausePlayback,
                                border = BorderStroke(1.dp, JudicialGold),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Pause, contentDescription = null, tint = JudicialGold, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("አቁም", color = JudicialGold, style = MaterialTheme.typography.labelSmall)
                            }
                        } else if (isPausedVoice) {
                            OutlinedButton(
                                onClick = onResumePlayback,
                                border = BorderStroke(1.dp, EmeraldTeal),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = EmeraldTeal, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ቀጥል", color = EmeraldTeal, style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        if (voiceQueueState.totalChunks > 1) {
                            OutlinedButton(
                                onClick = onPreviousVoiceChunk,
                                enabled = voiceQueueState.currentIndex > 0,
                                border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.SkipPrevious, contentDescription = "ቀዳሚ", tint = DefendantBlue, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("ቀዳሚ", color = DefendantBlue, style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = onNextVoiceChunk,
                                enabled = voiceQueueState.currentIndex >= 0 && voiceQueueState.currentIndex + 1 < voiceQueueState.totalChunks,
                                border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("ቀጣይ", color = DefendantBlue, style = MaterialTheme.typography.labelSmall)
                                Spacer(modifier = Modifier.width(3.dp))
                                Icon(Icons.Default.SkipNext, contentDescription = "ቀጣይ", tint = DefendantBlue, modifier = Modifier.size(15.dp))
                            }
                        }

                        OutlinedButton(
                            onClick = onStopPlayback,
                            border = BorderStroke(1.dp, CoralDanger),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, tint = CoralDanger, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("አቋርጥ", color = CoralDanger, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // 3. Conversation Messages Thread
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
                if (messages.isEmpty() && !isThinking) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp, horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "ሰላም ወዳጄ ዳኛ ኑህ!",
                            style = MaterialTheme.typography.titleMedium,
                            color = JudicialGold
                        )
                        Text(
                            text = "እዚህ ቦታ ከውሳኔ ቅርጽ ውጭ በነጻነት ስለ ኢትዮጵያ ሕግ፣ ሰበር አስገዳጅ ውሳኔዎች፣ የፍሬ ነገር ምዘና ወይም በእጅዎ ስላለው መዝገብ በጽሁፍ ወይም በድምፅ መወያየት እንችላለን። ከታች ያለውን የማይክሮፎን ቁልፍ (🎤) በመጫንም በድምፅ መነጋገር ይችላሉ።",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    messages.forEach { msg ->
                        key(msg.timestamp, msg.role) {
                        val isUser = msg.role == "user"
                        val isThisMsgSpeaking = speakingMsgTimestamp == msg.timestamp &&
                            (isSynthesizingSpeech || isPlayingSpeech || voiceStatus == NuhVoiceStatus.PAUSED)

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isUser) JudicialGoldTint else ChamberInputBg,
                            border = BorderStroke(
                                1.dp,
                                if (isUser) JudicialGold.copy(alpha = 0.45f) else EmeraldTeal.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isUser) "ዳኛ ኑህ" else "ወዳጅዎ Gemini",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isUser) JudicialGold else EmeraldTeal
                                    )
                                    if (!isUser) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            IconButton(
                                                onClick = { onSpeakMessage(msg.content, msg.timestamp) },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isThisMsgSpeaking) {
                                                        Icons.Default.Stop
                                                    } else {
                                                        Icons.AutoMirrored.Filled.VolumeUp
                                                    },
                                                    contentDescription = if (isThisMsgSpeaking) "አቁም" else "በድምፅ አዳምጥ",
                                                    tint = if (isThisMsgSpeaking) CoralDanger else DefendantBlue,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(msg.content))
                                                    onNotify("የውይይቱ ምላሽ ተቀድቷል።")
                                                },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.ContentCopy,
                                                    contentDescription = "ቅዳ",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                if (isUser && msg.attachmentLabel.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = EmeraldTealTint,
                                        border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.5f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AttachFile,
                                                contentDescription = null,
                                                tint = EmeraldTeal,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = msg.attachmentLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = EmeraldTeal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                SelectionContainer {
                                    Text(
                                        text = msg.content,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = if (isUser) MaterialTheme.typography.bodyMedium.fontFamily else NotoSerifEthiopicFamily
                                        ),
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }

                                if (!isUser && (msg.sources.isNotEmpty() || msg.searchSuggestionHtml.isNotBlank())) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "🔍 Google Search የተገኙ የመረጃ ምንጮች:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = JudicialGold
                                        )
                                        if (msg.sources.isNotEmpty()) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                msg.sources.forEach { source ->
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = DefendantBlueTint,
                                                        border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.5f)),
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .clickable {
                                                                runCatching { uriHandler.openUri(source.uri) }
                                                                    .onFailure { onNotify("አገናኙን መክፈት አልተቻለም።") }
                                                            }
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.OpenInNew,
                                                                contentDescription = "ምንጭ ክፈት",
                                                                tint = DefendantBlue,
                                                                modifier = Modifier.size(12.dp)
                                                            )
                                                            Text(
                                                                text = source.title.ifBlank { source.uri },
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = DefendantBlue,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (!isUser) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { onApplyInsightToDirection(msg.content) },
                                            border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.5f)),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.NoteAdd,
                                                contentDescription = null,
                                                tint = EmeraldTeal,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "ወደ ዳኛው መመሪያ ጨምር",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = EmeraldTeal
                                            )
                                        }

                                        Button(
                                            onClick = { onApplyToDraftOrGenerate(msg.content) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = JudicialGoldTint,
                                                contentColor = JudicialGold
                                            ),
                                            border = BorderStroke(1.dp, JudicialGold.copy(alpha = 0.65f)),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.testTag("companion_apply_to_draft_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Gavel,
                                                contentDescription = null,
                                                tint = JudicialGold,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (hasWorkspaceDraft) "በረቂቁ ላይ አዋህድ" else "በዚህ መሰረት ረቂቅ ስራ",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = JudicialGold,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        }
                    }
                }

                if (isThinking) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = DefendantBlueTint,
                        border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = DefendantBlue
                                )
                                Text(
                                    text = "ወዳጅዎ Gemini እያሰበ ነው...",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = DefendantBlue
                                )
                            }
                            if (streamingReply.isNotBlank()) {
                                Text(
                                    text = streamingReply,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = NotoSerifEthiopicFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CoralDanger.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, CoralDanger),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CoralDanger,
                                    modifier = Modifier.weight(1f)
                                )
                                if (messages.any { it.role == "user" }) {
                                    OutlinedButton(
                                        onClick = onRetryLastMessage,
                                        border = BorderStroke(1.dp, CoralDanger),
                                        modifier = Modifier.testTag("companion_retry_button")
                                    ) {
                                        Text("ድገም", color = CoralDanger)
                                    }
                                }
                            }
                            if (useCustomApiKey) {
                                OutlinedButton(
                                    onClick = onSwitchToFirebaseAi,
                                    border = BorderStroke(1.dp, EmeraldTeal),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "ወደ ነባሪ Firebase AI መልስና ድገም",
                                        color = EmeraldTeal,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Attached Documents Preview Strip + Message Composer + Voice Chat Microphone
        if (attachedDocs.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                attachedDocs.forEach { doc ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmeraldTealTint,
                        border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onOpenDocViewer(
                                    DocViewerPayload(
                                        title = doc.fileName,
                                        subtitle = if (doc.isPdf) "PDF ሰነድ (${doc.pageCountEstimate} ገጾች)" else "የተጫነ ሰነድ",
                                        bodyText = doc.extractedText
                                    )
                                )
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = EmeraldTeal,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = doc.fileName,
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldTeal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = { onRemoveAttachedDoc(doc.id) },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "ሰነድ አስወግድ",
                                    tint = CoralDanger,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("ከወዳጅዎ Gemini ጋር የሚወያዩትን ይጻፉ ወይም 🎤 ይጫኑ...") },
                    minLines = 1,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = DefendantBlue,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("companion_chat_input")
                )

                // Voice Conversation Mic Button
                IconButton(
                    onClick = {
                        if (isRecordingAudio) {
                            onStopRecording()
                        } else {
                            requestMicAndStart(VoiceRecordingTarget.COMPANION_VOICE_CHAT)
                        }
                    },
                    enabled = !isThinking && !isTranscribingAudio,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(
                            if (isRecordingAudio) CoralDanger else DefendantBlueTint
                        )
                        .testTag("companion_voice_chat_mic_button")
                ) {
                    Icon(
                        imageVector = if (isRecordingAudio) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = if (isRecordingAudio) "የድምፅ ቀረጻ አቁም" else "የድምፅ ውይይት ጀምር",
                        tint = if (isRecordingAudio) ChamberMidnight else DefendantBlue
                    )
                }

                // Send Text Button
                val canSend = !isThinking && !isRecordingAudio && (inputText.isNotBlank() || attachedDocs.isNotEmpty())
                IconButton(
                    onClick = {
                        if (canSend) {
                            onSendMessage(inputText)
                            inputText = ""
                        }
                    },
                    enabled = canSend,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(
                            if (canSend) JudicialGold else JudicialGold.copy(alpha = 0.4f)
                        )
                        .testTag("companion_chat_send_button")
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeminiLiveJudicialCard(
    liveSessionState: LiveSessionUiState,
    expanded: Boolean,
    mode: LiveSessionMode,
    sourceLang: CourtLanguage,
    targetLang: CourtLanguage,
    liveInputTranscript: String,
    liveOutputTranscript: String,
    onToggleExpand: () -> Unit,
    onSelectMode: (LiveSessionMode) -> Unit,
    onSelectSourceLang: (CourtLanguage) -> Unit,
    onSelectTargetLang: (CourtLanguage) -> Unit,
    onStartLive: () -> Unit,
    onStopLive: () -> Unit
) {
    val isConnecting = liveSessionState is LiveSessionUiState.Connecting
    val isActive = liveSessionState is LiveSessionUiState.Active
    val liveError = (liveSessionState as? LiveSessionUiState.Error)?.message

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.2.dp,
            if (isActive) CoralDanger else DefendantBlue.copy(alpha = 0.65f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gemini_live_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleExpand),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (mode == LiveSessionMode.COURT_TRANSLATION) {
                            Icons.Default.Translate
                        } else {
                            Icons.Default.RecordVoiceOver
                        },
                        contentDescription = null,
                        tint = if (isActive) CoralDanger else DefendantBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = if (isActive) {
                                "🔴 ቀጥታ የድምፅ ግንኙነት (Gemini Live - ንቁ)"
                            } else {
                                "Gemini Live፡ ቀጥታ የድምፅ ውይይት እና ትርጉም"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isActive) CoralDanger else DefendantBlue
                        )
                        Text(
                            text = "በቀጥታ ንግግር ወይም የችሎት አስተርጓሚ (አማርኛ ⇄ Afaan Oromoo ⇄ English ⇄ ሐረሪ)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "ዝጋ" else "ክፈት",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (expanded) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiveSessionMode.entries.forEach { itemMode ->
                        val selected = mode == itemMode
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) DefendantBlueTint else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (selected) DefendantBlue else MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !isActive && !isConnecting) {
                                    onSelectMode(itemMode)
                                }
                        ) {
                            Text(
                                text = itemMode.amharicLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) DefendantBlue else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                if (mode == LiveSessionMode.COURT_TRANSLATION) {
                    Text(
                        text = "ቋንቋ 1 (የሚናገሩት):",
                        style = MaterialTheme.typography.labelSmall,
                        color = JudicialGold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CourtLanguage.entries.forEach { lang ->
                            val selected = sourceLang == lang
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) JudicialGoldTint else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, if (selected) JudicialGold else MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !isActive && !isConnecting) {
                                        onSelectSourceLang(lang)
                                    }
                            ) {
                                Text(
                                    text = lang.amharicLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) JudicialGold else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = "ቋንቋ 2 (የሚተረጎምበት):",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldTeal
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CourtLanguage.entries.forEach { lang ->
                            val selected = targetLang == lang
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) EmeraldTealTint else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, if (selected) EmeraldTeal else MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !isActive && !isConnecting) {
                                        onSelectTargetLang(lang)
                                    }
                            ) {
                                Text(
                                    text = lang.amharicLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) EmeraldTeal else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                if (isConnecting) {
                    LinearProgressIndicator(
                        color = DefendantBlue,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (!liveError.isNullOrBlank()) {
                    Text(
                        text = liveError,
                        style = MaterialTheme.typography.bodySmall,
                        color = CoralDanger
                    )
                }

                if (liveInputTranscript.isNotBlank() || liveOutputTranscript.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ChamberInputBg,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (liveInputTranscript.isNotBlank()) {
                                Text(
                                    text = "🎙️ እርስዎ፡ $liveInputTranscript",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = JudicialGold
                                )
                            }
                            if (liveOutputTranscript.isNotBlank()) {
                                Text(
                                    text = "🔊 Gemini፡ $liveOutputTranscript",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldTeal
                                )
                            }
                        }
                    }
                }

                if (isActive || isConnecting) {
                    Button(
                        onClick = onStopLive,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CoralDanger,
                            contentColor = ChamberMidnight
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("stop_live_session_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("ቀጥታ ግንኙነቱን አቁም (End Live)", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = onStartLive,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DefendantBlue,
                            contentColor = ChamberMidnight
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("start_live_session_button")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (mode == LiveSessionMode.COURT_TRANSLATION) {
                                "ቀጥታ የችሎት ትርጉም ጀምር"
                            } else {
                                "ቀጥታ የድምፅ ውይይት ጀምር"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
