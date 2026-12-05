package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.BuildConfig
import com.example.data.drive.DriveSyncLog
import com.example.data.drive.GoogleAccountProfile
import com.example.data.drive.GoogleDriveService
import com.example.data.local.AppDatabase
import com.example.data.local.ArchiveDao
import com.example.data.local.ArchivedCaseEntity
import com.example.data.local.PendingSyncDao
import com.example.data.local.PendingSyncTaskEntity
import com.example.data.local.WorkspacePreferencesStore
import com.example.data.service.GeminiLegalService
import com.example.util.NetworkMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LegalAssistantRepository(context: Context) {

    val appContext: Context = context.applicationContext

    private val prefs: SharedPreferences =
        context.getSharedPreferences("harari_legal_assistant_prefs", Context.MODE_PRIVATE)

    private val database = AppDatabase.getInstance(context)
    private val archiveDao: ArchiveDao = database.archiveDao()
    private val pendingSyncDao: PendingSyncDao = database.pendingSyncDao()

    val workspaceStore = WorkspacePreferencesStore(appContext)
    val networkMonitor = NetworkMonitor(appContext)
    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline

    val driveService = GoogleDriveService(context)

    val googleAccountProfile: StateFlow<GoogleAccountProfile> = driveService.accountProfile
    val isDriveSyncing: StateFlow<Boolean> = driveService.isSyncing
    val driveSyncProgress: StateFlow<String> = driveService.syncProgressMessage
    val driveSyncLogs: StateFlow<List<DriveSyncLog>> = driveService.syncLogs
    val autoSync: StateFlow<Boolean> = driveService.autoSync

    private val _customApiKey = MutableStateFlow(loadApiKey())
    val customApiKey: StateFlow<String> = _customApiKey.asStateFlow()

    private val _selectedGeminiModel = MutableStateFlow(loadSelectedGeminiModel())
    val selectedGeminiModel: StateFlow<String> = _selectedGeminiModel.asStateFlow()

    val archivedCases: Flow<List<ArchivedCaseEntity>> = archiveDao.getAllArchivedCases()
    val styleLearningCount: Flow<Int> = archiveDao.observeStyleLearningCount()

    val pendingSyncCount: Flow<Int> = combine(
        pendingSyncDao.observePendingCount(),
        archiveDao.observePendingArchiveSyncCount()
    ) { taskCount, archivePending ->
        taskCount + archivePending
    }

    fun searchArchived(query: String): Flow<List<ArchivedCaseEntity>> =
        archiveDao.searchArchivedCases(query)

    suspend fun getAllArchivedCasesSnapshot(): List<ArchivedCaseEntity> =
        archiveDao.getAllArchivedCasesSnapshot()

    suspend fun saveToArchive(caseEntity: ArchivedCaseEntity): Long {
        val insertedId = archiveDao.insertCase(caseEntity)
        val entityWithId = caseEntity.copy(id = insertedId)

        if (driveService.autoSync.value && driveService.accountProfile.value.isConnected && driveService.hasOAuthToken() && isOnline.value) {
            syncCaseToDrive(entityWithId)
        }
        return insertedId
    }

    suspend fun saveBatchToArchive(cases: List<ArchivedCaseEntity>) {
        archiveDao.insertCases(cases)
    }

    suspend fun deleteArchivedCase(id: Long) {
        archiveDao.deleteCaseById(id)
    }

    suspend fun updateQualityReward(id: Long, reward: String) {
        archiveDao.updateQualityReward(id, reward)
    }

    suspend fun updateCategory(id: Long, category: String) {
        archiveDao.updateCategory(id, category)
    }

    suspend fun getArchivedCaseById(id: Long): ArchivedCaseEntity? {
        return archiveDao.getCaseById(id)
    }

    // Offline-first AI queue
    suspend fun queuePendingTask(task: PendingSyncTaskEntity): Long {
        return pendingSyncDao.insertTask(task)
    }

    suspend fun getPendingTasksSnapshot(): List<PendingSyncTaskEntity> {
        return pendingSyncDao.getPendingTasksSnapshot()
    }

    suspend fun updatePendingTaskStatus(id: Long, status: String) {
        pendingSyncDao.updateStatus(id, status)
    }

    suspend fun deletePendingTask(id: Long) {
        pendingSyncDao.deleteTask(id)
    }

    suspend fun syncCaseToDrive(case: ArchivedCaseEntity): Result<String> = withContext(Dispatchers.IO) {
        driveService.setSyncingState(true, "መዝገብ ቁጥር ${case.caseNumber} ወደ Google Drive በማመሳከር ላይ...")
        val result = driveService.uploadCaseToDrive(case)
        if (result.isSuccess) {
            val fileId = result.getOrNull()
            val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
            archiveDao.markCaseSynced(case.id, true, fileId, nowStr)
        }
        driveService.setSyncingState(false, "")
        result
    }

    suspend fun hasUnsyncedArchiveCases(): Boolean = withContext(Dispatchers.IO) {
        archiveDao.getUnsyncedCases().isNotEmpty()
    }

    suspend fun syncAllCasesToDrive(): Int = withContext(Dispatchers.IO) {
        if (!driveService.hasOAuthToken()) {
            return@withContext 0
        }
        driveService.setSyncingState(true, "ሁሉንም መዛግብት ወደ Google Drive በማመሳከር ላይ...")
        val unsynced = archiveDao.getUnsyncedCases()
        var successCount = 0

        for ((index, c) in unsynced.withIndex()) {
            driveService.setSyncingState(
                true,
                "መዝገብ ${index + 1}/${unsynced.size} (መ/ቁ: ${c.caseNumber}) በማመሳከር ላይ..."
            )
            val result = driveService.uploadCaseToDrive(c)
            if (result.isSuccess) {
                val fileId = result.getOrNull()
                val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
                archiveDao.markCaseSynced(c.id, true, fileId, nowStr)
                successCount++
            }
        }

        driveService.setSyncingState(false, "")
        successCount
    }

    fun updateGoogleAccount(email: String, displayName: String = "") {
        driveService.updateAccountEmail(email, displayName)
    }

    fun setAutoSync(enabled: Boolean) {
        driveService.setAutoSync(enabled)
    }

    fun createDriveShareIntent(case: ArchivedCaseEntity): Intent {
        return driveService.createDriveShareIntent(case)
    }

    fun getEffectiveApiKey(): String {
        val custom = _customApiKey.value.trim()
        if (custom.isNotEmpty() && custom != "MY_GEMINI_API_KEY") {
            return custom
        }
        val buildKey = BuildConfig.GEMINI_API_KEY.trim()
        if (buildKey.isNotEmpty() && buildKey != "MY_GEMINI_API_KEY") {
            return buildKey
        }
        return ""
    }

    private fun loadApiKey(): String {
        val saved = prefs.getString("custom_api_key", "") ?: ""
        if (saved.isNotEmpty() && saved != "MY_GEMINI_API_KEY") return saved
        val buildKey = BuildConfig.GEMINI_API_KEY.trim()
        if (buildKey.isNotEmpty() && buildKey != "MY_GEMINI_API_KEY") return buildKey
        return ""
    }

    fun saveApiKey(key: String) {
        prefs.edit { putString("custom_api_key", key.trim()) }
        _customApiKey.value = key.trim()
    }

    fun getSelectedGeminiModel(): String = _selectedGeminiModel.value

    private fun loadSelectedGeminiModel(): String {
        val saved = prefs.getString("selected_gemini_model", GeminiLegalService.MODEL_GEMINI_4_HYDROGEN)
            ?: GeminiLegalService.MODEL_GEMINI_4_HYDROGEN
        return when (saved.trim()) {
            GeminiLegalService.MODEL_GEMINI_3_8_FLASH -> GeminiLegalService.MODEL_GEMINI_3_8_FLASH
            else -> GeminiLegalService.MODEL_GEMINI_4_HYDROGEN
        }
    }

    fun saveSelectedGeminiModel(modelId: String) {
        val normalized = when (modelId.trim()) {
            GeminiLegalService.MODEL_GEMINI_3_8_FLASH -> GeminiLegalService.MODEL_GEMINI_3_8_FLASH
            else -> GeminiLegalService.MODEL_GEMINI_4_HYDROGEN
        }
        prefs.edit { putString("selected_gemini_model", normalized) }
        _selectedGeminiModel.value = normalized
    }
}
