package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CaseEntity
import com.example.data.CloudCase
import com.example.data.FirestoreJudicialRepository
import com.example.data.JudicialExtrasRepository
import com.example.data.JudicialRepository
import com.example.data.SettingsRepository
import com.example.data.toCaseEntity
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "FirestoreSyncVM"

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

class FirestoreSyncViewModel(
    private val cloudRepo: FirestoreJudicialRepository,
    private val localRepo: JudicialRepository,
    private val settingsRepo: SettingsRepository,
    private val currentUserId: String,
    private val extrasRepo: JudicialExtrasRepository? = null,
    private val onlineFlow: Flow<Boolean>? = null
) : ViewModel() {

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncStatus = MutableStateFlow<String?>(null)
    val lastSyncStatus: StateFlow<String?> = _lastSyncStatus.asStateFlow()

    private val _pendingSyncCountFallback = MutableStateFlow(0)
    val pendingSyncCount: StateFlow<Int> = extrasRepo?.pendingSyncOps
        ?.map { it.size }
        ?.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)
        ?: _pendingSyncCountFallback.asStateFlow()

    private val knownCloudIds: MutableSet<String> = ConcurrentHashMap.newKeySet()

    init {
        onlineFlow?.let { flow ->
            viewModelScope.launch {
                flow.distinctUntilChanged().collect { isOnline ->
                    if (isOnline) {
                        flushPendingSyncQueue(silentIfEmpty = true)
                    }
                }
            }
        }
    }

    val cloudCasesState: StateFlow<CloudUiState<List<CloudCase>>> =
        cloudRepo.observeCases(currentUserId)
            .onEach { cloudList ->
                knownCloudIds.clear()
                cloudList.forEach { knownCloudIds.add(it.id) }
                reconcileRemoteToLocal(cloudList)
            }
            .map<List<CloudCase>, CloudUiState<List<CloudCase>>> { CloudUiState.Success(it) }
            .flowOn(Dispatchers.IO)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing Firestore cases", rootError)
                emit(
                    CloudUiState.Error(
                        rootError.message ?: "የFirestore መዝገቦችን ማንበብ አልተቻለም"
                    )
                )
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = CloudUiState.Loading
            )

    private suspend fun reconcileRemoteToLocal(cloudCases: List<CloudCase>) {
        if (cloudCases.isEmpty()) return
        val localMap = localRepo.getAllCasesOnce().associateBy { it.id }
        val updates = mutableListOf<CaseEntity>()
        cloudCases.forEach { remote ->
            val local = localMap[remote.id]
            val remoteMs = maxOf(remote.localUpdatedAtMs, remote.updatedAt?.toDate()?.time ?: 0L)
            if (local == null || remoteMs > local.updatedAt + 1500L) {
                updates.add(remote.toCaseEntity(local))
            }
        }
        if (updates.isNotEmpty()) {
            localRepo.upsertCases(updates)
            extrasRepo?.rebuildFtsIndex()
            settingsRepo.setLastDriveSyncTime(System.currentTimeMillis())
        }
    }

    fun pushCaseToFirestore(entity: CaseEntity) {
        viewModelScope.launch {
            val result = cloudRepo.upsertCase(
                userId = currentUserId,
                entity = entity,
                knownInCloud = knownCloudIds.contains(entity.id)
            )
            result.onSuccess {
                knownCloudIds.add(entity.id)
                extrasRepo?.clearPendingSyncOp(entity.id)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "የኢንተርኔት ግንኙነት ተቋርጧል"
                extrasRepo?.enqueueUpsert(entity.id, msg)
                _lastSyncStatus.value = "በመጠባበቂያ ወረፋ ተቀምጧል (Offline Queue)፡ $msg"
            }
        }
    }

    fun deleteCaseFromFirestore(caseId: String) {
        viewModelScope.launch {
            cloudRepo.deleteCase(currentUserId, caseId)
                .onSuccess {
                    knownCloudIds.remove(caseId)
                    extrasRepo?.clearPendingSyncOp(caseId)
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "የኢንተርኔት ግንኙነት ተቋርጧል"
                    extrasRepo?.enqueueDelete(caseId, msg)
                    _lastSyncStatus.value = "መሰረዙ በመጠባበቂያ ወረፋ ተቀምጧል፡ $msg"
                }
        }
    }

    fun flushPendingSyncQueue(silentIfEmpty: Boolean = false) {
        val repo = extrasRepo ?: return
        if (_isSyncing.value) return
        viewModelScope.launch {
            val pending = withContext(Dispatchers.IO) { repo.getPendingSyncOpsOnce() }
            if (pending.isEmpty()) {
                if (!silentIfEmpty) {
                    _lastSyncStatus.value = "ሁሉም መዝገቦች ተመሳስለዋል"
                }
                return@launch
            }
            _isSyncing.value = true
            var flushed = 0
            var failed = 0
            try {
                val localMap = withContext(Dispatchers.IO) {
                    localRepo.getAllCasesOnce().associateBy { it.id }
                }
                pending.forEach { op ->
                    if (op.opType == "DELETE") {
                        val res = cloudRepo.deleteCase(currentUserId, op.caseId)
                        if (res.isSuccess) {
                            knownCloudIds.remove(op.caseId)
                            repo.clearPendingSyncOp(op.caseId)
                            flushed++
                        } else {
                            repo.enqueueDelete(op.caseId, res.exceptionOrNull()?.localizedMessage ?: "Error")
                            failed++
                        }
                    } else {
                        val entity = localMap[op.caseId]
                        if (entity == null) {
                            repo.clearPendingSyncOp(op.caseId)
                        } else {
                            val res = cloudRepo.upsertCase(
                                userId = currentUserId,
                                entity = entity,
                                knownInCloud = knownCloudIds.contains(entity.id)
                            )
                            if (res.isSuccess) {
                                knownCloudIds.add(entity.id)
                                repo.clearPendingSyncOp(op.caseId)
                                flushed++
                            } else {
                                repo.enqueueUpsert(op.caseId, res.exceptionOrNull()?.localizedMessage ?: "Error")
                                failed++
                            }
                        }
                    }
                }
                _lastSyncStatus.value = if (failed == 0) {
                    "በመጠባበቂያ ወረፋ የነበሩ $flushed መዝገቦች ተመሳስለዋል"
                } else {
                    "ወረፋ: $flushed ተልኳል ($failed በመጠባበቅ ላይ)"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Flush pending queue error", e)
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun syncAllNow() {
        viewModelScope.launch {
            _isSyncing.value = true
            _lastSyncStatus.value = "ከFirebase Firestore ጋር እየተመሳሰለ ነው..."
            var synced = 0
            var failed = 0
            try {
                val localCases = localRepo.getAllCasesOnce()
                localCases.forEach { entity ->
                    val res = cloudRepo.upsertCase(
                        userId = currentUserId,
                        entity = entity,
                        knownInCloud = knownCloudIds.contains(entity.id)
                    )
                    if (res.isSuccess) {
                        knownCloudIds.add(entity.id)
                        extrasRepo?.clearPendingSyncOp(entity.id)
                        synced++
                    } else {
                        extrasRepo?.enqueueUpsert(
                            entity.id,
                            res.exceptionOrNull()?.localizedMessage ?: "Sync failed"
                        )
                        failed++
                    }
                }
                _lastSyncStatus.value = if (failed == 0) {
                    "Firestore ተመሳስሏል ($synced መዝገቦች)"
                } else {
                    "Firestore: $synced ተመሳስሏል ($failed በወረፋ ተቀምጠዋል)"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Full Firestore sync failed", e)
                _lastSyncStatus.value = "Firestore ማመሳሰል አልተሳካም፡ ${e.localizedMessage}"
            } finally {
                _isSyncing.value = false
            }
        }
    }
}
