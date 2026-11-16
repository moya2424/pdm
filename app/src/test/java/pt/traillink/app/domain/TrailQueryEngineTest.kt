package pt.traillink.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.traillink.app.domain.model.Category
import pt.traillink.app.domain.model.SortOption
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.TrailQuery
import pt.traillink.app.domain.model.TrailStats
import pt.traillink.app.domain.model.Waypoint

class TrailQueryEngineTest {

    private fun trail(
        id: String,
        name: String = "Trail $id",
        area: String = "Sintra",
        description: String = "",
        category: Category = Category.HIKING,
        createdAt: String = "2026-10-01T10:00:00Z",
        rating: Double = 0.0,
        views: Int = 0,
        likes: Int = 0,
        lat: Double = 38.7000,
        lng: Double = -9.2000,
    ) = Trail(
        id = id,
        creatorId = "ana",
        name = name,
        area = area,
        description = description,
        category = category,
        createdAt = createdAt,
        waypoints = listOf(Waypoint(0, lat, lng)),
        stats = TrailStats(views = views, likes = likes, avgRating = rating),
    )

    @Test
    fun `text search matches name area and description ignoring case`() {
        val trails = listOf(
            trail("name", name = "Pena Loop"),
            trail("area", area = "Gerês"),
            trail("description", description = "Cascata escondida"),
            trail("other", name = "Rota do mar", area = "Costa"),
        )

        assertEquals(
            listOf("name"),
            TrailQueryEngine.apply(trails, TrailQuery(q = "pena")).map { it.id },
        )
        assertEquals(
            listOf("area"),
            TrailQueryEngine.apply(trails, TrailQuery(q = "gerês")).map { it.id },
        )
        assertEquals(
            listOf("description"),
            TrailQueryEngine.apply(trails, TrailQuery(q = "CASCATA")).map { it.id },
        )
    }

    @Test
    fun `category and area filters are combined`() {
        val trails = listOf(
            trail("hiking-sintra", area = "Sintra", category = Category.HIKING),
            trail("bike-sintra", area = "Sintra", category = Category.CYCLING),
            trail("hiking-geres", area = "Gerês", category = Category.HIKING),
        )

        val result = TrailQueryEngine.apply(
            trails,
            TrailQuery(area = "sintra", category = Category.HIKING),
        )

        assertEquals(listOf("hiking-sintra"), result.map { it.id })
    }

    @Test
    fun `near me keeps trails inside the radius`() {
        val near = trail("near", lat = 38.7100, lng = -9.2000)
        val far = trail("far", lat = 38.8000, lng = -9.2000)
        val withoutWaypoints = trail("no-route").copy(waypoints = emptyList())

        val result = TrailQueryEngine.apply(
            listOf(near, far, withoutWaypoints),
            TrailQuery(lat = 38.7000, lng = -9.2000, radiusKm = 5.0),
        )

        assertEquals(listOf("near"), result.map { it.id })
    }

    @Test
    fun `date sort puts the newest trail first`() {
        val old = trail("old", createdAt = "2026-09-01T10:00:00Z")
        val new = trail("new", createdAt = "2026-11-01T10:00:00Z")
        val middle = trail("middle", createdAt = "2026-10-01T10:00:00Z")

        val result = TrailQueryEngine.apply(
            listOf(middle, old, new),
            TrailQuery(sort = SortOption.DATE),
        )

        assertEquals(listOf("new", "middle", "old"), result.map { it.id })
    }

    @Test
    fun `rating views and likes sorts put the highest value first`() {
        val low = trail("low", rating = 2.0, views = 10, likes = 1)
        val high = trail("high", rating = 4.8, views = 500, likes = 40)
        val middle = trail("middle", rating = 3.5, views = 90, likes = 8)
        val trails = listOf(low, high, middle)

        assertEquals(
            listOf("high", "middle", "low"),
            TrailQueryEngine.apply(trails, TrailQuery(sort = SortOption.RATING)).map { it.id },
        )
        assertEquals(
            listOf("high", "middle", "low"),
            TrailQueryEngine.apply(trails, TrailQuery(sort = SortOption.VIEWS)).map { it.id },
        )
        assertEquals(
            listOf("high", "middle", "low"),
            TrailQueryEngine.apply(trails, TrailQuery(sort = SortOption.LIKES)).map { it.id },
        )
    }

    @Test
    fun `empty query returns every trail`() {
        val trails = listOf(trail("one"), trail("two"), trail("three"))

        val result = TrailQueryEngine.apply(trails, TrailQuery())

        assertEquals(3, result.size)
        assertTrue(result.map { it.id }.containsAll(listOf("one", "two", "three")))
    }
}
