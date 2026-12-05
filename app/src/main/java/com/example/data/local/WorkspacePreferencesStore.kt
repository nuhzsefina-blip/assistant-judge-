package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.BenchMode
import com.example.data.model.JudgmentType
import com.example.util.EthiopianCalendarUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.workspaceDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "harari_workspace_offline_store"
)

data class PersistedWorkspaceState(
    val caseNumber: String,
    val caseDateEth: String,
    val scheduledDateEth: String,
    val judgmentType: JudgmentType,
    val benchMode: BenchMode,
    val selectedJudges: List<String>,
    val customNotes: String,
    val currentDraft: String?,
    val qualityReward: QualityReward,
    val archivesBiometricLockEnabled: Boolean,
    val lastLocalSavedAt: Long
)

/**
 * Offline-first local workspace state persistence (Android equivalent of IndexedDB + localStorage sync).
 * Every user input and generated draft is immediately persisted locally before any network operation.
 */
class WorkspacePreferencesStore(private val context: Context) {

    private object Keys {
        val CASE_NUMBER = stringPreferencesKey("ws_case_number")
        val CASE_DATE_ETH = stringPreferencesKey("ws_case_date_eth")
        val SCHEDULED_DATE_ETH = stringPreferencesKey("ws_scheduled_date_eth")
        val JUDGMENT_TYPE = stringPreferencesKey("ws_judgment_type")
        val BENCH_MODE = stringPreferencesKey("ws_bench_mode")
        val JUDGES_CSV = stringPreferencesKey("ws_judges_csv")
        val CUSTOM_NOTES = stringPreferencesKey("ws_custom_notes")
        val CURRENT_DRAFT = stringPreferencesKey("ws_current_draft")
        val QUALITY_REWARD = stringPreferencesKey("ws_quality_reward")
        val ARCHIVES_BIOMETRIC_LOCK = booleanPreferencesKey("ws_archives_biometric_lock")
        val LAST_SAVED_AT = stringPreferencesKey("ws_last_saved_at")
    }

    val archivesBiometricLockFlow: Flow<Boolean> = context.workspaceDataStore.data.map { prefs ->
        prefs[Keys.ARCHIVES_BIOMETRIC_LOCK] ?: true
    }

    val workspaceFlow: Flow<PersistedWorkspaceState> = context.workspaceDataStore.data.map { prefs ->
        val rawDate = prefs[Keys.CASE_DATE_ETH].orEmpty()
        val rawScheduledDate = prefs[Keys.SCHEDULED_DATE_ETH].orEmpty()
        val rawJudges = prefs[Keys.JUDGES_CSV].orEmpty()
        val judgesList = if (rawJudges.isBlank()) {
            listOf("ኑህ መሀመድ")
        } else {
            rawJudges.split("|").map { it.trim() }.filter { it.isNotBlank() }
        }
        val typeName = prefs[Keys.JUDGMENT_TYPE].orEmpty()
        val type = JudgmentType.entries.firstOrNull { it.name == typeName } ?: JudgmentType.APPEAL
        val benchName = prefs[Keys.BENCH_MODE].orEmpty()
        val benchMode = BenchMode.entries.firstOrNull { it.name == benchName }
            ?: if (judgesList.size > 1) BenchMode.THREE_JUDGES else BenchMode.SINGLE
        val rewardName = prefs[Keys.QUALITY_REWARD].orEmpty()
        val reward = QualityReward.entries.firstOrNull { it.code == rewardName } ?: QualityReward.UNRATED
        val draftStr = prefs[Keys.CURRENT_DRAFT]

        PersistedWorkspaceState(
            caseNumber = prefs[Keys.CASE_NUMBER].orEmpty(),
            caseDateEth = rawDate.ifBlank { EthiopianCalendarUtils.todayFormatted() },
            scheduledDateEth = rawScheduledDate,
            judgmentType = type,
            benchMode = benchMode,
            selectedJudges = judgesList,
            customNotes = prefs[Keys.CUSTOM_NOTES].orEmpty(),
            currentDraft = if (draftStr.isNullOrBlank()) null else draftStr,
            qualityReward = reward,
            archivesBiometricLockEnabled = prefs[Keys.ARCHIVES_BIOMETRIC_LOCK] ?: true,
            lastLocalSavedAt = prefs[Keys.LAST_SAVED_AT]?.toLongOrNull() ?: 0L
        )
    }

    suspend fun getSnapshot(): PersistedWorkspaceState = workspaceFlow.first()

    suspend fun saveWorkspaceState(
        caseNumber: String,
        caseDateEth: String,
        scheduledDateEth: String,
        judgmentType: JudgmentType,
        benchMode: BenchMode,
        selectedJudges: List<String>,
        customNotes: String,
        currentDraft: String?,
        qualityReward: QualityReward
    ) {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.CASE_NUMBER] = caseNumber
            prefs[Keys.CASE_DATE_ETH] = caseDateEth
            prefs[Keys.SCHEDULED_DATE_ETH] = scheduledDateEth
            prefs[Keys.JUDGMENT_TYPE] = judgmentType.name
            prefs[Keys.BENCH_MODE] = benchMode.name
            prefs[Keys.JUDGES_CSV] = selectedJudges.joinToString("|")
            prefs[Keys.CUSTOM_NOTES] = customNotes
            prefs[Keys.CURRENT_DRAFT] = currentDraft.orEmpty()
            prefs[Keys.QUALITY_REWARD] = qualityReward.code
            prefs[Keys.LAST_SAVED_AT] = System.currentTimeMillis().toString()
        }
    }

    suspend fun setArchivesBiometricLockEnabled(enabled: Boolean) {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.ARCHIVES_BIOMETRIC_LOCK] = enabled
        }
    }

    suspend fun clearWorkspace() {
        context.workspaceDataStore.edit { prefs ->
            prefs[Keys.CASE_NUMBER] = ""
            prefs[Keys.CASE_DATE_ETH] = EthiopianCalendarUtils.todayFormatted()
            prefs[Keys.SCHEDULED_DATE_ETH] = ""
            prefs[Keys.CUSTOM_NOTES] = ""
            prefs[Keys.CURRENT_DRAFT] = ""
            prefs[Keys.QUALITY_REWARD] = QualityReward.UNRATED.code
            prefs[Keys.LAST_SAVED_AT] = System.currentTimeMillis().toString()
        }
    }
}
