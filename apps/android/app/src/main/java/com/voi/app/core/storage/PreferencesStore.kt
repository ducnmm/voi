package com.voi.app.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.voi.app.core.i18n.AppLanguage
import com.voi.app.core.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.voiDataStore: DataStore<Preferences> by preferencesDataStore(name = "voi_prefs")

data class LocalPreferencesSnapshot(
    val didOnboard: Boolean = false,
    val language: AppLanguage = AppLanguage.VIETNAMESE,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val chatLastRead: Map<String, Long> = emptyMap(),
    val blockedUserIds: Set<String> = emptySet(),
    val reportedMessageIds: Set<String> = emptySet(),
    val reportedReviewIds: Set<String> = emptySet(),
    val pushDeviceToken: String? = null
)

class PreferencesStore(context: Context) {
    private val dataStore = context.applicationContext.voiDataStore
    private val json = Json { ignoreUnknownKeys = true }

    val snapshotFlow: Flow<LocalPreferencesSnapshot> = dataStore.data.map { prefs ->
        val chatMap = prefs[KEY_CHAT_LAST_READ]?.let { raw ->
            runCatching { json.decodeFromString<Map<String, Long>>(raw) }.getOrDefault(emptyMap())
        } ?: emptyMap()

        LocalPreferencesSnapshot(
            didOnboard = prefs[KEY_DID_ONBOARD] ?: false,
            language = AppLanguage.fromWire(prefs[KEY_LANGUAGE]),
            themeMode = AppThemeMode.fromWire(prefs[KEY_THEME]),
            chatLastRead = chatMap,
            blockedUserIds = prefs[KEY_BLOCKED_USERS] ?: emptySet(),
            reportedMessageIds = prefs[KEY_REPORTED_MESSAGES] ?: emptySet(),
            reportedReviewIds = prefs[KEY_REPORTED_REVIEWS] ?: emptySet(),
            pushDeviceToken = prefs[KEY_PUSH_TOKEN]
        )
    }

    suspend fun current(): LocalPreferencesSnapshot = snapshotFlow.first()

    suspend fun setDidOnboard(value: Boolean) {
        dataStore.edit { it[KEY_DID_ONBOARD] = value }
    }

    suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[KEY_LANGUAGE] = language.wireCode }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        dataStore.edit { it[KEY_THEME] = mode.wireValue }
    }

    suspend fun markChatRead(roomId: String, epochMillis: Long = System.currentTimeMillis()) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_CHAT_LAST_READ]?.let { raw ->
                runCatching { json.decodeFromString<Map<String, Long>>(raw) }.getOrDefault(emptyMap())
            } ?: emptyMap()
            val updated = current.toMutableMap().apply { put(roomId, epochMillis) }
            prefs[KEY_CHAT_LAST_READ] = json.encodeToString(updated)
        }
    }

    suspend fun blockUser(userId: String) {
        dataStore.edit { prefs ->
            prefs[KEY_BLOCKED_USERS] = (prefs[KEY_BLOCKED_USERS] ?: emptySet()) + userId
        }
    }

    suspend fun unblockUser(userId: String) {
        dataStore.edit { prefs ->
            prefs[KEY_BLOCKED_USERS] = (prefs[KEY_BLOCKED_USERS] ?: emptySet()) - userId
        }
    }

    suspend fun reportMessage(messageId: String) {
        dataStore.edit { prefs ->
            prefs[KEY_REPORTED_MESSAGES] = (prefs[KEY_REPORTED_MESSAGES] ?: emptySet()) + messageId
        }
    }

    suspend fun reportReview(reviewId: String) {
        dataStore.edit { prefs ->
            prefs[KEY_REPORTED_REVIEWS] = (prefs[KEY_REPORTED_REVIEWS] ?: emptySet()) + reviewId
        }
    }

    suspend fun setPushDeviceToken(token: String?) {
        dataStore.edit { prefs ->
            if (token.isNullOrBlank()) prefs.remove(KEY_PUSH_TOKEN) else prefs[KEY_PUSH_TOKEN] = token
        }
    }

    companion object {
        private val KEY_DID_ONBOARD = booleanPreferencesKey("didOnboard")
        private val KEY_LANGUAGE = stringPreferencesKey("appLanguage")
        private val KEY_THEME = stringPreferencesKey("appTheme")
        private val KEY_CHAT_LAST_READ = stringPreferencesKey("voi.chatLastRead")
        private val KEY_BLOCKED_USERS = stringSetPreferencesKey("voi.blockedUsers")
        private val KEY_REPORTED_MESSAGES = stringSetPreferencesKey("voi.reportedMessages")
        private val KEY_REPORTED_REVIEWS = stringSetPreferencesKey("voi.reportedReviews")
        private val KEY_PUSH_TOKEN = stringPreferencesKey("voi.fcmDeviceToken")
    }
}
