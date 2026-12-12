package pt.traillink.app.data.remote

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pt.traillink.app.data.local.AppPreferences
import pt.traillink.app.data.local.CacheStore
import pt.traillink.app.data.local.LocalIds
import pt.traillink.app.data.local.TrailLinkDatabase
import pt.traillink.app.data.repository.ActionResult
import pt.traillink.app.data.repository.LoadResult
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.data.sync.OutboxProcessor
import pt.traillink.app.data.sync.RoomOutboxStore
import pt.traillink.app.domain.model.Category
import pt.traillink.app.domain.model.CreatePostRequest
import pt.traillink.app.domain.model.CreateTrailRequest
import pt.traillink.app.domain.model.Difficulty
import pt.traillink.app.domain.model.Permission
import pt.traillink.app.domain.model.PostType
import pt.traillink.app.domain.model.SeedBundle
import pt.traillink.app.domain.model.Visibility
import pt.traillink.app.domain.model.Waypoint

/**
 * The real repository, Retrofit API and Room outbox against the real backend.
 * Opt-in: runs only when TRAILLINK_BACKEND_URL points at a running gateway, e.g.
 *
 *     (cd backend && docker compose up -d)
 *     TRAILLINK_BACKEND_URL=http://localhost:8080/ ./gradlew :app:testDebugUnitTest \
 *         --tests '*BackendContractTest*'
 *
 * Use a fresh backend (it creates trails, posts and comments).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BackendContractTest {
    private val backendUrl: String? = System.getenv("TRAILLINK_BACKEND_URL")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        coerceInputValues = true
    }
    private lateinit var db: TrailLinkDatabase
    private lateinit var preferences: AppPreferences
    private lateinit var monitor: NetworkMonitor
    private lateinit var repository: TrailLinkRepository
    private lateinit var client: ApiClient

    @Before
    fun setUp() = runBlocking {
        assumeTrue("TRAILLINK_BACKEND_URL not set", !backendUrl.isNullOrBlank())
        val context = ApplicationProvider.getApplicationContext<Application>()
        db = Room.inMemoryDatabaseBuilder(context, TrailLinkDatabase::class.java).allowMainThreadQueries().build()
        val cache = CacheStore(db, json, { SeedBundle() })
        preferences = AppPreferences(context, json, CoroutineScope(SupervisorJob()))
        preferences.clearSession()
        preferences.setApiBase(backendUrl!!)
        monitor = NetworkMonitor(context)
        setOnline(true)
        client = ApiClient(preferences, json)
        repository = TrailLinkRepository(
            api = { client.api() },
            cache = cache,
            preferences = preferences,
            networkMonitor = monitor,
            json = json,
            outbox = OutboxProcessor(RoomOutboxStore(db.outboxDao(), cache, preferences::currentUserId), json),
            outboxDao = db.outboxDao(),
        )
    }

    @After
    fun tearDown() {
        if (::db.isInitialized) db.close()
    }

    @Test
    fun `the app works end to end against the backend`() = runBlocking {
        // Login returns a signed token; wrong passwords are refused.
        assertTrue(repository.login("ana_trails", "errada") is ActionResult.Error)
        val login = repository.login("ana_trails", "ana123")
        assertTrue(login.toString(), login is ActionResult.Ok)
        assertEquals(1, preferences.token()!!.count { it == '.' })

        // Reads used by the main screens.
        val trails = repository.getAllTrails() as LoadResult.Success
        assertTrue(trails.data.any { it.id == "t_sintra" })
        assertEquals("p_1", (repository.getPost("p_1") as LoadResult.Success).data.id)
        val users = repository.getUsersByIds(listOf("u_ana", "u_joao")) as LoadResult.Success
        assertEquals(setOf("u_ana", "u_joao"), users.data.map { it.id }.toSet())

        // A trail created as "Anúncios" gets a group with that permission.
        val trail = (repository.createTrail(trailRequest(Permission.BROADCAST)) as ActionResult.Ok).data
        assertTrue(!LocalIds.isLocal(trail.id))
        val conversation = (repository.getConversation(trail.id) as LoadResult.Success).data
        assertEquals(Permission.BROADCAST, conversation.permission)
        assertTrue(repository.sendMessage(conversation.id, "Encontro às 8h") is ActionResult.Ok)

        // Offline: a post and a comment on it are queued, then replayed in order.
        setOnline(false)
        val post = (
            repository.createPost(CreatePostRequest(trail.id, PostType.NOTE, "", "Nota offline", Visibility.PUBLIC))
                as ActionResult.Ok
            ).data
        assertTrue(LocalIds.isLocal(post.id))
        assertTrue(repository.addComment(post.id, "Comentário offline") is ActionResult.Ok)
        assertEquals(2, db.outboxDao().count())

        setOnline(true)
        val report = repository.syncPendingOperations()
        assertEquals(report.toString(), 2, report.sent)
        assertEquals(0, db.outboxDao().count())
        val comments = client.api().getComments(repository.getPost(post.id).let { (it as LoadResult.Success).data.id })
        assertEquals(listOf("Comentário offline"), comments.map { it.body })

        // Replaying a creation with the same key does not duplicate it.
        val request = CreatePostRequest(trail.id, PostType.NOTE, "", "Uma vez só", Visibility.PUBLIC)
        val first = client.api().createPost(request, idempotencyKey = "local_post_contract")
        val second = client.api().createPost(request, idempotencyKey = "local_post_contract")
        assertEquals(first.id, second.id)

        // "Amigos": João (not followed by Ana) cannot join; the message is in Portuguese.
        val friendsTrail = (repository.createTrail(trailRequest(Permission.FRIENDS)) as ActionResult.Ok).data
        repository.logout()
        assertTrue(repository.login("joao_outdoor", "joao123") is ActionResult.Ok)
        val refused = repository.joinTrail(friendsTrail.id)
        assertTrue(refused is ActionResult.Error)
        assertTrue((refused as ActionResult.Error).message, refused.message.contains("amigos"))

        // Group messages need membership.
        val messages = runCatching { client.api().getMessages(conversation.id) }
        assertTrue(messages.isFailure)
    }

    private fun trailRequest(permission: Permission) = CreateTrailRequest(
        name = "Contrato ${permission.name}",
        area = "Lisboa",
        category = Category.HIKING,
        difficulty = Difficulty.EASY,
        description = "",
        waypoints = listOf(Waypoint(0, 38.70, -9.10), Waypoint(1, 38.71, -9.10)),
        permission = permission,
    )

    @Suppress("UNCHECKED_CAST")
    private fun setOnline(online: Boolean) {
        val field = NetworkMonitor::class.java.getDeclaredField("_isOnline")
        field.isAccessible = true
        (field.get(monitor) as MutableStateFlow<Boolean>).value = online
    }
}
