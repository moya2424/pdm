package pt.traillink.app.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import pt.traillink.app.data.local.LocalKind
import retrofit2.HttpException
import java.io.IOException

/** One row of the outbox as seen by the processor. */
data class StoredOperation(val id: Long, val payload: String)

/** Persistence used by [OutboxProcessor]; implemented with Room in [RoomOutboxStore]. */
interface OutboxStore {
    suspend fun add(operation: OutboxOperation, payload: String)
    suspend fun pending(): List<StoredOperation>
    suspend fun mappings(): Map<String, String>
    suspend fun remove(id: Long)
    suspend fun markFailed(id: Long, error: String?)

    /** The server created the object: remember the id and update every local reference. */
    suspend fun onCreated(kind: LocalKind, localId: String, serverId: String)

    /** The server refused the operation: remove its optimistic local row. */
    suspend fun onRejected(kind: LocalKind, localId: String)
}

/** Sends one operation to the backend. Returns the server id when it created something. */
fun interface OutboxExecutor {
    suspend fun execute(operation: OutboxOperation): String?
}

data class SyncReport(
    val sent: Int = 0,
    val rejected: Int = 0,
    val remaining: Int = 0,
    /** True when the replay stopped because the network or the gateway went away. */
    val interrupted: Boolean = false,
    /** True when the server refused the session (401): the queue waits for a new login. */
    val authRequired: Boolean = false,
)

/**
 * Replays the outbox in insertion order. Before each operation the known
 * local -> server id mappings are applied, so a comment queued for a post that was
 * itself created offline is sent with the real post id.
 *
 * - connectivity problems (no network, timeout, gateway or service down: IO errors,
 *   HTTP 5xx/408/429) stop the replay and keep the operation for the next attempt;
 * - an expired or invalid session (HTTP 401) also stops and keeps the queue: it is
 *   sent after the user signs in again;
 * - any other HTTP error means the server rejected the write (validation, missing
 *   target, permission): the operation is dropped so it cannot block the queue.
 *
 * Creations are sent with their local id as `Idempotency-Key`, so an operation whose
 * response was lost is not created twice when it is replayed. If the id of an
 * operation's own object is already mapped, it was created before the app could
 * remove the row: the row is simply discarded.
 */
class OutboxProcessor(
    private val store: OutboxStore,
    private val json: Json,
) {
    private val mutex = Mutex()

    suspend fun enqueue(operation: OutboxOperation) {
        store.add(operation, json.encodeToString(OutboxOperation.serializer(), operation))
    }

    suspend fun flush(executor: OutboxExecutor): SyncReport = mutex.withLock {
        var sent = 0
        var rejected = 0
        // Re-read the head of the queue each time: operations queued while the replay
        // is running are picked up too, and each iteration removes its operation.
        while (true) {
            val stored = store.pending().firstOrNull() ?: break
            val mappings = store.mappings()
            val ownLocalId = runCatching {
                json.decodeFromString(OutboxOperation.serializer(), stored.payload).localId
            }.getOrNull()
            if (ownLocalId != null && ownLocalId in mappings) {
                store.remove(stored.id)
                sent++
                continue
            }
            val payload = IdRemapper.rewrite(stored.payload, mappings)
            val operation = runCatching {
                json.decodeFromString(OutboxOperation.serializer(), payload)
            }.getOrNull()
            if (operation == null) {
                store.remove(stored.id)
                rejected++
                continue
            }
            try {
                val serverId = executor.execute(operation)
                val localId = operation.localId
                val kind = operation.localKind
                if (localId != null && kind != null && serverId != null) {
                    store.onCreated(kind, localId, serverId)
                }
                store.remove(stored.id)
                sent++
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                if (isRetryable(throwable)) {
                    store.markFailed(stored.id, throwable.message)
                    return@withLock SyncReport(sent, rejected, store.pending().size, interrupted = true)
                }
                if (isAuthError(throwable)) {
                    store.markFailed(stored.id, throwable.message)
                    return@withLock SyncReport(
                        sent,
                        rejected,
                        store.pending().size,
                        interrupted = true,
                        authRequired = true,
                    )
                }
                val localId = operation.localId
                val kind = operation.localKind
                if (localId != null && kind != null) store.onRejected(kind, localId)
                store.remove(stored.id)
                rejected++
            }
        }
        SyncReport(sent, rejected, remaining = 0)
    }

    companion object {
        fun isRetryable(throwable: Throwable): Boolean = when (throwable) {
            is IOException -> true
            is HttpException -> throwable.code() >= 500 || throwable.code() == 408 || throwable.code() == 429
            else -> false
        }

        fun isAuthError(throwable: Throwable): Boolean =
            throwable is HttpException && throwable.code() == 401
    }
}
