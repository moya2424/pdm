package pt.traillink.app.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import pt.traillink.app.data.local.AppPreferences
import pt.traillink.app.data.local.CacheKeys
import pt.traillink.app.data.local.CacheStore
import pt.traillink.app.data.local.LocalIds
import pt.traillink.app.data.local.LocalKind
import pt.traillink.app.data.local.OfflineCredentials
import pt.traillink.app.data.local.OutboxDao
import pt.traillink.app.data.remote.ApiErrors
import pt.traillink.app.data.remote.NetworkMonitor
import pt.traillink.app.data.remote.TrailLinkApi
import pt.traillink.app.data.sync.IdRemapper
import pt.traillink.app.data.sync.OutboxOperation
import pt.traillink.app.data.sync.OutboxProcessor
import pt.traillink.app.data.sync.SyncReport
import pt.traillink.app.domain.GeoUtils
import pt.traillink.app.domain.TrailQueryEngine
import pt.traillink.app.domain.isVisibleTo
import pt.traillink.app.domain.model.*
import java.io.IOException
import java.time.Instant
import kotlin.math.round

class TrailLinkRepository(
    private val api: () -> TrailLinkApi,
    private val cache: CacheStore,
    private val preferences: AppPreferences,
    private val networkMonitor: NetworkMonitor,
    private val json: Json,
    private val outbox: OutboxProcessor,
    private val outboxDao: OutboxDao,
    /** Called after a write is queued (schedules the WorkManager replay). */
    private val onOperationQueued: () -> Unit = {},
) {
    private val listListSerializer = ListSerializer(FavouriteList.serializer())

    val session = preferences.session
    val apiBase = preferences.apiBase
    val isOnline = networkMonitor.isOnline
    val notificationsEnabled = preferences.notificationsEnabled
    val seenNotificationIds = preferences.seenNotificationIds

    /** Writes made offline by the signed-in user that are still waiting to be sent. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val pendingOperationCount: Flow<Int> = preferences.session.flatMapLatest { session ->
        outboxDao.observeCountFor(session?.user?.id)
    }

    private val _syncEvents = MutableSharedFlow<SyncReport>(extraBufferCapacity = 4)

    /**
     * Emits after queued writes were sent (or refused). Screens reload when it fires,
     * so content created offline shows its server version without a manual refresh.
     */
    val syncEvents: SharedFlow<SyncReport> = _syncEvents.asSharedFlow()

    val currentUser: User?
        get() = preferences.session.value?.user

    fun currentUserId(): String? = preferences.currentUserId()

    suspend fun ensureSeeded() {
        runCatching { cache.seedIfNeeded() }
    }

    // ---------------------------------------------------------------------
    // Auth
    // ---------------------------------------------------------------------

    suspend fun login(username: String, password: String): ActionResult<User> {
        ensureSeeded()
        val cleanUsername = username.trim()
        if (!networkMonitor.isOnline.value) {
            return localLogin(cleanUsername, password)
                ?: ActionResult.Error(
                    "Sem ligação ao servidor. Sem rede só podes entrar com uma conta que já usaste " +
                        "neste dispositivo, com a mesma palavra-passe.",
                )
        }
        return try {
            val response = api().login(LoginRequest(cleanUsername, password))
            onSignedIn(response.token, response.user, password)
            ActionResult.Ok(response.user)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (io: IOException) {
            // Server unreachable: accounts that signed in on this device before can
            // still use the offline cache (see localLogin).
            localLogin(cleanUsername, password)
                ?: ActionResult.Error(
                    "Sem ligação ao servidor. Verifica o endereço nas definições. " +
                        "Sem rede só podes entrar com uma conta que já usaste neste dispositivo.",
                )
        } catch (throwable: Throwable) {
            ActionResult.Error(ApiErrors.userMessage(throwable, json))
        }
    }

    /**
     * Offline login: only for accounts that signed in online on this device before.
     * The password is checked against the stored PBKDF2 hash and the signed token
     * issued by the server at that login is reused (no token is made up locally).
     */
    private suspend fun localLogin(username: String, password: String): ActionResult<User>? {
        val credential = preferences.offlineCredential(username) ?: return null
        if (!OfflineCredentials.matches(credential, password)) {
            return ActionResult.Error("Utilizador ou palavra-passe inválidos.")
        }
        val token = preferences.tokenOf(credential)
        if (token == null || OfflineCredentials.isExpired(token, json)) {
            return ActionResult.Error("A sessão guardada expirou. Liga-te à rede para voltares a entrar.")
        }
        val user = cache.user(credential.userId) ?: credential.user
        preferences.saveSession(token, user)
        cacheUser(user)
        return ActionResult.Ok(user)
    }

    private suspend fun onSignedIn(token: String, user: User, password: String) {
        preferences.saveSession(token, user)
        cacheUser(user)
        runCatching { preferences.rememberOfflineLogin(user, password, token) }
        // Changes this user queued before (e.g. before the session expired) can go now.
        if (outboxDao.countFor(user.id) > 0) onOperationQueued()
    }

    suspend fun register(
        username: String,
        email: String,
        password: String,
        description: String,
    ): ActionResult<User> = action {
        val response = api().register(
            RegisterRequest(username.trim(), email.trim(), password, description.trim()),
        )
        onSignedIn(response.token, response.user, password)
        response.user
    }

    suspend fun logout() {
        preferences.clearSession()
    }

    suspend fun refreshCurrentUser() {
        val user = currentUser ?: return
        if (!networkMonitor.isOnline.value) return
        runCatching { api().getUser(user.id) }.onSuccess { fresh ->
            cacheUser(fresh)
            preferences.updateSessionUser(fresh)
        }
    }

    suspend fun updateApiBase(url: String) {
        preferences.setApiBase(url)
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        preferences.setNotificationsEnabled(enabled)
    }

    suspend fun markNotificationsSeen(ids: Set<String>) {
        preferences.markNotificationsSeen(ids)
    }

    suspend fun clearSeenNotifications() {
        preferences.clearSeenNotifications()
    }

    // ---------------------------------------------------------------------
    // Users & social graph
    // ---------------------------------------------------------------------

    suspend fun getUsers(query: String = ""): LoadResult<List<User>> {
        ensureSeeded()
        return loadFromCacheOrRemote(
            cached = {
                filterUsers(cache.users(), query)
            },
            remote = {
                val users = api().getUsers(query.ifBlank { null })
                cache.upsertUsers(users, replaceAll = query.isBlank())
                reapplyQueuedLocalEffects()
                if (query.isBlank()) cache.users() else filterUsers(cache.users(), query)
            },
        )
    }

    suspend fun getUser(id: String): LoadResult<User> {
        ensureSeeded()
        return loadFromCacheOrRemote(
            cached = { cache.user(id) },
            remote = {
                api().getUser(id).also { cacheUser(it) }
            },
        )
    }

    /**
     * Only the given users (authors of the posts, members of a group...), instead of
     * downloading every account. Served from the device when all of them are cached
     * and the network is down.
     */
    suspend fun getUsersByIds(ids: Collection<String>): LoadResult<List<User>> {
        ensureSeeded()
        val wanted = ids.filter { it.isNotBlank() }.toSet()
        if (wanted.isEmpty()) return LoadResult.Success(emptyList())
        return loadFromCacheOrRemote(
            cached = { cache.users().filter { it.id in wanted } },
            remote = {
                val users = wanted.chunked(100).flatMap { chunk -> api().getUsers(ids = chunk.joinToString(",")) }
                cache.upsertUsers(users)
                reapplyQueuedLocalEffects()
                cache.users().filter { it.id in wanted }
            },
        )
    }

    suspend fun updateProfile(description: String, interests: List<String>): ActionResult<User> = action {
        val me = requireSession()
        val updated = api().updateProfile(
            me.id,
            UpdateProfileRequest(description.trim(), interests.map { it.trim() }.filter { it.isNotEmpty() }),
        )
        cacheUser(updated)
        preferences.updateSessionUser(updated)
        updated
    }

    suspend fun follow(targetId: String, unfollow: Boolean = false): ActionResult<Unit> {
        val me = currentUser ?: return ActionResult.Error("Inicia sessão para continuar.")
        return offlineCapable(
            remote = {
                if (unfollow) api().unfollow(targetId) else api().follow(targetId)
                applyFollowLocally(me, targetId, unfollow)
            },
            offline = {
                applyFollowLocally(me, targetId, unfollow)
                OutboxOperation.Follow(targetId, unfollow) to Unit
            },
        )
    }

    private suspend fun applyFollowLocally(me: User, targetId: String, unfollow: Boolean) {
        val base = cache.user(me.id) ?: me
        val updatedMe = base.copy(
            following = if (unfollow) base.following - targetId else (base.following + targetId).distinct(),
        )
        val target = cache.user(targetId)?.let { user ->
            user.copy(
                followers = if (unfollow) user.followers - me.id else (user.followers + me.id).distinct(),
            )
        }
        cache.upsertUsers(listOfNotNull(updatedMe, target))
        preferences.updateSessionUser(updatedMe)
    }

    // ---------------------------------------------------------------------
    // Trails
    // ---------------------------------------------------------------------

    suspend fun getTrails(query: TrailQuery = TrailQuery()): LoadResult<List<Trail>> {
        ensureSeeded()
        return loadFromCacheOrRemote(
            cached = {
                applyTrailQuery(cache.trails(), query)
            },
            remote = {
                val trails = api().getTrails(
                    query = query.q.ifBlank { null },
                    category = query.category?.name?.lowercase()?.replace('_', '-'),
                    area = query.area.ifBlank { null },
                    sort = query.sort.wire,
                    lat = query.lat,
                    lng = query.lng,
                    radius = if (query.lat != null && query.lng != null) query.radiusKm else null,
                )
                cache.upsertTrails(trails, replaceAll = query.isCacheable())
                trails
            },
        )
    }

    suspend fun getAllTrails(): LoadResult<List<Trail>> = getTrails(TrailQuery())

    suspend fun getTrail(id: String): LoadResult<Trail> {
        ensureSeeded()
        val realId = cache.resolveId(id)
        return loadFromCacheOrRemote(
            cached = { cache.trail(realId) },
            remote = { api().getTrail(realId).also { cacheTrail(it) } },
            localOnly = LocalIds.isLocal(realId),
        )
    }

    suspend fun createTrail(request: CreateTrailRequest): ActionResult<Trail> {
        val me = currentUser ?: return ActionResult.Error("Inicia sessão para continuar.")
        // The local id doubles as the idempotency key, online and when replayed.
        val localId = LocalIds.new(LocalKind.TRAIL)
        return offlineCapable(
            remote = {
                val trail = api().createTrail(request, idempotencyKey = localId)
                cacheTrail(trail)
                runCatching {
                    val conversation = api().getConversation(trail.id)
                    cacheConversation(conversation)
                }
                trail
            },
            offline = {
                // Shown immediately (marked as pending) and sent when the network returns.
                val trail = Trail(
                    id = localId,
                    creatorId = me.id,
                    name = request.name,
                    area = request.area,
                    category = request.category,
                    difficulty = request.difficulty,
                    description = request.description,
                    waypoints = request.waypoints,
                    distanceKm = round(GeoUtils.pathDistanceKm(request.waypoints) * 10) / 10.0,
                    elevationGainM = request.elevationGainM,
                    permission = request.permission,
                    createdAt = Instant.now().toString(),
                    joiners = listOf(me.id),
                    coverUrl = request.coverUrl,
                )
                cache.upsertTrails(listOf(trail), pending = true)
                cache.upsertConversation(
                    Conversation(
                        id = LocalIds.new(LocalKind.CONVERSATION),
                        trailId = localId,
                        creatorId = me.id,
                        permission = request.permission,
                        members = listOf(Member(me.id, me.tag, role = "creator")),
                    ),
                )
                OutboxOperation.CreateTrail(localId, request) to trail
            },
        )
    }

    suspend fun joinTrail(id: String): ActionResult<Trail> {
        val me = currentUser ?: return ActionResult.Error("Inicia sessão para continuar.")
        val realId = cache.resolveId(id)
        return offlineCapable(
            remote = { joinTrailRemote(realId, me.tag) },
            offline = {
                val trail = cache.trail(realId)
                    ?: throw IllegalStateException("Este trilho ainda não está guardado no dispositivo.")
                val joined = trail.copy(joiners = (trail.joiners + me.id).distinct())
                cache.upsertTrails(listOf(joined))
                val conversation = cache.conversationForTrail(realId)
                if (conversation != null && conversation.members.none { it.id == me.id }) {
                    cache.upsertConversation(
                        conversation.copy(
                            members = conversation.members + Member(me.id, me.tag, role = "member"),
                        ),
                    )
                }
                OutboxOperation.JoinTrail(realId, me.tag) to joined
            },
            queueOnly = LocalIds.isLocal(realId),
        )
    }

    private suspend fun joinTrailRemote(trailId: String, myTag: String): Trail {
        val me = requireSession()
        val trail = api().joinTrail(trailId)
        cacheTrail(trail)

        // Joining a trail also joins its group conversation. Chat is a separate
        // service, so failure here must not undo the trail membership.
        runCatching {
            val conversation = api().getConversation(trail.id)
            val updated = if (conversation.members.any { it.id == me.id }) {
                conversation
            } else {
                api().joinConversation(conversation.id, JoinConversationRequest(myTag))
            }
            cacheConversation(updated)
        }
        return trail
    }

    // ---------------------------------------------------------------------
    // Posts, comments and privacy-aware feed
    // ---------------------------------------------------------------------

    suspend fun getPosts(trailId: String? = null): LoadResult<List<Post>> {
        ensureSeeded()
        return loadFromCacheOrRemote(
            cached = {
                cache.posts().filter { trailId == null || it.trailId == trailId }
                    .sortedByDescending { it.createdAt }
            },
            remote = {
                val posts = api().getPosts(trailId)
                cache.upsertPosts(posts, replaceAll = trailId == null)
                posts
            },
        )
    }

    suspend fun getVisiblePosts(): LoadResult<List<Post>> {
        val postsResult = getPosts()
        if (postsResult is LoadResult.Error) return postsResult
        val posts = (postsResult as LoadResult.Success).data
        val me = currentUser
        val followed = me?.following?.toSet().orEmpty()
        val joinedTrails = runCatching {
            cache.trails()
                .filter { me != null && me.id in it.joiners }
                .map { it.id }
                .toSet()
        }.getOrDefault(emptySet())

        val visible = posts.filter { it.isVisibleTo(me?.id, followed, joinedTrails) }
        return LoadResult.Success(visible, postsResult.fromCache)
    }

    /** One post, fetched on its own (the server checks who may see it). */
    suspend fun getPost(id: String): LoadResult<Post> {
        ensureSeeded()
        val realId = cache.resolveId(id)
        val result = loadFromCacheOrRemote(
            cached = { visibleCachedPost(realId) },
            remote = { api().getPost(realId).also { cache.upsertPosts(listOf(it)) } },
            localOnly = LocalIds.isLocal(realId),
        )
        return if (result is LoadResult.Error) {
            LoadResult.Error("Este momento não está disponível para ti.")
        } else {
            result
        }
    }

    private suspend fun visibleCachedPost(id: String): Post? {
        val post = cache.posts().firstOrNull { it.id == id } ?: return null
        val me = currentUser
        val joinedTrails = cache.trails().filter { me != null && me.id in it.joiners }.map { it.id }.toSet()
        return post.takeIf { it.isVisibleTo(me?.id, me?.following?.toSet().orEmpty(), joinedTrails) }
    }

    suspend fun getUserPosts(authorId: String): LoadResult<List<Post>> {
        val result = getVisiblePosts()
        return when (result) {
            is LoadResult.Error -> result
            is LoadResult.Success -> LoadResult.Success(
                result.data.filter { it.authorId == authorId },
                result.fromCache,
            )
        }
    }

    suspend fun createPost(request: CreatePostRequest): ActionResult<Post> {
        val me = currentUser ?: return ActionResult.Error("Inicia sessão para continuar.")
        val localId = LocalIds.new(LocalKind.POST)
        val trailRequest = request.copy(trailId = cache.resolveId(request.trailId))
        return offlineCapable(
            remote = {
                val post = api().createPost(trailRequest, idempotencyKey = localId)
                cache.upsertPosts(listOf(post))
                post
            },
            offline = {
                val post = Post(
                    id = localId,
                    trailId = trailRequest.trailId,
                    authorId = me.id,
                    type = request.type,
                    imageUrl = request.imageUrl,
                    caption = request.caption,
                    createdAt = Instant.now().toString(),
                    visibility = request.visibility,
                )
                cache.upsertPosts(listOf(post), pending = true)
                OutboxOperation.CreatePost(localId, trailRequest) to post
            },
            queueOnly = LocalIds.isLocal(trailRequest.trailId),
        )
    }

    suspend fun getComments(postId: String): LoadResult<List<Comment>> {
        ensureSeeded()
        val realId = cache.resolveId(postId)
        return loadFromCacheOrRemote(
            cached = { cache.comments(realId) },
            remote = {
                api().getComments(realId).also { cache.replaceComments(realId, it) }
            },
            localOnly = LocalIds.isLocal(realId),
        )
    }

    suspend fun addComment(postId: String, body: String): ActionResult<Comment> {
        val me = currentUser ?: return ActionResult.Error("Inicia sessão para continuar.")
        val realId = cache.resolveId(postId)
        val localId = LocalIds.new(LocalKind.COMMENT)
        return offlineCapable(
            remote = {
                val comment = api().addComment(realId, CommentRequest(body.trim()), idempotencyKey = localId)
                cache.addComment(comment)
                comment
            },
            offline = {
                val comment = Comment(localId, realId, me.id, body.trim(), Instant.now().toString())
                cache.addComment(comment, pending = true)
                OutboxOperation.AddComment(localId, realId, body.trim()) to comment
            },
            queueOnly = LocalIds.isLocal(realId),
        )
    }

    // ---------------------------------------------------------------------
    // Ratings, reviews and favourites
    // ---------------------------------------------------------------------

    suspend fun getReviews(targetType: TargetType, rawTargetId: String): LoadResult<ReviewSummary> {
        ensureSeeded()
        val targetId = cache.resolveId(rawTargetId)
        return loadFromCacheOrRemote(
            cached = {
                readCache(
                    CacheKeys.reviews(targetType.wire, targetId),
                    ReviewSummary.serializer(),
                )
            },
            remote = {
                api().reviews(targetType.wire, targetId).also {
                    writeCache(
                        CacheKeys.reviews(targetType.wire, targetId),
                        it,
                        ReviewSummary.serializer(),
                    )
                }
            },
            localOnly = LocalIds.isLocal(targetId),
        )
    }

    suspend fun getMyRating(targetType: TargetType, rawTargetId: String): LoadResult<Rating?> {
        val me = currentUser ?: return LoadResult.Success(null)
        ensureSeeded()
        val targetId = cache.resolveId(rawTargetId)
        val key = CacheKeys.myRating(targetType.wire, targetId, me.id)
        return loadFromCacheOrRemote(
            cached = { readCache(key, Rating.serializer()) },
            remote = {
                val rating = api().myRating(targetType.wire, targetId).rating
                if (rating != null) writeCache(key, rating, Rating.serializer()) else cache.remove(key)
                rating
            },
            localOnly = LocalIds.isLocal(targetId),
        )
    }

    suspend fun rate(
        targetType: TargetType,
        targetId: String,
        stars: Int,
        liked: Boolean,
        review: String,
        improvement: String,
    ): ActionResult<RateResponse> {
        val me = currentUser ?: return ActionResult.Error("Inicia sessão para continuar.")
        val request = RateRequest(
            targetType = targetType,
            targetId = cache.resolveId(targetId),
            stars = stars.coerceIn(0, 5),
            liked = liked,
            review = review.trim(),
            improvement = improvement.trim(),
        )
        return offlineCapable(
            remote = { applyRateResponse(me, api().rate(request)) },
            offline = {
                // Same rules as the posts service: one rating per user and target.
                val key = CacheKeys.reviews(request.targetType.wire, request.targetId)
                val current = readCache(key, ReviewSummary.serializer()) ?: ReviewSummary()
                val previous = readCache(
                    CacheKeys.myRating(request.targetType.wire, request.targetId, me.id),
                    Rating.serializer(),
                )
                val rating = Rating(
                    id = previous?.id ?: "pending_rating_${request.targetId}_${me.id}",
                    targetType = request.targetType,
                    targetId = request.targetId,
                    userId = me.id,
                    stars = request.stars,
                    liked = request.liked,
                    review = request.review,
                    improvement = request.improvement,
                    createdAt = Instant.now().toString(),
                )
                val others = current.reviews.filterNot { it.userId == me.id }
                val withMine = if (rating.stars > 0) others + rating else others
                val likes = current.likes - (if (previous?.liked == true) 1 else 0) + (if (rating.liked) 1 else 0)
                val aggregate = Aggregate(
                    avg = if (withMine.isEmpty()) 0.0 else withMine.sumOf { it.stars }.toDouble() / withMine.size,
                    count = withMine.size,
                    likes = likes.coerceAtLeast(0),
                )
                val response = applyRateResponse(me, RateResponse(rating, aggregate))
                OutboxOperation.Rate(request) to response
            },
            queueOnly = LocalIds.isLocal(request.targetId),
        )
    }

    private suspend fun applyRateResponse(me: User, response: RateResponse): RateResponse {
        writeCache(
            CacheKeys.myRating(response.rating.targetType.wire, response.rating.targetId, me.id),
            response.rating,
            Rating.serializer(),
        )
        updateReviewCache(response.rating.targetType, response.rating.targetId, response)
        updateContentStats(response.rating.targetType, response.rating.targetId, response.aggregate)
        return response
    }

    suspend fun getLists(ownerId: String): LoadResult<List<FavouriteList>> {
        ensureSeeded()
        return loadFromCacheOrRemote(
            cached = { readCache(CacheKeys.lists(ownerId), listListSerializer).orEmpty() },
            remote = {
                cache.mergeRemoteLists(ownerId, api().getLists(ownerId))
            },
        )
    }

    suspend fun createList(name: String, trailIds: List<String> = emptyList()): ActionResult<FavouriteList> {
        val me = currentUser ?: return ActionResult.Error("Inicia sessão para continuar.")
        val request = CreateListRequest(name.trim(), trailIds.map { cache.resolveId(it) })
        val localId = LocalIds.new(LocalKind.LIST)
        return offlineCapable(
            remote = {
                val list = api().createList(request, idempotencyKey = localId)
                val existing = readCache(CacheKeys.lists(me.id), listListSerializer).orEmpty()
                writeCache(CacheKeys.lists(me.id), existing + list, listListSerializer)
                list
            },
            offline = {
                val list = FavouriteList(localId, me.id, request.name, request.trailIds)
                val existing = readCache(CacheKeys.lists(me.id), listListSerializer).orEmpty()
                writeCache(CacheKeys.lists(me.id), existing + list, listListSerializer)
                OutboxOperation.CreateList(localId, request) to list
            },
            queueOnly = request.trailIds.any(LocalIds::isLocal),
        )
    }

    suspend fun addToList(listId: String, trailId: String): ActionResult<FavouriteList> {
        val me = currentUser ?: return ActionResult.Error("Inicia sessão para continuar.")
        val realListId = cache.resolveId(listId)
        val realTrailId = cache.resolveId(trailId)
        return offlineCapable(
            remote = { addToListRemote(me, realListId, realTrailId) },
            offline = {
                val existing = readCache(CacheKeys.lists(me.id), listListSerializer).orEmpty()
                val list = existing.firstOrNull { it.id == realListId }
                    ?: throw IllegalStateException("Lista não encontrada.")
                val updated = list.copy(trailIds = (list.trailIds + realTrailId).distinct())
                writeCache(
                    CacheKeys.lists(me.id),
                    existing.map { if (it.id == updated.id) updated else it },
                    listListSerializer,
                )
                OutboxOperation.AddToList(realListId, realTrailId) to updated
            },
            queueOnly = LocalIds.isLocal(realListId) || LocalIds.isLocal(realTrailId),
        )
    }

    private suspend fun addToListRemote(me: User, listId: String, trailId: String): FavouriteList {
        val updated = api().addToList(listId, AddToListRequest(trailId))
        val existing = readCache(CacheKeys.lists(me.id), listListSerializer).orEmpty()
        writeCache(
            CacheKeys.lists(me.id),
            existing.map { if (it.id == updated.id) updated else it },
            listListSerializer,
        )
        return updated
    }

    suspend fun share(targetType: TargetType, targetId: String, toUserId: String): ActionResult<Unit> = action {
        requireSession()
        api().share(ShareRequest(targetType, targetId, toUserId))
        Unit
    }

    // ---------------------------------------------------------------------
    // Group conversations
    // ---------------------------------------------------------------------

    suspend fun getConversations(): LoadResult<List<Conversation>> {
        ensureSeeded()
        val me = currentUser ?: return LoadResult.Success(emptyList())
        return loadFromCacheOrRemote(
            cached = {
                cache.conversations()
                    .filter { conversation -> conversation.members.any { it.id == me.id } }
            },
            remote = {
                api().getConversations().also { conversations -> cache.upsertConversations(conversations) }
            },
        )
    }

    suspend fun getConversation(trailId: String): LoadResult<Conversation> {
        ensureSeeded()
        val realId = cache.resolveId(trailId)
        return loadFromCacheOrRemote(
            cached = { cache.conversationForTrail(realId) },
            remote = {
                api().getConversation(realId).also { cacheConversation(it) }
            },
            localOnly = LocalIds.isLocal(realId),
            localOnlyMessage = "O grupo fica disponível quando o trilho for sincronizado com o servidor.",
        )
    }

    suspend fun joinConversation(conversationId: String, tag: String): ActionResult<Conversation> = action {
        val conversation = api().joinConversation(conversationId, JoinConversationRequest(tag))
        cacheConversation(conversation)
        conversation
    }

    suspend fun sendMessage(conversationId: String, body: String): ActionResult<Conversation> {
        val me = currentUser ?: return ActionResult.Error("Inicia sessão para continuar.")
        if (cache.conversationById(conversationId) == null) {
            return ActionResult.Error("Conversa não encontrada.")
        }
        val localId = LocalIds.new(LocalKind.MESSAGE)
        return offlineCapable(
            remote = {
                val message = api().sendMessage(
                    conversationId,
                    SendMessageRequest(body.trim()),
                    idempotencyKey = localId,
                )
                cache.addMessage(conversationId, message)
                requireNotNull(cache.conversationById(conversationId))
            },
            offline = {
                val message = Message(localId, me.id, me.tag, body.trim(), Instant.now().toString())
                cache.addMessage(conversationId, message, pending = true)
                OutboxOperation.SendMessage(localId, conversationId, body.trim()) to
                    requireNotNull(cache.conversationById(conversationId))
            },
            queueOnly = LocalIds.isLocal(conversationId),
        )
    }

    suspend fun addMember(conversationId: String, tag: String): ActionResult<Conversation> = action {
        val clean = tag.trim().removePrefix("@")
        val users = api().getUsers(clean)
        val user = users.firstOrNull { it.username == clean || it.tag == "@$clean" }
            ?: throw IllegalStateException("Não existe nenhum utilizador com @$clean.")
        cacheUser(user)
        val conversation = api().addMember(
            conversationId,
            AddMemberRequest(user.tag, user.id),
        )
        cacheConversation(conversation)
        conversation
    }

    suspend fun removeMember(conversationId: String, memberId: String): ActionResult<Conversation> = action {
        val conversation = api().removeMember(conversationId, memberId)
        cacheConversation(conversation)
        conversation
    }

    suspend fun setConversationPermission(
        conversationId: String,
        permission: Permission,
    ): ActionResult<Conversation> = action {
        val conversation = api().setPermission(conversationId, SetPermissionRequest(permission))
        cacheConversation(conversation)
        conversation
    }

    // ---------------------------------------------------------------------
    // Notifications & profile statistics
    // ---------------------------------------------------------------------

    suspend fun getNotifications(): LoadResult<List<AppNotification>> {
        ensureSeeded()
        val me = currentUser ?: return LoadResult.Success(emptyList())
        return loadFromCacheOrRemote(
            cached = {
                cache.notifications(me.id).sortedByDescending { it.createdAt }
            },
            remote = {
                cache.replaceNotifications(me.id, api().getNotifications())
                reapplyQueuedLocalEffects()
                cache.notifications(me.id).sortedByDescending { it.createdAt }
            },
        )
    }

    suspend fun markNotificationRead(id: String): ActionResult<Unit> {
        val me = currentUser ?: return ActionResult.Error("Inicia sessão primeiro.")
        return offlineCapable(
            remote = {
                api().markNotificationRead(id)
                markNotificationReadLocally(me.id, id)
            },
            offline = {
                markNotificationReadLocally(me.id, id)
                OutboxOperation.MarkNotificationRead(id) to Unit
            },
        )
    }

    private suspend fun markNotificationReadLocally(userId: String, id: String) {
        val updated = cache.notifications(userId).filter { it.id == id }.map { it.copy(read = true) }
        cache.upsertNotifications(updated)
    }

    suspend fun getStats(userId: String): LoadResult<UserStats> {
        ensureSeeded()
        return loadFromCacheOrRemote(
            cached = {
                readCache(CacheKeys.stats(userId), UserStats.serializer())
                    ?: UserStats(userId)
            },
            remote = {
                api().getStats(userId).also {
                    writeCache(CacheKeys.stats(userId), it, UserStats.serializer())
                }
            },
        )
    }

    suspend fun clearOfflineCacheAndReseed() {
        cache.clear()
        ensureSeeded()
    }

    // ---------------------------------------------------------------------
    // Outbox (writes made offline)
    // ---------------------------------------------------------------------

    /**
     * Sends the queued writes, oldest first, and swaps temporary local ids for the
     * server ids. Called by [pt.traillink.app.data.sync.OutboxSyncWorker], on
     * reconnection and before the periodic notification sync.
     */
    suspend fun syncPendingOperations(): SyncReport {
        val me = currentUser
            ?: return SyncReport(remaining = outboxDao.countFor(null), authRequired = true)
        if (!networkMonitor.isOnline.value) {
            val remaining = outboxDao.countFor(me.id)
            return SyncReport(remaining = remaining, interrupted = remaining > 0)
        }
        val report = outbox.flush { operation -> executeQueued(operation) }
        if (report.sent > 0 || report.rejected > 0) _syncEvents.tryEmit(report)
        return report
    }

    private suspend fun executeQueued(operation: OutboxOperation): String? = when (operation) {
        is OutboxOperation.CreateTrail -> {
            val trail = api().createTrail(operation.request, idempotencyKey = operation.localId)
            cacheTrail(trail)
            val localConversation = cache.conversationForTrail(operation.localId)
            val serverConversation = runCatching { api().getConversation(trail.id) }.getOrNull()
            if (serverConversation != null) {
                cache.adoptServerConversation(localConversation?.id, serverConversation)
            }
            trail.id
        }
        is OutboxOperation.JoinTrail -> {
            joinTrailRemote(operation.trailId, operation.tag)
            null
        }
        is OutboxOperation.CreatePost -> api().createPost(operation.request, idempotencyKey = operation.localId).also {
            cache.upsertPosts(listOf(it))
        }.id
        is OutboxOperation.AddComment -> api().addComment(
            operation.postId,
            CommentRequest(operation.body),
            idempotencyKey = operation.localId,
        ).also {
            cache.addComment(it)
        }.id
        is OutboxOperation.SendMessage ->
            api().sendMessage(
                operation.conversationId,
                SendMessageRequest(operation.body),
                idempotencyKey = operation.localId,
            ).also {
                cache.addMessage(operation.conversationId, it)
            }.id
        is OutboxOperation.Rate -> {
            applyRateResponse(requireSession(), api().rate(operation.request))
            null
        }
        is OutboxOperation.Follow -> {
            if (operation.unfollow) api().unfollow(operation.targetId) else api().follow(operation.targetId)
            applyFollowLocally(requireSession(), operation.targetId, operation.unfollow)
            null
        }
        is OutboxOperation.MarkNotificationRead -> {
            api().markNotificationRead(operation.notificationId)
            markNotificationReadLocally(requireSession().id, operation.notificationId)
            null
        }
        is OutboxOperation.CreateList -> {
            val list = api().createList(operation.request, idempotencyKey = operation.localId)
            cache.replaceList(operation.localId, list)
            list.id
        }
        is OutboxOperation.AddToList -> {
            addToListRemote(requireSession(), operation.listId, operation.trailId)
            null
        }
    }

    /**
     * Writes that also work offline. Online, [remote] runs as before. Without network,
     * or when the gateway/service cannot be reached, [offline] applies the change to
     * the local database and returns the operation to queue; it is replayed later.
     * Errors returned by the server (validation, permissions) are shown as before.
     */
    private suspend fun <T> offlineCapable(
        remote: suspend () -> T,
        offline: suspend () -> Pair<OutboxOperation, T>,
        /**
         * True when the write refers to an object that only exists on the device (its
         * creation is still queued): it must wait in the queue behind that creation.
         */
        queueOnly: Boolean = false,
    ): ActionResult<T> {
        if (networkMonitor.isOnline.value && !queueOnly) {
            try {
                return ActionResult.Ok(remote())
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                if (!OutboxProcessor.isRetryable(throwable)) {
                    return ActionResult.Error(ApiErrors.userMessage(throwable, json))
                }
            }
        }
        return try {
            val (operation, value) = offline()
            outbox.enqueue(operation)
            onOperationQueued()
            ActionResult.Ok(value)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            ActionResult.Error(throwable.message ?: "Não foi possível guardar a alteração offline.")
        }
    }

    // ---------------------------------------------------------------------
    // Internals
    // ---------------------------------------------------------------------

    private suspend fun <T> loadFromCacheOrRemote(
        cached: suspend () -> T?,
        remote: suspend () -> T,
        /** True for objects created offline that the server does not know yet. */
        localOnly: Boolean = false,
        localOnlyMessage: String = "Este conteúdo ainda está a aguardar sincronização.",
    ): LoadResult<T> {
        ensureSeeded()
        if (localOnly) {
            val local = runCatching { cached() }.getOrNull()
            return if (local != null) LoadResult.Success(local, fromCache = true) else LoadResult.Error(localOnlyMessage)
        }
        if (!networkMonitor.isOnline.value) {
            val local = runCatching { cached() }.getOrNull()
            return if (local != null) {
                LoadResult.Success(local, fromCache = true)
            } else {
                LoadResult.Error("Sem ligação e sem conteúdo guardado para mostrar.")
            }
        }

        return try {
            LoadResult.Success(remote())
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            val local = runCatching { cached() }.getOrNull()
            if (local != null) {
                LoadResult.Success(local, fromCache = true)
            } else {
                LoadResult.Error(ApiErrors.userMessage(throwable, json))
            }
        }
    }

    private suspend fun <T> action(block: suspend () -> T): ActionResult<T> {
        if (!networkMonitor.isOnline.value) {
            return ActionResult.Error(
                "Estás sem ligação. Podes preparar o conteúdo, mas publicar precisa de rede.",
            )
        }
        return try {
            ActionResult.Ok(block())
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            ActionResult.Error(ApiErrors.userMessage(throwable, json))
        }
    }


    /**
     * Re-applies optimistic follow and notification-read changes after a server
     * refresh, so a [getUsers] / [getNotifications] that arrives before the
     * outbox is flushed does not overwrite work still waiting to be sent.
     */
    private suspend fun reapplyQueuedLocalEffects() {
        val me = currentUser ?: return
        val mappings = outboxDao.mappings().associate { it.localId to it.serverId }
        outboxDao.allFor(me.id).forEach { row ->
            val operation = runCatching {
                json.decodeFromString(
                    OutboxOperation.serializer(),
                    IdRemapper.rewrite(row.payload, mappings),
                )
            }.getOrNull() ?: return@forEach
            when (operation) {
                is OutboxOperation.Follow -> applyFollowLocally(me, operation.targetId, operation.unfollow)
                is OutboxOperation.MarkNotificationRead ->
                    markNotificationReadLocally(me.id, operation.notificationId)
                else -> Unit
            }
        }
    }

    private fun requireSession(): User =
        currentUser ?: throw IllegalStateException("Inicia sessão para continuar.")

    private suspend fun cacheUser(user: User) {
        cache.upsertUsers(listOf(user))
    }

    private suspend fun cacheTrail(trail: Trail) {
        cache.upsertTrails(listOf(trail))
    }

    private suspend fun cacheConversation(conversation: Conversation) {
        cache.upsertConversation(conversation)
    }

    private suspend fun updateReviewCache(
        targetType: TargetType,
        targetId: String,
        response: RateResponse,
    ) {
        val key = CacheKeys.reviews(targetType.wire, targetId)
        val current = readCache(key, ReviewSummary.serializer()) ?: ReviewSummary()
        // One rating per user and target: this also replaces a rating made offline.
        val others = current.reviews.filterNot {
            it.id == response.rating.id || it.userId == response.rating.userId
        }
        val reviews = if (response.rating.stars > 0) others + response.rating else others
        writeCache(
            key,
            ReviewSummary(
                avg = response.aggregate.avg,
                count = response.aggregate.count,
                likes = response.aggregate.likes,
                reviews = reviews.sortedByDescending { it.createdAt },
            ),
            ReviewSummary.serializer(),
        )
    }

    private suspend fun updateContentStats(
        targetType: TargetType,
        targetId: String,
        aggregate: Aggregate,
    ) {
        if (targetType == TargetType.TRAIL) {
            val trail = cache.trail(targetId) ?: return
            cache.upsertTrails(
                listOf(
                    trail.copy(
                        stats = trail.stats.copy(
                            avgRating = aggregate.avg,
                            ratingCount = aggregate.count,
                            likes = aggregate.likes,
                        ),
                    ),
                ),
            )
        } else {
            val post = cache.posts().firstOrNull { it.id == targetId } ?: return
            cache.upsertPosts(listOf(post.copy(stats = post.stats.copy(likes = aggregate.likes))))
        }
    }

    private fun filterUsers(users: List<User>, query: String): List<User> {
        if (query.isBlank()) return users
        val q = query.trim().lowercase()
        return users.filter {
            it.username.lowercase().contains(q) ||
                it.tag.lowercase().contains(q) ||
                it.description.lowercase().contains(q)
        }
    }

    private fun applyTrailQuery(trails: List<Trail>, query: TrailQuery): List<Trail> =
        TrailQueryEngine.apply(trails, query)

    private fun TrailQuery.isCacheable(): Boolean =
        q.isBlank() && category == null && area.isBlank() && lat == null && lng == null

    private suspend fun <T> readCache(key: String, serializer: DeserializationStrategy<T>): T? {
        val raw = cache.get(key) ?: return null
        return runCatching { json.decodeFromString(serializer, raw) }.getOrNull()
    }

    private suspend fun <T> writeCache(key: String, value: T, serializer: SerializationStrategy<T>) {
        cache.put(key, cacheTypeForKey(key), json.encodeToString(serializer, value))
    }

    private fun cacheTypeForKey(key: String): String = when {
        key.startsWith("lists") -> CacheKeys.TYPE_LISTS
        key.startsWith("stats") -> CacheKeys.TYPE_STATS
        key.startsWith("reviews") || key.startsWith("myrating") -> CacheKeys.TYPE_REVIEWS
        else -> "misc"
    }
}
