package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.CaseType
import com.example.data.CourtReminderEntity
import com.example.ui.theme.ChamberInputBg
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.DefendantBlue
import com.example.ui.theme.EmeraldTeal
import com.example.ui.theme.JudicialGold
import com.example.util.EthiopianCalendarHelper

private val REMINDER_TYPES = listOf("ለውሳኔ", "ለብይን", "ለምስክር መስማት", "ለክርክር", "ሌላ")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CourtRemindersDialog(
    reminders: List<CourtReminderEntity>,
    activeFileNumber: String,
    activeCaseType: CaseType,
    activeCaseId: String,
    onAddReminder: (
        title: String,
        fileNum: String,
        caseType: CaseType,
        ethDate: String,
        type: String,
        notes: String,
        linkActive: Boolean
    ) -> Unit,
    onToggleCompleted: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onJumpToFileNumber: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var showAddForm by remember { mutableStateOf(reminders.isEmpty()) }
    var titleInput by remember { mutableStateOf("") }
    var fileNumInput by remember { mutableStateOf(activeFileNumber) }
    var selectedType by remember { mutableStateOf("ለውሳኔ") }
    var ethDateInput by remember { mutableStateOf(EthiopianCalendarHelper.todayNumeric()) }
    var notesInput by remember { mutableStateOf("") }
    var linkActiveCase by remember { mutableStateOf(activeCaseId.isNotBlank()) }
    var filterPendingOnly by remember { mutableStateOf(false) }

    val displayedReminders = remember(reminders, filterPendingOnly) {
        val sorted = reminders.sortedWith(
            compareBy<CourtReminderEntity> { it.isCompleted }.thenByDescending { it.createdAt }
        )
        if (filterPendingOnly) sorted.filter { !it.isCompleted } else sorted
    }
    val pendingCount = remember(reminders) { reminders.count { !it.isCompleted } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, JudicialGold.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 700.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = "የችሎት ቀጠሮዎች",
                            tint = JudicialGold,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "የችሎት ቀጠሮዎችና ማስታወሻ",
                                style = MaterialTheme.typography.titleMedium,
                                color = JudicialGold,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$pendingCount ያልተጠናቀቁ • ${reminders.size} ጠቅላላ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_reminders_dialog_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "ዝጋ",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Controls row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { showAddForm = !showAddForm },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (showAddForm) MaterialTheme.colorScheme.surfaceVariant else JudicialGold,
                            contentColor = if (showAddForm) MaterialTheme.colorScheme.onSurface else ChamberInputBg
                        ),
                        modifier = Modifier.testTag("toggle_add_reminder_form_button")
                    ) {
                        Icon(
                            imageVector = if (showAddForm) Icons.Default.Close else Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (showAddForm) "ቅጽ ዝጋ" else "አዲስ ቀጠሮ",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (filterPendingOnly) EmeraldTeal.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(
                            1.dp,
                            if (filterPendingOnly) EmeraldTeal else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { filterPendingOnly = !filterPendingOnly }
                            .testTag("filter_pending_reminders_chip")
                    ) {
                        Text(
                            text = if (filterPendingOnly) "ያልተጠናቀቁ ብቻ" else "ሁሉንም አሳይ",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (filterPendingOnly) EmeraldTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                // Add form
                if (showAddForm) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = titleInput,
                                onValueChange = { titleInput = it },
                                label = { Text("የቀጠሮው ርዕስ") },
                                placeholder = { Text("ለምሳሌ፡ የመጨረሻ ውሳኔ ለመስጠት") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = JudicialGold,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reminder_title_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = fileNumInput,
                                    onValueChange = { fileNumInput = it },
                                    label = { Text("መ/ቁ") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("reminder_file_number_input")
                                )
                                OutlinedTextField(
                                    value = ethDateInput,
                                    onValueChange = { ethDateInput = it },
                                    label = { Text("ቀን (ዓ.ም)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .testTag("reminder_date_input")
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                REMINDER_TYPES.forEach { type ->
                                    val selected = selectedType == type
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = if (selected) JudicialGold.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) JudicialGold else MaterialTheme.colorScheme.outline
                                        ),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(20.dp))
                                            .clickable { selectedType = type }
                                    ) {
                                        Text(
                                            text = type,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) JudicialGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = notesInput,
                                onValueChange = { notesInput = it },
                                label = { Text("ተጨማሪ ማስታወሻ (አማራጭ)") },
                                maxLines = 2,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (activeFileNumber.isNotBlank() || activeCaseId.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            linkActiveCase = !linkActiveCase
                                            if (linkActiveCase && fileNumInput.isBlank()) {
                                                fileNumInput = activeFileNumber
                                            }
                                        }
                                ) {
                                    Checkbox(
                                        checked = linkActiveCase,
                                        onCheckedChange = { linkActiveCase = it },
                                        colors = CheckboxDefaults.colors(checkedColor = EmeraldTeal)
                                    )
                                    Icon(
                                        imageVector = Icons.Default.Link,
                                        contentDescription = null,
                                        tint = EmeraldTeal,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (activeFileNumber.isNotBlank()) {
                                            "ከተከፈተው መ/ቁ $activeFileNumber ጋር አያይዝ"
                                        } else {
                                            "ከተከፈተው Workspace መዝገብ ጋር አያይዝ"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    val cleanTitle = titleInput.trim().ifBlank { "$selectedType ቀጠሮ" }
                                    onAddReminder(
                                        cleanTitle,
                                        fileNumInput.trim(),
                                        activeCaseType,
                                        ethDateInput.trim().ifBlank { EthiopianCalendarHelper.todayNumeric() },
                                        selectedType,
                                        notesInput.trim(),
                                        linkActiveCase
                                    )
                                    titleInput = ""
                                    notesInput = ""
                                    showAddForm = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldTeal,
                                    contentColor = ChamberInputBg
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("save_reminder_button")
                            ) {
                                Text("ቀጠሮ አስቀምጥ", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // List
                if (displayedReminders.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "የተመዘገበ የችሎት ቀጠሮ የለም።",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(displayedReminders, key = { it.id }) { reminder ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (reminder.isCompleted) {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                                } else {
                                    JudicialGold.copy(alpha = 0.08f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (reminder.isCompleted) {
                                        MaterialTheme.colorScheme.outline
                                    } else {
                                        JudicialGold.copy(alpha = 0.45f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(if (reminder.isCompleted) 0.72f else 1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = { onToggleCompleted(reminder.id, !reminder.isCompleted) },
                                            modifier = Modifier.testTag("toggle_reminder_${reminder.id}")
                                        ) {
                                            Icon(
                                                imageVector = if (reminder.isCompleted) {
                                                    Icons.Default.CheckCircle
                                                } else {
                                                    Icons.Default.RadioButtonUnchecked
                                                },
                                                contentDescription = if (reminder.isCompleted) "ተጠናቋል" else "አጠናቅቅ",
                                                tint = if (reminder.isCompleted) EmeraldTeal else JudicialGold
                                            )
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = reminder.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.Bold,
                                                textDecoration = if (reminder.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "ቀን: ${reminder.ethiopianDate}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = JudicialGold
                                                )
                                                Text(
                                                    text = "• ${reminder.reminderType}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = DefendantBlue
                                                )
                                                if (reminder.fileNumber.isNotBlank()) {
                                                    Text(
                                                        text = "• መ/ቁ ${reminder.fileNumber}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = EmeraldTeal
                                                    )
                                                }
                                            }
                                        }

                                        IconButton(
                                            onClick = { onDelete(reminder.id) },
                                            modifier = Modifier.testTag("delete_reminder_${reminder.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "ቀጠሮ ሰርዝ",
                                                tint = CoralDanger,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    if (reminder.notes.isNotBlank()) {
                                        Text(
                                            text = reminder.notes,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(start = 12.dp)
                                        )
                                    }

                                    if (reminder.fileNumber.isNotBlank()) {
                                        OutlinedButton(
                                            onClick = { onJumpToFileNumber(reminder.fileNumber) },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.5f)),
                                            modifier = Modifier
                                                .padding(start = 12.dp)
                                                .testTag("jump_reminder_file_${reminder.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Search,
                                                contentDescription = null,
                                                tint = EmeraldTeal,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "በማህደር ፈልግ (${reminder.fileNumber})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = EmeraldTeal
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
