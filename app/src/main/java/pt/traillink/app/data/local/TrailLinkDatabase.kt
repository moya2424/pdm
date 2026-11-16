package pt.traillink.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Local source of truth. Version 1 only had the generic `cache_entries` table; version 2
 * adds typed tables for the main content and the outbox. The schema is exported to
 * `app/schemas`. Because every row can be rebuilt from the server or the seed, an older
 * database is recreated instead of migrated (see AppContainer).
 */
@Database(
    entities = [
        CacheEntry::class,
        UserEntity::class,
        TrailEntity::class,
        PostEntity::class,
        CommentEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        NotificationEntity::class,
        PendingOperationEntity::class,
        IdMappingEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class TrailLinkDatabase : RoomDatabase() {
    abstract fun cacheDao(): CacheDao
    abstract fun userDao(): UserDao
    abstract fun trailDao(): TrailDao
    abstract fun postDao(): PostDao
    abstract fun commentDao(): CommentDao
    abstract fun conversationDao(): ConversationDao
    abstract fun notificationDao(): NotificationDao
    abstract fun outboxDao(): OutboxDao
}
