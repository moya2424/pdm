package pt.traillink.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/**
 * Key/value rows for the small derived documents that are always read as a whole
 * (review summaries, the user's own rating, favourite lists and profile statistics).
 * The main content (trails, users, posts, comments, groups, messages, notifications)
 * has its own tables, see [LocalEntities.kt].
 */
@Entity(tableName = "cache_entries")
data class CacheEntry(
    @PrimaryKey val key: String,
    val type: String,
    val payload: String,
    val updatedAt: Long,
)

@Dao
interface CacheDao {
    @Query("SELECT * FROM cache_entries WHERE `key` = :key LIMIT 1")
    suspend fun get(key: String): CacheEntry?

    @Query("SELECT * FROM cache_entries WHERE type = :type")
    suspend fun byType(type: String): List<CacheEntry>

    @Query("SELECT COUNT(*) FROM cache_entries")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(entry: CacheEntry)

    @Query("DELETE FROM cache_entries")
    suspend fun clear()

    @Query("DELETE FROM cache_entries WHERE `key` = :key")
    suspend fun remove(key: String)

    @Query(
        "UPDATE OR REPLACE cache_entries SET `key` = REPLACE(`key`, :localId, :serverId), " +
            "payload = REPLACE(payload, '\"' || :localId || '\"', '\"' || :serverId || '\"') " +
            "WHERE `key` LIKE '%' || :localId || '%' OR payload LIKE '%\"' || :localId || '\"%'",
    )
    suspend fun remapId(localId: String, serverId: String)
}
