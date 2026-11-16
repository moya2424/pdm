package pt.traillink.app.domain

import pt.traillink.app.domain.model.SortOption
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.TrailQuery

/**
 * Pure filtering and ordering for trail listings. Keeping it outside the repository
 * makes the search rules easy to test and identical for remote and cached data.
 */
object TrailQueryEngine {

    fun apply(trails: List<Trail>, query: TrailQuery): List<Trail> {
        var filtered = trails

        if (query.q.isNotBlank()) {
            val term = query.q.trim().lowercase()
            filtered = filtered.filter {
                it.name.lowercase().contains(term) ||
                    it.area.lowercase().contains(term) ||
                    it.description.lowercase().contains(term)
            }
        }
        query.category?.let { category ->
            filtered = filtered.filter { it.category == category }
        }
        if (query.area.isNotBlank()) {
            filtered = filtered.filter { it.area.contains(query.area, ignoreCase = true) }
        }
        if (query.lat != null && query.lng != null) {
            filtered = filtered.filter { trail ->
                val distance = GeoUtils.trailDistanceFromStartKm(
                    query.lat,
                    query.lng,
                    trail.waypoints,
                )
                distance != null && distance <= query.radiusKm
            }
        }

        return when (query.sort) {
            SortOption.DATE -> filtered.sortedByDescending { it.createdAt }
            SortOption.RATING -> filtered.sortedByDescending { it.stats.avgRating }
            SortOption.VIEWS -> filtered.sortedByDescending { it.stats.views }
            SortOption.LIKES -> filtered.sortedByDescending { it.stats.likes }
        }
    }
}
