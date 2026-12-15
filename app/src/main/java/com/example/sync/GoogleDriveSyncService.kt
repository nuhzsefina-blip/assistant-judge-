package com.example.sync

import android.accounts.Account
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.CaseEntity
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "GoogleDriveSync"
private const val DRIVE_FOLDER_NAME = "የኑህ_ረዳት_ዳኛ_ማህደር"
private const val BACKUP_FILE_NAME = "nuh_judicial_backup.json"
private const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
private const val SCOPE_DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"

data class GoogleUserInfo(
    val email: String,
    val displayName: String
)

sealed interface DriveAuthOutcome {
    data class Authorized(val accessToken: String) : DriveAuthOutcome
    data class NeedsUserConsent(val pendingIntent: PendingIntent) : DriveAuthOutcome
}

data class DriveSyncReport(
    val uploadedCount: Int,
    val downloadedCount: Int,
    val mergedCases: List<CaseEntity>
)

class GoogleDriveSyncService(private val context: Context) {

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    suspend fun attemptSilentSignIn(): GoogleUserInfo? {
        val current = Firebase.auth.currentUser
        if (current != null && !current.email.isNullOrBlank()) {
            return GoogleUserInfo(
                email = current.email.orEmpty(),
                displayName = current.displayName.orEmpty().ifBlank { current.email.orEmpty() }
            )
        }
        val clientId = runCatching { context.getString(R.string.default_web_client_id) }.getOrNull()
            ?: return null
        val cm = CredentialManager.create(context)
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()
        return try {
            val result = cm.getCredential(context, request)
            handleGoogleCredential(result.credential)
        } catch (_: NoCredentialException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun signInInteractive(activity: Activity): Result<GoogleUserInfo> {
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            return Result.failure(IllegalStateException("የGoogle Sign-In ውቅር (default_web_client_id) አልተገኘም።"))
        }

        val cm = CredentialManager.create(activity)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val response = cm.getCredential(activity, request)
            val user = handleGoogleCredential(response.credential)
                ?: return Result.failure(IllegalStateException("የGoogle መለያ መረጃ ማግኘት አልተቻለም።"))
            Result.success(user)
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
            Result.failure(IllegalStateException("የGoogle መግቢያ ተሰርዟል።"))
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google credentials available: ${e.message}", e)
            Result.failure(
                IllegalStateException("በስልኩ ላይ የGoogle መለያ አልተገኘም። እባክዎ በስልኩ ቅንብር (Settings) ውስጥ Google መለያ ያክሉ።")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            Result.failure(IllegalStateException(e.localizedMessage ?: "በGoogle መግባት አልተቻለም።"))
        }
    }

    private suspend fun handleGoogleCredential(credential: androidx.credentials.Credential): GoogleUserInfo? {
        if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val tokenCred = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(tokenCred.idToken, null)
            val authResult = Firebase.auth.signInWithCredential(firebaseCred).await()
            val user = authResult.user
            val email = user?.email ?: tokenCred.id
            val name = user?.displayName ?: tokenCred.displayName ?: email
            return GoogleUserInfo(email = email, displayName = name)
        }
        return null
    }

    suspend fun signOut() {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching { Firebase.auth.signOut() }
            }
        }
    }

    suspend fun authorizeDriveAccess(
        activity: Activity,
        accountEmail: String = ""
    ): DriveAuthOutcome {
        val scopes = listOf(Scope(SCOPE_DRIVE_FILE), Scope(SCOPE_DRIVE_APPDATA))
        val effectiveEmail = accountEmail.ifBlank { Firebase.auth.currentUser?.email.orEmpty() }
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(scopes)
            .apply {
                if (effectiveEmail.isNotBlank()) {
                    setAccount(Account(effectiveEmail, "com.google"))
                }
            }
            .build()

        val result = suspendCancellableCoroutine { cont ->
            Identity.getAuthorizationClient(activity)
                .authorize(request)
                .addOnSuccessListener { authResult -> cont.resume(authResult) }
                .addOnFailureListener { e -> cont.resumeWithException(e) }
        }

        val pending = result.pendingIntent
        return if (result.hasResolution() && pending != null) {
            DriveAuthOutcome.NeedsUserConsent(pending)
        } else {
            val token = result.accessToken
                ?: throw IllegalStateException("የGoogle Drive Access Token ማግኘት አልተቻለም።")
            DriveAuthOutcome.Authorized(token)
        }
    }

    fun extractTokenFromConsentResult(activity: Activity?, data: Intent?): String? {
        val client = if (activity != null) {
            Identity.getAuthorizationClient(activity)
        } else {
            Identity.getAuthorizationClient(context)
        }
        val authResult = client.getAuthorizationResultFromIntent(data)
        return authResult.accessToken
    }

    suspend fun syncCasesWithDrive(
        accessToken: String,
        localCases: List<CaseEntity>
    ): DriveSyncReport = withContext(Dispatchers.IO) {
        val (parentId, useAppDataFolder) = try {
            findOrCreateDriveFolder(accessToken) to false
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            if ("(403)" in msg || "(404)" in msg) {
                Log.w(TAG, "Visible Drive folder unavailable ($msg); falling back to appDataFolder")
                "appDataFolder" to true
            } else {
                throw e
            }
        }

        val existingBackup = findBackupFile(accessToken, parentId, useAppDataFolder)

        val remoteCases = if (existingBackup != null) {
            downloadBackupCases(accessToken, existingBackup)
        } else {
            emptyList()
        }

        // Merge local and remote by id, keeping whichever has newer updatedAt
        val mergedMap = linkedMapOf<String, CaseEntity>()
        remoteCases.forEach { mergedMap[it.id] = it }

        var downloadedCount = 0
        remoteCases.forEach { remote ->
            val local = localCases.firstOrNull { it.id == remote.id }
            if (local == null || remote.updatedAt > local.updatedAt) {
                downloadedCount++
            }
        }

        localCases.forEach { local ->
            val existing = mergedMap[local.id]
            if (existing == null || local.updatedAt >= existing.updatedAt) {
                mergedMap[local.id] = local
            }
        }

        val mergedList = mergedMap.values.sortedByDescending { it.updatedAt }
        val payloadJson = serializeCases(mergedList)

        if (existingBackup != null) {
            updateDriveFile(accessToken, existingBackup, payloadJson)
        } else {
            createDriveFile(accessToken, parentId, payloadJson)
        }

        DriveSyncReport(
            uploadedCount = mergedList.size,
            downloadedCount = downloadedCount,
            mergedCases = mergedList
        )
    }

    private fun findOrCreateDriveFolder(token: String): String {
        val query = URLEncoder.encode(
            "name='$DRIVE_FOLDER_NAME' and mimeType='application/vnd.google-apps.folder' and trashed=false",
            "UTF-8"
        )
        val searchReq = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?q=$query&fields=files(id,name)")
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        client.newCall(searchReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Google Drive ፍለጋ ስህተት (${resp.code}): $body")
            }
            val files = JSONObject(body).optJSONArray("files")
            if (files != null && files.length() > 0) {
                return files.getJSONObject(0).getString("id")
            }
        }

        val meta = JSONObject()
            .put("name", DRIVE_FOLDER_NAME)
            .put("mimeType", "application/vnd.google-apps.folder")
        val createReq = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?fields=id")
            .header("Authorization", "Bearer $token")
            .post(meta.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(createReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Google Drive አቃፊ መፍጠር አልተቻለም (${resp.code}): $body")
            }
            return JSONObject(body).getString("id")
        }
    }

    private fun findBackupFile(
        token: String,
        parentId: String,
        useAppDataFolder: Boolean
    ): String? {
        val query = URLEncoder.encode(
            "name='$BACKUP_FILE_NAME' and '$parentId' in parents and trashed=false",
            "UTF-8"
        )
        val spacesParam = if (useAppDataFolder) "&spaces=appDataFolder" else ""
        val req = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?q=$query$spacesParam&fields=files(id,name,modifiedTime)")
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                if (resp.code == 401 || resp.code == 403) {
                    throw IllegalStateException("የGoogle Drive መዳረሻ ተከልክሏል (${resp.code}): ${extractDriveErrorMessage(body)}")
                }
                return null
            }
            val files = JSONObject(body).optJSONArray("files")
            if (files != null && files.length() > 0) {
                return files.getJSONObject(0).getString("id")
            }
        }
        return null
    }

    private fun downloadBackupCases(token: String, fileId: String): List<CaseEntity> {
        val req = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || body.isBlank()) return emptyList()
            return deserializeCases(body)
        }
    }

    private fun createDriveFile(token: String, parentId: String, jsonPayload: String) {
        val metadata = JSONObject()
            .put("name", BACKUP_FILE_NAME)
            .put("parents", JSONArray().put(parentId))
            .put("mimeType", "application/json")

        val createMetaReq = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?fields=id")
            .header("Authorization", "Bearer $token")
            .post(metadata.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val newFileId = client.newCall(createMetaReq).execute().use { resp ->
            val respBody = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("ወደ Google Drive መላክ አልተቻለም (${resp.code}): ${extractDriveErrorMessage(respBody)}")
            }
            JSONObject(respBody).getString("id")
        }

        updateDriveFile(token, newFileId, jsonPayload)
    }

    private fun updateDriveFile(token: String, fileId: String, jsonPayload: String) {
        val req = Request.Builder()
            .url("https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=media")
            .header("Authorization", "Bearer $token")
            .patch(jsonPayload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val err = resp.body?.string().orEmpty()
                throw IllegalStateException("የGoogle Drive ማህደርን ማዘመን አልተቻለም (${resp.code}): ${extractDriveErrorMessage(err)}")
            }
        }
    }

    private fun extractDriveErrorMessage(rawBody: String): String = runCatching {
        JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
    }.getOrDefault("").ifBlank { rawBody.take(180) }

    fun toAmharicDriveErrorMessage(e: Throwable): String {
        val msg = e.message.orEmpty()
        val lower = msg.lowercase()
        if (e is ApiException) {
            return "የGoogle Drive ፈቃድ ስህተት (${e.statusCode})፡ እባክዎ Google መለያዎን ደግመው ይምረጡ።"
        }
        return when {
            "401" in lower || "invalid credentials" in lower ->
                "የGoogle Drive ፈቃድ ጊዜው አልፏል (401)። እባክዎ 'አሁን አመሳስል' የሚለውን ደግመው ይጫኑ።"
            "403" in lower || "access_denied" in lower || "insufficient" in lower || "has not been used" in lower ->
                "የGoogle Drive አገልግሎት ፈቃድ ችግር (403)፡ $msg"
            "unknownhost" in lower || "connect" in lower || "network" in lower ->
                "የኢንተርኔት ግንኙነት የለም። መስመር ሲኖር Drive ማመሳሰልን ይሞክሩ።"
            msg.isNotBlank() -> msg
            else -> "የGoogle Drive ማመሳሰል አልተሳካም።"
        }
    }

    private fun serializeCases(cases: List<CaseEntity>): String {
        val arr = JSONArray()
        cases.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("fileNumber", c.fileNumber)
                    put("ethiopianDate", c.ethiopianDate)
                    put("caseType", c.caseType)
                    put("judgesText", c.judgesText)
                    put("plaintiffLabel", c.plaintiffLabel)
                    put("defendantLabel", c.defendantLabel)
                    put("witnessNotes", c.witnessNotes)
                    put("judgeDirection", c.judgeDirection)
                    put("step1ExtractionText", c.step1ExtractionText)
                    put("draftText", c.draftText)
                    put("grade", c.grade)
                    put("chatHistoryJson", c.chatHistoryJson)
                    put("isArchived", c.isArchived)
                    put("isStyleReference", c.isStyleReference)
                    put("sourceFormat", c.sourceFormat)
                    put("createdAt", c.createdAt)
                    put("updatedAt", c.updatedAt)
                }
            )
        }
        return JSONObject()
            .put("version", 1)
            .put("exportedAt", System.currentTimeMillis())
            .put("cases", arr)
            .toString()
    }

    private fun deserializeCases(rawJson: String): List<CaseEntity> {
        return runCatching {
            val root = JSONObject(rawJson)
            val arr = root.optJSONArray("cases") ?: return emptyList()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id")
                if (id.isBlank()) return@mapNotNull null
                CaseEntity(
                    id = id,
                    fileNumber = o.optString("fileNumber"),
                    ethiopianDate = o.optString("ethiopianDate"),
                    caseType = o.optString("caseType"),
                    judgesText = o.optString("judgesText", "ኑህ መሀመድ"),
                    plaintiffLabel = o.optString("plaintiffLabel"),
                    defendantLabel = o.optString("defendantLabel"),
                    witnessNotes = o.optString("witnessNotes"),
                    plaintiffImagePathsJson = "[]",
                    defendantImagePathsJson = "[]",
                    witnessImagePathsJson = "[]",
                    judgeDirection = o.optString("judgeDirection"),
                    step1ExtractionText = o.optString("step1ExtractionText"),
                    draftText = o.optString("draftText"),
                    grade = o.optString("grade", "NONE"),
                    chatHistoryJson = o.optString("chatHistoryJson", "[]"),
                    isArchived = o.optBoolean("isArchived", false),
                    isStyleReference = o.optBoolean("isStyleReference", false),
                    sourceFormat = o.optString("sourceFormat", "DRIVE_SYNC"),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }
}
