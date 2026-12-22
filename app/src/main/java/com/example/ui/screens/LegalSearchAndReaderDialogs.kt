package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import com.example.ai.NuhVoiceQueueState
import com.example.ai.NuhVoiceStatus
import com.example.data.CaseEntity
import com.example.data.CaseType
import com.example.ui.components.RedatDagnaVoicePanel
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

enum class LegalSearchScope(val amharicLabel: String) {
    ALL("ሁሉም"),
    CASSATION("የሰበር ውሳኔ"),
    LAW("የኢትዮጵያ ሕጎች / አዋጅ")
}

data class DocViewerPayload(
    val title: String,
    val subtitle: String = "",
    val bodyText: String,
    val caseEntity: CaseEntity? = null
)

data class LocalTrainingMatch(
    val entity: CaseEntity,
    val score: Int,
    val snippet: String
)

private val QUICK_LEGAL_SITES = listOf("chilot.me", "fsc.gov.et", "abyssinialaw.com")

fun buildStructuredLegalSearchQuery(
    rawQuery: String,
    scope: LegalSearchScope,
    siteFilter: String
): String {
    val cleanQuery = rawQuery.trim()
    val cleanSite = siteFilter.trim()
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("site:")
        .trimEnd('/')

    val parts = mutableListOf<String>()
    if (cleanQuery.isNotBlank()) {
        parts.add(cleanQuery)
    }
    when (scope) {
        LegalSearchScope.ALL -> {
            if (cleanQuery.isNotBlank()) {
                parts.add("የኢትዮጵያ ሕግ OR ሰበር ውሳኔ")
            }
        }
        LegalSearchScope.CASSATION -> {
            parts.add("የፌዴራል ጠቅላይ ፍርድ ቤት ሰበር ሰሚ ችሎት ውሳኔ Federal Supreme Court Cassation")
        }
        LegalSearchScope.LAW -> {
            parts.add("የኢትዮጵያ ሕግ አዋጅ Proclamation Federal Negarit Gazeta")
        }
    }
    if (cleanSite.isNotBlank()) {
        parts.add("site:$cleanSite")
    }
    return parts.joinToString(" ").trim()
}

fun findLocalTrainingMatches(
    rawQuery: String,
    scope: LegalSearchScope,
    archivedCases: List<CaseEntity>
): List<LocalTrainingMatch> {
    val q = rawQuery.trim()
    if (q.isBlank() || archivedCases.isEmpty()) return emptyList()

    val tokens = q.lowercase()
        .split(Regex("""\s+"""))
        .map { it.trim() }
        .filter { it.length >= 2 }
        .ifEmpty { listOf(q.lowercase()) }

    return archivedCases.mapNotNull { item ->
        val fullText = buildString {
            if (item.fileNumber.isNotBlank()) append("መ/ቁ ${item.fileNumber} ")
            if (item.judgesText.isNotBlank()) append("ዳኞች: ${item.judgesText} ")
            if (item.judgeDirection.isNotBlank()) append("${item.judgeDirection} ")
            if (item.step1ExtractionText.isNotBlank()) append("${item.step1ExtractionText} ")
            append(item.draftText)
        }
        val lowerFull = fullText.lowercase()
        val matchedCount = tokens.count { token -> token in lowerFull }
        val exactPhrase = q.lowercase() in lowerFull
        if (matchedCount == 0 && !exactPhrase) return@mapNotNull null

        var score = matchedCount * 20 + if (exactPhrase) 40 else 0
        if (scope == LegalSearchScope.CASSATION && ("ሰበር" in lowerFull || "cassation" in lowerFull)) {
            score += 25
        } else if (scope == LegalSearchScope.LAW && ("አንቀጽ" in lowerFull || "አዋጅ" in lowerFull || "ሕግ" in lowerFull)) {
            score += 20
        }

        val firstToken = tokens.firstOrNull { it in lowerFull } ?: q.lowercase()
        val hitIdx = lowerFull.indexOf(firstToken).coerceAtLeast(0)
        val start = (hitIdx - 70).coerceAtLeast(0)
        val end = (hitIdx + 170).coerceAtMost(fullText.length)
        val snippet = buildString {
            if (start > 0) append("...")
            append(fullText.substring(start, end).replace(Regex("""\s+"""), " ").trim())
            if (end < fullText.length) append("...")
        }

        LocalTrainingMatch(
            entity = item,
            score = score,
            snippet = snippet
        )
    }.sortedByDescending { it.score }.take(15)
}

fun formatLocalMatchForClipboard(match: LocalTrainingMatch): String {
    val typeLabel = CaseType.fromName(match.entity.caseType).amharicLabel
    return buildString {
        appendLine("መ/ቁ ${match.entity.fileNumber.ifBlank { "---" }} • $typeLabel")
        if (match.entity.ethiopianDate.isNotBlank() || match.entity.judgesText.isNotBlank()) {
            appendLine(
                "ቀን: ${match.entity.ethiopianDate.ifBlank { "-" }} • ዳኞች: ${match.entity.judgesText.ifBlank { "-" }}"
            )
        }
        val extraction = match.entity.step1ExtractionText.trim()
        val draft = match.entity.draftText.trim()
        when {
            extraction.isNotBlank() && draft.isNotBlank() -> {
                appendLine(extraction)
                appendLine(draft.take(1200))
            }
            draft.isNotBlank() -> appendLine(draft.take(1500))
            extraction.isNotBlank() -> appendLine(extraction)
            match.snippet.isNotBlank() -> appendLine(match.snippet)
        }
    }.trim()
}

fun formatLegalSearchResultsForClipboard(
    rawQuery: String,
    scope: LegalSearchScope,
    builtSearchQuery: String,
    localMatches: List<LocalTrainingMatch>
): String = buildString {
    appendLine("⚖️ የኑህ ረዳት ዳኛና ወዳጅ — የፍለጋ ውጤቶች")
    if (rawQuery.isNotBlank()) {
        appendLine("የፍለጋ ቃል፦ ${rawQuery.trim()} (${scope.amharicLabel})")
    }
    if (builtSearchQuery.isNotBlank()) {
        appendLine("የተዋቀረ ፍለጋ፦ $builtSearchQuery")
    }
    if (localMatches.isNotEmpty()) {
        appendLine()
        appendLine("📚 ከመማሪያ ውሳኔዎች የተገኙ (${localMatches.size})፦")
        localMatches.forEachIndexed { index, match ->
            appendLine()
            appendLine("${index + 1}. ${formatLocalMatchForClipboard(match)}")
        }
    }
}.trim()

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentReaderModal(
    payload: DocViewerPayload,
    onCopyText: (String) -> Unit,
    onSendToCompanion: (DocViewerPayload) -> Unit,
    onExportPdf: ((CaseEntity) -> Unit)?,
    onExportWord: ((CaseEntity) -> Unit)? = null,
    voiceStatus: NuhVoiceStatus = NuhVoiceStatus.IDLE,
    voiceQueueState: NuhVoiceQueueState = NuhVoiceQueueState(),
    voiceEngineError: String? = null,
    onStartVoiceReader: ((text: String, sourceId: String, sourceTitle: String, startIndex: Int) -> Unit)? = null,
    onPauseVoiceReader: () -> Unit = {},
    onResumeVoiceReader: () -> Unit = {},
    onPreviousVoiceChunk: () -> Unit = {},
    onNextVoiceChunk: () -> Unit = {},
    onStopVoiceReader: () -> Unit = {},
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    val docSourceId = remember(payload.title, payload.bodyText) {
        "doc_viewer_${payload.title.hashCode()}_${payload.bodyText.length}"
    }
    var showVoiceReader by remember { mutableStateOf(false) }
    val isVoiceBound = voiceQueueState.sourceId == docSourceId && voiceQueueState.totalChunks > 0

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.2.dp, JudicialGold.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 720.dp)
                .padding(vertical = 16.dp)
                .testTag("doc_viewer_modal")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 1. Toolbar (nuhRedatDocViewerModal toolbar)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(JudicialGoldTint)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        tint = JudicialGold,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = payload.title.ifBlank { "መዝገብ.docx" },
                            style = MaterialTheme.typography.titleMedium,
                            color = JudicialGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (payload.subtitle.isNotBlank()) {
                            Text(
                                text = payload.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, CoralDanger.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("doc_viewer_close_button")
                    ) {
                        Text("ዝጋ ✕", color = CoralDanger, style = MaterialTheme.typography.labelMedium)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                // 2. Document Sheet Body (redat-doc-sheet)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = if (showVoiceReader || isVoiceBound) 310.dp else 450.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ChamberInputBg,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (payload.bodyText.isBlank()) {
                            Text(
                                text = "የዚህ ሰነድ ጽሁፍ በቀጥታ አልተገኘም (ስካን የተደረገ PDF ከሆነ Gemini AI በራዕይ ያነበዋል)።",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(18.dp)
                            )
                        } else {
                            SelectionContainer {
                                Text(
                                    text = payload.bodyText,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontFamily = NotoSerifEthiopicFamily,
                                        lineHeight = 25.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = (showVoiceReader || isVoiceBound) && payload.bodyText.isNotBlank() && onStartVoiceReader != null) {
                    Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        RedatDagnaVoicePanel(
                            sourceId = docSourceId,
                            text = payload.bodyText,
                            voiceStatus = voiceStatus,
                            queueState = voiceQueueState,
                            errorMessage = voiceEngineError,
                            onPlayFromChunk = { chunkIdx ->
                                onStartVoiceReader?.invoke(
                                    payload.bodyText,
                                    docSourceId,
                                    payload.title.ifBlank { "የመዝገብ ማንበቢያ (Charon)" },
                                    chunkIdx
                                )
                            },
                            onPause = onPauseVoiceReader,
                            onResume = onResumeVoiceReader,
                            onPrevious = onPreviousVoiceChunk,
                            onNext = onNextVoiceChunk,
                            onStop = onStopVoiceReader,
                            title = "የሰነድ ድምፅ አንባቢ (Charon)",
                            testTagPrefix = "doc_viewer_voice_panel"
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                // 3. Reader Actions Footer
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (payload.bodyText.isNotBlank()) {
                        if (onStartVoiceReader != null) {
                            OutlinedButton(
                                onClick = { showVoiceReader = !showVoiceReader },
                                border = BorderStroke(
                                    1.dp,
                                    if (showVoiceReader || isVoiceBound) EmeraldTeal else DefendantBlue.copy(alpha = 0.65f)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("doc_viewer_voice_toggle_btn")
                            ) {
                                Icon(
                                    Icons.Default.RecordVoiceOver,
                                    contentDescription = "በድምፅ አንብብ",
                                    tint = if (showVoiceReader || isVoiceBound) EmeraldTeal else DefendantBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (showVoiceReader || isVoiceBound) "አንባቢ ክፍት ነው" else "በድምፅ አንብብ",
                                    color = if (showVoiceReader || isVoiceBound) EmeraldTeal else DefendantBlue,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { onCopyText(payload.bodyText) },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ጽሁፍ ቅዳ", style = MaterialTheme.typography.labelMedium)
                        }

                        Button(
                            onClick = { onSendToCompanion(payload) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DefendantBlueTint,
                                contentColor = DefendantBlue
                            ),
                            border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ወደ ወዳጄ ላክ", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    val entity = payload.caseEntity
                    if (entity != null && onExportPdf != null) {
                        Button(
                            onClick = { onExportPdf(entity) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = JudicialGold,
                                contentColor = ChamberMidnight
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("PDF", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    if (entity != null && onExportWord != null) {
                        Button(
                            onClick = { onExportWord(entity) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DefendantBlueTint,
                                contentColor = DefendantBlue
                            ),
                            border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("reader_export_word_button")
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Word", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LegalCassationSearchModal(
    archivedCases: List<CaseEntity>,
    query: String,
    scope: LegalSearchScope,
    siteFilter: String,
    isRecordingVoice: Boolean,
    recordingDurationSec: Int,
    isTranscribingVoice: Boolean,
    onQueryChange: (String) -> Unit,
    onScopeChange: (LegalSearchScope) -> Unit,
    onSiteFilterChange: (String) -> Unit,
    onStartVoiceSearch: () -> Unit,
    onStopVoiceSearch: () -> Unit,
    onOpenDocViewer: (DocViewerPayload) -> Unit,
    onCopyText: (String) -> Unit,
    onSearchGoogleWeb: (String) -> Unit,
    onSendToCompanionChat: (builtQuery: String, rawQuery: String) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    var copyFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copyFeedback) {
        if (copyFeedback != null) {
            delay(2200)
            copyFeedback = null
        }
    }

    val builtSearchQuery = remember(query, scope, siteFilter) {
        buildStructuredLegalSearchQuery(query, scope, siteFilter)
    }

    val localMatches = remember(query, scope, archivedCases) {
        findLocalTrainingMatches(query, scope, archivedCases)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.3.dp, EmeraldTeal.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .widthIn(max = 720.dp)
                .padding(vertical = 14.dp)
                .testTag("legal_cassation_search_modal")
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
                            imageVector = Icons.Default.Balance,
                            contentDescription = null,
                            tint = JudicialGold,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "⚖️ የኑህ ረዳት ዳኛና ወዳጅ — የሰበር ውሳኔ፣ የሕግ እና የመማሪያ መዝገቦች ፍለጋ",
                            style = MaterialTheme.typography.titleMedium,
                            color = JudicialGold
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("legal_search_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "ዝጋ",
                            tint = CoralDanger
                        )
                    }
                }

                AnimatedVisibility(visible = copyFeedback != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmeraldTealTint,
                        border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = EmeraldTeal,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = copyFeedback.orEmpty(),
                                style = MaterialTheme.typography.labelLarge,
                                color = EmeraldTeal
                            )
                        }
                    }
                }

                // Scope Radio Filter Row
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LegalSearchScope.entries.forEach { option ->
                        val selected = scope == option
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) JudicialGoldTint else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (selected) JudicialGold else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onScopeChange(option) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(end = 12.dp, start = 4.dp, top = 2.dp, bottom = 2.dp)
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { onScopeChange(option) },
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = JudicialGold,
                                        unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                                Text(
                                    text = option.amharicLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) JudicialGold else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Query Input with Voice-to-Text Mic Button
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("ሕግ፣ አንቀጽ፣ መ/ቁ ወይም የሰበር ጭብጥ ይጻፉ (ወይም በ🎤 ይናገሩ)...") },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = JudicialGold)
                    },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (query.isNotEmpty() && !isRecordingVoice) {
                                IconButton(
                                    onClick = { onQueryChange("") },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "አጽዳ", tint = CoralDanger)
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (isRecordingVoice) onStopVoiceSearch() else onStartVoiceSearch()
                                },
                                enabled = !isTranscribingVoice,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("legal_search_voice_mic_btn")
                            ) {
                                when {
                                    isTranscribingVoice -> CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = JudicialGold
                                    )
                                    isRecordingVoice -> Icon(
                                        imageVector = Icons.Default.Stop,
                                        contentDescription = "የድምፅ ፍለጋ አቁም",
                                        tint = CoralDanger
                                    )
                                    else -> Icon(
                                        imageVector = Icons.Default.Mic,
                                        contentDescription = "በድምጽ ፈልግ (Voice-to-Text)",
                                        tint = EmeraldTeal
                                    )
                                }
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = if (isRecordingVoice) CoralDanger else JudicialGold,
                        unfocusedBorderColor = if (isRecordingVoice) CoralDanger else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("legal_search_query_input")
                )

                AnimatedVisibility(visible = isRecordingVoice || isTranscribingVoice) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isRecordingVoice) CoralDangerTint else DefendantBlueTint,
                        border = BorderStroke(
                            1.dp,
                            if (isRecordingVoice) CoralDanger.copy(alpha = 0.7f) else DefendantBlue.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isRecordingVoice) {
                                "🔴 የፍለጋ ቃሉን ይናገሩ (${recordingDurationSec}s) — ሲጨርሱ ⏹ ይንኩ"
                            } else {
                                "🎙️ ድምፁን ወደ የፍለጋ ጽሁፍ በመቀየር ላይ..."
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isRecordingVoice) CoralDanger else DefendantBlue,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                // Optional Site Filter Input + Quick Legal Site Chips
                OutlinedTextField(
                    value = siteFilter,
                    onValueChange = onSiteFilterChange,
                    placeholder = { Text("የተወሰነ ድረ-ገጽ ለመለየት (አማራጭ)") },
                    leadingIcon = {
                        Icon(Icons.Default.Public, contentDescription = null, tint = EmeraldTeal)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldTeal,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("legal_search_site_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QUICK_LEGAL_SITES.forEach { domain ->
                        val active = siteFilter.trim().equals(domain, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) EmeraldTealTint else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (active) EmeraldTeal else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSiteFilterChange(if (active) "" else domain)
                                }
                        ) {
                            Text(
                                text = "site:$domain",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) EmeraldTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // Section 1: Local Training Decisions (.docx / Archives) Matches
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ChamberInputBg,
                    border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.LibraryBooks,
                                    contentDescription = null,
                                    tint = EmeraldTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "📚 ከመማሪያ ውሳኔዎች (.docx / ማህደር) የተገኙ (${localMatches.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = EmeraldTeal
                                )
                            }

                            if (localMatches.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        val formatted = formatLegalSearchResultsForClipboard(
                                            rawQuery = query,
                                            scope = scope,
                                            builtSearchQuery = builtSearchQuery,
                                            localMatches = localMatches
                                        )
                                        onCopyText(formatted)
                                        copyFeedback = "የፍለጋ ውጤቶች (${localMatches.size}) ወደ ቅንጥብ ሰሌዳ ተቀድተዋል።"
                                    },
                                    border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.7f)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("legal_search_copy_local_results_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = null,
                                        tint = EmeraldTeal,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "ውጤቶችን ቅዳ",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EmeraldTeal
                                    )
                                }
                            }
                        }

                        if (query.isBlank()) {
                            Text(
                                text = "የሕግ አንቀጽ ወይም ቃል ሲጽፉ በተቀመጡ የመማሪያ መዝገቦች ውስጥ እዚህ ይታያል።",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (localMatches.isEmpty()) {
                            Text(
                                text = "በተቀመጡ ${archivedCases.size} የመማሪያ መዝገቦች ውስጥ «${query.trim()}» አልተገኘም። ከታች በ Google ወይም በGemini ኦንላይን ይፈልጉ።",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                localMatches.forEach { match ->
                                    val typeLabel = CaseType.fromName(match.entity.caseType).amharicLabel
                                    val docTitle = "መ/ቁ ${match.entity.fileNumber.ifBlank { "---" }} • $typeLabel"
                                    val fullBody = buildString {
                                        if (match.entity.step1ExtractionText.isNotBlank()) {
                                            appendLine("【የክርክር ጭብጥና ማጠቃለያ】")
                                            appendLine(match.entity.step1ExtractionText)
                                            appendLine()
                                        }
                                        if (match.entity.draftText.isNotBlank()) {
                                            appendLine("【ሙሉ ውሳኔ / ብይን】")
                                            append(match.entity.draftText)
                                        }
                                    }.trim()

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                onOpenDocViewer(
                                                    DocViewerPayload(
                                                        title = "$docTitle (${match.entity.sourceFormat})",
                                                        subtitle = "${match.entity.ethiopianDate} • ዳኞች: ${match.entity.judgesText}",
                                                        bodyText = fullBody,
                                                        caseEntity = match.entity
                                                    )
                                                )
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = docTitle,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = JudicialGold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = match.snippet,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onBackground,
                                                    maxLines = 3,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    onCopyText(formatLocalMatchForClipboard(match))
                                                    copyFeedback = "መ/ቁ ${match.entity.fileNumber.ifBlank { "---" }} ወደ ቅንጥብ ሰሌዳ ተቀድቷል።"
                                                },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("legal_search_copy_match_${match.entity.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.ContentCopy,
                                                    contentDescription = "ይህን ውጤት ወደ ቅንጥብ ሰሌዳ ቅዳ",
                                                    tint = JudicialGold,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Default.MenuBook,
                                                contentDescription = "በማንበቢያ ክፈት",
                                                tint = EmeraldTeal,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Section 2: Online Search (Google Search & Companion Chat)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ChamberInputBg,
                    border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "🌐 ኦንላይን ፍለጋ (Google Search & Web)",
                            style = MaterialTheme.typography.titleSmall,
                            color = DefendantBlue
                        )

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "የተዋቀረ ፍለጋ፦",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = builtSearchQuery.ifBlank { "(ከላይ ሕግ ወይም የሰበር ጭብጥ ይጻፉ)" },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = if (builtSearchQuery.isBlank()) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        JudicialGold
                                    }
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (builtSearchQuery.isNotBlank()) {
                                        onSearchGoogleWeb(builtSearchQuery)
                                    }
                                },
                                enabled = query.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = DefendantBlue,
                                    contentColor = ChamberMidnight
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("legal_search_google_btn")
                            ) {
                                Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("🌐 በ Google / Online Web ፈልግ", fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    if (query.isNotBlank()) {
                                        onSendToCompanionChat(builtSearchQuery, query.trim())
                                    }
                                },
                                enabled = query.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = JudicialGold,
                                    contentColor = ChamberMidnight
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("legal_search_send_chat_btn")
                            ) {
                                Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("💬 ወደ የኑህ ረዳት ዳኛና ወዳጅ ላክ", fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = {
                                    val formatted = formatLegalSearchResultsForClipboard(
                                        rawQuery = query,
                                        scope = scope,
                                        builtSearchQuery = builtSearchQuery,
                                        localMatches = localMatches
                                    )
                                    if (formatted.isNotBlank()) {
                                        onCopyText(formatted)
                                        copyFeedback = if (localMatches.isNotEmpty()) {
                                            "የፍለጋ ውጤቶች እና የተዋቀረ ፍለጋ ወደ ቅንጥብ ሰሌዳ ተቀድተዋል።"
                                        } else {
                                            "የተዋቀረው የፍለጋ ቃል ወደ ቅንጥብ ሰሌዳ ተቀድቷል።"
                                        }
                                    }
                                },
                                enabled = builtSearchQuery.isNotBlank() || localMatches.isNotEmpty(),
                                border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("legal_search_copy_results_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = null,
                                    tint = EmeraldTeal,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (localMatches.isNotEmpty()) {
                                        "📋 የፍለጋ ውጤቶችን ቅዳ"
                                    } else {
                                        "📋 የተዋቀረ ፍለጋ ቅዳ"
                                    },
                                    color = EmeraldTeal,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Verification Note
                Text(
                    text = "* ማስታወሻ፦ የሰበር መዝገብ ቁጥር ወይም የሕግ አንቀጽ ሲገኝ ሁልጊዜ ከዋናው ቅጽ/መዝገብ ወይም ከነጋሪት ጋዜጣ ማረጋገጥ ይመከራል።",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
