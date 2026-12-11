package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.VoiceCommandResult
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

private val QUICK_VOICE_COMMAND_EXAMPLES = listOf(
    "የሰበር ውሳኔ ፈልግ",
    "በማህደር ፈልግ",
    "ቀጣይ መዝገብ",
    "ቀዳሚ መዝገብ",
    "አዲስ መዝገብ",
    "ወደ ማህደር ግባ",
    "ወደ ወዳጄ ግባ",
    "ጭብጡን አውጣ",
    "ውሳኔውን ጀምር",
    "መዝገቡን አስቀምጥ",
    "በማንበቢያ ክፈት",
    "በPDF አውጣ"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceCommandModal(
    isRecording: Boolean,
    recordingDurationSec: Int,
    isProcessing: Boolean,
    lastResult: VoiceCommandResult?,
    errorText: String?,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onRunQuickCommandText: (String) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    var typedCommand by remember { mutableStateOf("") }

    val pulseTransition = rememberInfiniteTransition(label = "voice_cmd_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mic_pulse"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.4.dp,
                if (isRecording) CoralDanger else JudicialGold.copy(alpha = 0.75f)
            ),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 620.dp)
                .padding(vertical = 16.dp)
                .testTag("voice_command_modal")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.RecordVoiceOver,
                            contentDescription = null,
                            tint = JudicialGold,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "🎙️ የድምፅ ትዕዛዝ እና ፍለጋ (Voice-to-Text)",
                            style = MaterialTheme.typography.titleMedium,
                            color = JudicialGold
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("voice_command_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "ዝጋ",
                            tint = CoralDanger
                        )
                    }
                }

                // Mic Control Stage
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = ChamberInputBg,
                    border = BorderStroke(
                        1.dp,
                        when {
                            isRecording -> CoralDanger.copy(alpha = 0.8f)
                            isProcessing -> DefendantBlue.copy(alpha = 0.8f)
                            else -> EmeraldTeal.copy(alpha = 0.55f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(82.dp)
                                .scale(if (isRecording) pulseScale else 1f)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isRecording -> CoralDanger
                                        isProcessing -> DefendantBlue
                                        else -> EmeraldTeal
                                    }
                                )
                                .clickable(enabled = !isProcessing) {
                                    if (isRecording) onStopRecording() else onStartRecording()
                                }
                                .testTag("voice_command_mic_circle_btn")
                        ) {
                            when {
                                isProcessing -> CircularProgressIndicator(
                                    color = ChamberMidnight,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(34.dp)
                                )
                                isRecording -> Icon(
                                    imageVector = Icons.Default.Stop,
                                    contentDescription = "ቀረጻ አቁምና ትዕዛዙን አስፈጽም",
                                    tint = ChamberMidnight,
                                    modifier = Modifier.size(36.dp)
                                )
                                else -> Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = "በድምፅ ትዕዛዝ ጀምር",
                                    tint = ChamberMidnight,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }

                        Text(
                            text = when {
                                isRecording -> "🔴 በማዳመጥ ላይ (${recordingDurationSec}s) — ሲጨርሱ ለማስፈጸም ይንኩ"
                                isProcessing -> "⏳ ድምፁን ወደ ጽሁፍ እየቀየረ እና ትዕዛዙን እያስፈጸመ ነው..."
                                else -> "ማይክሮፎኑን ነክተው በአማርኛ ወይም በእንግሊዝኛ ትዕዛዝ ይስጡ"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = when {
                                isRecording -> CoralDanger
                                isProcessing -> DefendantBlue
                                else -> MaterialTheme.colorScheme.onBackground
                            },
                            textAlign = TextAlign.Center
                        )

                        if (isRecording) {
                            OutlinedButton(
                                onClick = onCancelRecording,
                                border = BorderStroke(1.dp, CoralDanger.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("ቀረጻ ሰርዝ", color = CoralDanger)
                            }
                        }
                    }
                }

                // Last recognized command / error feedback
                AnimatedVisibility(visible = lastResult != null && lastResult.transcript.isNotBlank()) {
                    lastResult?.let { res ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = EmeraldTealTint,
                            border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = EmeraldTeal,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "የተገለበጠ ድምፅ (Voice-to-Text)፦",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EmeraldTeal
                                    )
                                }
                                Text(
                                    text = "«${res.transcript}»",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (res.feedbackAmharic.isNotBlank()) {
                                    Text(
                                        text = res.feedbackAmharic,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EmeraldTeal
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = !errorText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CoralDangerTint,
                        border = BorderStroke(1.dp, CoralDanger.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = CoralDanger,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                // Quick Voice Command Text Input Fallback
                OutlinedTextField(
                    value = typedCommand,
                    onValueChange = { typedCommand = it },
                    placeholder = { Text("ወይም ትዕዛዝ ይጻፉ (ምሳሌ፦ መ/ቁ 31513 ክፈት)...") },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val cmd = typedCommand.trim()
                                if (cmd.isNotBlank()) {
                                    typedCommand = ""
                                    onRunQuickCommandText(cmd)
                                }
                            },
                            enabled = typedCommand.isNotBlank(),
                            modifier = Modifier.testTag("voice_command_text_submit_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "ትዕዛዙን አስፈጽም",
                                tint = if (typedCommand.isNotBlank()) JudicialGold else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = JudicialGold,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_command_text_input")
                )

                // Tappable Voice Command Examples
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "ምሳሌ የድምፅ ትዕዛዞች (ነክተውም ማስፈጸም ይችላሉ)፦",
                        style = MaterialTheme.typography.labelMedium,
                        color = JudicialGold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QUICK_VOICE_COMMAND_EXAMPLES.forEach { example ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = DefendantBlueTint,
                                border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onRunQuickCommandText(example) }
                            ) {
                                Text(
                                    text = example,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DefendantBlue,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
