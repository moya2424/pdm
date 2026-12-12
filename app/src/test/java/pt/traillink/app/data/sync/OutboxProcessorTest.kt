package pt.traillink.app.data.sync

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.traillink.app.data.local.LocalKind
import pt.traillink.app.domain.model.Category
import pt.traillink.app.domain.model.CreatePostRequest
import pt.traillink.app.domain.model.CreateTrailRequest
import pt.traillink.app.domain.model.Difficulty
import pt.traillink.app.domain.model.Permission
import pt.traillink.app.domain.model.PostType
import pt.traillink.app.domain.model.Visibility
import pt.traillink.app.domain.model.Waypoint
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

/** In-memory outbox, same contract as RoomOutboxStore. */
private class FakeStore : OutboxStore {
    val rows = mutableListOf<StoredOperation>()
    val mapping = linkedMapOf<String, String>()
    val created = mutableListOf<Triple<LocalKind, String, String>>()
    val rejected = mutableListOf<String>()
    val failures = mutableListOf<Long>()
    private var nextId = 1L

    override suspend fun add(operation: OutboxOperation, payload: String) {
        rows += StoredOperation(nextId++, payload)
    }
    override suspend fun pending() = rows.toList()
    override suspend fun mappings() = mapping.toMap()
    override suspend fun remove(id: Long) { rows.removeAll { it.id == id } }
    override suspend fun markFailed(id: Long, error: String?) { failures += id }
    override suspend fun onCreated(kind: LocalKind, localId: String, serverId: String) {
        mapping[localId] = serverId
        created += Triple(kind, localId, serverId)
    }
    override suspend fun onRejected(kind: LocalKind, localId: String) { rejected += localId }
}

class OutboxProcessorTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val trailRequest = CreateTrailRequest(
        name = "Serra",
        area = "Sintra",
        category = Category.HIKING,
        difficulty = Difficulty.EASY,
        description = "",
        waypoints = listOf(Waypoint(0, 38.79, -9.39), Waypoint(1, 38.80, -9.40)),
        permission = Permission.OPEN,
    )

    private fun http(code: Int) =
        HttpException(Response.error<Any>(code, "{\"error\":\"x\"}".toResponseBody()))

    @Test
    fun `replays in order and rewrites ids created earlier in the queue`() = runTest {
        val store = FakeStore()
        val processor = OutboxProcessor(store, json)
        processor.enqueue(OutboxOperation.CreateTrail("local_trail_1", trailRequest))
        processor.enqueue(
            OutboxOperation.CreatePost(
                "local_post_1",
                CreatePostRequest("local_trail_1", PostType.PHOTO, "", "Vista", Visibility.PUBLIC),
            ),
        )
        processor.enqueue(OutboxOperation.AddComment("local_comment_1", "local_post_1", "Top"))

        val sent = mutableListOf<OutboxOperation>()
        val report = processor.flush { op ->
            sent += op
            when (op) {
                is OutboxOperation.CreateTrail -> "t_100"
                is OutboxOperation.CreatePost -> "p_200"
                is OutboxOperation.AddComment -> "c_300"
                else -> null
            }
        }

        assertEquals(SyncReport(sent = 3, rejected = 0, remaining = 0), report)
        assertEquals("t_100", (sent[1] as OutboxOperation.CreatePost).request.trailId)
        assertEquals("p_200", (sent[2] as OutboxOperation.AddComment).postId)
        assertEquals(
            listOf(
                Triple(LocalKind.TRAIL, "local_trail_1", "t_100"),
                Triple(LocalKind.POST, "local_post_1", "p_200"),
                Triple(LocalKind.COMMENT, "local_comment_1", "c_300"),
            ),
            store.created,
        )
        assertTrue(store.rows.isEmpty())
    }

    @Test
    fun `connectivity errors stop the replay and keep the operations`() = runTest {
        val store = FakeStore()
        val processor = OutboxProcessor(store, json)
        processor.enqueue(OutboxOperation.Follow("u_joao", unfollow = false))
        processor.enqueue(OutboxOperation.MarkNotificationRead("n_1"))

        val report = processor.flush { throw IOException("timeout") }

        assertTrue(report.interrupted)
        assertEquals(2, report.remaining)
        assertEquals(2, store.rows.size)
        assertEquals(listOf(1L), store.failures)
    }

    @Test
    fun `server errors 5xx are retried later, 4xx are dropped`() = runTest {
        assertTrue(OutboxProcessor.isRetryable(http(503)))
        assertTrue(OutboxProcessor.isRetryable(IOException()))
        assertFalse(OutboxProcessor.isRetryable(http(403)))

        val store = FakeStore()
        val processor = OutboxProcessor(store, json)
        processor.enqueue(OutboxOperation.SendMessage("local_message_1", "c_1", "Olá"))
        processor.enqueue(OutboxOperation.Follow("u_joao", unfollow = false))

        val report = processor.flush { op ->
            if (op is OutboxOperation.SendMessage) throw http(403) else null
        }

        assertEquals(SyncReport(sent = 1, rejected = 1, remaining = 0), report)
        assertEquals(listOf("local_message_1"), store.rejected)
        assertTrue(store.rows.isEmpty())
    }

    @Test
    fun `an expired session stops the replay and keeps the queue`() = runTest {
        assertTrue(OutboxProcessor.isAuthError(http(401)))
        assertFalse(OutboxProcessor.isRetryable(http(401)))

        val store = FakeStore()
        val processor = OutboxProcessor(store, json)
        processor.enqueue(OutboxOperation.Follow("u_joao", unfollow = false))

        val report = processor.flush { throw http(401) }

        assertTrue(report.authRequired)
        assertTrue(report.interrupted)
        assertEquals(1, store.rows.size)
        assertTrue(store.rejected.isEmpty())
    }

    @Test
    fun `an operation whose object was already created is not sent again`() = runTest {
        val store = FakeStore()
        val processor = OutboxProcessor(store, json)
        processor.enqueue(OutboxOperation.CreateTrail("local_trail_9", trailRequest))
        // The app stopped after the server answered but before the row was removed.
        store.mapping["local_trail_9"] = "t_900"

        val sent = mutableListOf<OutboxOperation>()
        val report = processor.flush { op -> sent += op; "t_duplicate" }

        assertTrue(sent.isEmpty())
        assertEquals(1, report.sent)
        assertTrue(store.rows.isEmpty())
    }

    @Test
    fun `operations queued during the replay are also sent`() = runTest {
        val store = FakeStore()
        val processor = OutboxProcessor(store, json)
        processor.enqueue(OutboxOperation.Follow("u_1", unfollow = false))
        var queuedExtra = false
        val report = processor.flush { op ->
            if (!queuedExtra) {
                queuedExtra = true
                store.add(op, json.encodeToString(OutboxOperation.serializer(), OutboxOperation.Follow("u_2", true)))
            }
            null
        }
        assertEquals(2, report.sent)
        assertTrue(store.rows.isEmpty())
    }
}
