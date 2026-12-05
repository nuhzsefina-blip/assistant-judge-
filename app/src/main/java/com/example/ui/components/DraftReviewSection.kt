package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.QualityReward
import com.example.data.model.CourtTextAlignment
import com.example.data.model.JudgmentType
import com.example.data.model.RefinementTurn
import com.example.ui.theme.JudicialEmeraldPrimary
import com.example.ui.theme.JudicialGoldSecondary
import com.example.ui.theme.JudicialPlumAccent
import com.example.ui.theme.JudicialSlateTertiary
import com.example.ui.theme.JudicialTealAccent
import com.example.ui.theme.judicialOutlinedTextFieldColors
import com.example.util.JudicialDocumentLayoutHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun DraftReviewSection(
    caseNumber: String,
    caseDateEth: String,
    scheduledDateEth: String = "",
    selectedJudges: List<String>,
    judgmentType: JudgmentType,
    currentDraft: String,
    onDraftChange: (String) -> Unit = {},
    matchedStyleSummary: String?,
    draftQualityReward: QualityReward,
    onSetQualityReward: (QualityReward) -> Unit,
    isRefiningDraft: Boolean,
    refinementInput: String,
    onRefinementInputChange: (String) -> Unit,
    refinementTurns: List<RefinementTurn>,
    onRefineDraft: (String) -> Unit,
    onForwardDraftToChat: () -> Unit,
    onExportDraftPdf: (Boolean) -> Unit,
    onArchiveDraft: (String?) -> Unit,
    onClearAll: () -> Unit,
    onOpenVoiceModal: (String) -> Unit,
    onToggleSpeakDraft: (String) -> Unit,
    isTtsSpeaking: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDarkTheme = isSystemInDarkTheme()
    val emeraldTint = if (isDarkTheme) Color(0xFF34D399) else JudicialEmeraldPrimary
    val goldTint = if (isDarkTheme) Color(0xFFFBBF24) else JudicialGoldSecondary
    val blueTint = if (isDarkTheme) Color(0xFF60A5FA) else JudicialSlateTertiary
    val tealTint = if (isDarkTheme) Color(0xFF2DD4BF) else JudicialTealAccent
    val plumTint = if (isDarkTheme) Color(0xFFA78BFA) else JudicialPlumAccent
    val redTint = if (isDarkTheme) Color(0xFFF87171) else Color(0xFFDC2626)

    val coroutineScope = rememberCoroutineScope()
    val draftEditRequester = remember { BringIntoViewRequester() }
    val refineRequester = remember { BringIntoViewRequester() }

    var isEditing by remember { mutableStateOf(false) }
    var editableDraft by remember(currentDraft) { mutableStateOf(currentDraft) }
    var fontSizeSp by remember { mutableFloatStateOf(15f) }
    var overrideAlignment by remember { mutableStateOf<CourtTextAlignment?>(null) }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        // 1. Document Viewer & Toolbar Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, emeraldTint.copy(alpha = 0.35f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Header + Quick Actions
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = emeraldTint,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "የተዘጋጀ የ${judgmentType.labelAmharic} ረቂቅ",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = buildString {
                                    if (caseNumber.isNotBlank()) append("መ/ቁ፡ $caseNumber • ")
                                    append("ቀን፡ $caseDateEth")
                                    if (scheduledDateEth.isNotBlank()) append(" • የተቀጠረበት፡ $scheduledDateEth")
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                color = emeraldTint
                            )
                            Text(
                                text = "ዳኛ/ዳኞች፡ ${selectedJudges.joinToString("፣ ")}",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = { fontSizeSp = (fontSizeSp - 1.5f).coerceAtLeast(12f) },
                            modifier = Modifier
                                .size(36.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                        ) {
                            Text("A-", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        }
                        IconButton(
                            onClick = { fontSizeSp = (fontSizeSp + 1.5f).coerceAtMost(22f) },
                            modifier = Modifier
                                .size(36.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                        ) {
                            Text("A+", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        }
                        IconButton(
                            onClick = { isEditing = !isEditing },
                            modifier = Modifier
                                .size(36.dp)
                                .background(
                                    if (isEditing) JudicialEmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant,
                                    CircleShape
                                )
                                .testTag("toggle_edit_draft_btn")
                        ) {
                            Icon(
                                imageVector = if (isEditing) Icons.Default.Check else Icons.Default.Edit,
                                contentDescription = if (isEditing) "አርትዖት ጨርስ" else "ጽሑፉን አስተካክል",
                                tint = if (isEditing) Color.White else emeraldTint,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val cleanCopy = JudicialDocumentLayoutHelper.toPlainText(
                                    if (isEditing) editableDraft else currentDraft
                                )
                                val clip = ClipData.newPlainText("የፍርድ ቤት ውሳኔ", cleanCopy)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "የውሳኔ ረቂቁ ተቀድቷል", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "ቅዳ",
                                tint = blueTint,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                val plainSpeak = JudicialDocumentLayoutHelper.toPlainText(
                                    if (isEditing) editableDraft else currentDraft
                                )
                                onToggleSpeakDraft(plainSpeak)
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .background(
                                    if (isTtsSpeaking) redTint.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                    CircleShape
                                )
                        ) {
                            Icon(
                                imageVector = if (isTtsSpeaking) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isTtsSpeaking) "አቁም" else "ረቂቁን በድምፅ አድምጥ",
                                tint = if (isTtsSpeaking) redTint else emeraldTint,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Style Learning Match Pill
                if (!matchedStyleSummary.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = JudicialGoldSecondary.copy(alpha = if (isDarkTheme) 0.22f else 0.14f),
                        border = BorderStroke(1.1.dp, goldTint.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Psychology,
                                contentDescription = null,
                                tint = goldTint,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = matchedStyleSummary,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Compact Alignment & Font Layout Switcher (Auto from Sample / Left / Center / Right / Justify)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("draft_alignment_bar")
                ) {
                    val alignOptions = listOf(
                        null to "ከናሙና (Auto)",
                        CourtTextAlignment.LEFT to "ግራ (Left)",
                        CourtTextAlignment.CENTER to "መሃል (Center)",
                        CourtTextAlignment.RIGHT to "ቀኝ (Right)",
                        CourtTextAlignment.JUSTIFY to "የተስተካከለ (Justify)"
                    )
                    alignOptions.forEach { (alignVal, label) ->
                        val selected = overrideAlignment == alignVal
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (selected) JudicialEmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(
                                1.dp,
                                if (selected) emeraldTint else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .height(32.dp)
                                .clickable { overrideAlignment = alignVal }
                                .testTag("align_chip_${alignVal?.code ?: "AUTO"}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Document Viewer or Editor
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isEditing) {
                        OutlinedTextField(
                            value = editableDraft,
                            onValueChange = {
                                editableDraft = it
                                onDraftChange(it)
                            },
                            label = { Text("የውሳኔውን ጽሑፍ እዚህ ጋር ያስተካክሉ") },
                            textStyle = LocalTextStyle.current.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp * 1.62f).sp
                            ),
                            colors = judicialOutlinedTextFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(420.dp)
                                .padding(8.dp)
                                .bringIntoViewRequester(draftEditRequester)
                                .onFocusEvent {
                                    if (it.isFocused) {
                                        coroutineScope.launch {
                                            delay(150)
                                            draftEditRequester.bringIntoView()
                                        }
                                    }
                                }
                                .testTag("draft_editor_field"),
                            shape = RoundedCornerShape(12.dp)
                        )
                    } else {
                        StyledJudicialDocumentView(
                            text = editableDraft.ifBlank { currentDraft },
                            fontSizeSp = fontSizeSp,
                            overrideAlignment = overrideAlignment,
                            textColor = MaterialTheme.colorScheme.onSurface,
                            headingColor = emeraldTint,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 2. Tamper-Proof Official PDF Export Bar
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = JudicialEmeraldPrimary.copy(alpha = if (isDarkTheme) 0.20f else 0.10f),
                    border = BorderStroke(1.dp, emeraldTint.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(redTint.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureAsPdf,
                                    contentDescription = null,
                                    tint = redTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "ይፋዊ የማይበረዝ PDF ሰነድ",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "የፍርድ ቤቱን አርማና ማህተም ይዞ እንዳይበረዝ ታሽጎ ይዘጋጃል",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = { onExportDraftPdf(false) },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = JudicialEmeraldPrimary,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("export_draft_pdf_btn")
                            ) {
                                Text("በ PDF ክፈት", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = { onExportDraftPdf(true) },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = JudicialSlateTertiary.copy(alpha = if (isDarkTheme) 0.22f else 0.10f),
                                    contentColor = blueTint
                                ),
                                border = BorderStroke(1.dp, blueTint.copy(alpha = 0.55f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("share_draft_pdf_btn")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "PDF አጋራ", tint = blueTint, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 3. Work Quality Grading / Reward Bar (የስራ ጥራት መመዘኛ)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, goldTint.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.EmojiEvents,
                                    contentDescription = null,
                                    tint = goldTint,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "የስራ ጥራት መመዘኛ:",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            if (draftQualityReward != QualityReward.UNRATED) {
                                val badgeColor = when (draftQualityReward) {
                                    QualityReward.EXCELLENT -> goldTint
                                    QualityReward.GOOD -> emeraldTint
                                    QualityReward.BAD -> redTint
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = badgeColor.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f)),
                                    modifier = Modifier.testTag("quality_saved_badge")
                                ) {
                                    Text(
                                        text = "${draftQualityReward.emoji} ${draftQualityReward.labelAmharic}",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            QualityGradeChip(
                                label = QualityReward.BAD.labelAmharic,
                                icon = Icons.Default.ThumbDown,
                                isSelected = draftQualityReward == QualityReward.BAD,
                                selectedBg = Color(0xFFDC2626),
                                unselectedTint = redTint,
                                isDarkTheme = isDarkTheme,
                                testTag = "grade_bad_btn",
                                onClick = { onSetQualityReward(QualityReward.BAD) },
                                modifier = Modifier.weight(1f)
                            )
                            QualityGradeChip(
                                label = QualityReward.GOOD.labelAmharic,
                                icon = Icons.Default.ThumbUp,
                                isSelected = draftQualityReward == QualityReward.GOOD,
                                selectedBg = JudicialEmeraldPrimary,
                                unselectedTint = emeraldTint,
                                isDarkTheme = isDarkTheme,
                                testTag = "grade_good_btn",
                                onClick = { onSetQualityReward(QualityReward.GOOD) },
                                modifier = Modifier.weight(1f)
                            )
                            QualityGradeChip(
                                label = QualityReward.EXCELLENT.labelAmharic,
                                icon = Icons.Default.Star,
                                isSelected = draftQualityReward == QualityReward.EXCELLENT,
                                selectedBg = JudicialGoldSecondary,
                                unselectedTint = goldTint,
                                isDarkTheme = isDarkTheme,
                                testTag = "grade_excellent_btn",
                                onClick = { onSetQualityReward(QualityReward.EXCELLENT) },
                                modifier = Modifier.weight(1.25f)
                            )
                        }
                    }
                }
            }
        }

        // 4. Interactive Post-Draft Discussion Box ("በውይይት ማሻሻያ") directly below the draft
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, blueTint.copy(alpha = 0.35f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                        tint = blueTint,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "በውይይት ማሻሻያ (የረቂቅ ማስተካከያ ውይይት)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = blueTint
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "የህግ ነጥቦችን፣ ፍሬ ነገሮችን ወይም ትዕዛዞችን እንዲጨመር፣ እንዲቀነስ ወይም እንዲስተካከል መመሪያ ይስጡ።",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Conversation History inside Refinement Box
                if (refinementTurns.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        refinementTurns.forEach { turn ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = JudicialSlateTertiary.copy(alpha = if (isDarkTheme) 0.22f else 0.11f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "ዳኛ፡ ${turn.instruction}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "ረዳት ዳኛ፡ ${turn.summaryReply}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                    color = emeraldTint,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Quick Legal Refinement Suggestion Chips (Colorful Jewel Tones)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    val suggestions = listOf(
                        Triple("የይርጋ መቃወሚያ አካትት", JudicialPlumAccent, plumTint),
                        Triple("ወለድና ኪሳራ አሻሽል", JudicialEmeraldPrimary, emeraldTint),
                        Triple("የሰበር ማጣቀሻ ጨምር", JudicialGoldSecondary, goldTint),
                        Triple("የፍርድ ትዕዛዝ አስፋ", JudicialSlateTertiary, blueTint)
                    )
                    suggestions.forEach { (chipText, solidBase, borderTint) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = solidBase.copy(alpha = if (isDarkTheme) 0.22f else 0.12f),
                            border = BorderStroke(1.dp, borderTint.copy(alpha = 0.55f)),
                            modifier = Modifier.clickable { onRefinementInputChange(chipText) }
                        ) {
                            Text(
                                text = chipText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = refinementInput,
                    onValueChange = onRefinementInputChange,
                    label = { Text("የሚጨመር፣ የሚቀነስ ወይም የሚሻሻል ሃሳብ ይጻፉ") },
                    placeholder = { Text("ምሳሌ፡ በተከሳሽ የቀረበው የይርጋ መቃወሚያ ተቀባይነት አግኝቷል ተብሎ ይሻሻል...") },
                    textStyle = LocalTextStyle.current.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp
                    ),
                    colors = judicialOutlinedTextFieldColors(),
                    maxLines = 4,
                    trailingIcon = {
                        IconButton(onClick = { onOpenVoiceModal("REFINE_INSTRUCTION") }) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "በድምፅ መመሪያ ስጥ",
                                tint = emeraldTint
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(refineRequester)
                        .onFocusEvent {
                            if (it.isFocused) {
                                coroutineScope.launch {
                                    delay(150)
                                    refineRequester.bringIntoView()
                                }
                            }
                        }
                        .testTag("refinement_input_field"),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { onRefineDraft(refinementInput) },
                        enabled = !isRefiningDraft && refinementInput.isNotBlank(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialEmeraldPrimary,
                            contentColor = Color.White,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("refine_draft_button")
                    ) {
                        if (isRefiningDraft) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("በማሻሻል ላይ...", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ረቂቁን አሻሽል", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = onForwardDraftToChat,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = JudicialSlateTertiary.copy(alpha = if (isDarkTheme) 0.20f else 0.09f),
                            contentColor = blueTint
                        ),
                        border = BorderStroke(1.2.dp, blueTint.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp), tint = blueTint)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ሙሉ ውይይት ጀምር", fontSize = 11.5.sp, color = blueTint, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Bottom Archive / New Case Row
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = onClearAll,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = JudicialTealAccent.copy(alpha = if (isDarkTheme) 0.20f else 0.09f),
                    contentColor = tealTint
                ),
                border = BorderStroke(1.2.dp, tealTint.copy(alpha = 0.6f)),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("new_case_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = tealTint, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("አዲስ መዝገብ", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tealTint)
            }

            Button(
                onClick = {
                    onArchiveDraft(if (isEditing) editableDraft else currentDraft)
                    Toast.makeText(context, "በ Archives ተቀምጧል!", Toast.LENGTH_SHORT).show()
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = JudicialEmeraldPrimary,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("archive_draft_button")
            ) {
                Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("በ Archives አስቀምጥ", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun QualityGradeChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    selectedBg: Color,
    unselectedTint: Color,
    isDarkTheme: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) selectedBg else unselectedTint.copy(alpha = if (isDarkTheme) 0.22f else 0.11f),
        border = if (isSelected) null else BorderStroke(1.2.dp, unselectedTint.copy(alpha = 0.55f)),
        modifier = modifier
            .height(44.dp)
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) Color.White else unselectedTint,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 10.5.sp,
                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
