package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.JudicialEmeraldPrimary

enum class VoiceActionType(val titleAmharic: String, val subtitleAmharic: String) {
    TRANSCRIPTION_TO_TEXT(
        titleAmharic = "የድምፅ ጽሑፍ ቅየራ",
        subtitleAmharic = "የሚናገሩትን ድምፅ በትክክል ወደ አማርኛ ጽሑፍ ይቀይራል"
    ),
    VOICE_CONVERSATION(
        titleAmharic = "የድምፅ ውይይት",
        subtitleAmharic = "ከረዳት ዳኛው ጋር በድምፅ ይወያዩ፤ በድምፅም ይመልሳል"
    )
}

@Composable
fun VoiceRecordingModal(
    actionType: VoiceActionType,
    onActionTypeChange: (VoiceActionType) -> Unit,
    isRecording: Boolean,
    isProcessing: Boolean,
    amplitude: Float,
    targetName: String,
    onStartRecording: () -> Unit,
    onStopAndProcess: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    fun checkRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    var hasRecordPermission by remember { mutableStateOf(checkRecordPermission()) }
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasRecordPermission = checkRecordPermission()
                if (hasRecordPermission) {
                    permissionDeniedOnce = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasRecordPermission = granted || checkRecordPermission()
        if (hasRecordPermission) {
            permissionDeniedOnce = false
            onStartRecording()
        } else {
            permissionDeniedOnce = true
            Toast.makeText(
                context,
                "ማይክሮፎን ለመጠቀም ፈቃድ ያስፈልጋል። ከSettings 'Microphone' መፍቀድ ይችላሉ።",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isRecording) 1.25f else 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Dialog(
        onDismissRequest = {
            if (!isProcessing) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = !isProcessing,
            dismissOnClickOutside = !isProcessing,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                .padding(20.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = JudicialEmeraldPrimary.copy(alpha = 0.12f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (actionType == VoiceActionType.VOICE_CONVERSATION)
                                        Icons.Default.RecordVoiceOver
                                    else
                                        Icons.Default.Mic,
                                    contentDescription = null,
                                    tint = JudicialEmeraldPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = actionType.titleAmharic,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            )
                            val targetLabel = when (targetName) {
                                "CHAT_INPUT" -> "የውይይት ጽሑፍ"
                                "CASE_NOTES" -> "የዳኛ መመሪያና ትዕዛዝ"
                                "REFINE_INSTRUCTION" -> "የውሳኔ ረቂቅ ማሻሻያ መመሪያ"
                                "SEARCH_QUERY" -> "የህግ ፍለጋ"
                                else -> "ጽሑፍ"
                            }
                            Text(
                                text = "መዳረሻ: $targetLabel",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        enabled = !isProcessing,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "ዝጋ",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Action Type Selector (Toggle between Transcription & Conversation)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val isTranscription = actionType == VoiceActionType.TRANSCRIPTION_TO_TEXT
                    val isConversation = actionType == VoiceActionType.VOICE_CONVERSATION

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isTranscription) MaterialTheme.colorScheme.surface else Color.Transparent
                            )
                            .clickable(enabled = !isRecording && !isProcessing) {
                                onActionTypeChange(VoiceActionType.TRANSCRIPTION_TO_TEXT)
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.TextFields,
                                contentDescription = null,
                                tint = if (isTranscription) JudicialEmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ወደ ጽሑፍ ቀይር",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isTranscription) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isTranscription) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isConversation) MaterialTheme.colorScheme.surface else Color.Transparent
                            )
                            .clickable(enabled = !isRecording && !isProcessing) {
                                onActionTypeChange(VoiceActionType.VOICE_CONVERSATION)
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.RecordVoiceOver,
                                contentDescription = null,
                                tint = if (isConversation) JudicialEmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "የድምፅ ውይይት",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isConversation) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isConversation) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Animated Mic & Pulse Area
                Box(
                    modifier = Modifier
                        .size(140.dp)
                        .testTag("voice_modal_center_box"),
                    contentAlignment = Alignment.Center
                ) {
                    // Pulsing Ring when Recording
                    if (isRecording) {
                        val dynamicScale = (1f + (amplitude * 0.8f)).coerceIn(1f, 1.6f)
                        Box(
                            modifier = Modifier
                                .size(130.dp)
                                .scale(dynamicScale)
                                .clip(CircleShape)
                                .background(JudicialEmeraldPrimary.copy(alpha = 0.15f))
                        )
                        Box(
                            modifier = Modifier
                                .size(110.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .background(JudicialEmeraldPrimary.copy(alpha = 0.25f))
                        )
                    }

                    // Main Circle Button
                    val buttonColor by animateColorAsState(
                        targetValue = when {
                            isProcessing -> MaterialTheme.colorScheme.surfaceVariant
                            isRecording -> Color(0xFFD32F2F) // Red stop
                            else -> JudicialEmeraldPrimary
                        },
                        label = "btnColor"
                    )

                    Surface(
                        shape = CircleShape,
                        color = buttonColor,
                        shadowElevation = if (isRecording) 8.dp else 4.dp,
                        modifier = Modifier
                            .size(86.dp)
                            .clickable(enabled = !isProcessing) {
                                if (!hasRecordPermission) {
                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    if (isRecording) {
                                        onStopAndProcess()
                                    } else {
                                        onStartRecording()
                                    }
                                }
                            }
                            .testTag("record_toggle_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isProcessing) {
                                CircularProgressIndicator(
                                    color = JudicialEmeraldPrimary,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(36.dp)
                                )
                            } else if (isRecording) {
                                Icon(
                                    imageVector = Icons.Default.Stop,
                                    contentDescription = "መቅረፅ አቁም",
                                    tint = Color.White,
                                    modifier = Modifier.size(38.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = "መቅረፅ ጀምር",
                                    tint = Color.White,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Status Message Text
                Text(
                    text = when {
                        isProcessing -> "ድምፅዎን በማዳመጥና በህግ ትንታኔ በመተርጎም ላይ..."
                        isRecording -> "እየተደመጠ ነው... ንግግርዎን እንደጨረሱ ቀዩን ቁልፍ ይጫኑ"
                        !hasRecordPermission -> "ለመናገር የማይክሮፎን ፈቃድ ይስጡ"
                        else -> "ለመጀመር የማይክሮፎን ምልክቱን ይጫኑ"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isRecording || isProcessing) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isRecording) Color(0xFFD32F2F) else MaterialTheme.colorScheme.onSurface
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                // Subtitle
                Text(
                    text = actionType.subtitleAmharic,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp, start = 16.dp, end = 16.dp)
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Bottom Action Button
                if (isRecording) {
                    Button(
                        onClick = onStopAndProcess,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFD32F2F)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (actionType == VoiceActionType.VOICE_CONVERSATION) "አጠናቅቅና መልስ አድምጥ" else "አጠናቅቅና ወደ ጽሑፍ ቀይር",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                } else if (!isProcessing) {
                    Button(
                        onClick = {
                            if (!hasRecordPermission) {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                onStartRecording()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialEmeraldPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (hasRecordPermission) "መናገር ጀምር" else "የማይክሮፎን ፈቃድ ስጥ",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    if (!hasRecordPermission && permissionDeniedOnce) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                try {
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    Toast.makeText(context, "የስልክ ቅንብር መክፈት አልተቻለም", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("voice_open_settings_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("የስልክ ቅንብር ክፈት (Settings)")
                        }
                    }
                }
            }
        }
    }
}
