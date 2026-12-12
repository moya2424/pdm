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
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import pt.traillink.app.BuildConfig
import pt.traillink.app.domain.model.Session
import pt.traillink.app.domain.model.User

private val Context.trailLinkDataStore by preferencesDataStore(name = "traillink_prefs")

/**
 * Session and user settings. Values used by OkHttp interceptors are exposed as
 * StateFlows with in-memory write-through so login/settings changes are visible to
 * the very next request without reading DataStore on the network thread.
 *
 * The initial values are read once, synchronously, when the container is created:
 * the session must be known before the first screen and the first request. It is a
 * single small file read on an IO thread; everything after that is asynchronous.
 *
 * The token is stored encrypted ([SecureStrings]). Tokens from older versions of the
 * app (unsigned) or already expired are discarded, so the user signs in again.
 */
class AppPreferences(
    context: Context,
    private val json: Json,
    private val scope: CoroutineScope,
    private val secure: SecureStrings = SecureStrings(),
) {
    private object Keys {
        val token = stringPreferencesKey("token")
        val userJson = stringPreferencesKey("session_user")
        val apiBase = stringPreferencesKey("api_base")
        val seenNotifications = stringSetPreferencesKey("seen_notifications")
        val notificationsEnabled = booleanPreferencesKey("notifications_enabled")
        val offlineCredentials = stringPreferencesKey("offline_credentials")
    }

    private val credentialsSerializer = ListSerializer(OfflineCredential.serializer())

    private val dataStore = context.trailLinkDataStore

    private val initialPreferences = runBlocking(Dispatchers.IO) {
        val stored = dataStore.data.first()
        val token = stored[Keys.token]?.let(secure::decrypt)
        if (stored[Keys.token] != null && (token == null || !isUsableToken(token))) {
            // Unsigned token from an older version of the app, or expired: sign in again.
            dataStore.edit {
                it.remove(Keys.token)
                it.remove(Keys.userJson)
            }
        } else {
            stored
        }
    }

    private val initialUser = initialPreferences[Keys.userJson]?.let(::decodeUser)
    private val initialToken = initialPreferences[Keys.token]?.let(secure::decrypt)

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

    private var offlineCredentials: List<OfflineCredential> =
        initialPreferences[Keys.offlineCredentials]
            ?.let { raw -> runCatching { json.decodeFromString(credentialsSerializer, raw) }.getOrNull() }
            .orEmpty()

    fun token(): String? = _session.value?.token

    fun currentUserId(): String? = _session.value?.user?.id

    suspend fun saveSession(token: String, user: User) {
        _session.value = Session(token, user)
        dataStore.edit {
            it[Keys.token] = secure.encrypt(token)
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

    /**
     * The server refused the stored token (401: expired or signed with another
     * secret). Called from the OkHttp thread, so the DataStore write is launched.
     */
    fun expireSession(token: String) {
        if (_session.value?.token != token) return
        _session.value = null
        scope.launch {
            dataStore.edit {
                it.remove(Keys.token)
                it.remove(Keys.userJson)
            }
        }
    }

    // ------------------------------------------------------------ offline login

    /** Remembers a hash of the password and the token of a successful online login. */
    suspend fun rememberOfflineLogin(user: User, password: String, token: String) {
        val credential = OfflineCredentials.create(user, password, secure.encrypt(token))
        offlineCredentials = offlineCredentials.filterNot { it.userId == user.id } + credential
        val encoded = json.encodeToString(credentialsSerializer, offlineCredentials)
        dataStore.edit { it[Keys.offlineCredentials] = encoded }
    }

    fun offlineCredential(username: String): OfflineCredential? =
        offlineCredentials.firstOrNull { it.username.equals(username, ignoreCase = true) }

    fun tokenOf(credential: OfflineCredential): String? = secure.decrypt(credential.token)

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

    private fun isUsableToken(token: String): Boolean =
        OfflineCredentials.isSignedToken(token) && !OfflineCredentials.isExpired(token, json)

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
