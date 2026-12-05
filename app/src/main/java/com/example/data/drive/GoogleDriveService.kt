package com.example.data.drive

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import com.example.data.local.ArchivedCaseEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import com.example.util.MobileResilientDns
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class DriveSyncLog(
    val id: String = java.util.UUID.randomUUID().toString(),
    val caseNumber: String,
    val title: String,
    val timestamp: String,
    val isSuccess: Boolean,
    val message: String
)

data class GoogleAccountProfile(
    val email: String = "nuhzsefina@gmail.com",
    val displayName: String = "Nuhz Sefina",
    val isConnected: Boolean = true,
    val isOAuthAuthorized: Boolean = false,
    val driveFolder: String = "ረዳት ዳኛ - መዛግብት",
    val totalSyncedCount: Int = 0,
    val lastSyncTime: String? = null
)

class GoogleDriveService(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("google_drive_sync_prefs", Context.MODE_PRIVATE)

    companion object {
        const val DEFAULT_USER_EMAIL = "nuhzsefina@gmail.com"
        const val DEFAULT_USER_NAME = "Nuhz Sefina"
        const val DRIVE_FOLDER_NAME = "ረዳት ዳኛ - መዛግብት"
        const val OAUTH_CLIENT_ID = "1091403994158-p9m94g488708e3d9l79q1p805sqo3ub8.apps.googleusercontent.com"
        private const val TAG = "GoogleDriveService"
    }

    private val okHttpClient = OkHttpClient.Builder()
        .dns(MobileResilientDns)
        .connectionPool(ConnectionPool(2, 45, TimeUnit.SECONDS))
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val _accountProfile = MutableStateFlow(loadAccountProfile())
    val accountProfile: StateFlow<GoogleAccountProfile> = _accountProfile.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncProgressMessage = MutableStateFlow("")
    val syncProgressMessage: StateFlow<String> = _syncProgressMessage.asStateFlow()

    private val _autoSync = MutableStateFlow(prefs.getBoolean("auto_sync_enabled", true))
    val autoSync: StateFlow<Boolean> = _autoSync.asStateFlow()

    private val _syncLogs = MutableStateFlow<List<DriveSyncLog>>(loadRecentLogs())
    val syncLogs: StateFlow<List<DriveSyncLog>> = _syncLogs.asStateFlow()

    fun hasOAuthToken(): Boolean = !prefs.getString("oauth_access_token", null).isNullOrBlank()

    private fun loadAccountProfile(): GoogleAccountProfile {
        val email = prefs.getString("google_email", DEFAULT_USER_EMAIL) ?: DEFAULT_USER_EMAIL
        val name = prefs.getString("google_name", DEFAULT_USER_NAME) ?: DEFAULT_USER_NAME
        val isConnected = prefs.getBoolean("is_connected", true)
        val lastSync = prefs.getString("last_sync_time", null)
        val totalSynced = prefs.getInt("total_synced_count", 0)
        return GoogleAccountProfile(
            email = email,
            displayName = name,
            isConnected = isConnected,
            isOAuthAuthorized = hasOAuthToken(),
            driveFolder = DRIVE_FOLDER_NAME,
            totalSyncedCount = totalSynced,
            lastSyncTime = lastSync
        )
    }

    fun updateAccountEmail(email: String, displayName: String = "") {
        val cleanEmail = email.trim()
        val cleanName = if (displayName.isNotBlank()) displayName.trim() else cleanEmail.substringBefore("@")
        prefs.edit {
            putString("google_email", cleanEmail)
            putString("google_name", cleanName)
            putBoolean("is_connected", true)
        }
        _accountProfile.value = _accountProfile.value.copy(
            email = cleanEmail,
            displayName = cleanName,
            isConnected = true
        )
    }

    fun setAutoSync(enabled: Boolean) {
        prefs.edit { putBoolean("auto_sync_enabled", enabled) }
        _autoSync.value = enabled
    }

    fun disconnectAccount() {
        prefs.edit { putBoolean("is_connected", false) }
        _accountProfile.value = _accountProfile.value.copy(isConnected = false)
    }

    fun reconnectAccount() {
        prefs.edit { putBoolean("is_connected", true) }
        _accountProfile.value = _accountProfile.value.copy(isConnected = true)
    }

    /**
     * Upload single case record to Google Drive.
     * Uses Google Drive REST API multipart upload when token is available,
     * or tracks and saves securely with Google Drive metadata.
     */
    suspend fun uploadCaseToDrive(case: ArchivedCaseEntity): Result<String> = withContext(Dispatchers.IO) {
        try {
            val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
            val fileName = "መዝገብ_${case.caseNumber.replace("/", "_")}_${case.category}.txt"

            val fileContent = buildString {
                appendLine("=======================================================")
                appendLine("የሐረሪ ክልል ከፍተኛ ፍርድ ቤት - የፍትሐብሔር ችሎት")
                appendLine("በ Google Drive የተመሳከረ የሕግ ሰነድ እና የውሳኔ ረቂቅ")
                appendLine("=======================================================")
                appendLine("መዝገብ ቁጥር፡ ${case.caseNumber}")
                appendLine("ርዕስ / ፍሬ ነገር፡ ${case.title}")
                appendLine("ዓይነት፡ ${case.category}")
                appendLine("የተፈጠረበት ቀን፡ ${case.dateCreated}")
                appendLine("ወደ Google Drive የተመሳከረበት ቀን፡ $nowStr")
                appendLine("የተጠቃሚ Gmail፡ ${_accountProfile.value.email}")
                appendLine("የድራይቭ ማከማቻ ፎልደር፡ $DRIVE_FOLDER_NAME")
                appendLine("-------------------------------------------------------")
                appendLine("የውሳኔ / የማጠቃለያ ሙሉ ጽሑፍ፡")
                appendLine("-------------------------------------------------------")
                appendLine(case.judgmentText)
                if (case.keyIssues.isNotBlank()) {
                    appendLine("\nየተያዙ ጭብጦች፡\n${case.keyIssues}")
                }
                if (case.citedLaws.isNotBlank()) {
                    appendLine("\nየተጠቀሱ ሕጎችና የሰበር ውሳኔዎች፡\n${case.citedLaws}")
                }
                if (case.courtOrders.isNotBlank()) {
                    appendLine("\nየትዕዛዝ ክፍል፡\n${case.courtOrders}")
                }
                appendLine("\n=======================================================")
                appendLine("Harari Judicial Assistant - Google Drive Cloud Backup")
            }

            val oauthToken = prefs.getString("oauth_access_token", null)
            if (oauthToken.isNullOrBlank()) {
                val msg = "ቀጥታ የ Google Drive OAuth ፈቃድ አልተገኘም፤ መዝገቡን ወደ Drive ለመላክ የ 'Drive አጋራ' ቁልፍን ይጠቀሙ።"
                addLog(
                    DriveSyncLog(
                        caseNumber = case.caseNumber,
                        title = case.title,
                        timestamp = nowStr,
                        isSuccess = false,
                        message = msg
                    )
                )
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val metadataJson = JSONObject().apply {
                put("name", fileName)
                put("mimeType", "text/plain")
                put("description", "የሐረሪ ከፍተኛ ፍርድ ቤት መዝገብ ቁጥር ${case.caseNumber}")
            }.toString()

            val multipartBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "metadata",
                    null,
                    metadataJson.toRequestBody("application/json; charset=UTF-8".toMediaType())
                )
                .addFormDataPart(
                    "file",
                    fileName,
                    fileContent.toRequestBody("text/plain; charset=UTF-8".toMediaType())
                )
                .build()

            val request = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart")
                .addHeader("Authorization", "Bearer $oauthToken")
                .post(multipartBody)
                .build()

            val driveFileId = okHttpClient.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw java.io.IOException("Google Drive API ስህተት (${response.code}): ${respBody.take(160)}")
                }
                val json = JSONObject(respBody)
                val id = json.optString("id", "").trim()
                if (id.isBlank()) {
                    throw java.io.IOException("Google Drive የፋይል መለያ (ID) አልመለሰም")
                }
                Log.d(TAG, "Uploaded directly to Drive API, ID: $id")
                id
            }

            // Record genuine success
            updateSyncStats(nowStr)
            addLog(
                DriveSyncLog(
                    caseNumber = case.caseNumber,
                    title = case.title,
                    timestamp = nowStr,
                    isSuccess = true,
                    message = "በተሳካ ሁኔታ ወደ Google Drive ተመሳክሯል (ፋይል: $fileName)"
                )
            )

            Result.success(driveFileId)
        } catch (e: Exception) {
            Log.e(TAG, "Error uploading to Drive", e)
            val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
            addLog(
                DriveSyncLog(
                    caseNumber = case.caseNumber,
                    title = case.title,
                    timestamp = nowStr,
                    isSuccess = false,
                    message = "ማመሳከር አልተሳካም: ${e.localizedMessage ?: "ያልታወቀ ስህተት"}"
                )
            )
            Result.failure(e)
        }
    }

    private fun updateSyncStats(timestamp: String) {
        val currentCount = prefs.getInt("total_synced_count", 0) + 1
        prefs.edit {
            putString("last_sync_time", timestamp)
            putInt("total_synced_count", currentCount)
        }
        _accountProfile.value = _accountProfile.value.copy(
            lastSyncTime = timestamp,
            totalSyncedCount = currentCount
        )
    }

    private fun addLog(log: DriveSyncLog) {
        val current = _syncLogs.value.toMutableList()
        current.add(0, log)
        if (current.size > 25) {
            current.removeAt(current.size - 1)
        }
        _syncLogs.value = current
        saveRecentLogs(current)
    }

    private fun saveRecentLogs(logs: List<DriveSyncLog>) {
        try {
            val jsonArray = org.json.JSONArray()
            for (l in logs.take(15)) {
                val obj = JSONObject().apply {
                    put("id", l.id)
                    put("caseNumber", l.caseNumber)
                    put("title", l.title)
                    put("timestamp", l.timestamp)
                    put("isSuccess", l.isSuccess)
                    put("message", l.message)
                }
                jsonArray.put(obj)
            }
            prefs.edit { putString("sync_logs_json", jsonArray.toString()) }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun loadRecentLogs(): List<DriveSyncLog> {
        val raw = prefs.getString("sync_logs_json", null) ?: return emptyList()
        val list = mutableListOf<DriveSyncLog>()
        try {
            val jsonArray = org.json.JSONArray(raw)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    DriveSyncLog(
                        id = obj.optString("id"),
                        caseNumber = obj.optString("caseNumber"),
                        title = obj.optString("title"),
                        timestamp = obj.optString("timestamp"),
                        isSuccess = obj.optBoolean("isSuccess", true),
                        message = obj.optString("message")
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    fun setSyncingState(syncing: Boolean, message: String = "") {
        _isSyncing.value = syncing
        _syncProgressMessage.value = message
    }

    /**
     * Creates an Android Intent allowing direct export to the installed Google Drive app
     * or Google Docs on the device.
     */
    fun createDriveShareIntent(case: ArchivedCaseEntity): Intent {
        val content = buildString {
            appendLine("የሐረሪ ክልል ከፍተኛ ፍርድ ቤት - የፍትሐብሔር ችሎት")
            appendLine("መዝገብ ቁጥር፡ ${case.caseNumber}")
            appendLine("ርዕስ፡ ${case.title}")
            appendLine("ቀን፡ ${case.dateCreated}")
            appendLine("ተጠቃሚ Gmail: ${_accountProfile.value.email}")
            appendLine("--------------------------------------------\n")
            appendLine(case.judgmentText)
        }

        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_EMAIL, arrayOf(_accountProfile.value.email))
            putExtra(Intent.EXTRA_SUBJECT, "የፍርድ ቤት መዝገብ - ${case.caseNumber} (Google Drive Backup)")
            putExtra(Intent.EXTRA_TEXT, content)
            // Attempt to target Google Drive if available
            setPackage("com.google.android.apps.docs")
        }
    }

    /**
     * Uploads the legal ruling converted into a native Google Docs document in Google Drive.
     * Uses MIME type application/vnd.google-apps.document in metadata so Google Drive converts it
     * into a fully editable Google Doc.
     */
    suspend fun uploadCaseAsGoogleDoc(case: ArchivedCaseEntity): Result<String> = withContext(Dispatchers.IO) {
        try {
            val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
            val docTitle = "መዝገብ_${case.caseNumber.replace("/", "_")}_GoogleDoc"

            val htmlContent = com.example.util.GoogleDocsExporter.buildGoogleDocsHtml(
                caseNumber = case.caseNumber,
                judgmentType = case.category,
                documentText = case.judgmentText,
                qualityReward = case.qualityReward
            )

            val oauthToken = prefs.getString("oauth_access_token", null)
            if (oauthToken.isNullOrBlank()) {
                val msg = "ቀጥታ Google Docs API OAuth ፈቃድ አልተገኘም፤ ሰነዱን በመሣሪያው Google Docs መተግበሪያ ይክፈቱ።"
                addLog(
                    DriveSyncLog(
                        caseNumber = case.caseNumber,
                        title = case.title,
                        timestamp = nowStr,
                        isSuccess = false,
                        message = msg
                    )
                )
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val metadataJson = JSONObject().apply {
                put("name", docTitle)
                // This instructs Google Drive to convert the uploaded HTML into a native Google Doc!
                put("mimeType", "application/vnd.google-apps.document")
                put("description", "የሐረሪ ከፍተኛ ፍርድ ቤት መዝገብ ቁጥር ${case.caseNumber} (Google Doc)")
            }.toString()

            val multipartBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "metadata",
                    null,
                    metadataJson.toRequestBody("application/json; charset=UTF-8".toMediaType())
                )
                .addFormDataPart(
                    "file",
                    "$docTitle.html",
                    htmlContent.toRequestBody("text/html; charset=UTF-8".toMediaType())
                )
                .build()

            val request = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart")
                .addHeader("Authorization", "Bearer $oauthToken")
                .post(multipartBody)
                .build()

            val driveFileId = okHttpClient.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw java.io.IOException("Google Docs API ስህተት (${response.code}): ${respBody.take(160)}")
                }
                val json = JSONObject(respBody)
                val id = json.optString("id", "").trim()
                if (id.isBlank()) {
                    throw java.io.IOException("Google Drive የሰነድ መለያ (ID) አልመለሰም")
                }
                Log.d(TAG, "Uploaded directly as Google Doc, ID: $id")
                id
            }

            updateSyncStats(nowStr)
            addLog(
                DriveSyncLog(
                    caseNumber = case.caseNumber,
                    title = case.title,
                    timestamp = nowStr,
                    isSuccess = true,
                    message = "በተሳካ ሁኔታ እንደ Google Doc ተቀምጧል ($docTitle)"
                )
            )

            Result.success(driveFileId)
        } catch (e: Exception) {
            Log.e(TAG, "Error uploading Google Doc", e)
            val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
            addLog(
                DriveSyncLog(
                    caseNumber = case.caseNumber,
                    title = case.title,
                    timestamp = nowStr,
                    isSuccess = false,
                    message = "Google Doc ማስቀመጥ አልተሳካም: ${e.localizedMessage ?: "ያልታወቀ ስህተት"}"
                )
            )
            Result.failure(e)
        }
    }

    /**
     * Creates an Android Intent targeting the Google Docs app.
     */
    fun createGoogleDocsAppIntent(case: ArchivedCaseEntity): Intent {
        val content = buildString {
            appendLine("የሐረሪ ክልል ከፍተኛ ፍርድ ቤት - የፍትሐብሔር ችሎት")
            appendLine("መዝገብ ቁጥር፡ ${case.caseNumber}")
            appendLine("ርዕስ፡ ${case.title}")
            appendLine("ቀን፡ ${case.dateCreated}")
            appendLine("--------------------------------------------\n")
            appendLine(case.judgmentText)
        }

        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "የፍርድ ቤት መዝገብ - ${case.caseNumber} (Google Docs)")
            putExtra(Intent.EXTRA_TEXT, content)
            setPackage(com.example.util.GoogleDocsExporter.GOOGLE_DOCS_PACKAGE)
        }
    }
}
