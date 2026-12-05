package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChatMessage
import com.example.data.model.LegalAttachment
import com.example.ui.components.JudgeChip
import com.example.ui.components.VoiceActionType
import com.example.ui.theme.JudicialEmeraldPrimary
import com.example.ui.theme.JudicialGoldSecondary
import com.example.ui.theme.JudicialPlumAccent
import com.example.ui.theme.JudicialSlateTertiary
import com.example.ui.theme.judicialOutlinedTextFieldColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscussionChatScreen(
    messages: List<ChatMessage>,
    input: String,
    onInputChange: (String) -> Unit,
    attachments: List<LegalAttachment>,
    onAddAttachments: (List<Uri>) -> Unit,
    onRemoveAttachment: (LegalAttachment) -> Unit,
    isProcessing: Boolean,
    onSendMessage: () -> Unit,
    onSummarizeAttachment: () -> Unit,
    onSaveDiscussionToArchive: () -> Unit,
    onSaveMessageToArchive: (title: String, text: String, category: String) -> Unit,
    onResetChat: () -> Unit,
    onOpenVoiceModal: (VoiceActionType) -> Unit = {},
    onToggleSpeakText: (String, String) -> Unit = { _, _ -> },
    isTtsSpeaking: Boolean = false,
    currentSpeakingId: String? = null,
    onSearchInApp: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDarkTheme = isSystemInDarkTheme()
    val emeraldTint = if (isDarkTheme) Color(0xFF34D399) else JudicialEmeraldPrimary
    val goldTint = if (isDarkTheme) Color(0xFFFBBF24) else JudicialGoldSecondary
    val blueTint = if (isDarkTheme) Color(0xFF60A5FA) else JudicialSlateTertiary
    val plumTint = if (isDarkTheme) Color(0xFFA78BFA) else JudicialPlumAccent
    val pdfRedTint = if (isDarkTheme) Color(0xFFF87171) else Color(0xFFD32F2F)

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isKeyboardOpen = WindowInsets.ime.getBottom(density) > 0
    var showControlsWhenTyping by remember { mutableStateOf(false) }

    val showScrollToTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex >= 2 ||
                (listState.firstVisibleItemIndex == 1 && listState.firstVisibleItemScrollOffset > 120)
        }
    }
    val showScrollToBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            if (total == 0) {
                false
            } else {
                val lastVisible = info.visibleItemsInfo.lastOrNull()
                lastVisible == null ||
                    lastVisible.index < total - 1 ||
                    (lastVisible.offset + lastVisible.size) > (info.viewportEndOffset + 48)
            }
        }
    }

    // Photo picker (Images)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) onAddAttachments(uris)
    }

    // Document & File picker (PDFs, Docs, Text files)
    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onAddAttachments(uris)
    }

    // Auto scroll down when messages arrive or keyboard opens
    LaunchedEffect(messages.size, isProcessing, isKeyboardOpen) {
        if (messages.isNotEmpty()) {
            delay(60)
            val targetIndex = if (isProcessing) messages.size else (messages.size - 1).coerceAtLeast(0)
            listState.animateScrollToItem(targetIndex)
        }
    }

    // Outer container: fills screen with imePadding so input card sits flush above keyboard
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        // Compact judicial banner bar (collapses to a sleek single row while typing)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (isKeyboardOpen && !showControlsWhenTyping) {
                    // Single compact row when keyboard is open to leave maximum space for messages + input
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Gavel,
                                contentDescription = null,
                                tint = emeraldTint,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ውይይትና ማጠቃለያ",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = JudicialEmeraldPrimary.copy(alpha = if (isDarkTheme) 0.24f else 0.14f),
                                border = BorderStroke(1.dp, emeraldTint.copy(alpha = 0.55f)),
                                modifier = Modifier.clickable { onOpenVoiceModal(VoiceActionType.VOICE_CONVERSATION) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.RecordVoiceOver,
                                        contentDescription = "የድምፅ ውይይት",
                                        tint = emeraldTint,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "ድምፅ",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = emeraldTint
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = JudicialSlateTertiary.copy(alpha = if (isDarkTheme) 0.24f else 0.13f),
                                border = BorderStroke(1.dp, blueTint.copy(alpha = 0.55f)),
                                modifier = Modifier.clickable { showControlsWhenTyping = true }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = "ቅንብር",
                                        tint = blueTint,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "ቅንብር",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = blueTint
                                    )
                                }
                            }

                            IconButton(
                                onClick = onResetChat,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "አዲስ ውይይት",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                } else {
                    // Full responsive FlowRow header when keyboard is closed or controls expanded
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Gavel,
                                contentDescription = null,
                                tint = emeraldTint,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ውይይትና ማጠቃለያ",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            JudgeChip(name = "ዳኛ ኑህ መሀመድ", isHighlight = true)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Voice Conversation Mode Button
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = JudicialEmeraldPrimary.copy(alpha = if (isDarkTheme) 0.24f else 0.14f),
                                border = BorderStroke(1.dp, emeraldTint.copy(alpha = 0.55f)),
                                modifier = Modifier.clickable { onOpenVoiceModal(VoiceActionType.VOICE_CONVERSATION) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.RecordVoiceOver,
                                        contentDescription = "የድምፅ ውይይት",
                                        tint = emeraldTint,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "የድምፅ ውይይት",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = emeraldTint,
                                        maxLines = 1
                                    )
                                }
                            }

                            // Save whole conversation to archives
                            if (messages.size > 1) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = JudicialGoldSecondary.copy(alpha = if (isDarkTheme) 0.24f else 0.15f),
                                    border = BorderStroke(1.dp, goldTint.copy(alpha = 0.6f)),
                                    modifier = Modifier.clickable { onSaveDiscussionToArchive() }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Archive,
                                            contentDescription = "አስቀምጥ",
                                            tint = goldTint,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "ውይይቱን አስቀምጥ",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            // Collapse model & role options when typing
                            if (isKeyboardOpen) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = JudicialEmeraldPrimary,
                                    modifier = Modifier.clickable { showControlsWhenTyping = false }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Tune,
                                            contentDescription = "ቅንብር ደብቅ",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "ቅንብር ደብቅ",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            // Reset chat
                            IconButton(
                                onClick = onResetChat,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "አዲስ ውይይት",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = !isKeyboardOpen || showControlsWhenTyping) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        // Quick 3 Sample Prompt Templates (Vibrant & High Contrast)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "የናሙና ስልት:",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = emeraldTint
                            )
                            listOf(
                                Triple(
                                    "የይግባኝ ፍርድ ናሙና",
                                    "በይግባኝ ፍርድ ናሙና (መ/ቁ 31513) አፃፃፍ ስልት መሰረት: ",
                                    JudicialSlateTertiary to blueTint
                                ),
                                Triple(
                                    "የቀጥታ ፍርድ ናሙና",
                                    "በቀጥታ ፍርድ ናሙና አፃፃፍ ስልት መሰረት: ",
                                    JudicialEmeraldPrimary to emeraldTint
                                ),
                                Triple(
                                    "የብይን ናሙና",
                                    "በብይን ናሙና አፃፃፍ ስልት መሰረት: ",
                                    JudicialPlumAccent to plumTint
                                )
                            ).forEach { (label, prefix, colorsPair) ->
                                val (solidBase, borderTint) = colorsPair
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = solidBase.copy(alpha = if (isDarkTheme) 0.24f else 0.13f),
                                    border = BorderStroke(1.1.dp, borderTint.copy(alpha = 0.6f)),
                                    modifier = Modifier.clickable {
                                        if (!input.startsWith(prefix)) {
                                            onInputChange(prefix + input)
                                        }
                                    }
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                )
            }
        }

        // Full Screen Scrollable Chat Messages with Scroll-to-Top / Scroll-to-Bottom controls
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 56.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(messages, key = { _, it -> it.id }) { index, msg ->
                    val isSpeakingThis = isTtsSpeaking && currentSpeakingId == "voice_chat_${msg.id}"
                    val isStreamingMsg = isProcessing && !msg.isUser && index == messages.lastIndex
                    ChatMessageItem(
                        message = msg,
                        context = context,
                        isSpeakingThis = isSpeakingThis,
                        isStreaming = isStreamingMsg,
                        onToggleSpeak = { text -> onToggleSpeakText(text, "voice_chat_${msg.id}") },
                        onSaveToArchive = {
                            val title = if (msg.text.contains("ማጠቃለያ")) "የተጠቃለለ የህግ ሰነድ" else "የዳኝነት ውይይት ምክክር"
                            val cat = if (msg.text.contains("ማጠቃለያ")) "ማጠቃለያ" else "ውይይት"
                            onSaveMessageToArchive(title, msg.text, cat)
                        },
                        onSearchInApp = onSearchInApp
                    )
                }

                if (isProcessing) {
                    item(key = "chat_processing_indicator") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = emeraldTint,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "ሰነዶችን በማንበብ፣ ማጠቃለያና የህግ ትንተና በማዘጋጀት ላይ...",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                    color = emeraldTint
                                )
                            }
                        }
                    }
                }
            }

            // Floating Scroll-to-Top pill when scrolled down
            androidx.compose.animation.AnimatedVisibility(
                visible = showScrollToTop,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.2.dp, emeraldTint.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .size(36.dp)
                        .clickable {
                            scope.launch { listState.animateScrollToItem(0) }
                        }
                        .testTag("chat_scroll_to_top_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowUp,
                            contentDescription = "ወደ ላይ ሸብልል",
                            tint = emeraldTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Floating Scroll-to-Bottom pill when scrolled up away from newest message
            androidx.compose.animation.AnimatedVisibility(
                visible = showScrollToBottom && messages.isNotEmpty(),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 8.dp, end = 12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = JudicialEmeraldPrimary.copy(alpha = 0.95f),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .size(36.dp)
                        .clickable {
                            scope.launch {
                                val bottomIdx = if (isProcessing) messages.size else (messages.size - 1).coerceAtLeast(0)
                                listState.animateScrollToItem(bottomIdx)
                            }
                        }
                        .testTag("chat_scroll_to_bottom_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "ወደ ታች ሸብልል",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Attached Files / Photos Strip
        AnimatedVisibility(visible = attachments.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "የተያያዙ ${attachments.size} ሰነዶች/ፎቶዎች:",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = emeraldTint
                        )

                        // Quick summarize button for attached files
                        Button(
                            onClick = onSummarizeAttachment,
                            enabled = !isProcessing,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = JudicialGoldSecondary,
                                contentColor = Color.White,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ይህን ሰነድ አጠቃልል", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(attachments, key = { it.id }) { att ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            att.isPdf -> Icons.Default.PictureAsPdf
                                            att.isImage -> Icons.Default.AddPhotoAlternate
                                            else -> Icons.Default.Description
                                        },
                                        contentDescription = null,
                                        tint = if (att.isPdf) pdfRedTint else emeraldTint,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = att.name,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 120.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    IconButton(
                                        onClick = { onRemoveAttachment(att) },
                                        modifier = Modifier.size(16.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "አስወግድ",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Input Area - Full width clear field + compact action bar underneath
        Card(
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Full-width Text Input Field so typed Amharic/English characters are always wide & clearly visible
                OutlinedTextField(
                    value = input,
                    onValueChange = onInputChange,
                    placeholder = {
                        Text(
                            text = "የሚወያዩበትን ጥያቄ ወይም የሚጠቃለል ጽሑፍ እዚህ ይጻፉ...",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    textStyle = LocalTextStyle.current.copy(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    colors = judicialOutlinedTextFieldColors(),
                    minLines = 1,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Default
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_input_field"),
                    shape = RoundedCornerShape(14.dp)
                )

                // Compact Action Toolbar directly below input field
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Left: Photo, Document, Voice Input buttons
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = "ፎቶ አያይዝ",
                                tint = emeraldTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                documentPicker.launch(arrayOf("*/*"))
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AttachFile,
                                contentDescription = "ሰነድ/PDF አያይዝ",
                                tint = goldTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                onOpenVoiceModal(VoiceActionType.TRANSCRIPTION_TO_TEXT)
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("voice_input_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "በድምፅ ጻፍ (Voice Input)",
                                tint = blueTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Right: Quick Summarize + Clear Send Button
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val hasPayload = (input.isNotBlank() || attachments.isNotEmpty()) && !isProcessing

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (hasPayload) JudicialGoldSecondary.copy(alpha = if (isDarkTheme) 0.25f else 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (hasPayload) BorderStroke(1.dp, goldTint.copy(alpha = 0.6f)) else null,
                            modifier = Modifier
                                .height(40.dp)
                                .clickable(enabled = hasPayload) { onSummarizeAttachment() }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "አጠቃልል",
                                    tint = if (hasPayload) goldTint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "አጠቃልል",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (hasPayload) goldTint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                            }
                        }

                        Button(
                            onClick = onSendMessage,
                            enabled = hasPayload,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = JudicialEmeraldPrimary,
                                contentColor = Color.White,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(42.dp)
                                .testTag("chat_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "ተወያይ/ላክ",
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "ላክ",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChatMessageItem(
    message: ChatMessage,
    context: Context,
    isSpeakingThis: Boolean = false,
    isStreaming: Boolean = false,
    onToggleSpeak: (String) -> Unit = {},
    onSaveToArchive: () -> Unit,
    onSearchInApp: (String) -> Unit = {}
) {
    val isDarkTheme = isSystemInDarkTheme()
    val emeraldTint = if (isDarkTheme) Color(0xFF34D399) else JudicialEmeraldPrimary
    val goldTint = if (isDarkTheme) Color(0xFFFBBF24) else JudicialGoldSecondary
    val blueTint = if (isDarkTheme) Color(0xFF60A5FA) else JudicialSlateTertiary

    val isUser = message.isUser
    val alignment = if (isUser) Alignment.End else Alignment.Start
    var isSaved by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            color = if (isUser) JudicialEmeraldPrimary else MaterialTheme.colorScheme.surface,
            tonalElevation = if (isUser) 0.dp else 2.dp,
            modifier = Modifier
                .widthIn(max = 330.dp)
                .then(
                    if (!isUser) {
                        Modifier.border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                            RoundedCornerShape(16.dp)
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (!isUser) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = goldTint,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "ረዳት ዳኛ (High Court Assistant)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = emeraldTint,
                                fontSize = 11.sp
                            )
                        }

                        // Direct Save to Archive Button
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isSaved) emeraldTint.copy(alpha = 0.16f) else JudicialGoldSecondary.copy(alpha = if (isDarkTheme) 0.24f else 0.15f),
                            border = BorderStroke(0.8.dp, if (isSaved) emeraldTint.copy(alpha = 0.5f) else goldTint.copy(alpha = 0.55f)),
                            modifier = Modifier.clickable {
                                onSaveToArchive()
                                isSaved = true
                                Toast.makeText(context, "ወደ Archives በቋሚነት ተቀምጧል!", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Default.Check else Icons.Default.Archive,
                                    contentDescription = "አስቀምጥ",
                                    tint = if (isSaved) emeraldTint else goldTint,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = if (isSaved) "ተቀምጧል" else "አስቀምጥ",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSaved) emeraldTint else goldTint
                                )
                            }
                        }
                    }
                }

                // If user attached files or images
                if (message.attachedFiles.isNotEmpty()) {
                    Text(
                        text = "የተያያዙ ${message.attachedFiles.size} ሰነዶች/ፎቶዎች:",
                        fontSize = 10.sp,
                        color = if (isUser) Color.White.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        items(message.attachedFiles, key = { it.id }) { file ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isUser) Color.White.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = if (file.isPdf) Icons.Default.PictureAsPdf else Icons.Default.Description,
                                        contentDescription = null,
                                        tint = if (isUser) Color.White else emeraldTint,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = file.name,
                                        fontSize = 10.sp,
                                        color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 100.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (isStreaming) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 21.sp
                        ),
                        color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    SelectionContainer {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                lineHeight = 21.sp
                            ),
                            color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Automatic Legal Citations Extraction with Clickable In-App / Online Reference Search (deferred until streaming completes)
                if (!isUser && !isStreaming) {
                    val extractedCitations = remember(message.text) {
                        com.example.util.LegalCitationHelper.extractLegalCitations(message.text)
                    }
                    if (extractedCitations.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        com.example.ui.components.LegalCitationsCard(
                            citations = extractedCitations,
                            onSearchInApp = onSearchInApp
                        )
                    }
                }

                if (!isUser) {
                    Row(
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        // Speak / Listen aloud Button
                        IconButton(
                            onClick = { onToggleSpeak(message.text) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = if (isSpeakingThis) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isSpeakingThis) "አቁም" else "በድምፅ አድምጥ",
                                tint = if (isSpeakingThis) Color(0xFFEF4444) else emeraldTint,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        // Share
                        IconButton(
                            onClick = {
                                val intent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, message.text)
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(intent, "አጋራ"))
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "አጋራ",
                                tint = blueTint,
                                modifier = Modifier.size(15.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        // Copy
                        IconButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("የፍርድ ቤት ውይይት", message.text)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "ተቀድቷል", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "ቅዳ",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
