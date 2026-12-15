package com.example.data

import android.util.Log
import androidx.annotation.Keep
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

private const val MAX_FILE_NUMBER = 200
private const val MAX_DATE_LEN = 100
private const val MAX_JUDGES_LEN = 500
private const val MAX_PARTY_LEN = 20000
private const val MAX_DIRECTION_LEN = 10000
private const val MAX_STEP1_LEN = 80000
private const val MAX_DRAFT_LEN = 150000
private const val MAX_FORMAT_LEN = 40
private const val MAX_CHAT_ITEMS = 50
private const val MAX_CHAT_ROLE_LEN = 20
private const val MAX_CHAT_CONTENT_LEN = 10000

@Keep
@IgnoreExtraProperties
data class CloudChatMessage(
    val role: String = "user",
    val content: String = "",
    val timestampMs: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class CloudCase(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fileNumber: String = "",
    val ethiopianDate: String = "",
    val caseType: String = CaseType.DIRECT.name,
    val judgesText: String = "ኑህ መሀመድ",
    val plaintiffLabel: String = "",
    val defendantLabel: String = "",
    val judgeDirection: String = "",
    val step1ExtractionText: String = "",
    val draftText: String = "",
    val grade: String = DraftGrade.NONE.name,
    val chatHistory: List<CloudChatMessage> = emptyList(),
    val archived: Boolean = false,
    val styleReference: Boolean = false,
    val sourceFormat: String = "WORKSPACE",
    val localUpdatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

fun CloudCase.toCaseEntity(existingLocal: CaseEntity? = null): CaseEntity {
    val safeType = CaseType.fromName(caseType).name
    val safeGrade = DraftGrade.fromName(grade).name
    val resolvedUpdatedMs = maxOf(
        localUpdatedAtMs,
        updatedAt?.toDate()?.time ?: 0L
    ).let { if (it > 0L) it else System.currentTimeMillis() }
    val resolvedCreatedMs = createdAt?.toDate()?.time
        ?: existingLocal?.createdAt
        ?: resolvedUpdatedMs

    val chatList = chatHistory.map { msg ->
        RefinementMessage(
            role = msg.role.ifBlank { "user" },
            content = msg.content,
            timestamp = msg.timestampMs.takeIf { it > 0L } ?: resolvedUpdatedMs
        )
    }

    return CaseEntity(
        id = id,
        fileNumber = fileNumber,
        ethiopianDate = ethiopianDate,
        caseType = safeType,
        judgesText = judgesText.ifBlank { "ኑህ መሀመድ" },
        plaintiffLabel = plaintiffLabel,
        defendantLabel = defendantLabel,
        witnessNotes = existingLocal?.witnessNotes.orEmpty(),
        plaintiffImagePathsJson = existingLocal?.plaintiffImagePathsJson ?: "[]",
        defendantImagePathsJson = existingLocal?.defendantImagePathsJson ?: "[]",
        witnessImagePathsJson = existingLocal?.witnessImagePathsJson ?: "[]",
        judgeDirection = judgeDirection,
        step1ExtractionText = step1ExtractionText,
        draftText = draftText,
        grade = safeGrade,
        chatHistoryJson = JudicialRepository.encodeChatHistory(chatList),
        isArchived = archived,
        isStyleReference = styleReference,
        sourceFormat = sourceFormat.ifBlank { "FIRESTORE" },
        createdAt = resolvedCreatedMs,
        updatedAt = resolvedUpdatedMs
    )
}

fun CaseEntity.toFirestoreCreateMap(uid: String): Map<String, Any> {
    val base = toMutableFieldsMap().toMutableMap()
    base["userId"] = uid
    base["createdAt"] = FieldValue.serverTimestamp()
    base["updatedAt"] = FieldValue.serverTimestamp()
    @Suppress("UNCHECKED_CAST")
    return base.filterValues { it != null } as Map<String, Any>
}

fun CaseEntity.toFirestoreUpdateMap(): Map<String, Any> {
    val base = toMutableFieldsMap().toMutableMap()
    base["updatedAt"] = FieldValue.serverTimestamp()
    @Suppress("UNCHECKED_CAST")
    return base.filterValues { it != null } as Map<String, Any>
}

private fun CaseEntity.toMutableFieldsMap(): Map<String, Any?> {
    val safeCaseType = CaseType.fromName(caseType).name
    val safeGrade = DraftGrade.fromName(grade).name
    val encodedChat = JudicialRepository.decodeChatHistory(chatHistoryJson)
        .takeLast(MAX_CHAT_ITEMS)
        .map { msg ->
            mapOf(
                "role" to msg.role.ifBlank { "user" }.take(MAX_CHAT_ROLE_LEN),
                "content" to msg.content.take(MAX_CHAT_CONTENT_LEN),
                "timestampMs" to msg.timestamp.coerceAtLeast(0L)
            )
        }

    return mapOf(
        "fileNumber" to fileNumber.take(MAX_FILE_NUMBER),
        "ethiopianDate" to ethiopianDate.take(MAX_DATE_LEN),
        "caseType" to safeCaseType,
        "judgesText" to judgesText.take(MAX_JUDGES_LEN),
        "plaintiffLabel" to plaintiffLabel.take(MAX_PARTY_LEN),
        "defendantLabel" to defendantLabel.take(MAX_PARTY_LEN),
        "judgeDirection" to judgeDirection.take(MAX_DIRECTION_LEN),
        "step1ExtractionText" to step1ExtractionText.take(MAX_STEP1_LEN),
        "draftText" to draftText.take(MAX_DRAFT_LEN),
        "grade" to safeGrade,
        "chatHistory" to encodedChat,
        "archived" to isArchived,
        "styleReference" to isStyleReference,
        "sourceFormat" to sourceFormat.ifBlank { "WORKSPACE" }.take(MAX_FORMAT_LEN),
        "localUpdatedAtMs" to updatedAt.coerceAtLeast(0L)
    )
}

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = Firebase.auth.currentUser
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}
