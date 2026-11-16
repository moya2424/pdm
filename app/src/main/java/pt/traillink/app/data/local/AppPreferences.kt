package pt.traillink.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import pt.traillink.app.BuildConfig
import pt.traillink.app.domain.model.Session
import pt.traillink.app.domain.model.User

private val Context.trailLinkDataStore by preferencesDataStore(name = "traillink_prefs")

/**
 * Session and user settings. Values used by OkHttp interceptors are exposed as
 * StateFlows with in-memory write-through so login/settings changes are visible to
 * the very next request without reading DataStore on the network thread.
 */
class AppPreferences(
    context: Context,
    private val json: Json,
    private val scope: CoroutineScope,
) {
    private object Keys {
        val token = stringPreferencesKey("token")
        val userJson = stringPreferencesKey("session_user")
        val apiBase = stringPreferencesKey("api_base")
        val seenNotifications = stringSetPreferencesKey("seen_notifications")
        val notificationsEnabled = booleanPreferencesKey("notifications_enabled")
    }

    private val dataStore = context.trailLinkDataStore

    private val initialPreferences = runBlocking(Dispatchers.IO) {
        dataStore.data.first()
    }

    private val initialUser = initialPreferences[Keys.userJson]?.let(::decodeUser)
    private val initialToken = initialPreferences[Keys.token]

    private val _session = MutableStateFlow(
        if (initialToken != null && initialUser != null) Session(initialToken, initialUser) else null,
    )
    val session: StateFlow<Session?> = _session.asStateFlow()

    private val _apiBase = MutableStateFlow(
        normalizeBaseUrl(initialPreferences[Keys.apiBase] ?: BuildConfig.DEFAULT_API_BASE),
    )
    val apiBase: StateFlow<String> = _apiBase.asStateFlow()

    private val _seenNotificationIds = MutableStateFlow(
        initialPreferences[Keys.seenNotifications] ?: emptySet(),
    )
    val seenNotificationIds: StateFlow<Set<String>> = _seenNotificationIds.asStateFlow()

    private val _notificationsEnabled = MutableStateFlow(
        initialPreferences[Keys.notificationsEnabled] ?: true,
    )
    val notificationsEnabled: StateFlow<Boolean> = _notificationsEnabled.asStateFlow()

    fun token(): String? = _session.value?.token

    fun currentUserId(): String? = _session.value?.user?.id

    suspend fun saveSession(token: String, user: User) {
        _session.value = Session(token, user)
        dataStore.edit {
            it[Keys.token] = token
            it[Keys.userJson] = json.encodeToString(User.serializer(), user)
        }
    }

    suspend fun updateSessionUser(user: User) {
        val current = _session.value ?: return
        _session.value = current.copy(user = user)
        dataStore.edit {
            it[Keys.userJson] = json.encodeToString(User.serializer(), user)
        }
    }

    suspend fun clearSession() {
        _session.value = null
        dataStore.edit {
            it.remove(Keys.token)
            it.remove(Keys.userJson)
        }
    }

    suspend fun setApiBase(value: String) {
        val normalized = normalizeBaseUrl(value)
        _apiBase.value = normalized
        dataStore.edit { it[Keys.apiBase] = normalized }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        _notificationsEnabled.value = enabled
        dataStore.edit { it[Keys.notificationsEnabled] = enabled }
    }

    suspend fun markNotificationsSeen(ids: Set<String>) {
        if (ids.isEmpty()) return
        val combined = _seenNotificationIds.value + ids
        _seenNotificationIds.value = combined
        dataStore.edit { it[Keys.seenNotifications] = combined }
    }

    suspend fun clearSeenNotifications() {
        _seenNotificationIds.value = emptySet()
        dataStore.edit { it.remove(Keys.seenNotifications) }
    }

    private fun decodeUser(raw: String): User? = runCatching {
        json.decodeFromString(User.serializer(), raw)
    }.getOrNull()

    companion object {
        fun normalizeBaseUrl(input: String): String {
            var value = input.trim()
            if (value.isEmpty()) return BuildConfig.DEFAULT_API_BASE
            if (!value.startsWith("http://") && !value.startsWith("https://")) {
                value = "http://$value"
            }
            return value.trimEnd('/') + "/"
        }
    }
}
