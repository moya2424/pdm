package pt.traillink.app.data.local

import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import pt.traillink.app.domain.model.*

object CacheKeys {
    const val TYPE_STATS = "stats"
    const val TYPE_REVIEWS = "reviews"
    const val TYPE_LISTS = "lists"
    const val TYPE_META = "meta"

    const val SEEDED = "meta:seeded"

    fun lists(ownerId: String) = "lists:$ownerId"
    fun stats(userId: String) = "stats:$userId"
    fun reviews(targetType: String, targetId: String) = "reviews:$targetType:$targetId"
    fun myRating(targetType: String, targetId: String, userId: String) =
        "myrating:$targetType:$targetId:$userId"
}

/** Which kind of object a temporary local id belongs to (used when remapping). */
enum class LocalKind { TRAIL, POST, COMMENT, MESSAGE, LIST, CONVERSATION }

/**
 * Local data source backed by Room: the repository reads every screen from here and
 * only uses the network to refresh it (offline-first). Rows store the domain object as
 * JSON next to the indexed columns, so the domain models remain the single definition.
 * The seed bundle is inserted on first launch, which means visitors can browse a full
 * demo feed even with no backend or network available.
 */
class CacheStore(
    private val db: TrailLinkDatabase,
    private val json: Json,
    private val seedLoader: () -> SeedBundle,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val kv = db.cacheDao()
    private val userDao = db.userDao()
    private val trailDao = db.trailDao()
    private val postDao = db.postDao()
    private val commentDao = db.commentDao()
    private val conversationDao = db.conversationDao()
    private val notificationDao = db.notificationDao()
    private val outboxDao = db.outboxDao()

    private val seedMutex = Mutex()
    @Volatile
    private var seeded = false

    // ------------------------------------------------------------------ seed

    suspend fun seedIfNeeded() {
        if (seeded) return
        seedMutex.withLock {
            if (!seeded && kv.get(CacheKeys.SEEDED) == null) {
                seed(seedLoader())
            }
            seeded = true
        }
    }

    private suspend fun seed(seed: SeedBundle) = db.withTransaction {
        userDao.upsert(seed.users.map { it.toEntity() })
        trailDao.upsert(seed.trails.map { it.toEntity(pending = false) })
        postDao.upsert(seed.posts.map { it.toEntity(pending = false) })
        commentDao.upsert(seed.comments.map { it.toEntity(pending = false) })

        seed.ratings.groupBy { it.targetType.wire to it.targetId }.forEach { (target, ratings) ->
            val reviews = ratings.filter { it.stars > 0 }
            val summary = ReviewSummary(
                avg = if (reviews.isEmpty()) 0.0 else reviews.sumOf { it.stars }.toDouble() / reviews.size,
                count = reviews.size,
                likes = ratings.count { it.liked },
                reviews = reviews,
            )
            put(CacheKeys.reviews(target.first, target.second), CacheKeys.TYPE_REVIEWS, json.encodeToString(summary))
        }
        seed.lists.groupBy { it.ownerId }.forEach { (ownerId, lists) ->
            put(CacheKeys.lists(ownerId), CacheKeys.TYPE_LISTS, json.encodeToString(lists))
        }
        seed.conversations.forEach { writeConversation(it) }
        notificationDao.upsert(seed.notifications.map { it.toEntity() })
        seed.stats.forEach { put(CacheKeys.stats(it.userId), CacheKeys.TYPE_STATS, json.encodeToString(it)) }
        put(CacheKeys.SEEDED, CacheKeys.TYPE_META, "true")
    }

    /**
     * "Restaurar cache offline": drops everything that came from the server or the
     * seed and seeds again. Writes still waiting in the outbox (and the local rows
     * that show them) are kept, so nothing the user did offline is lost.
     */
    suspend fun clear() {
        db.withTransaction {
            kv.clear()
            userDao.clear()
            trailDao.clearSynced()
            postDao.clearSynced()
            commentDao.clearSynced()
            conversationDao.clear()
            conversationDao.clearSyncedMessages()
            notificationDao.clear()
        }
        seeded = false
    }

    // ------------------------------------------------------------------ users

    suspend fun users(): List<User> = userDao.all().mapNotNull { decode(it.payload, User.serializer()) }

    suspend fun user(id: String): User? = userDao.get(id)?.let { decode(it.payload, User.serializer()) }

    suspend fun upsertUsers(users: List<User>, replaceAll: Boolean = false) {
        val rows = users.map { it.toEntity() }
        if (replaceAll) userDao.replaceAll(rows) else userDao.upsert(rows)
    }

    // ------------------------------------------------------------------ trails

    suspend fun trails(): List<Trail> = trailDao.all().mapNotNull { decode(it.payload, Trail.serializer()) }

    suspend fun trail(id: String): Trail? =
        trailDao.get(resolveId(id))?.let { decode(it.payload, Trail.serializer()) }

    suspend fun upsertTrails(trails: List<Trail>, replaceAll: Boolean = false, pending: Boolean = false) {
        val rows = trails.map { it.toEntity(pending) }
        if (replaceAll) trailDao.replaceAll(rows) else trailDao.upsert(rows)
    }

    // ------------------------------------------------------------------ posts

    suspend fun posts(): List<Post> = postDao.all().mapNotNull { decode(it.payload, Post.serializer()) }

    suspend fun upsertPosts(posts: List<Post>, replaceAll: Boolean = false, pending: Boolean = false) {
        val rows = posts.map { it.toEntity(pending) }
        if (replaceAll) postDao.replaceAll(rows) else postDao.upsert(rows)
    }

    suspend fun comments(postId: String): List<Comment> =
        commentDao.forPost(resolveId(postId)).mapNotNull { decode(it.payload, Comment.serializer()) }

    suspend fun replaceComments(postId: String, comments: List<Comment>) {
        commentDao.replaceForPost(postId, comments.map { it.toEntity(pending = false) })
    }

    suspend fun addComment(comment: Comment, pending: Boolean = false) {
        commentDao.upsert(listOf(comment.toEntity(pending)))
    }

    // ------------------------------------------------------------------ groups

    suspend fun conversations(): List<Conversation> =
        conversationDao.all().mapNotNull { assemble(it) }

    suspend fun conversationForTrail(trailId: String): Conversation? =
        conversationDao.forTrail(resolveId(trailId))?.let { assemble(it) }

    suspend fun conversationById(id: String): Conversation? =
        conversationDao.get(id)?.let { assemble(it) }

    /** Stores the conversation and the server's messages; queued local messages are kept. */
    suspend fun upsertConversation(conversation: Conversation) = db.withTransaction {
        writeConversation(conversation)
    }

    suspend fun upsertConversations(conversations: List<Conversation>) = db.withTransaction {
        conversations.forEach { writeConversation(it) }
    }

    suspend fun addMessage(conversationId: String, message: Message, pending: Boolean = false) {
        conversationDao.upsertMessages(listOf(message.toEntity(conversationId, pending)))
    }

    private suspend fun writeConversation(conversation: Conversation) {
        val now = clock()
        conversationDao.upsert(
            listOf(
                ConversationEntity(
                    id = conversation.id,
                    trailId = conversation.trailId,
                    payload = json.encodeToString(Conversation.serializer(), conversation.copy(messages = emptyList())),
                    updatedAt = now,
                ),
            ),
        )
        conversationDao.deleteSyncedMessagesExcept(conversation.id, conversation.messages.map { it.id })
        conversationDao.upsertMessages(conversation.messages.map { it.toEntity(conversation.id, pending = false) })
    }

    private suspend fun assemble(row: ConversationEntity): Conversation? {
        val base = decode(row.payload, Conversation.serializer()) ?: return null
        val messages = conversationDao.messages(row.id).mapNotNull { decode(it.payload, Message.serializer()) }
        return base.copy(messages = messages)
    }

    // ------------------------------------------------------------------ notifications

    suspend fun notifications(userId: String): List<AppNotification> =
        notificationDao.forUser(userId).mapNotNull { decode(it.payload, AppNotification.serializer()) }

    suspend fun replaceNotifications(userId: String, notifications: List<AppNotification>) {
        notificationDao.replaceForUser(userId, notifications.map { it.toEntity() })
    }

    suspend fun upsertNotifications(notifications: List<AppNotification>) {
        notificationDao.upsert(notifications.map { it.toEntity() })
    }

    // ------------------------------------------------------------------ key/value documents

    suspend fun put(key: String, type: String, payload: String) {
        kv.upsert(CacheEntry(key, type, payload, clock()))
    }

    suspend fun get(key: String): String? = kv.get(key)?.payload

    suspend fun remove(key: String) {
        kv.remove(key)
    }

    suspend fun byType(type: String): List<CacheEntry> = kv.byType(type)

    // ------------------------------------------------------------------ local ids

    /** Returns the server id for a temporary local id that has already been synced. */
    suspend fun resolveId(id: String): String =
        if (LocalIds.isLocal(id)) outboxDao.serverIdFor(id) ?: id else id

    /**
     * After the server accepted an object created offline: drops the temporary row
     * (the caller stores the server version) and points every reference to the new id.
     */
    suspend fun remapId(kind: LocalKind, localId: String, serverId: String) = db.withTransaction {
        outboxDao.saveMapping(IdMappingEntity(localId, serverId))
        when (kind) {
            LocalKind.TRAIL -> {
                trailDao.delete(localId)
                postDao.remapTrail(localId, serverId)
                conversationDao.remapTrail(localId, serverId)
            }
            LocalKind.POST -> {
                postDao.delete(localId)
                commentDao.remapPost(localId, serverId)
            }
            LocalKind.COMMENT -> commentDao.delete(localId)
            LocalKind.MESSAGE -> conversationDao.deleteMessage(localId)
            LocalKind.LIST -> Unit
            LocalKind.CONVERSATION -> {
                conversationDao.reassignMessages(localId, serverId)
                conversationDao.delete(localId)
            }
        }
        kv.remapId(localId, serverId)
    }

    /** Removes the optimistic row of an operation the server rejected. */
    suspend fun discardLocal(kind: LocalKind, localId: String) {
        when (kind) {
            LocalKind.TRAIL -> {
                trailDao.delete(localId)
                conversationDao.forTrail(localId)?.let { row ->
                    conversationDao.deleteMessagesForConversation(row.id)
                    conversationDao.delete(row.id)
                }
            }
            LocalKind.POST -> postDao.delete(localId)
            LocalKind.COMMENT -> commentDao.delete(localId)
            LocalKind.MESSAGE -> conversationDao.deleteMessage(localId)
            LocalKind.LIST -> removeList(localId)
            LocalKind.CONVERSATION -> {
                conversationDao.deleteMessagesForConversation(localId)
                conversationDao.delete(localId)
            }
        }
    }


    /**
     * Keeps lists created offline (and optimistic trail ids added to an existing
     * list) when a server refresh would otherwise replace the whole document.
     */
    suspend fun mergeRemoteLists(ownerId: String, remote: List<FavouriteList>): List<FavouriteList> {
        val key = CacheKeys.lists(ownerId)
        val local = get(key)?.let { decodeLists(it) }.orEmpty()
        val pendingNew = local.filter { LocalIds.isLocal(it.id) }
        val mergedRemote = remote.map { serverList ->
            val localVersion = local.firstOrNull { it.id == serverList.id } ?: return@map serverList
            serverList.copy(trailIds = (serverList.trailIds + localVersion.trailIds).distinct())
        }
        val merged = mergedRemote + pendingNew
        put(key, CacheKeys.TYPE_LISTS, json.encodeToString(listListSerializer, merged))
        return merged
    }

    /** Replaces the temporary local list with the list the server returned. */
    suspend fun replaceList(localId: String, serverList: FavouriteList) {
        val key = CacheKeys.lists(serverList.ownerId)
        val existing = get(key)?.let { decodeLists(it) }.orEmpty()
        val next = existing.filterNot { it.id == localId || it.id == serverList.id } + serverList
        put(key, CacheKeys.TYPE_LISTS, json.encodeToString(listListSerializer, next))
    }

    suspend fun removeList(listId: String) {
        kv.byType(CacheKeys.TYPE_LISTS).forEach { entry ->
            val lists = decodeLists(entry.payload) ?: return@forEach
            val filtered = lists.filterNot { it.id == listId }
            if (filtered.size != lists.size) {
                put(entry.key, CacheKeys.TYPE_LISTS, json.encodeToString(listListSerializer, filtered))
            }
        }
    }

    /**
     * Swaps a temporary local group for the server conversation, moving any
     * queued messages and remembering the id mapping so later outbox writes
     * (for example a message sent while the trail was still local) use the
     * real conversation id.
     */
    suspend fun adoptServerConversation(localConversationId: String?, server: Conversation) = db.withTransaction {
        val localId = localConversationId?.takeIf { it != server.id }
        if (localId != null) {
            conversationDao.reassignMessages(localId, server.id)
            conversationDao.delete(localId)
            outboxDao.saveMapping(IdMappingEntity(localId, server.id))
        }
        conversationDao.deleteOthersForTrail(server.trailId, server.id)
        writeConversation(server)
    }

    private val listListSerializer = ListSerializer(FavouriteList.serializer())

    private fun decodeLists(raw: String): List<FavouriteList>? =
        runCatching { json.decodeFromString(listListSerializer, raw) }.getOrNull()

    // ------------------------------------------------------------------ mapping

    private fun <T> decode(raw: String, serializer: KSerializer<T>): T? =
        runCatching { json.decodeFromString(serializer, raw) }.getOrNull()

    private fun User.toEntity() =
        UserEntity(id, username, json.encodeToString(User.serializer(), this), clock())

    private fun Trail.toEntity(pending: Boolean) =
        TrailEntity(id, creatorId, createdAt, json.encodeToString(Trail.serializer(), this), pending, clock())

    private fun Post.toEntity(pending: Boolean) =
        PostEntity(id, trailId, authorId, createdAt, json.encodeToString(Post.serializer(), this), pending, clock())

    private fun Comment.toEntity(pending: Boolean) =
        CommentEntity(id, postId, createdAt, json.encodeToString(Comment.serializer(), this), pending)

    private fun Message.toEntity(conversationId: String, pending: Boolean) =
        MessageEntity(id, conversationId, createdAt, json.encodeToString(Message.serializer(), this), pending)

    private fun AppNotification.toEntity() =
        NotificationEntity(id, userId, createdAt, read, json.encodeToString(AppNotification.serializer(), this))
}

/** Temporary ids for objects created offline, e.g. `local_trail_3f2a…`. */
object LocalIds {
    private const val PREFIX = "local_"

    fun new(kind: LocalKind): String =
        PREFIX + kind.name.lowercase() + "_" + java.util.UUID.randomUUID().toString().replace("-", "").take(12)

    fun isLocal(id: String?): Boolean = id != null && id.startsWith(PREFIX)
}
