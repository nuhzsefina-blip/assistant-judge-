package com.example.data

import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

class JudicialRepository(private val caseDao: CaseDao) {
    val workspaceCases: Flow<List<CaseEntity>> = caseDao.observeWorkspaceCases()
    val archivedCases: Flow<List<CaseEntity>> = caseDao.observeArchivedCases()

    suspend fun getCaseById(id: String): CaseEntity? = caseDao.getCaseById(id)

    suspend fun getAllCasesOnce(): List<CaseEntity> = caseDao.getAllCasesOnce()

    suspend fun upsertCases(items: List<CaseEntity>) {
        items.forEach { caseDao.upsertCase(it) }
    }

    suspend fun saveCase(entity: CaseEntity) {
        caseDao.upsertCase(entity.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteCase(id: String) {
        caseDao.deleteCaseById(id)
    }

    suspend fun getStyleReferencesFor(caseType: CaseType): List<CaseEntity> {
        val primary = caseDao.getTopStyleReferences(caseType.name, limit = 5)
        if (primary.size >= 5) return primary
        val fallback = caseDao.getFallbackArchiveReferences(caseType.name, limit = 5)
        return (primary + fallback).distinctBy { it.id }.take(5)
    }

    companion object {
        fun encodeStringList(items: List<String>): String {
            val array = JSONArray()
            items.forEach { array.put(it) }
            return array.toString()
        }

        fun decodeStringList(json: String): List<String> {
            if (json.isBlank()) return emptyList()
            return try {
                val array = JSONArray(json)
                (0 until array.length()).mapNotNull { idx ->
                    array.optString(idx).takeIf { it.isNotBlank() }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        fun encodeChatHistory(messages: List<RefinementMessage>): String {
            val array = JSONArray()
            messages.forEach { msg ->
                array.put(
                    JSONObject().apply {
                        put("role", msg.role)
                        put("content", msg.content)
                        put("timestamp", msg.timestamp)
                        if (msg.attachmentLabel.isNotBlank()) {
                            put("attachmentLabel", msg.attachmentLabel)
                        }
                        if (msg.searchSuggestionHtml.isNotBlank()) {
                            put("searchSuggestionHtml", msg.searchSuggestionHtml)
                        }
                        if (msg.sources.isNotEmpty()) {
                            val srcArray = JSONArray()
                            msg.sources.forEach { src ->
                                srcArray.put(
                                    JSONObject()
                                        .put("title", src.title)
                                        .put("uri", src.uri)
                                )
                            }
                            put("sources", srcArray)
                        }
                    }
                )
            }
            return array.toString()
        }

        fun decodeChatHistory(json: String): List<RefinementMessage> {
            if (json.isBlank()) return emptyList()
            return try {
                val array = JSONArray(json)
                (0 until array.length()).mapNotNull { idx ->
                    val obj = array.optJSONObject(idx) ?: return@mapNotNull null
                    val srcJson = obj.optJSONArray("sources")
                    val sources = if (srcJson != null) {
                        (0 until srcJson.length()).mapNotNull { sIdx ->
                            val sObj = srcJson.optJSONObject(sIdx) ?: return@mapNotNull null
                            val uri = sObj.optString("uri", "")
                            if (uri.isBlank()) null else GroundedSource(
                                title = sObj.optString("title", "ምንጭ").ifBlank { "ምንጭ" },
                                uri = uri
                            )
                        }
                    } else {
                        emptyList()
                    }
                    RefinementMessage(
                        role = obj.optString("role", "user"),
                        content = obj.optString("content", ""),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                        sources = sources,
                        searchSuggestionHtml = obj.optString("searchSuggestionHtml", ""),
                        attachmentLabel = obj.optString("attachmentLabel", "")
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
