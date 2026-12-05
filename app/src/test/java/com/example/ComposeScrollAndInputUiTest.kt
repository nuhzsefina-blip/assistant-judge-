package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.example.data.drive.GoogleAccountProfile
import com.example.data.local.ArchivedCaseEntity
import com.example.data.local.QualityReward
import com.example.data.model.BenchMode
import com.example.data.model.ChatMessage
import com.example.data.model.JudgmentType
import com.example.ui.screens.ArchivesScreen
import com.example.ui.screens.CaseRecordScreen
import com.example.ui.screens.DiscussionChatScreen
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ComposeScrollAndInputUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `case record screen removes duplicate yellow date field, accepts form inputs, toggles bench mode, edits draft live, and scores quality`() {
        var latestNotes = ""
        var latestDraft = "[CENTER][BOLD] ፍ ር ድ\n\n[JUSTIFY] የመጀመሪያ ረቂቅ ውሳኔ"
        var latestReward = QualityReward.UNRATED
        var latestBenchMode = BenchMode.SINGLE
        var latestCaseDate = "12/03/2018 ዓ.ም"
        val showDraft = mutableStateOf(false)

        composeTestRule.setContent {
            MyApplicationTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 740.dp)) {
                    var caseNo by remember { mutableStateOf("") }
                    var caseDate by remember { mutableStateOf(latestCaseDate) }
                    var notes by remember { mutableStateOf("") }
                    var draftText by remember { mutableStateOf(latestDraft) }
                    var benchMode by remember { mutableStateOf(BenchMode.SINGLE) }
                    var reward by remember { mutableStateOf(QualityReward.UNRATED) }

                    CaseRecordScreen(
                        currentSubTab = 0,
                        caseNumber = caseNo,
                        onCaseNumberChange = { caseNo = it },
                        caseDateEth = caseDate,
                        onCaseDateEthChange = {
                            caseDate = it
                            latestCaseDate = it
                        },
                        onResetDateToToday = {},
                        benchMode = benchMode,
                        onBenchModeChange = {
                            benchMode = it
                            latestBenchMode = it
                        },
                        selectedJudges = if (benchMode == BenchMode.SINGLE) listOf("ኑህ መሀመድ") else listOf("ኑህ መሀመድ", "አብራሂም ረሺድ", "ቲማጅ አብዱልቃድር"),
                        onToggleJudge = {},
                        onAddCustomJudge = {},
                        customNotes = notes,
                        onCustomNotesChange = {
                            notes = it
                            latestNotes = it
                        },
                        judgmentType = JudgmentType.DIRECT_SUIT,
                        onJudgmentTypeChange = {},
                        plaintiffAttachments = emptyList(),
                        onAddPlaintiffUris = {},
                        onRemovePlaintiffAttachment = {},
                        onClearPlaintiffAttachments = {},
                        defendantAttachments = emptyList(),
                        onAddDefendantUris = {},
                        onRemoveDefendantAttachment = {},
                        onClearDefendantAttachments = {},
                        isProcessing = false,
                        processingStage = "",
                        currentDraft = if (showDraft.value) draftText else null,
                        onDraftChange = {
                            draftText = it
                            latestDraft = it
                        },
                        matchedStyleSummary = null,
                        onGenerateDecision = {},
                        onArchiveDraft = {},
                        onSavePendingCase = {},
                        onClearAll = {},
                        draftQualityReward = reward,
                        onSetQualityReward = {
                            reward = it
                            latestReward = it
                        }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        // Duplicate yellow scheduled_date_eth_field must be completely removed
        composeTestRule.onNodeWithTag("scheduled_date_eth_field").assertDoesNotExist()
        composeTestRule.onNodeWithTag("case_date_eth_field").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("generate_decision_btn").performScrollTo().assertIsNotEnabled()

        composeTestRule.onNodeWithTag("case_number_field").performScrollTo().performTextInput("31513")
        composeTestRule.onNodeWithTag("case_date_eth_field").performScrollTo().performTextInput(" (22)")
        composeTestRule.onNodeWithTag("bench_mode_three_judges").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("custom_notes_field").performScrollTo().performTextInput("በይርጋ መቃወሚያ ላይ ትኩረት ይሰጥ")
        composeTestRule.waitForIdle()

        assertEquals(BenchMode.THREE_JUDGES, latestBenchMode)
        assertTrue(latestCaseDate.contains("(22)"))
        assertTrue(latestNotes.contains("ይርጋ"))
        composeTestRule.onNodeWithTag("generate_decision_btn").performScrollTo().assertIsEnabled()

        // Switch to Draft view and test alignment bar + live edit propagation + quality grading
        showDraft.value = true
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("draft_alignment_bar").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("align_chip_CENTER").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("toggle_edit_draft_btn").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("draft_editor_field").performScrollTo().performTextInput(" - ተሻሽሏል")
        composeTestRule.onNodeWithTag("grade_excellent_btn").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertTrue(latestDraft.contains("ተሻሽሏል"))
        assertEquals(QualityReward.EXCELLENT, latestReward)
    }

    @Test
    fun `discussion chat screen handles long message list and input`() {
        var currentInput = ""
        val messages = (1..20).map { idx ->
            ChatMessage(
                text = "የህግ ትንተና መልእክት $idx — የሐረሪ ክልል ከፍተኛ ፍርድ ቤት የሰበር ችሎት ማብራሪያ።",
                isUser = idx % 2 == 1
            )
        }

        composeTestRule.setContent {
            MyApplicationTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 740.dp)) {
                    var input by remember { mutableStateOf("") }
                    DiscussionChatScreen(
                        messages = messages,
                        input = input,
                        onInputChange = {
                            input = it
                            currentInput = it
                        },
                        attachments = emptyList(),
                        onAddAttachments = {},
                        onRemoveAttachment = {},
                        isProcessing = false,
                        onSendMessage = {},
                        onSummarizeAttachment = {},
                        onSaveDiscussionToArchive = {},
                        onSaveMessageToArchive = { _, _, _ -> },
                        onResetChat = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_input_field").assertIsDisplayed().performTextInput("የፍርድ ቤት ጥያቄ")
        composeTestRule.waitForIdle()
        assertEquals("የፍርድ ቤት ጥያቄ", currentInput)
        composeTestRule.onNodeWithTag("chat_send_button").assertIsEnabled()
    }

    @Test
    fun `archives screen enforces biometric lock gate and reveals upload controls when unlocked`() {
        var unlocked by mutableStateOf(false)
        var requestedUnlock = false

        composeTestRule.setContent {
            MyApplicationTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 740.dp)) {
                    ArchivesScreen(
                        archivedCases = emptyList(),
                        searchFilter = "",
                        archiveTypeFilter = "ALL",
                        styleLearningCount = 3,
                        isImportingFiles = false,
                        pendingImportCandidates = emptyList(),
                        googleProfile = GoogleAccountProfile(),
                        isSyncing = false,
                        onSearchFilterChange = {},
                        onTypeFilterChange = {},
                        onImportMultipleFiles = {},
                        onUpdateImportCandidateType = { _, _ -> },
                        onUpdateImportCandidateCaseNumber = { _, _ -> },
                        onRemoveImportCandidate = {},
                        onConfirmImportCandidates = {},
                        onDismissImportCandidates = {},
                        onDeleteCase = {},
                        onManualSaveCase = { _, _, _, _ -> },
                        onDiscussInChat = {},
                        onOpenDriveSyncDialog = {},
                        onSyncAllToDrive = {},
                        onSyncCaseToDrive = {},
                        onShareToDrive = {},
                        isBiometricLockEnabled = true,
                        isUnlocked = unlocked,
                        onRequestBiometricUnlock = { requestedUnlock = true },
                        onToggleBiometricLock = {},
                        onLockArchivesNow = { unlocked = false },
                        onFallbackUnlockWhenNoHardware = { unlocked = true }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("biometric_unlock_btn").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(requestedUnlock)

        unlocked = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("archives_lazy_list")
            .performScrollToNode(hasTestTag("lock_archives_now_btn"))
        composeTestRule.onNodeWithTag("lock_archives_now_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("archives_lazy_list")
            .performScrollToNode(hasTestTag("upload_past_decisions_btn"))
        composeTestRule.onNodeWithTag("upload_past_decisions_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("archives_lazy_list")
            .performScrollToNode(hasTestTag("style_learning_indicator"))
        composeTestRule.onNodeWithTag("style_learning_indicator").assertIsDisplayed()
    }

    @Test
    fun `archives screen strictly separates newly worked cases from uploaded training samples`() {
        val workedCase = ArchivedCaseEntity(
            id = 10L,
            caseNumber = "NEW-101",
            title = "አዲስ የተዘጋጀ መዝገብ",
            category = JudgmentType.DIRECT_SUIT.labelAmharic,
            isStyleReference = false,
            judgmentText = "[JUSTIFY] በአፑ የተዘጋጀ አዲስ የፍርድ ቤት ውሳኔ።",
            dateCreated = "2026-12-01"
        )
        val trainingSample = ArchivedCaseEntity(
            id = 20L,
            caseNumber = "TRAIN-202",
            title = "የተጫነ የመማሪያ ናሙና",
            category = JudgmentType.APPEAL.labelAmharic,
            isStyleReference = true,
            judgmentText = "[CENTER][BOLD] ፍ ር ድ\n\n[JUSTIFY] ለመማሪያ የተጫነ የቀድሞ ናሙና።",
            dateCreated = "2026-12-01"
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 740.dp)) {
                    ArchivesScreen(
                        archivedCases = listOf(workedCase, trainingSample),
                        searchFilter = "",
                        archiveTypeFilter = "ALL",
                        styleLearningCount = 1,
                        isImportingFiles = false,
                        pendingImportCandidates = emptyList(),
                        googleProfile = GoogleAccountProfile(),
                        isSyncing = false,
                        onSearchFilterChange = {},
                        onTypeFilterChange = {},
                        onImportMultipleFiles = {},
                        onUpdateImportCandidateType = { _, _ -> },
                        onUpdateImportCandidateCaseNumber = { _, _ -> },
                        onRemoveImportCandidate = {},
                        onConfirmImportCandidates = {},
                        onDismissImportCandidates = {},
                        onDeleteCase = {},
                        onManualSaveCase = { _, _, _, _ -> },
                        onDiscussInChat = {},
                        onOpenDriveSyncDialog = {},
                        onSyncAllToDrive = {},
                        onSyncCaseToDrive = {},
                        onShareToDrive = {},
                        isBiometricLockEnabled = false,
                        isUnlocked = true
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        // Default Tab 0: Only newly worked cases are shown; training samples must NEVER mix in
        composeTestRule.onNodeWithTag("archives_lazy_list")
            .performScrollToNode(hasTestTag("archive_tab_new_cases"))
        composeTestRule.onNodeWithText("መ/ቁ፡ NEW-101").assertIsDisplayed()
        composeTestRule.onNodeWithText("መ/ቁ፡ TRAIN-202").assertDoesNotExist()

        // Switch to Tab 1: Only uploaded training samples are shown; worked cases must NEVER mix in
        composeTestRule.onNodeWithTag("archive_tab_training_samples").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("መ/ቁ፡ TRAIN-202").assertIsDisplayed()
        composeTestRule.onNodeWithText("መ/ቁ፡ NEW-101").assertDoesNotExist()
    }
}
