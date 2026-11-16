package pt.traillink.app.di

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import pt.traillink.app.data.hardware.ImageStore
import pt.traillink.app.data.hardware.LocationTracker
import pt.traillink.app.data.local.AppPreferences
import pt.traillink.app.data.local.CacheStore
import pt.traillink.app.data.local.SeedProvider
import pt.traillink.app.data.local.TrailLinkDatabase
import pt.traillink.app.data.notifications.TrailNotifier
import pt.traillink.app.data.remote.ApiClient
import pt.traillink.app.data.remote.NetworkMonitor
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.data.hardware.RouteRecordingController
import pt.traillink.app.data.sync.OutboxProcessor
import pt.traillink.app.data.sync.OutboxSyncWorker
import pt.traillink.app.data.sync.RoomOutboxStore

/**
 * Manual dependency container. For a project this size it is clearer than adding a
 * DI framework, while still keeping construction in one testable place.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        coerceInputValues = true
    }

    private val database: TrailLinkDatabase = Room.databaseBuilder(
        appContext,
        TrailLinkDatabase::class.java,
        "traillink_cache.db",
    ).fallbackToDestructiveMigration(dropAllTables = true).build()

    private val seedProvider = SeedProvider(appContext, json)

    private val cacheStore = CacheStore(database, json, seedProvider::load)

    private val outbox = OutboxProcessor(RoomOutboxStore(database.outboxDao(), cacheStore), json)

    val preferences = AppPreferences(appContext, json, appScope)

    val networkMonitor = NetworkMonitor(appContext)

    private val apiClient = ApiClient(preferences, json)

    val repository = TrailLinkRepository(
        api = { apiClient.api() },
        cache = cacheStore,
        preferences = preferences,
        networkMonitor = networkMonitor,
        json = json,
        outbox = outbox,
        outboxDao = database.outboxDao(),
        onOperationQueued = { OutboxSyncWorker.enqueue(appContext) },
    )

    val imageStore = ImageStore(appContext)
    val locationTracker = LocationTracker(appContext)
    val routeRecording = RouteRecordingController(appContext)
    val notifier = TrailNotifier(appContext)

    init {
        // Replay the outbox whenever connectivity comes back, and once at start-up in
        // case something was left queued when the app was closed.
        appScope.launch {
            networkMonitor.reconnections.collect { OutboxSyncWorker.enqueue(appContext) }
        }
        appScope.launch {
            if (database.outboxDao().count() > 0) OutboxSyncWorker.enqueue(appContext)
        }
    }
}
