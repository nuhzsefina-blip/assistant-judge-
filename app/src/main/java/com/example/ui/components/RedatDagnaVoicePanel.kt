package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.NuhVoiceQueueState
import com.example.ai.NuhVoiceStatus
import com.example.ai.splitRedatDagnaChunks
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RedatDagnaVoicePanel(
    sourceId: String,
    text: String,
    voiceStatus: NuhVoiceStatus,
    queueState: NuhVoiceQueueState,
    errorMessage: String?,
    onPlayFromChunk: (Int) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "ረዳት ዳኛ — የትንታኔና የረቂቅ አንባቢ (Charon)",
    testTagPrefix: String = "voice_panel"
) {
    val previewChunks = remember(text) { splitRedatDagnaChunks(text, 450) }
    val isBoundToSource = queueState.sourceId == sourceId && queueState.totalChunks > 0
    val displayChunks = if (isBoundToSource) queueState.chunks else previewChunks
    val effectiveStatus = if (isBoundToSource) voiceStatus else NuhVoiceStatus.IDLE
    val currentChunkNumber = if (isBoundToSource && queueState.currentIndex >= 0) {
        queueState.currentIndex + 1
    } else {
        0
    }
    var showChunkList by remember { mutableStateOf(true) }

    val isLoading = effectiveStatus == NuhVoiceStatus.LOADING
    val isPlaying = effectiveStatus == NuhVoiceStatus.PLAYING
    val isPaused = effectiveStatus == NuhVoiceStatus.PAUSED
    val isActive = isLoading || isPlaying || isPaused

    val accentColor = when {
        isPlaying -> EmeraldTeal
        isLoading -> DefendantBlue
        isPaused -> JudicialGold
        effectiveStatus == NuhVoiceStatus.ERROR -> CoralDanger
        else -> DefendantBlue
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ChamberInputBg,
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.65f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_container")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header + Live Status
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
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = DefendantBlue
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.RecordVoiceOver,
                            contentDescription = null,
                            tint = JudicialGold,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = JudicialGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "ድምጽ: Charon • ሁኔታ: ${effectiveStatus.amharicLabel} • ክፍል $currentChunkNumber / ${displayChunks.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor
                        )
                    }
                }
            }

            // Error banner if synthesis/playback failed on this source
            if (isBoundToSource && effectiveStatus == NuhVoiceStatus.ERROR && !errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CoralDangerTint,
                    border = BorderStroke(1.dp, CoralDanger.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = CoralDanger,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            // Transport Controls Row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onPlayFromChunk(0) },
                    enabled = displayChunks.isNotEmpty() && !isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldTeal,
                        contentColor = ChamberMidnight,
                        disabledContainerColor = EmeraldTeal.copy(alpha = 0.35f),
                        disabledContentColor = ChamberMidnight.copy(alpha = 0.7f)
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${testTagPrefix}_play_btn")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isLoading) "በማዘጋጀት ላይ..." else "አንብብ",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (isPlaying) {
                    Button(
                        onClick = onPause,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialGoldTint,
                            contentColor = JudicialGold
                        ),
                        border = BorderStroke(1.dp, JudicialGold.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("${testTagPrefix}_pause_btn")
                    ) {
                        Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("አቁም", style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (isPaused) {
                    Button(
                        onClick = onResume,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DefendantBlueTint,
                            contentColor = DefendantBlue
                        ),
                        border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("${testTagPrefix}_resume_btn")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ቀጥል", style = MaterialTheme.typography.labelMedium)
                    }
                }

                OutlinedButton(
                    onClick = onPrevious,
                    enabled = isBoundToSource && queueState.currentIndex > 0 && !isLoading,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${testTagPrefix}_prev_btn")
                ) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("ቀዳሚ", style = MaterialTheme.typography.labelSmall)
                }

                OutlinedButton(
                    onClick = onNext,
                    enabled = isBoundToSource &&
                        queueState.currentIndex >= 0 &&
                        queueState.currentIndex + 1 < queueState.totalChunks &&
                        !isLoading,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${testTagPrefix}_next_btn")
                ) {
                    Text("ቀጣይ", style = MaterialTheme.typography.labelSmall)
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                }

                OutlinedButton(
                    onClick = onStop,
                    enabled = isActive,
                    border = BorderStroke(
                        1.dp,
                        if (isActive) CoralDanger.copy(alpha = 0.8f) else MaterialTheme.colorScheme.outline
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${testTagPrefix}_stop_btn")
                ) {
                    Icon(
                        Icons.Default.Stop,
                        contentDescription = null,
                        tint = if (isActive) CoralDanger else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "አቋርጥ",
                        color = if (isActive) CoralDanger else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            // Active Chunk Highlight Card
            if (isBoundToSource && queueState.currentChunkText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldTealTint,
                    border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "አሁን እየተነበበ ያለው ክፍል (${queueState.currentIndex + 1}/${queueState.totalChunks}):",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldTeal,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = queueState.currentChunkText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = NotoSerifEthiopicFamily
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Expandable Chunk Selector Queue
            if (displayChunks.size > 1) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showChunkList = !showChunkList }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "የንባብ ክፍሎች (${displayChunks.size}) — ከፈለጉት ክፍል ይምረጡ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = if (showChunkList) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "ክፍሎችን ክፈት ወይም ዝጋ",
                            tint = JudicialGold,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                AnimatedVisibility(visible = showChunkList) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 190.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        displayChunks.forEachIndexed { idx, chunk ->
                            val isCurrentChunk = isBoundToSource && idx == queueState.currentIndex
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isCurrentChunk) EmeraldTealTint else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isCurrentChunk) EmeraldTeal else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onPlayFromChunk(idx) }
                                    .testTag("${testTagPrefix}_chunk_$idx")
                            ) {
                                Text(
                                    text = "${idx + 1}. $chunk",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = NotoSerifEthiopicFamily
                                    ),
                                    color = if (isCurrentChunk) {
                                        EmeraldTeal
                                    } else {
                                        MaterialTheme.colorScheme.onBackground
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
