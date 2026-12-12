package pt.traillink.app.data.repository

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pt.traillink.app.data.local.AppPreferences
import pt.traillink.app.data.local.CacheKeys
import pt.traillink.app.data.local.CacheStore
import pt.traillink.app.data.local.LocalIds
import pt.traillink.app.data.local.TrailLinkDatabase
import pt.traillink.app.data.remote.NetworkMonitor
import pt.traillink.app.data.remote.TrailLinkApi
import pt.traillink.app.data.sync.OutboxProcessor
import pt.traillink.app.data.sync.RoomOutboxStore
import pt.traillink.app.domain.model.AddMemberRequest
import pt.traillink.app.domain.model.AddToListRequest
import pt.traillink.app.domain.model.AppNotification
import pt.traillink.app.domain.model.AuthResponse
import pt.traillink.app.domain.model.Category
import pt.traillink.app.domain.model.Comment
import pt.traillink.app.domain.model.CommentRequest
import pt.traillink.app.domain.model.Conversation
import pt.traillink.app.domain.model.CreateListRequest
import pt.traillink.app.domain.model.CreatePostRequest
import pt.traillink.app.domain.model.CreateTrailRequest
import pt.traillink.app.domain.model.Difficulty
import pt.traillink.app.domain.model.FavouriteList
import pt.traillink.app.domain.model.HealthResponse
import pt.traillink.app.domain.model.JoinConversationRequest
import pt.traillink.app.domain.model.LoginRequest
import pt.traillink.app.domain.model.Member
import pt.traillink.app.domain.model.Message
import pt.traillink.app.domain.model.MyRatingResponse
import pt.traillink.app.domain.model.OkResponse
import pt.traillink.app.domain.model.Permission
import pt.traillink.app.domain.model.Post
import pt.traillink.app.domain.model.PostType
import pt.traillink.app.domain.model.RateRequest
import pt.traillink.app.domain.model.RateResponse
import pt.traillink.app.domain.model.RegisterRequest
import pt.traillink.app.domain.model.ReviewSummary
import pt.traillink.app.domain.model.SeedBundle
import pt.traillink.app.domain.model.SendMessageRequest
import pt.traillink.app.domain.model.SetPermissionRequest
import pt.traillink.app.domain.model.ShareRequest
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.UpdateProfileRequest
import pt.traillink.app.domain.model.User
import pt.traillink.app.domain.model.UserStats
import pt.traillink.app.domain.model.Visibility
import pt.traillink.app.domain.model.Waypoint
import retrofit2.HttpException
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class OfflinePersistenceRepositoryTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }
    private val ana = User("u_ana", "ana_trails")
    private val joao = User("u_joao", "joao_hike")
    private val seed = SeedBundle(
        users = listOf(ana, joao),
        trails = listOf(Trail("t_1", "u_ana", "Sintra", "Sintra", createdAt = "2026-01-01", joiners = listOf("u_ana"))),
        conversations = listOf(
            Conversation(
                "c_1",
                "t_1",
                "u_ana",
                members = listOf(Member("u_ana", "@ana_trails", role = "creator")),
            ),
        ),
        lists = listOf(FavouriteList("l_1", "u_ana", "Para fazer", listOf("t_1"))),
        notifications = listOf(AppNotification("n_1", "u_ana", "join", "Novo membro", read = false)),
    )

    private lateinit var db: TrailLinkDatabase
    private lateinit var cache: CacheStore
    private lateinit var api: FakeApi
    private lateinit var monitor: NetworkMonitor
    private lateinit var preferences: AppPreferences
    private lateinit var repository: TrailLinkRepository

    @Before
    fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        db = Room.inMemoryDatabaseBuilder(context, TrailLinkDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        cache = CacheStore(db, json, { seed })
        api = FakeApi()
        monitor = NetworkMonitor(context)
        setOnline(monitor, true)
        preferences = AppPreferences(context, json, CoroutineScope(SupervisorJob()))
        preferences.saveSession(signedToken(), ana)
        repository = newRepository()
        repository.ensureSeeded()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `online create trail remains readable from Room after the server goes down`() = runTest {
        val created = repository.createTrail(sampleTrailRequest("Arrábida"))
        assertTrue(created is ActionResult.Ok)
        val serverId = (created as ActionResult.Ok).data.id
        assertEquals("t_server_1", serverId)

        api.down = true
        setOnline(monitor, false)
        val fromColdStart = newRepository().getTrails()
        assertTrue(fromColdStart is LoadResult.Success)
        fromColdStart as LoadResult.Success
        assertTrue(fromColdStart.fromCache)
        assertTrue(fromColdStart.data.any { it.id == serverId && it.name == "Arrábida" })
    }

    @Test
    fun `offline create post is queued remapped to the server id and survives a later outage`() = runTest {
        setOnline(monitor, false)
        val created = repository.createPost(
            CreatePostRequest("t_1", PostType.NOTE, "", "Partida ao nascer do sol", Visibility.PUBLIC),
        )
        assertTrue(created is ActionResult.Ok)
        val localId = (created as ActionResult.Ok).data.id
        assertTrue(LocalIds.isLocal(localId))
        assertEquals(1, db.outboxDao().count())

        setOnline(monitor, true)
        val report = repository.syncPendingOperations()
        assertEquals(0, report.remaining)
        assertEquals("p_server_1", cache.resolveId(localId))
        assertTrue(cache.posts().any { it.id == "p_server_1" && it.caption == "Partida ao nascer do sol" })

        api.down = true
        setOnline(monitor, false)
        val afterOutage = repository.getPosts()
        assertTrue(afterOutage is LoadResult.Success)
        afterOutage as LoadResult.Success
        assertTrue(afterOutage.data.any { it.id == "p_server_1" && it.caption == "Partida ao nascer do sol" })
    }

    @Test
    fun `getLists keeps a list created offline and sync rewrites it with the server id`() = runTest {
        setOnline(monitor, false)
        val created = repository.createList("Fins de semana")
        assertTrue(created is ActionResult.Ok)
        val localId = (created as ActionResult.Ok).data.id
        assertTrue(LocalIds.isLocal(localId))

        setOnline(monitor, true)
        api.lists.clear()
        api.lists += FavouriteList("l_1", "u_ana", "Para fazer", listOf("t_1"))
        val refreshed = repository.getLists("u_ana")
        assertTrue(refreshed is LoadResult.Success)
        refreshed as LoadResult.Success
        assertTrue(refreshed.data.any { it.id == localId && it.name == "Fins de semana" })

        val report = repository.syncPendingOperations()
        assertEquals(0, report.remaining)
        val afterSync = (repository.getLists("u_ana") as LoadResult.Success).data
        assertTrue(afterSync.any { it.id == "l_server_1" && it.name == "Fins de semana" })
        assertFalse(afterSync.any { it.id == localId })
        assertEquals("l_server_1", cache.resolveId(localId))
    }

    @Test
    fun `getLists keeps a trail added offline to an existing list`() = runTest {
        setOnline(monitor, false)
        val added = repository.addToList("l_1", "t_new")
        assertTrue(added is ActionResult.Ok)
        assertTrue((added as ActionResult.Ok).data.trailIds.contains("t_new"))

        setOnline(monitor, true)
        api.lists.clear()
        api.lists += FavouriteList("l_1", "u_ana", "Para fazer", listOf("t_1"))
        val refreshed = repository.getLists("u_ana") as LoadResult.Success
        val list = refreshed.data.single { it.id == "l_1" }
        assertTrue(list.trailIds.contains("t_1"))
        assertTrue(list.trailIds.contains("t_new"))
    }

    @Test
    fun `a list rejected by the server is removed from the local cache`() = runTest {
        setOnline(monitor, false)
        val created = repository.createList("Inválida")
        val localId = (created as ActionResult.Ok).data.id
        assertTrue(cache.get(CacheKeys.lists("u_ana"))!!.contains(localId))

        setOnline(monitor, true)
        api.rejectLists = true
        val report = repository.syncPendingOperations()
        assertEquals(0, report.remaining)
        assertEquals(1, report.rejected)
        val payload = cache.get(CacheKeys.lists("u_ana")).orEmpty()
        assertFalse(payload.contains(localId))
    }

    @Test
    fun `getUsers does not undo a follow that is still waiting in the outbox`() = runTest {
        setOnline(monitor, false)
        val followed = repository.follow("u_joao")
        assertTrue(followed is ActionResult.Ok)
        assertTrue(cache.user("u_ana")?.following?.contains("u_joao") == true)
        assertTrue(cache.user("u_joao")?.followers?.contains("u_ana") == true)

        setOnline(monitor, true)
        api.users = listOf(ana, joao)
        val refreshed = repository.getUsers() as LoadResult.Success
        val me = refreshed.data.single { it.id == "u_ana" }
        val target = refreshed.data.single { it.id == "u_joao" }
        assertTrue(me.following.contains("u_joao"))
        assertTrue(target.followers.contains("u_ana"))

        val report = repository.syncPendingOperations()
        assertEquals(0, report.remaining)
        assertTrue(cache.user("u_ana")?.following?.contains("u_joao") == true)
    }

    @Test
    fun `getNotifications does not undo a queued mark-as-read`() = runTest {
        setOnline(monitor, false)
        val marked = repository.markNotificationRead("n_1")
        assertTrue(marked is ActionResult.Ok)
        assertTrue(cache.notifications("u_ana").single { it.id == "n_1" }.read)

        setOnline(monitor, true)
        api.notifications = listOf(AppNotification("n_1", "u_ana", "join", "Novo membro", read = false))
        val refreshed = repository.getNotifications() as LoadResult.Success
        assertTrue(refreshed.data.single { it.id == "n_1" }.read)
    }

    @Test
    fun `a trail created offline gets a local group that is remapped on sync`() = runTest {
        setOnline(monitor, false)
        val created = repository.createTrail(sampleTrailRequest("Gerês"))
        assertTrue(created is ActionResult.Ok)
        val localTrailId = (created as ActionResult.Ok).data.id
        val localConversation = cache.conversationForTrail(localTrailId)
        assertNotNull(localConversation)
        assertTrue(LocalIds.isLocal(localConversation!!.id))
        assertEquals(localTrailId, localConversation.trailId)
        assertTrue(localConversation.members.any { it.id == "u_ana" && it.role == "creator" })

        val loaded = repository.getConversation(localTrailId)
        assertTrue(loaded is LoadResult.Success)
        assertEquals(localConversation.id, (loaded as LoadResult.Success).data.id)

        setOnline(monitor, true)
        val report = repository.syncPendingOperations()
        assertEquals(0, report.remaining)
        val serverTrailId = cache.resolveId(localTrailId)
        val serverConversation = cache.conversationForTrail(serverTrailId)
        assertNotNull(serverConversation)
        assertEquals("c_server_1", serverConversation!!.id)
        assertEquals(serverTrailId, serverConversation.trailId)
        assertTrue(serverConversation.members.any { it.id == "u_ana" })
        assertEquals("c_server_1", cache.resolveId(localConversation.id))
        assertEquals(1, cache.conversations().count { it.trailId == serverTrailId })
    }

    @Test
    fun `joining a trail offline adds the user to the cached group`() = runTest {
        preferences.saveSession("token-joao", joao)
        repository = newRepository()
        setOnline(monitor, false)

        val joined = repository.joinTrail("t_1")
        assertTrue(joined is ActionResult.Ok)
        assertTrue((joined as ActionResult.Ok).data.joiners.contains("u_joao"))

        val conversation = cache.conversationForTrail("t_1")
        assertNotNull(conversation)
        assertTrue(conversation!!.members.any { it.id == "u_joao" && it.role == "member" })
        assertTrue(conversation.members.any { it.id == "u_ana" && it.role == "creator" })
    }

    @Test
    fun `queued changes belong to the user who made them`() = runTest {
        setOnline(monitor, false)
        repository.createList("Só da Ana")
        assertEquals(1, db.outboxDao().count())

        // Ana signs out and João signs in on the same device: nothing is sent as João.
        preferences.saveSession(signedToken("u_joao"), joao)
        setOnline(monitor, true)
        val asJoao = repository.syncPendingOperations()
        assertEquals(0, asJoao.sent)
        assertEquals(1, db.outboxDao().count())
        assertTrue(api.lists.isEmpty())

        preferences.saveSession(signedToken(), ana)
        val asAna = repository.syncPendingOperations()
        assertEquals(1, asAna.sent)
        assertEquals(0, db.outboxDao().count())
        assertEquals("Só da Ana", api.lists.single().name)
    }

    @Test
    fun `creations are sent with the local id as idempotency key`() = runTest {
        setOnline(monitor, false)
        val created = repository.createPost(
            CreatePostRequest("t_1", PostType.NOTE, "", "Nota", Visibility.PUBLIC),
        ) as ActionResult.Ok
        setOnline(monitor, true)
        repository.syncPendingOperations()
        assertEquals(listOf<String?>(created.data.id), api.idempotencyKeys)

        repository.createTrail(sampleTrailRequest("Online"))
        val onlineKey = api.idempotencyKeys.last()
        assertNotNull(onlineKey)
        assertTrue(LocalIds.isLocal(onlineKey))
    }

    @Test
    fun `an expired session keeps the queue instead of dropping it`() = runTest {
        setOnline(monitor, false)
        repository.createList("Fim de semana")
        setOnline(monitor, true)
        api.sessionExpired = true

        val report = repository.syncPendingOperations()
        assertTrue(report.authRequired)
        assertEquals(1, db.outboxDao().count())

        api.sessionExpired = false
        assertEquals(1, repository.syncPendingOperations().sent)
        assertEquals(0, db.outboxDao().count())
    }

    @Test
    fun `a comment on a post that only exists on the device waits for the post`() = runTest {
        setOnline(monitor, false)
        val post = repository.createPost(
            CreatePostRequest("t_1", PostType.NOTE, "", "Nota", Visibility.PUBLIC),
        ) as ActionResult.Ok

        // Back online, but the post is still queued: the comment must not go first.
        setOnline(monitor, true)
        val comment = repository.addComment(post.data.id, "Boa!")
        assertTrue(comment is ActionResult.Ok)
        assertTrue(api.commentedPosts.isEmpty())
        assertEquals(2, db.outboxDao().count())

        repository.syncPendingOperations()
        assertEquals(listOf("p_server_1"), api.commentedPosts)
    }

    @Test
    fun `offline login only works for an account that signed in on this device`() = runTest {
        repository.logout()
        setOnline(monitor, false)
        assertTrue(repository.login("ana_trails", "ana123") is ActionResult.Error)

        preferences.rememberOfflineLogin(ana, "ana123", signedToken())
        assertTrue(repository.login("ana_trails", "errada") is ActionResult.Error)
        val ok = repository.login("ANA_TRAILS", "ana123")
        assertTrue(ok is ActionResult.Ok)
        assertEquals("u_ana", repository.currentUserId())
    }

    private fun newRepository() = TrailLinkRepository(
        api = { api },
        cache = cache,
        preferences = preferences,
        networkMonitor = monitor,
        json = json,
        outbox = OutboxProcessor(
            RoomOutboxStore(db.outboxDao(), cache, currentUserId = preferences::currentUserId),
            json,
        ),
        outboxDao = db.outboxDao(),
    )

    private fun sampleTrailRequest(name: String) = CreateTrailRequest(
        name = name,
        area = "Setúbal",
        category = Category.HIKING,
        difficulty = Difficulty.EASY,
        description = "",
        waypoints = listOf(Waypoint(0, 38.48, -8.98), Waypoint(1, 38.49, -8.97)),
        permission = Permission.OPEN,
    )

    private class FakeApi : TrailLinkApi {
        var down = false
        var rejectLists = false
        var sessionExpired = false
        val idempotencyKeys = mutableListOf<String?>()
        val commentedPosts = mutableListOf<String>()
        var users = listOf<User>()
        val trails = mutableListOf<Trail>()
        val posts = mutableListOf<Post>()
        val lists = mutableListOf<FavouriteList>()
        var notifications = listOf<AppNotification>()
        private var trailSeq = 1
        private var postSeq = 1
        private var listSeq = 1
        private var conversationSeq = 1

        private fun guard() {
            if (down) throw IOException("server down")
        }

        private fun dead(): Nothing = throw UnsupportedOperationException()

        private fun http(code: Int) =
            HttpException(Response.error<Any>(code, """{"error":"x"}""".toResponseBody()))

        override suspend fun login(body: LoginRequest): AuthResponse = dead()
        override suspend fun register(body: RegisterRequest): AuthResponse = dead()
        override suspend fun getUsers(query: String?, ids: String?): List<User> {
            guard()
            val wanted = ids?.split(",")?.toSet() ?: return users
            return users.filter { it.id in wanted }
        }
        override suspend fun me(): User = dead()
        override suspend fun getPost(id: String): Post {
            guard(); return posts.first { it.id == id }
        }
        override suspend fun getUser(id: String): User = dead()
        override suspend fun updateProfile(id: String, body: UpdateProfileRequest): User = dead()
        override suspend fun follow(id: String): OkResponse { guard(); return OkResponse(ok = true) }
        override suspend fun unfollow(id: String): OkResponse { guard(); return OkResponse(ok = true) }
        override suspend fun followers(id: String): List<String> = emptyList()
        override suspend fun following(id: String): List<String> = emptyList()
        override suspend fun getTrails(
            query: String?,
            category: String?,
            area: String?,
            sort: String,
            lat: Double?,
            lng: Double?,
            radius: Double?,
        ): List<Trail> {
            guard(); return trails.toList()
        }
        override suspend fun getTrail(id: String): Trail {
            guard(); return trails.first { it.id == id }
        }
        override suspend fun createTrail(body: CreateTrailRequest, idempotencyKey: String?): Trail {
            guard()
            idempotencyKeys += idempotencyKey
            val trail = Trail(
                id = "t_server_${trailSeq++}",
                creatorId = "u_ana",
                name = body.name,
                area = body.area,
                category = body.category,
                difficulty = body.difficulty,
                description = body.description,
                waypoints = body.waypoints,
                permission = body.permission,
                coverUrl = body.coverUrl,
                joiners = listOf("u_ana"),
            )
            trails += trail
            return trail
        }
        override suspend fun joinTrail(id: String): Trail {
            guard()
            return Trail(id, "u_ana", "Sintra", "Sintra", joiners = listOf("u_ana", "u_joao"))
        }
        override suspend fun getPosts(trailId: String?, sort: String): List<Post> {
            guard()
            return posts.filter { trailId == null || it.trailId == trailId }
        }
        override suspend fun createPost(body: CreatePostRequest, idempotencyKey: String?): Post {
            guard()
            idempotencyKeys += idempotencyKey
            val post = Post(
                id = "p_server_${postSeq++}",
                trailId = body.trailId,
                authorId = "u_ana",
                type = body.type,
                imageUrl = body.imageUrl,
                caption = body.caption,
                visibility = body.visibility,
            )
            posts += post
            return post
        }
        override suspend fun getComments(postId: String): List<Comment> {
            guard(); return emptyList()
        }
        override suspend fun addComment(postId: String, body: CommentRequest, idempotencyKey: String?): Comment {
            guard()
            idempotencyKeys += idempotencyKey
            commentedPosts += postId
            return Comment("cm_server_${commentedPosts.size}", postId, "u_ana", body.body)
        }
        override suspend fun rate(body: RateRequest): RateResponse = dead()
        override suspend fun myRating(targetType: String, targetId: String): MyRatingResponse = dead()
        override suspend fun reviews(targetType: String, targetId: String): ReviewSummary = dead()
        override suspend fun share(body: ShareRequest): OkResponse = dead()
        override suspend fun getLists(ownerId: String): List<FavouriteList> {
            guard(); return lists.toList()
        }
        override suspend fun createList(body: CreateListRequest, idempotencyKey: String?): FavouriteList {
            guard()
            if (rejectLists) throw http(400)
            if (sessionExpired) throw http(401)
            val list = FavouriteList("l_server_${listSeq++}", "u_ana", body.name, body.trailIds)
            lists += list
            return list
        }
        override suspend fun addToList(listId: String, body: AddToListRequest): FavouriteList {
            guard()
            val current = lists.firstOrNull { it.id == listId } ?: FavouriteList(listId, "u_ana", "Para fazer")
            val updated = current.copy(trailIds = (current.trailIds + body.trailId).distinct())
            lists.removeAll { it.id == listId }
            lists += updated
            return updated
        }
        override suspend fun getConversations(): List<Conversation> {
            guard(); return emptyList()
        }
        override suspend fun getConversation(trailId: String): Conversation {
            guard()
            return Conversation(
                id = "c_server_${conversationSeq++}",
                trailId = trailId,
                creatorId = "u_ana",
                members = listOf(Member("u_ana", "@ana_trails", role = "creator")),
            )
        }
        override suspend fun joinConversation(id: String, body: JoinConversationRequest): Conversation = dead()
        override suspend fun sendMessage(id: String, body: SendMessageRequest, idempotencyKey: String?): Message = dead()
        override suspend fun getMessages(id: String): List<Message> = emptyList()
        override suspend fun addMember(id: String, body: AddMemberRequest): Conversation = dead()
        override suspend fun removeMember(id: String, memberId: String): Conversation = dead()
        override suspend fun setPermission(id: String, body: SetPermissionRequest): Conversation = dead()
        override suspend fun getNotifications(): List<AppNotification> {
            guard(); return notifications
        }
        override suspend fun markNotificationRead(id: String): AppNotification {
            guard()
            return AppNotification(id, "u_ana", "join", "Novo membro", read = true)
        }
        override suspend fun getStats(userId: String): UserStats {
            guard(); return UserStats(userId)
        }
        override suspend fun health(): HealthResponse = dead()
    }

    companion object {
        /** Same shape as the server's tokens (`payload.signature`), valid for an hour. */
        fun signedToken(userId: String = "u_ana"): String {
            val exp = System.currentTimeMillis() / 1000 + 3600
            val payload = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("""{"id":"$userId","username":"x","exp":$exp}""".toByteArray())
            return "$payload.signature"
        }

        @Suppress("UNCHECKED_CAST")
        private fun setOnline(monitor: NetworkMonitor, online: Boolean) {
            val field = NetworkMonitor::class.java.getDeclaredField("_isOnline")
            field.isAccessible = true
            (field.get(monitor) as MutableStateFlow<Boolean>).value = online
        }
    }
}
