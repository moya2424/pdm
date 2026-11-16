package pt.traillink.app.data.local

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pt.traillink.app.data.sync.OutboxOperation
import pt.traillink.app.data.sync.OutboxProcessor
import pt.traillink.app.data.sync.RoomOutboxStore
import pt.traillink.app.domain.model.*

/** Room DAOs, local-id remapping and the outbox, on an in-memory database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CacheStoreRoomTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }
    private lateinit var db: TrailLinkDatabase
    private lateinit var store: CacheStore

    private val seed = SeedBundle(
        users = listOf(User("u_ana", "ana_trails", password = "ana123")),
        trails = listOf(Trail("t_1", "u_ana", "Sintra", "Sintra", createdAt = "2026-01-01")),
        posts = listOf(Post("p_1", "t_1", "u_ana", createdAt = "2026-01-02")),
        conversations = listOf(
            Conversation("c_1", "t_1", "u_ana", messages = listOf(Message("m_1", "u_ana", "@ana", "Olá", "2026-01-03"))),
        ),
        notifications = listOf(AppNotification("n_1", "u_ana", "join", "Novo membro")),
    )

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            TrailLinkDatabase::class.java,
        ).allowMainThreadQueries().build()
        store = CacheStore(db, json, { seed })
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `seed fills the typed tables once`() = runTest {
        store.seedIfNeeded()
        store.seedIfNeeded()
        assertEquals(listOf("t_1"), store.trails().map { it.id })
        assertEquals("ana_trails", store.user("u_ana")?.username)
        assertEquals(1, store.conversationForTrail("t_1")?.messages?.size)
        assertEquals(1, store.notifications("u_ana").size)
    }

    @Test
    fun `server refresh replaces synced rows but keeps rows created offline`() = runTest {
        store.seedIfNeeded()
        store.upsertTrails(listOf(Trail("local_trail_a1", "u_ana", "Novo", "Porto")), pending = true)
        store.upsertTrails(listOf(Trail("t_2", "u_joao", "Gerês", "Gerês")), replaceAll = true)
        assertEquals(setOf("t_2", "local_trail_a1"), store.trails().map { it.id }.toSet())
    }

    @Test
    fun `refreshing a conversation keeps queued messages`() = runTest {
        store.seedIfNeeded()
        store.addMessage("c_1", Message("local_message_x1", "u_ana", "@ana", "offline", "2026-01-04"), pending = true)
        store.upsertConversation(Conversation("c_1", "t_1", "u_ana"))
        assertEquals(listOf("local_message_x1"), store.conversationById("c_1")?.messages?.map { it.id })
    }

    @Test
    fun `remap moves references from the local id to the server id`() = runTest {
        store.seedIfNeeded()
        store.upsertTrails(listOf(Trail("local_trail_a1", "u_ana", "Novo", "Porto")), pending = true)
        store.upsertPosts(listOf(Post("local_post_b2", "local_trail_a1", "u_ana")), pending = true)
        store.addComment(Comment("local_comment_c3", "local_post_b2", "u_ana", "Boa"), pending = true)
        store.put(CacheKeys.reviews("post", "local_post_b2"), CacheKeys.TYPE_REVIEWS, "{}")

        store.upsertTrails(listOf(Trail("t_9", "u_ana", "Novo", "Porto")))
        store.remapId(LocalKind.TRAIL, "local_trail_a1", "t_9")
        store.upsertPosts(listOf(Post("p_9", "t_9", "u_ana")))
        store.remapId(LocalKind.POST, "local_post_b2", "p_9")

        assertNull(store.trails().firstOrNull { it.id == "local_trail_a1" })
        assertEquals("t_9", store.trail("local_trail_a1")?.id) // old id still resolves
        assertEquals(listOf("p_9"), store.posts().filter { it.trailId == "t_9" }.map { it.id })
        assertEquals(listOf("local_comment_c3"), store.comments("p_9").map { it.id })
        assertEquals("p_9", store.comments("local_post_b2").single().postId)
        assertNotNull(store.get(CacheKeys.reviews("post", "p_9")))
    }

    @Test
    fun `outbox replay through Room creates the trail and remaps the post queued after it`() = runTest {
        store.seedIfNeeded()
        val processor = OutboxProcessor(RoomOutboxStore(db.outboxDao(), store), json)
        val request = CreateTrailRequest(
            "Novo", "Porto", Category.HIKING, Difficulty.EASY, "",
            listOf(Waypoint(0, 41.15, -8.61), Waypoint(1, 41.16, -8.62)), Permission.OPEN,
        )
        store.upsertTrails(listOf(Trail("local_trail_a1", "u_ana", "Novo", "Porto")), pending = true)
        processor.enqueue(OutboxOperation.CreateTrail("local_trail_a1", request))
        store.upsertPosts(listOf(Post("local_post_b2", "local_trail_a1", "u_ana")), pending = true)
        processor.enqueue(
            OutboxOperation.CreatePost(
                "local_post_b2",
                CreatePostRequest("local_trail_a1", PostType.NOTE, "", "Partida", Visibility.PUBLIC),
            ),
        )
        assertEquals(2, db.outboxDao().count())

        val report = processor.flush { op ->
            when (op) {
                is OutboxOperation.CreateTrail -> {
                    store.upsertTrails(listOf(Trail("t_50", "u_ana", op.request.name, op.request.area)))
                    "t_50"
                }
                is OutboxOperation.CreatePost -> {
                    assertEquals("t_50", op.request.trailId)
                    store.upsertPosts(listOf(Post("p_60", op.request.trailId, "u_ana")))
                    "p_60"
                }
                else -> null
            }
        }

        assertEquals(2, report.sent)
        assertEquals(0, db.outboxDao().count())
        assertTrue(store.posts().none { it.id.startsWith("local_") })
        assertEquals("p_60", store.posts().first { it.trailId == "t_50" }.id)
    }
}
