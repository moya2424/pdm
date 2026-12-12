package pt.traillink.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Room tables that make the local database the source of truth for the screens.
 *
 * Each row keeps the columns that are queried, filtered or remapped (ids, foreign
 * keys, dates, read flag, sync state) plus `payload`: the domain object serialised
 * with kotlinx.serialization. The domain models stay the single definition of the
 * data (the same classes the REST layer decodes), so a new field returned by a
 * service does not need a schema migration.
 *
 * `pending = true` marks rows created offline that are still waiting in the outbox;
 * a refresh from the server never deletes them.
 */

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String,
    val username: String,
    val payload: String,
    val updatedAt: Long,
)

@Entity(tableName = "trails", indices = [Index("creatorId")])
data class TrailEntity(
    @PrimaryKey val id: String,
    val creatorId: String,
    val createdAt: String,
    val payload: String,
    val pending: Boolean = false,
    val updatedAt: Long,
)

@Entity(tableName = "posts", indices = [Index("trailId"), Index("authorId")])
data class PostEntity(
    @PrimaryKey val id: String,
    val trailId: String,
    val authorId: String,
    val createdAt: String,
    val payload: String,
    val pending: Boolean = false,
    val updatedAt: Long,
)

@Entity(tableName = "comments", indices = [Index("postId")])
data class CommentEntity(
    @PrimaryKey val id: String,
    val postId: String,
    val createdAt: String,
    val payload: String,
    val pending: Boolean = false,
)

/** A trail's group conversation; its messages live in [MessageEntity]. */
@Entity(tableName = "conversations", indices = [Index("trailId")])
data class ConversationEntity(
    @PrimaryKey val id: String,
    val trailId: String,
    val payload: String,
    val updatedAt: Long,
)

@Entity(tableName = "messages", indices = [Index("conversationId")])
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val createdAt: String,
    val payload: String,
    val pending: Boolean = false,
)

@Entity(tableName = "notifications", indices = [Index("userId")])
data class NotificationEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val createdAt: String,
    val read: Boolean,
    val payload: String,
)

/**
 * Outbox: a write made while offline (or while the gateway was unreachable), replayed
 * in insertion order when connectivity returns. [payload] is a serialised
 * [pt.traillink.app.data.sync.OutboxOperation].
 */
@Entity(tableName = "pending_operations")
data class PendingOperationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val payload: String,
    /** Temporary id given to the object this operation creates, if any. */
    val localId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val attempts: Int = 0,
    val lastError: String? = null,
    /**
     * Who made the change. Only that user's operations are replayed, so a change made
     * by one account is never sent with another account's token after a logout.
     * Null for rows queued before database version 3.
     */
    val userId: String? = null,
)

/** Local id -> server id, kept so screens holding an old local id still resolve. */
@Entity(tableName = "id_mappings")
data class IdMappingEntity(
    @PrimaryKey val localId: String,
    val serverId: String,
)
