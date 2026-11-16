package pt.traillink.app.data.sync

/**
 * Rewrites temporary local ids inside a serialised operation. Only whole JSON string
 * values are replaced (`"local_trail_1"`), so an id that is a prefix of another one, or
 * an id that happens to appear inside free text, is never touched.
 */
object IdRemapper {
    fun rewrite(payload: String, mappings: Map<String, String>): String {
        if (mappings.isEmpty()) return payload
        var result = payload
        mappings.forEach { (localId, serverId) ->
            result = result.replace("\"$localId\"", "\"$serverId\"")
        }
        return result
    }

    /** Local ids still referenced by a payload (used to detect orphaned operations). */
    fun localIdsIn(payload: String): Set<String> =
        Regex("\"(local_[a-z]+_[0-9a-f]+)\"").findAll(payload).map { it.groupValues[1] }.toSet()
}
