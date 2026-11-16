package pt.traillink.app.ui.explore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.traillink.app.domain.model.Category
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.TrailStats
import pt.traillink.app.domain.model.User

class ExploreUiStateTest {

    private fun user(
        id: String = "me",
        interests: List<String> = emptyList(),
        following: List<String> = emptyList(),
    ) = User(
        id = id,
        username = "ana_trails",
        interests = interests,
        following = following,
    )

    private fun trail(
        id: String,
        creatorId: String = "creator",
        category: Category = Category.CYCLING,
        rating: Double = 0.0,
    ) = Trail(
        id = id,
        creatorId = creatorId,
        name = "Trail $id",
        area = "Sintra",
        category = category,
        stats = TrailStats(avgRating = rating, ratingCount = if (rating > 0) 1 else 0),
    )

    @Test
    fun `for you is empty for visitors`() {
        val state = ExploreUiState(currentUser = null, trails = listOf(trail("1")))

        assertTrue(state.forYou.isEmpty())
    }

    @Test
    fun `for you is hidden while searching or filtering`() {
        val me = user(interests = listOf("Caminhada"))
        val trails = listOf(trail("1"))

        assertTrue(
            ExploreUiState(currentUser = me, trails = trails, query = "gerês").forYou.isEmpty(),
        )
        assertTrue(
            ExploreUiState(
                currentUser = me,
                trails = trails,
                category = Category.HIKING,
            ).forYou.isEmpty(),
        )
        assertTrue(
            ExploreUiState(currentUser = me, trails = trails, nearMe = true).forYou.isEmpty(),
        )
    }

    @Test
    fun `for you ranks interests above followed creators and ratings`() {
        val me = user(
            interests = listOf("Caminhada"),
            following = listOf("followed-creator"),
        )
        val interestTrail = trail("interest", category = Category.HIKING)
        val followedTrail = trail("followed", creatorId = "followed-creator")
        val topRatedTrail = trail("rated", rating = 5.0)

        val ranked = ExploreUiState(
            currentUser = me,
            trails = listOf(topRatedTrail, followedTrail, interestTrail),
        ).forYou

        assertEquals(
            listOf("interest", "followed", "rated"),
            ranked.map { it.id },
        )
    }

    @Test
    fun `for you returns at most five trails`() {
        val me = user()
        val trails = (1..8).map { trail(it.toString()) }

        assertEquals(5, ExploreUiState(currentUser = me, trails = trails).forYou.size)
    }
}
