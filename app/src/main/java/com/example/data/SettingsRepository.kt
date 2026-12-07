package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.judicialPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "judicial_assistant_prefs"
)

data class JudicialSettings(
    val customApiKey: String = "",
    val useCustomApiKey: Boolean = false,
    val preferredModelId: String = AiModelOption.HYDROGEN.modelId,
    val lockEnabled: Boolean = false,
    val archiveLockEnabled: Boolean = true,
    val passcodeHash: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val activeCaseId: String = "",
    val googleEmail: String = "",
    val googleDisplayName: String = "",
    val lastDriveSyncTime: Long = 0L,
    val autoDriveSync: Boolean = true
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val CUSTOM_API_KEY = stringPreferencesKey("custom_api_key")
        val USE_CUSTOM_API_KEY = booleanPreferencesKey("use_custom_api_key")
        val PREFERRED_MODEL_ID = stringPreferencesKey("preferred_model_id")
        val LOCK_ENABLED = booleanPreferencesKey("lock_enabled")
        val ARCHIVE_LOCK_ENABLED = booleanPreferencesKey("archive_lock_enabled")
        val PASSCODE_HASH = stringPreferencesKey("passcode_hash")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACTIVE_CASE_ID = stringPreferencesKey("active_case_id")
        val GOOGLE_EMAIL = stringPreferencesKey("google_email")
        val GOOGLE_DISPLAY_NAME = stringPreferencesKey("google_display_name")
        val LAST_DRIVE_SYNC_TIME = longPreferencesKey("last_drive_sync_time")
        val AUTO_DRIVE_SYNC = booleanPreferencesKey("auto_drive_sync")
    }

    val settingsFlow: Flow<JudicialSettings> = context.judicialPrefsDataStore.data.map { prefs ->
        JudicialSettings(
            customApiKey = prefs[Keys.CUSTOM_API_KEY].orEmpty(),
            useCustomApiKey = prefs[Keys.USE_CUSTOM_API_KEY] ?: false,
            preferredModelId = prefs[Keys.PREFERRED_MODEL_ID] ?: AiModelOption.HYDROGEN.modelId,
            lockEnabled = prefs[Keys.LOCK_ENABLED] ?: false,
            archiveLockEnabled = prefs[Keys.ARCHIVE_LOCK_ENABLED] ?: true,
            passcodeHash = prefs[Keys.PASSCODE_HASH].orEmpty(),
            themeMode = ThemeMode.fromName(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name),
            activeCaseId = prefs[Keys.ACTIVE_CASE_ID].orEmpty(),
            googleEmail = prefs[Keys.GOOGLE_EMAIL].orEmpty(),
            googleDisplayName = prefs[Keys.GOOGLE_DISPLAY_NAME].orEmpty(),
            lastDriveSyncTime = prefs[Keys.LAST_DRIVE_SYNC_TIME] ?: 0L,
            autoDriveSync = prefs[Keys.AUTO_DRIVE_SYNC] ?: true
        )
    }

    suspend fun saveApiKeyConfig(apiKey: String, useCustomKey: Boolean) {
        context.judicialPrefsDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_API_KEY] = apiKey.trim()
            prefs[Keys.USE_CUSTOM_API_KEY] = useCustomKey && apiKey.trim().isNotEmpty()
        }
    }

    suspend fun setPreferredModel(modelId: String) {
        context.judicialPrefsDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_MODEL_ID] = modelId
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.judicialPrefsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setActiveCaseId(caseId: String) {
        context.judicialPrefsDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_CASE_ID] = caseId
        }
    }

    suspend fun setSecurityLock(
        appLockEnabled: Boolean,
        archiveLockEnabled: Boolean,
        passcode: String? = null
    ) {
        context.judicialPrefsDataStore.edit { prefs ->
            prefs[Keys.LOCK_ENABLED] = appLockEnabled
            prefs[Keys.ARCHIVE_LOCK_ENABLED] = archiveLockEnabled
            if (passcode != null) {
                prefs[Keys.PASSCODE_HASH] = hashPasscode(passcode)
            }
            if (!appLockEnabled && !archiveLockEnabled && passcode == null) {
                prefs[Keys.PASSCODE_HASH] = ""
            }
        }
    }

    suspend fun setGoogleAccount(email: String, displayName: String) {
        context.judicialPrefsDataStore.edit { prefs ->
            prefs[Keys.GOOGLE_EMAIL] = email
            prefs[Keys.GOOGLE_DISPLAY_NAME] = displayName
        }
    }

    suspend fun setLastDriveSyncTime(timestamp: Long) {
        context.judicialPrefsDataStore.edit { prefs ->
            prefs[Keys.LAST_DRIVE_SYNC_TIME] = timestamp
        }
    }

    suspend fun setAutoDriveSync(enabled: Boolean) {
        context.judicialPrefsDataStore.edit { prefs ->
            prefs[Keys.AUTO_DRIVE_SYNC] = enabled
        }
    }

    fun verifyPasscode(rawPasscode: String, storedHash: String): Boolean {
        if (storedHash.isBlank()) return true
        return hashPasscode(rawPasscode) == storedHash
    }

    companion object {
        fun hashPasscode(raw: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
