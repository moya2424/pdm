package pt.traillink.app.data.sync

import pt.traillink.app.data.local.CacheStore
import pt.traillink.app.data.local.LocalKind
import pt.traillink.app.data.local.OutboxDao
import pt.traillink.app.data.local.PendingOperationEntity

class RoomOutboxStore(
    private val dao: OutboxDao,
    private val cache: CacheStore,
) : OutboxStore {
    override suspend fun add(operation: OutboxOperation, payload: String) {
        dao.insert(
            PendingOperationEntity(type = operation.type, payload = payload, localId = operation.localId),
        )
    }

    override suspend fun pending(): List<StoredOperation> =
        dao.all().map { StoredOperation(it.id, it.payload) }

    override suspend fun mappings(): Map<String, String> =
        dao.mappings().associate { it.localId to it.serverId }

    override suspend fun remove(id: Long) = dao.delete(id)

    override suspend fun markFailed(id: Long, error: String?) = dao.markFailed(id, error)

    override suspend fun onCreated(kind: LocalKind, localId: String, serverId: String) =
        cache.remapId(kind, localId, serverId)

    override suspend fun onRejected(kind: LocalKind, localId: String) =
        cache.discardLocal(kind, localId)
}
