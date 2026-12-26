package com.example.data

import kotlinx.coroutines.flow.Flow

class JudicialExtrasRepository(private val dao: JudicialExtrasDao) {

    // --- FTS4 Full-Text Search ---
    suspend fun searchArchivedFts(rawQuery: String, limit: Int = 80): List<CaseEntity> {
        val ftsQuery = buildSafeFtsQuery(rawQuery) ?: return emptyList()
        return runCatching { dao.searchArchivedFts(ftsQuery, limit) }.getOrDefault(emptyList())
    }

    suspend fun rebuildFtsIndex() {
        runCatching { dao.rebuildFtsIndex() }
    }

    // --- Draft Version History ---
    fun observeDraftVersions(caseId: String): Flow<List<DraftVersionEntity>> =
        dao.observeDraftVersions(caseId)

    suspend fun saveDraftSnapshot(caseId: String, draftText: String, label: String) {
        val clean = draftText.trim()
        if (clean.isBlank()) return
        val latest = dao.getDraftVersionsOnce(caseId).firstOrNull()
        if (latest != null && latest.draftText == clean) return
        dao.insertDraftVersion(
            DraftVersionEntity(
                caseId = caseId,
                draftText = clean,
                label = label
            )
        )
        dao.trimOldVersions(caseId)
    }

    suspend fun deleteDraftVersion(versionId: String) = dao.deleteDraftVersion(versionId)

    // --- Court Reminders ---
    val allReminders: Flow<List<CourtReminderEntity>> = dao.observeAllReminders()

    suspend fun saveReminder(reminder: CourtReminderEntity) = dao.upsertReminder(reminder)

    suspend fun toggleReminderCompleted(id: String, completed: Boolean) =
        dao.setReminderCompleted(id, completed)

    suspend fun deleteReminder(id: String) = dao.deleteReminder(id)

    // --- Offline Sync Queue ---
    val pendingSyncOps: Flow<List<PendingSyncEntity>> = dao.observePendingSyncOps()

    suspend fun getPendingSyncOpsOnce(): List<PendingSyncEntity> = dao.getPendingSyncOpsOnce()

    suspend fun enqueueUpsert(caseId: String, error: String) {
        val existing = dao.getPendingSyncOpsOnce().firstOrNull { it.caseId == caseId }
        dao.upsertPendingSyncOp(
            PendingSyncEntity(
                caseId = caseId,
                opType = "UPSERT",
                queuedAt = existing?.queuedAt ?: System.currentTimeMillis(),
                lastError = error.take(240),
                retryCount = (existing?.retryCount ?: 0) + 1
            )
        )
    }

    suspend fun enqueueDelete(caseId: String, error: String) {
        val existing = dao.getPendingSyncOpsOnce().firstOrNull { it.caseId == caseId }
        dao.upsertPendingSyncOp(
            PendingSyncEntity(
                caseId = caseId,
                opType = "DELETE",
                queuedAt = existing?.queuedAt ?: System.currentTimeMillis(),
                lastError = error.take(240),
                retryCount = (existing?.retryCount ?: 0) + 1
            )
        )
    }

    suspend fun clearPendingSyncOp(caseId: String) = dao.deletePendingSyncOp(caseId)

    // --- Evidence OCR/Summary Cache ---
    fun observeEvidenceCache(caseId: String): Flow<EvidenceCacheEntity?> =
        dao.observeEvidenceCache(caseId)

    suspend fun getEvidenceCache(caseId: String): EvidenceCacheEntity? =
        dao.getEvidenceCache(caseId)

    suspend fun saveEvidenceCache(
        caseId: String,
        evidenceHash: String,
        summaryText: String,
        photoCount: Int,
        docCount: Int
    ) {
        if (summaryText.isBlank()) return
        dao.upsertEvidenceCache(
            EvidenceCacheEntity(
                caseId = caseId,
                evidenceHash = evidenceHash,
                summaryText = summaryText.take(5000),
                photoCount = photoCount,
                docCount = docCount,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearEvidenceCache(caseId: String) = dao.clearEvidenceCache(caseId)

    companion object {
        fun buildSafeFtsQuery(rawQuery: String): String? {
            val tokens = rawQuery
                .trim()
                .split(Regex("""[\s,.;:!?()\[\]{}"'“”«»/\\|።፣፤፥፦*\-^~]+"""))
                .map { it.trim() }
                .filter { it.length >= 2 }
                .distinct()
                .take(8)
            if (tokens.isEmpty()) return null
            return tokens.joinToString(" ") { token -> "\"$token\"*" }
        }
    }
}
