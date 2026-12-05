package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.QualityReward
import com.example.data.model.BenchMode
import com.example.data.model.ChatMessage
import com.example.data.model.JudgmentType
import com.example.data.model.LegalAttachment
import com.example.data.model.RefinementTurn
import com.example.ui.components.CourtHeaderCard
import com.example.ui.components.DraftReviewSection
import com.example.ui.components.ImagePickerSection
import com.example.ui.components.ProcessingIndicatorCard
import com.example.ui.components.VoiceActionType
import com.example.ui.theme.JudicialEmeraldPrimary
import com.example.ui.theme.JudicialGoldSecondary
import com.example.ui.theme.JudicialSlateTertiary
import com.example.ui.theme.JudicialTealAccent
import com.example.ui.theme.judicialOutlinedTextFieldColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun CaseRecordScreen(
    // Sub-tab: 0 = የውሳኔ ረቂቅ ማዘጋጃ, 1 = ውይይትና ማጠቃለያ
    currentSubTab: Int = 0,
    onSubTabChange: (Int) -> Unit = {},

    // Case Metadata Params
    caseNumber: String,
    onCaseNumberChange: (String) -> Unit,
    caseDateEth: String,
    onCaseDateEthChange: (String) -> Unit,
    onResetDateToToday: () -> Unit,
    scheduledDateEth: String = "",
    @Suppress("UNUSED_PARAMETER") onScheduledDateEthChange: (String) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onFillScheduledDateToday: () -> Unit = {},
    benchMode: BenchMode,
    onBenchModeChange: (BenchMode) -> Unit,
    selectedJudges: List<String>,
    onToggleJudge: (String) -> Unit,
    onAddCustomJudge: (String) -> Unit,
    customNotes: String,
    onCustomNotesChange: (String) -> Unit,
    judgmentType: JudgmentType,
    onJudgmentTypeChange: (JudgmentType) -> Unit,

    // Multi-Image / File Attachments
    plaintiffAttachments: List<LegalAttachment>,
    onAddPlaintiffUris: (List<Uri>) -> Unit,
    onRemovePlaintiffAttachment: (LegalAttachment) -> Unit,
    onClearPlaintiffAttachments: () -> Unit,
    defendantAttachments: List<LegalAttachment>,
    onAddDefendantUris: (List<Uri>) -> Unit,
    onRemoveDefendantAttachment: (LegalAttachment) -> Unit,
    onClearDefendantAttachments: () -> Unit,

    // Drafting & Refinement & Grading
    isProcessing: Boolean,
    processingStage: String,
    currentDraft: String?,
    onDraftChange: (String) -> Unit = {},
    matchedStyleSummary: String?,
    onGenerateDecision: () -> Unit,
    onArchiveDraft: (String?) -> Unit,
    onSavePendingCase: () -> Unit,
    onClearAll: () -> Unit,
    onOpenVoiceModal: (String) -> Unit = {},
    onToggleSpeakDraft: (String) -> Unit = {},
    isTtsSpeaking: Boolean = false,
    isRefiningDraft: Boolean = false,
    refinementInput: String = "",
    onRefinementInputChange: (String) -> Unit = {},
    refinementTurns: List<RefinementTurn> = emptyList(),
    onRefineDraft: (String) -> Unit = {},
    onForwardDraftToChat: () -> Unit = {},
    draftQualityReward: QualityReward = QualityReward.UNRATED,
    onSetQualityReward: (QualityReward) -> Unit = {},
    onExportDraftPdf: (Boolean) -> Unit = {},

    // Discussion Chat Params (for sub-tab 1)
    chatMessages: List<ChatMessage> = emptyList(),
    chatInput: String = "",
    onChatInputChange: (String) -> Unit = {},
    chatAttachments: List<LegalAttachment> = emptyList(),
    onAddChatAttachments: (List<Uri>) -> Unit = {},
    onRemoveChatAttachment: (LegalAttachment) -> Unit = {},
    isChatProcessing: Boolean = false,
    onSendChatMessage: () -> Unit = {},
    onSummarizeAttachment: () -> Unit = {},
    onSaveDiscussionToArchive: () -> Unit = {},
    onSaveMessageToArchive: (String, String, String) -> Unit = { _, _, _ -> },
    onResetChat: () -> Unit = {},
    onOpenChatVoiceModal: (VoiceActionType) -> Unit = {},
    onToggleSpeakChatText: (String, String) -> Unit = { _, _ -> },
    currentSpeakingChatId: String? = null,

    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDarkTheme = isSystemInDarkTheme()
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    val caseNumberRequester = remember { BringIntoViewRequester() }
    val notesRequester = remember { BringIntoViewRequester() }
    var customJudgeInput by remember { mutableStateOf("") }

    if (currentSubTab == 1) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            SubMenuSwitcher(
                currentSubTab = currentSubTab,
                onSubTabChange = onSubTabChange,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
            DiscussionChatScreen(
                messages = chatMessages,
                input = chatInput,
                onInputChange = onChatInputChange,
                attachments = chatAttachments,
                onAddAttachments = onAddChatAttachments,
                onRemoveAttachment = onRemoveChatAttachment,
                isProcessing = isChatProcessing,
                onSendMessage = onSendChatMessage,
                onSummarizeAttachment = onSummarizeAttachment,
                onSaveDiscussionToArchive = onSaveDiscussionToArchive,
                onSaveMessageToArchive = onSaveMessageToArchive,
                onResetChat = onResetChat,
                onOpenVoiceModal = onOpenChatVoiceModal,
                onToggleSpeakText = onToggleSpeakChatText,
                isTtsSpeaking = isTtsSpeaking,
                currentSpeakingId = currentSpeakingChatId,
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .padding(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CourtHeaderCard(
                selectedJudges = selectedJudges,
                benchMode = benchMode
            )

            SubMenuSwitcher(
                currentSubTab = currentSubTab,
                onSubTabChange = onSubTabChange
            )

            if (currentDraft == null) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "የመዝገብ መረጃ ማስገቢያ",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    onSavePendingCase()
                                    Toast.makeText(context, "መዝገቡ በ Archives ተቀምጧል!", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                    contentColor = MaterialTheme.colorScheme.primary
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Save, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("መዝገቡን አስቀምጥ", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // 1. Required Case Type Selector (የመዝገቡ ዓይነት)
                        Text(
                            text = "የመዝገቡ ዓይነት (የግድ ይምረጡ):",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontSize = 12.5.sp),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            JudgmentType.entries.forEach { type ->
                                val isSelected = judgmentType == type
                                val (solidColor, tintAccent) = when (type) {
                                    JudgmentType.APPEAL -> JudicialSlateTertiary to (if (isDarkTheme) Color(0xFF60A5FA) else JudicialSlateTertiary)
                                    JudgmentType.DIRECT_SUIT -> JudicialEmeraldPrimary to (if (isDarkTheme) Color(0xFF34D399) else JudicialEmeraldPrimary)
                                    JudgmentType.RULING -> JudicialGoldSecondary to (if (isDarkTheme) Color(0xFFFBBF24) else JudicialGoldSecondary)
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) solidColor else solidColor.copy(alpha = if (isDarkTheme) 0.24f else 0.12f),
                                    border = BorderStroke(
                                        width = if (isSelected) 2.dp else 1.3.dp,
                                        color = if (isSelected) tintAccent else tintAccent.copy(alpha = 0.65f)
                                    ),
                                    shadowElevation = if (isSelected) 3.dp else 0.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .clickable { onJudgmentTypeChange(type) }
                                        .testTag("case_type_${type.name.lowercase()}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    ) {
                                        Text(
                                            text = type.labelAmharic,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        val activeTypeTint = when (judgmentType) {
                            JudgmentType.APPEAL -> if (isDarkTheme) Color(0xFF60A5FA) else JudicialSlateTertiary
                            JudgmentType.DIRECT_SUIT -> if (isDarkTheme) Color(0xFF34D399) else JudicialEmeraldPrimary
                            JudgmentType.RULING -> if (isDarkTheme) Color(0xFFFBBF24) else JudicialGoldSecondary
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = activeTypeTint.copy(alpha = if (isDarkTheme) 0.16f else 0.10f),
                            border = BorderStroke(1.dp, activeTypeTint.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Gavel,
                                    contentDescription = null,
                                    tint = activeTypeTint,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = judgmentType.descriptionAmharic,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // 2. Case Number (የመዝገብ ቁጥር)
                        OutlinedTextField(
                            value = caseNumber,
                            onValueChange = onCaseNumberChange,
                            label = { Text("የመዝገብ ቁጥር (ለምሳሌ፡ 31513)") },
                            placeholder = { Text("ምሳሌ፡ 31513 ወይም ሐ/ክ/ከ/ፍ/0458/17") },
                            singleLine = true,
                            colors = judicialOutlinedTextFieldColors(),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewRequester(caseNumberRequester)
                                .onFocusEvent {
                                    if (it.isFocused) {
                                        coroutineScope.launch {
                                            delay(150)
                                            caseNumberRequester.bringIntoView()
                                        }
                                    }
                                }
                                .testTag("case_number_field"),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // 3A. Judgment / Ruling Date in Ethiopian Calendar (የውሳኔ ቀን)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = caseDateEth,
                                onValueChange = onCaseDateEthChange,
                                label = { Text("የውሳኔው/ብይኑ ቀን (በኢ.ዘ.አ)") },
                                placeholder = { Text("ምሳሌ፡ 16/03/2018 ዓ/ም") },
                                singleLine = true,
                                colors = judicialOutlinedTextFieldColors(),
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.CalendarMonth,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("case_date_eth_field"),
                                shape = RoundedCornerShape(12.dp)
                            )

                            OutlinedButton(
                                onClick = onResetDateToToday,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    contentColor = MaterialTheme.colorScheme.primary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(54.dp)
                                    .testTag("reset_today_eth_btn")
                            ) {
                                Icon(Icons.Default.Today, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ዛሬ", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // 4. Explicit Bench Composition Selector: በአንድ ዳኛ vs በሶስት ዳኞች
                        Text(
                            text = "የችሎቱ ዳኞች አወቃቀር (በአንድ ዳኛ ወይም በሶስት ዳኞች):",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontSize = 12.5.sp),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            BenchMode.entries.forEach { mode ->
                                val isModeSelected = benchMode == mode
                                val (solidColor, tintAccent) = if (mode == BenchMode.SINGLE) {
                                    JudicialTealAccent to (if (isDarkTheme) Color(0xFF2DD4BF) else JudicialTealAccent)
                                } else {
                                    JudicialGoldSecondary to (if (isDarkTheme) Color(0xFFFBBF24) else JudicialGoldSecondary)
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isModeSelected) solidColor else solidColor.copy(alpha = if (isDarkTheme) 0.24f else 0.12f),
                                    border = BorderStroke(
                                        width = if (isModeSelected) 2.dp else 1.3.dp,
                                        color = if (isModeSelected) tintAccent else tintAccent.copy(alpha = 0.65f)
                                    ),
                                    shadowElevation = if (isModeSelected) 3.dp else 0.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .clickable { onBenchModeChange(mode) }
                                        .testTag("bench_mode_${mode.name.lowercase()}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (mode == BenchMode.SINGLE) Icons.Default.Person else Icons.Default.Groups,
                                            contentDescription = null,
                                            tint = if (isModeSelected) Color.White else tintAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = mode.labelAmharic,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isModeSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (benchMode == BenchMode.SINGLE) {
                                "ጉዳዩ በአንድ ዳኛ የሚታይ ነው — ከታች 1 ዳኛ ይምረጡ ወይም ይጨምሩ"
                            } else {
                                "ጉዳዩ በሶስት ዳኞች ችሎት የሚታይ ነው — የችሎቱን ዳኞች ይምረጡ ወይም ይጨምሩ"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        val standardBench = listOf("ኑህ መሀመድ", "አብራሂም ረሺድ", "ቲማጅ አብዱልቃድር")
                        val allDisplayedJudges = (standardBench + selectedJudges).distinct()

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            allDisplayedJudges.forEach { judgeName ->
                                val isChosen = selectedJudges.contains(judgeName)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isChosen) JudicialEmeraldPrimary else MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkTheme) 0.18f else 0.10f),
                                    border = BorderStroke(
                                        width = if (isChosen) 1.5.dp else 1.2.dp,
                                        color = if (isChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                    ),
                                    modifier = Modifier
                                        .height(44.dp)
                                        .clickable { onToggleJudge(judgeName) }
                                        .testTag("judge_chip_$judgeName")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isChosen) Icons.Default.Check else Icons.Default.Person,
                                            contentDescription = null,
                                            tint = if (isChosen) Color.White else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = judgeName,
                                            fontSize = 12.sp,
                                            fontWeight = if (isChosen) FontWeight.Bold else FontWeight.SemiBold,
                                            color = if (isChosen) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = customJudgeInput,
                                onValueChange = { customJudgeInput = it },
                                placeholder = { Text("ሌላ ዳኛ ስም ጨምር...", fontSize = 12.sp) },
                                singleLine = true,
                                colors = judicialOutlinedTextFieldColors(),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            Button(
                                onClick = {
                                    if (customJudgeInput.isNotBlank()) {
                                        onAddCustomJudge(customJudgeInput)
                                        customJudgeInput = ""
                                    }
                                },
                                enabled = customJudgeInput.isNotBlank(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = JudicialEmeraldPrimary,
                                    contentColor = Color.White,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.height(50.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "ዳኛ ጨምር", modifier = Modifier.size(18.dp))
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // 5. Custom Judge Instructions / Notes
                        OutlinedTextField(
                            value = customNotes,
                            onValueChange = onCustomNotesChange,
                            label = { Text("ልዩ የዳኛ መመሪያ / ማስታወሻ (አማራጭ)") },
                            placeholder = { Text("ምሳሌ፡ በይርጋ መቃወሚያ፣ በመብት ማስተላለፍ ውል ወይም በሰበር ውሳኔዎች ላይ ትኩረት ይሰጥ...") },
                            colors = judicialOutlinedTextFieldColors(),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            trailingIcon = {
                                IconButton(onClick = { onOpenVoiceModal("CASE_NOTES") }) {
                                    Icon(
                                        imageVector = Icons.Default.Mic,
                                        contentDescription = "በድምፅ ጻፍ",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            },
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewRequester(notesRequester)
                                .onFocusEvent {
                                    if (it.isFocused) {
                                        coroutineScope.launch {
                                            delay(150)
                                            notesRequester.bringIntoView()
                                        }
                                    }
                                }
                                .testTag("custom_notes_field"),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }

                // Multi-Image Uploader A: የከሳሽ / ይግባኝ ባይ ክስ ፎቶዎች
                ImagePickerSection(
                    title = "የከሳሽ / ይግባኝ ባይ ክስ ፎቶዎች (Plaintiff/Appellant)",
                    subtitle = "የክስ ማመልከቻ፣ የይግባኝ አቤቱታ፣ ሰነዶች (ብዙ ፎቶ ወይም PDF/Word)",
                    icon = Icons.Default.Description,
                    attachments = plaintiffAttachments,
                    onAddUris = onAddPlaintiffUris,
                    onRemoveAttachment = onRemovePlaintiffAttachment,
                    onClearAll = onClearPlaintiffAttachments,
                    accentColor = JudicialEmeraldPrimary,
                    buttonTag = "select_plaintiff_photos"
                )

                // Multi-Image Uploader B: የተከሳሽ / መልስ ሰጪ መልስ ፎቶዎች
                ImagePickerSection(
                    title = "የተከሳሽ / መልስ ሰጪ መልስ ፎቶዎች (Defendant/Respondent)",
                    subtitle = "የመከላከያ መልስ፣ የመጀመሪያ ደረጃ መቃወሚያ፣ ሰነዶች (ብዙ ፎቶ/PDF/Word)",
                    icon = Icons.Default.Shield,
                    attachments = defendantAttachments,
                    onAddUris = onAddDefendantUris,
                    onRemoveAttachment = onRemoveDefendantAttachment,
                    onClearAll = onClearDefendantAttachments,
                    accentColor = JudicialGoldSecondary,
                    buttonTag = "select_defendant_photos"
                )

                // Primary Action Button / Progress Indicator
                if (isProcessing) {
                    ProcessingIndicatorCard(stage = processingStage)
                } else {
                    val canGenerate = plaintiffAttachments.isNotEmpty() || defendantAttachments.isNotEmpty() || customNotes.isNotBlank()
                    Button(
                        onClick = onGenerateDecision,
                        enabled = canGenerate,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialEmeraldPrimary,
                            contentColor = Color.White,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("generate_decision_btn")
                    ) {
                        Icon(imageVector = Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "ውሳኔ/ብይን ረቂቅ እና ጭብጥ አዘጋጅ",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (!canGenerate) {
                        Text(
                            text = "💡 እባክዎ ረቂቁን ለማዘጋጀት ቢያንስ የከሳሽ/ይግባኝ ባይ ወይም የተከሳሽ/መልስ ሰጪ ፎቶዎችን ወይም ማስታወሻ ያስገቡ።",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
            } else {
                DraftReviewSection(
                    caseNumber = caseNumber,
                    caseDateEth = caseDateEth,
                    scheduledDateEth = scheduledDateEth,
                    selectedJudges = selectedJudges,
                    judgmentType = judgmentType,
                    currentDraft = currentDraft,
                    onDraftChange = onDraftChange,
                    matchedStyleSummary = matchedStyleSummary,
                    draftQualityReward = draftQualityReward,
                    onSetQualityReward = onSetQualityReward,
                    isRefiningDraft = isRefiningDraft,
                    refinementInput = refinementInput,
                    onRefinementInputChange = onRefinementInputChange,
                    refinementTurns = refinementTurns,
                    onRefineDraft = onRefineDraft,
                    onForwardDraftToChat = onForwardDraftToChat,
                    onExportDraftPdf = onExportDraftPdf,
                    onArchiveDraft = onArchiveDraft,
                    onClearAll = onClearAll,
                    onOpenVoiceModal = onOpenVoiceModal,
                    onToggleSpeakDraft = onToggleSpeakDraft,
                    isTtsSpeaking = isTtsSpeaking
                )
            }
        }
    }
}

@Composable
private fun SubMenuSwitcher(
    currentSubTab: Int,
    onSubTabChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDarkTheme = isSystemInDarkTheme()
    val draftingTint = if (isDarkTheme) Color(0xFF34D399) else JudicialEmeraldPrimary
    val discussionTint = if (isDarkTheme) Color(0xFF60A5FA) else JudicialSlateTertiary

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val isDraftActive = currentSubTab == 0
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isDraftActive) JudicialEmeraldPrimary else JudicialEmeraldPrimary.copy(alpha = if (isDarkTheme) 0.22f else 0.11f),
                border = if (isDraftActive) null else BorderStroke(1.dp, draftingTint.copy(alpha = 0.55f)),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clickable { onSubTabChange(0) }
                    .testTag("subtab_drafting")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Gavel,
                        contentDescription = null,
                        tint = if (isDraftActive) Color.White else draftingTint,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "የውሳኔ ረቂቅ ማዘጋጃ",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isDraftActive) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            val isChatActive = currentSubTab == 1
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isChatActive) JudicialSlateTertiary else JudicialSlateTertiary.copy(alpha = if (isDarkTheme) 0.22f else 0.11f),
                border = if (isChatActive) null else BorderStroke(1.dp, discussionTint.copy(alpha = 0.55f)),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clickable { onSubTabChange(1) }
                    .testTag("subtab_discussion")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                        tint = if (isChatActive) Color.White else discussionTint,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "ውይይትና ማጠቃለያ",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isChatActive) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

