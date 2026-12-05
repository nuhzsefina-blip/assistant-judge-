package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.ArchivedCaseEntity
import com.example.data.local.QualityReward
import com.example.data.model.ImportedArchiveCandidate
import com.example.data.model.JudgmentType
import com.example.ui.theme.JudicialEmeraldPrimary
import com.example.ui.theme.JudicialGoldSecondary
import com.example.ui.theme.JudicialPlumAccent
import com.example.ui.theme.JudicialSlateTertiary
import com.example.ui.theme.judicialOutlinedTextFieldColors
import com.example.util.JudicialDocumentLayoutHelper

private val GoogleBlue = Color(0xFF4285F4)
private val GoogleGreen = Color(0xFF34A853)

@Composable
fun BulkImportTaggingDialog(
    candidates: List<ImportedArchiveCandidate>,
    onUpdateType: (id: String, newType: JudgmentType) -> Unit,
    onUpdateCaseNumber: (id: String, caseNumber: String) -> Unit,
    onRemoveCandidate: (id: String) -> Unit,
    onConfirmAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDarkTheme = isSystemInDarkTheme()
    val emeraldTint = if (isDarkTheme) Color(0xFF34D399) else JudicialEmeraldPrimary
    val blueTint = if (isDarkTheme) Color(0xFF60A5FA) else JudicialSlateTertiary
    val plumTint = if (isDarkTheme) Color(0xFFA78BFA) else JudicialPlumAccent

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 620.dp)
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "የተመረጡ የቀድሞ ውሳኔዎች (${candidates.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = emeraldTint
                        )
                        Text(
                            text = "እያንዳንዱን ፋይል በመዝገብ ዓይነት ይመድቡ፤ በራስ-ሰር 'የአጻጻፍ ስልት ናሙና' ይሆናሉ",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "ዝጋ", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                ) {
                    items(candidates, key = { it.id }) { candidate ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = candidate.fileName,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onRemoveCandidate(candidate.id) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = "አስወግድ",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                OutlinedTextField(
                                    value = candidate.caseNumber,
                                    onValueChange = { onUpdateCaseNumber(candidate.id, it) },
                                    label = { Text("የመዝገብ ቁጥር", fontSize = 11.sp) },
                                    singleLine = true,
                                    textStyle = LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface, fontSize = 13.5.sp),
                                    colors = judicialOutlinedTextFieldColors(),
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp)
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = "የመዝገቡ ዓይነት ምደባ:",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = emeraldTint
                                )
                                Spacer(modifier = Modifier.height(6.dp))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    JudgmentType.entries.forEach { type ->
                                        val selected = candidate.selectedType == type
                                        val (solidColor, borderTint) = when (type) {
                                            JudgmentType.APPEAL -> JudicialSlateTertiary to blueTint
                                            JudgmentType.DIRECT_SUIT -> JudicialEmeraldPrimary to emeraldTint
                                            JudgmentType.RULING -> JudicialPlumAccent to plumTint
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selected) solidColor else solidColor.copy(alpha = if (isDarkTheme) 0.22f else 0.12f),
                                            border = if (selected) null else BorderStroke(1.dp, borderTint.copy(alpha = 0.55f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(40.dp)
                                                .clickable { onUpdateType(candidate.id, type) }
                                        ) {
                                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                                Text(
                                                    text = type.labelAmharic,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                if (candidate.extractedText.isBlank()) {
                                    Text(
                                        text = "⚠️ ጽሑፍ ማንበብ አልተቻለም (የተቃኘ PDF ከሆነ ኢንተርኔት ሲኖር OCR ይጠቀማል ወይም በጽሁፍ ይለጥፉ)",
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                } else {
                                    Text(
                                        text = candidate.extractedText.take(180).replace("\n", " "),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("ይቅር", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onConfirmAll,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialEmeraldPrimary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1.6f)
                            .height(48.dp)
                            .testTag("confirm_bulk_import_btn")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("እንደ ስልት ናሙና አስቀምጥ", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun PastePastJudgmentDialog(
    onSave: (caseNumber: String, title: String, text: String, category: String) -> Unit,
    onDismiss: () -> Unit
) {
    val isDarkTheme = isSystemInDarkTheme()
    val emeraldTint = if (isDarkTheme) Color(0xFF34D399) else JudicialEmeraldPrimary
    val goldTint = if (isDarkTheme) Color(0xFFFBBF24) else JudicialGoldSecondary
    val blueTint = if (isDarkTheme) Color(0xFF60A5FA) else JudicialSlateTertiary
    val plumTint = if (isDarkTheme) Color(0xFFA78BFA) else JudicialPlumAccent

    var inputCaseNo by remember { mutableStateOf("") }
    var inputTitle by remember { mutableStateOf("") }
    var inputText by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(JudgmentType.DIRECT_SUIT) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text(
                    text = "በጽሁፍ ለጥፍ (የቀድሞ ውሳኔ / ብይን ናሙና)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = emeraldTint
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "የሚለጥፉት ውሳኔ ወዲያውኑ 'የአጻጻፍ ስልት ናሙና' ሆኖ አፑ ከእርስዎ ስልት እንዲማር ያደርጋል።",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "የመዝገቡ ዓይነት:",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = emeraldTint
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    JudgmentType.entries.forEach { type ->
                        val isSelected = selectedType == type
                        val (solidColor, borderTint) = when (type) {
                            JudgmentType.APPEAL -> JudicialSlateTertiary to blueTint
                            JudgmentType.DIRECT_SUIT -> JudicialEmeraldPrimary to emeraldTint
                            JudgmentType.RULING -> JudicialPlumAccent to plumTint
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) solidColor else solidColor.copy(alpha = if (isDarkTheme) 0.22f else 0.12f),
                            border = if (isSelected) null else BorderStroke(1.dp, borderTint.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clickable { selectedType = type }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                Text(
                                    text = type.labelAmharic,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = inputCaseNo,
                    onValueChange = { inputCaseNo = it },
                    label = { Text("የመዝገብ ቁጥር") },
                    placeholder = { Text("ምሳሌ፡ 31513 ወይም 0458/17") },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp),
                    colors = judicialOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = inputTitle,
                    onValueChange = { inputTitle = it },
                    label = { Text("ርዕስ / የጉዳዩ ፍሬ ነገር") },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp),
                    colors = judicialOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = { Text("የውሳኔው/ብይኑ ሙሉ ጽሑፍ") },
                    textStyle = LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface, fontSize = 13.5.sp),
                    colors = judicialOutlinedTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("ይቅር", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (inputText.isNotBlank()) {
                                onSave(inputCaseNo, inputTitle, inputText, selectedType.labelAmharic)
                                onDismiss()
                            }
                        },
                        enabled = inputText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialEmeraldPrimary,
                            contentColor = Color.White,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        )
                    ) {
                        Text("እንደ ናሙና አስቀምጥ", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun ArchivedCaseDetailDialog(
    caseEntity: ArchivedCaseEntity,
    onDismiss: () -> Unit,
    onUpdateQualityReward: (caseId: Long, reward: QualityReward) -> Unit,
    onExportCasePdf: (caseEntity: ArchivedCaseEntity, andShare: Boolean) -> Unit,
    onDiscussInChat: (ArchivedCaseEntity) -> Unit,
    onSyncCaseToDrive: (ArchivedCaseEntity) -> Unit
) {
    val context = LocalContext.current
    val isDarkTheme = isSystemInDarkTheme()
    val emeraldTint = if (isDarkTheme) Color(0xFF34D399) else JudicialEmeraldPrimary
    val goldTint = if (isDarkTheme) Color(0xFFFBBF24) else JudicialGoldSecondary
    val blueTint = if (isDarkTheme) Color(0xFF60A5FA) else JudicialSlateTertiary
    val redTint = if (isDarkTheme) Color(0xFFF87171) else Color(0xFFDC2626)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .height(600.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "መ/ቁ፡ ${caseEntity.caseNumber}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = emeraldTint
                        )
                        Text(
                            text = buildString {
                                append(caseEntity.category)
                                if (caseEntity.caseDateEth.isNotBlank()) append(" • ${caseEntity.caseDateEth}")
                                else append(" • ${caseEntity.dateCreated}")
                                if (caseEntity.scheduledDateEth.isNotBlank()) append(" • የተቀጠረበት፡ ${caseEntity.scheduledDateEth}")
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (caseEntity.isStyleReference) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = JudicialGoldSecondary.copy(alpha = if (isDarkTheme) 0.24f else 0.16f)
                            ) {
                                Text(
                                    text = "የአጻጻፍ ስልት ናሙና (Style Reference)",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = goldTint,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "ዝጋ", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    StyledJudicialDocumentView(
                        text = caseEntity.judgmentText,
                        fontSizeSp = 13.5f,
                        textColor = MaterialTheme.colorScheme.onSurface,
                        headingColor = emeraldTint
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 3-tier Quality Reward Bar
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "የስራ ጥራት መመዘኛ:",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val currentReward = caseEntity.qualityReward
                            val isBad = currentReward == QualityReward.BAD.code
                            OutlinedButton(
                                onClick = { onUpdateQualityReward(caseEntity.id, QualityReward.BAD) },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (isBad) redTint.copy(alpha = 0.22f) else redTint.copy(alpha = 0.08f)
                                ),
                                border = BorderStroke(1.dp, redTint.copy(alpha = if (isBad) 0.9f else 0.45f)),
                                modifier = Modifier.weight(1f).height(40.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.ThumbDown, contentDescription = null, tint = redTint, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("ዝቅተኛ", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (isBad) redTint else MaterialTheme.colorScheme.onSurface)
                            }

                            val isGood = currentReward == QualityReward.GOOD.code
                            OutlinedButton(
                                onClick = { onUpdateQualityReward(caseEntity.id, QualityReward.GOOD) },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (isGood) emeraldTint.copy(alpha = 0.22f) else emeraldTint.copy(alpha = 0.08f)
                                ),
                                border = BorderStroke(1.dp, emeraldTint.copy(alpha = if (isGood) 0.9f else 0.45f)),
                                modifier = Modifier.weight(1f).height(40.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.ThumbUp, contentDescription = null, tint = emeraldTint, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("ጥሩ", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (isGood) emeraldTint else MaterialTheme.colorScheme.onSurface)
                            }

                            val isExc = currentReward == QualityReward.EXCELLENT.code
                            OutlinedButton(
                                onClick = { onUpdateQualityReward(caseEntity.id, QualityReward.EXCELLENT) },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (isExc) goldTint.copy(alpha = 0.24f) else goldTint.copy(alpha = 0.09f)
                                ),
                                border = BorderStroke(1.dp, goldTint.copy(alpha = if (isExc) 0.9f else 0.45f)),
                                modifier = Modifier.weight(1.25f).height(40.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.Star, contentDescription = null, tint = goldTint, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("እጅግ በጣም ጥሩ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isExc) goldTint else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Tamper-Proof PDF Row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { onExportCasePdf(caseEntity, false) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialEmeraldPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(42.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("የማይበረዝ PDF ክፈት", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = { onExportCasePdf(caseEntity, true) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = JudicialSlateTertiary.copy(alpha = if (isDarkTheme) 0.20f else 0.08f),
                            contentColor = blueTint
                        ),
                        border = BorderStroke(1.dp, blueTint.copy(alpha = 0.55f)),
                        modifier = Modifier.weight(1f).height(42.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = blueTint, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PDF አጋራ", fontSize = 11.sp, color = blueTint, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            onDismiss()
                            onDiscussInChat(caseEntity)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialGoldSecondary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("በውይይት", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = { onSyncCaseToDrive(caseEntity) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoogleBlue,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(42.dp)
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sync", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText(
                                "የፍርድ ቤት ውሳኔ",
                                JudicialDocumentLayoutHelper.toPlainText(caseEntity.judgmentText)
                            )
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "ተቀድቷል", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialSlateTertiary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(42.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ቅዳ", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun DeleteArchiveConfirmDialog(
    caseEntity: ArchivedCaseEntity,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("መዝገብ ይሰረዝ?") },
        text = { Text("መዝገብ ቁጥር '${caseEntity.caseNumber}' ከArchives ማከማቻ በቋሚነት እንዲሰረዝ ይፈልጋሉ?") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("አዎ ሰርዝ", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("ይቅር")
            }
        }
    )
}
