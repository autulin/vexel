package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.SessionExpiryNotice
import com.example.data.model.StoredCookie
import com.example.data.model.ThemeMode
import com.example.data.model.UserPreferences
import com.example.data.model.UserSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "v2reader_prefs")

class PreferencesRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AMOLED_DARK = booleanPreferencesKey("amoled_dark")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val AUTO_CHECKIN_LAUNCH = booleanPreferencesKey("auto_checkin_launch")
        val DAILY_BG_CHECKIN = booleanPreferencesKey("daily_bg_checkin")
        val CHECKIN_NOTIFICATIONS = booleanPreferencesKey("checkin_notifications")
        val LAST_CHECKIN_DATE = stringPreferencesKey("last_checkin_date")
        val LAST_CHECKIN_SUMMARY = stringPreferencesKey("last_checkin_summary")
        val COOKIES_JSON = stringPreferencesKey("cookies_json")
        val USERNAME = stringPreferencesKey("session_username")
        val AVATAR_URL = stringPreferencesKey("session_avatar")
        val GOLD = intPreferencesKey("session_gold")
        val SILVER = intPreferencesKey("session_silver")
        val BRONZE = intPreferencesKey("session_bronze")
        val CONSECUTIVE_DAYS = intPreferencesKey("session_consecutive_days")
        val CHECKED_IN_TODAY = booleanPreferencesKey("session_checked_in_today")
        val SESSION_EXPIRED_USERNAME = stringPreferencesKey("session_expired_username")
        val SESSION_EXPIRED_REASON = stringPreferencesKey("session_expired_reason")
        val SESSION_EXPIRED_AT = longPreferencesKey("session_expired_at")
        val WEBVIEW_USER_AGENT = stringPreferencesKey("webview_user_agent")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrDefault(ThemeMode.SYSTEM)
            } ?: ThemeMode.SYSTEM,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            amoledDark = prefs[Keys.AMOLED_DARK] ?: false,
            fontScale = prefs[Keys.FONT_SCALE] ?: 1.0f,
            autoCheckInOnLaunch = prefs[Keys.AUTO_CHECKIN_LAUNCH] ?: true,
            dailyBackgroundCheckIn = prefs[Keys.DAILY_BG_CHECKIN] ?: true,
            checkInNotifications = prefs[Keys.CHECKIN_NOTIFICATIONS] ?: false,
            lastCheckInDate = prefs[Keys.LAST_CHECKIN_DATE] ?: "",
            lastCheckInSummary = prefs[Keys.LAST_CHECKIN_SUMMARY] ?: ""
        )
    }

    val sessionFlow: Flow<UserSession> = context.dataStore.data.map { prefs ->
        val username = prefs[Keys.USERNAME].orEmpty()
        UserSession(
            isLoggedIn = username.isNotBlank(),
            username = username,
            avatarUrl = prefs[Keys.AVATAR_URL].orEmpty(),
            gold = prefs[Keys.GOLD] ?: 0,
            silver = prefs[Keys.SILVER] ?: 0,
            bronze = prefs[Keys.BRONZE] ?: 0,
            consecutiveDays = prefs[Keys.CONSECUTIVE_DAYS] ?: 0,
            checkedInToday = prefs[Keys.CHECKED_IN_TODAY] ?: false,
            lastCheckInMessage = prefs[Keys.LAST_CHECKIN_SUMMARY].orEmpty()
        )
    }

    val sessionExpiryFlow: Flow<SessionExpiryNotice?> = context.dataStore.data.map { prefs ->
        val reason = prefs[Keys.SESSION_EXPIRED_REASON].orEmpty()
        if (reason.isBlank()) {
            null
        } else {
            SessionExpiryNotice(
                username = prefs[Keys.SESSION_EXPIRED_USERNAME].orEmpty(),
                reason = reason,
                detectedAt = prefs[Keys.SESSION_EXPIRED_AT] ?: 0L
            )
        }
    }

    suspend fun getPreferences(): UserPreferences = preferencesFlow.first()

    suspend fun getSession(): UserSession = sessionFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAmoledDark(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AMOLED_DARK] = enabled }
    }

    suspend fun setFontScale(scale: Float) {
        context.dataStore.edit { it[Keys.FONT_SCALE] = scale.coerceIn(0.85f, 1.3f) }
    }

    suspend fun setAutoCheckInOnLaunch(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CHECKIN_LAUNCH] = enabled }
    }

    suspend fun setDailyBackgroundCheckIn(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DAILY_BG_CHECKIN] = enabled }
    }

    suspend fun setCheckInNotifications(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CHECKIN_NOTIFICATIONS] = enabled }
    }

    suspend fun saveCheckInStatus(date: String, summary: String, consecutiveDays: Int) {
        context.dataStore.edit {
            it[Keys.LAST_CHECKIN_DATE] = date
            it[Keys.LAST_CHECKIN_SUMMARY] = summary
            it[Keys.CHECKED_IN_TODAY] = true
            if (consecutiveDays > 0) {
                it[Keys.CONSECUTIVE_DAYS] = consecutiveDays
            }
        }
    }

    suspend fun saveUserSession(session: UserSession) {
        context.dataStore.edit {
            it[Keys.USERNAME] = session.username
            if (session.avatarUrl.isNotBlank()) {
                it[Keys.AVATAR_URL] = session.avatarUrl
            }
            if (session.gold > 0 || session.silver > 0 || session.bronze > 0) {
                it[Keys.GOLD] = session.gold
                it[Keys.SILVER] = session.silver
                it[Keys.BRONZE] = session.bronze
            }
            if (session.consecutiveDays > 0) {
                it[Keys.CONSECUTIVE_DAYS] = session.consecutiveDays
            }
            it[Keys.CHECKED_IN_TODAY] = session.checkedInToday
            it.remove(Keys.SESSION_EXPIRED_USERNAME)
            it.remove(Keys.SESSION_EXPIRED_REASON)
            it.remove(Keys.SESSION_EXPIRED_AT)
        }
    }

    suspend fun markSessionExpired(username: String, reason: String) {
        context.dataStore.edit {
            it.remove(Keys.USERNAME)
            it.remove(Keys.CHECKED_IN_TODAY)
            it.remove(Keys.COOKIES_JSON)
            it[Keys.SESSION_EXPIRED_USERNAME] = username
            it[Keys.SESSION_EXPIRED_REASON] = reason
            it[Keys.SESSION_EXPIRED_AT] = System.currentTimeMillis()
        }
    }

    suspend fun clearSessionExpired() {
        context.dataStore.edit {
            it.remove(Keys.SESSION_EXPIRED_USERNAME)
            it.remove(Keys.SESSION_EXPIRED_REASON)
            it.remove(Keys.SESSION_EXPIRED_AT)
        }
    }

    suspend fun clearUserSession() {
        context.dataStore.edit {
            it.remove(Keys.USERNAME)
            it.remove(Keys.AVATAR_URL)
            it.remove(Keys.GOLD)
            it.remove(Keys.SILVER)
            it.remove(Keys.BRONZE)
            it.remove(Keys.CONSECUTIVE_DAYS)
            it.remove(Keys.CHECKED_IN_TODAY)
            it.remove(Keys.LAST_CHECKIN_DATE)
            it.remove(Keys.LAST_CHECKIN_SUMMARY)
            it.remove(Keys.COOKIES_JSON)
            it.remove(Keys.SESSION_EXPIRED_USERNAME)
            it.remove(Keys.SESSION_EXPIRED_REASON)
            it.remove(Keys.SESSION_EXPIRED_AT)
        }
    }

    suspend fun saveCookies(cookies: List<StoredCookie>) {
        val encoded = json.encodeToString(cookies)
        context.dataStore.edit { it[Keys.COOKIES_JSON] = encoded }
    }

    suspend fun loadCookies(): List<StoredCookie> {
        val raw = context.dataStore.data.first()[Keys.COOKIES_JSON].orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<StoredCookie>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun saveWebViewUserAgent(userAgent: String) {
        context.dataStore.edit { it[Keys.WEBVIEW_USER_AGENT] = userAgent }
    }

    suspend fun loadWebViewUserAgent(): String? {
        return context.dataStore.data.first()[Keys.WEBVIEW_USER_AGENT]?.takeIf { it.isNotBlank() }
    }
}
