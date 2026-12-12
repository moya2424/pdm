package pt.traillink.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// Remapping helpers: `'"' || :localId || '"'` matches the id only as a whole JSON
// string, so "local_trail_1" never touches "local_trail_10".

@Dao
interface UserDao {
    @Query("SELECT * FROM users ORDER BY username")
    suspend fun all(): List<UserEntity>

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun get(id: String): UserEntity?

    @Upsert
    suspend fun upsert(users: List<UserEntity>)

    @Query("DELETE FROM users WHERE id NOT IN (:keep)")
    suspend fun deleteOthers(keep: List<String>)

    @Transaction
    suspend fun replaceAll(users: List<UserEntity>) {
        deleteOthers(users.map { it.id })
        upsert(users)
    }

    @Query("DELETE FROM users")
    suspend fun clear()
}

@Dao
interface TrailDao {
    @Query("SELECT * FROM trails ORDER BY createdAt DESC")
    suspend fun all(): List<TrailEntity>

    @Query("SELECT * FROM trails WHERE id = :id LIMIT 1")
    suspend fun get(id: String): TrailEntity?

    @Upsert
    suspend fun upsert(trails: List<TrailEntity>)

    @Query("DELETE FROM trails WHERE pending = 0 AND id NOT IN (:keep)")
    suspend fun deleteSyncedExcept(keep: List<String>)

    @Transaction
    suspend fun replaceAll(trails: List<TrailEntity>) {
        deleteSyncedExcept(trails.map { it.id })
        upsert(trails)
    }

    @Query("DELETE FROM trails WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM trails WHERE pending = 0")
    suspend fun clearSynced()
}

@Dao
interface PostDao {
    @Query("SELECT * FROM posts ORDER BY createdAt DESC")
    suspend fun all(): List<PostEntity>

    @Query("SELECT * FROM posts WHERE id = :id LIMIT 1")
    suspend fun get(id: String): PostEntity?

    @Upsert
    suspend fun upsert(posts: List<PostEntity>)

    @Query("DELETE FROM posts WHERE pending = 0 AND id NOT IN (:keep)")
    suspend fun deleteSyncedExcept(keep: List<String>)

    @Transaction
    suspend fun replaceAll(posts: List<PostEntity>) {
        deleteSyncedExcept(posts.map { it.id })
        upsert(posts)
    }

    @Query("DELETE FROM posts WHERE id = :id")
    suspend fun delete(id: String)

    @Query(
        "UPDATE posts SET trailId = :serverId, " +
            "payload = REPLACE(payload, '\"' || :localId || '\"', '\"' || :serverId || '\"') " +
            "WHERE trailId = :localId",
    )
    suspend fun remapTrail(localId: String, serverId: String)

    @Query("DELETE FROM posts WHERE pending = 0")
    suspend fun clearSynced()
}

@Dao
interface CommentDao {
    @Query("SELECT * FROM comments WHERE postId = :postId ORDER BY createdAt")
    suspend fun forPost(postId: String): List<CommentEntity>

    @Upsert
    suspend fun upsert(comments: List<CommentEntity>)

    @Query("DELETE FROM comments WHERE postId = :postId AND pending = 0 AND id NOT IN (:keep)")
    suspend fun deleteSyncedExcept(postId: String, keep: List<String>)

    @Transaction
    suspend fun replaceForPost(postId: String, comments: List<CommentEntity>) {
        deleteSyncedExcept(postId, comments.map { it.id })
        upsert(comments)
    }

    @Query("DELETE FROM comments WHERE id = :id")
    suspend fun delete(id: String)

    @Query(
        "UPDATE comments SET postId = :serverId, " +
            "payload = REPLACE(payload, '\"' || :localId || '\"', '\"' || :serverId || '\"') " +
            "WHERE postId = :localId",
    )
    suspend fun remapPost(localId: String, serverId: String)

    @Query("DELETE FROM comments WHERE pending = 0")
    suspend fun clearSynced()
}

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations")
    suspend fun all(): List<ConversationEntity>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun get(id: String): ConversationEntity?

    @Query("SELECT * FROM conversations WHERE trailId = :trailId LIMIT 1")
    suspend fun forTrail(trailId: String): ConversationEntity?

    @Upsert
    suspend fun upsert(conversations: List<ConversationEntity>)

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt")
    suspend fun messages(conversationId: String): List<MessageEntity>

    @Upsert
    suspend fun upsertMessages(messages: List<MessageEntity>)

    @Query(
        "DELETE FROM messages WHERE conversationId = :conversationId AND pending = 0 " +
            "AND id NOT IN (:keep)",
    )
    suspend fun deleteSyncedMessagesExcept(conversationId: String, keep: List<String>)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteMessage(id: String)

    @Query(
        "UPDATE conversations SET trailId = :serverId, " +
            "payload = REPLACE(payload, '\"' || :localId || '\"', '\"' || :serverId || '\"') " +
            "WHERE trailId = :localId",
    )
    suspend fun remapTrail(localId: String, serverId: String)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM conversations WHERE trailId = :trailId AND id != :keepId")
    suspend fun deleteOthersForTrail(trailId: String, keepId: String)

    @Query("UPDATE messages SET conversationId = :newId WHERE conversationId = :oldId")
    suspend fun reassignMessages(oldId: String, newId: String)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun deleteMessagesForConversation(conversationId: String)

    @Query("DELETE FROM conversations")
    suspend fun clear()

    @Query("DELETE FROM messages WHERE pending = 0")
    suspend fun clearSyncedMessages()
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications WHERE userId = :userId ORDER BY createdAt DESC")
    suspend fun forUser(userId: String): List<NotificationEntity>

    @Upsert
    suspend fun upsert(notifications: List<NotificationEntity>)

    @Query("DELETE FROM notifications WHERE userId = :userId AND id NOT IN (:keep)")
    suspend fun deleteOthers(userId: String, keep: List<String>)

    @Transaction
    suspend fun replaceForUser(userId: String, notifications: List<NotificationEntity>) {
        deleteOthers(userId, notifications.map { it.id })
        upsert(notifications)
    }

    @Query("DELETE FROM notifications")
    suspend fun clear()
}

@Dao
interface OutboxDao {
    @Insert
    suspend fun insert(operation: PendingOperationEntity): Long

    @Query("SELECT * FROM pending_operations ORDER BY id")
    suspend fun all(): List<PendingOperationEntity>

    /** Operations of [userId] (plus rows from before version 3, which have no owner). */
    @Query("SELECT * FROM pending_operations WHERE userId IS NULL OR userId = :userId ORDER BY id")
    suspend fun allFor(userId: String?): List<PendingOperationEntity>

    @Query("SELECT COUNT(*) FROM pending_operations")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM pending_operations WHERE userId IS NULL OR userId = :userId")
    fun observeCountFor(userId: String?): Flow<Int>

    @Query("SELECT COUNT(*) FROM pending_operations")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM pending_operations WHERE userId IS NULL OR userId = :userId")
    suspend fun countFor(userId: String?): Int

    @Query("DELETE FROM pending_operations WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE pending_operations SET attempts = attempts + 1, lastError = :error WHERE id = :id")
    suspend fun markFailed(id: Long, error: String?)

    @Query("UPDATE pending_operations SET payload = :payload WHERE id = :id")
    suspend fun updatePayload(id: Long, payload: String)

    @Upsert
    suspend fun saveMapping(mapping: IdMappingEntity)

    @Query("SELECT * FROM id_mappings")
    suspend fun mappings(): List<IdMappingEntity>

    @Query("SELECT serverId FROM id_mappings WHERE localId = :localId LIMIT 1")
    suspend fun serverIdFor(localId: String): String?

}
