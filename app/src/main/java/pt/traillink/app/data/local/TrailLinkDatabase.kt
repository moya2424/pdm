package pt.traillink.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Local database. Version 1 only had the generic `cache_entries` table; version 2
 * adds typed tables for the main content and the outbox; version 3 records which
 * user queued each pending operation. The schema is exported to `app/schemas`.
 * 2 -> 3 is migrated (pending offline changes must not be lost); version 1 is still
 * recreated, since everything in it can be rebuilt from the server or the seed.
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
    version = 3,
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

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE pending_operations ADD COLUMN userId TEXT")
            }
        }
    }
}
