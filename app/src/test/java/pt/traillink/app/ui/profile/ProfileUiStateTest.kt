package pt.traillink.app.ui.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.traillink.app.domain.model.Post
import pt.traillink.app.domain.model.PostStats
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.TrailStats
import pt.traillink.app.domain.model.User
import pt.traillink.app.domain.model.UserStats

class ProfileUiStateTest {

    private fun trail(id: String, views: Int, likes: Int, rating: Double) = Trail(
        id = id,
        creatorId = "ana",
        name = "Trail $id",
        area = "Sintra",
        stats = TrailStats(views = views, likes = likes, avgRating = rating),
    )

    private fun post(views: Int, likes: Int) = Post(
        id = "post",
        trailId = "trail",
        authorId = "ana",
        stats = PostStats(views = views, likes = likes),
    )

    @Test
    fun `dashboard falls back to published content when stats are empty`() {
        val state = ProfileUiState(
            userId = "ana",
            trails = listOf(
                trail("1", views = 10, likes = 2, rating = 4.0),
                trail("2", views = 5, likes = 3, rating = 0.0),
            ),
            posts = listOf(post(views = 7, likes = 1)),
        )

        assertEquals(22, state.totalViews)
        assertEquals(6, state.totalLikes)
        assertEquals(3, state.publishedCount)
        assertEquals(4.0, state.ratingAverage, 0.000_001)
    }

    @Test
    fun `dashboard prefers aggregated statistics when available`() {
        val stats = UserStats(
            userId = "ana",
            publishedCount = 12,
            totalViews = 501,
            totalLikes = 87,
            avgRating = 4.6,
        )
        val state = ProfileUiState(
            userId = "ana",
            stats = stats,
            trails = listOf(trail("1", views = 1, likes = 1, rating = 1.0)),
        )

        assertEquals(501, state.totalViews)
        assertEquals(87, state.totalLikes)
        assertEquals(12, state.publishedCount)
        assertEquals(4.6, state.ratingAverage, 0.000_001)
    }

    @Test
    fun `empty dashboard reports zero`() {
        val state = ProfileUiState(userId = "ana")

        assertEquals(0, state.totalViews)
        assertEquals(0, state.totalLikes)
        assertEquals(0, state.publishedCount)
        assertEquals(0.0, state.ratingAverage, 0.0)
    }

    @Test
    fun `is self and is following reflect the signed-in user`() {
        val me = User(id = "ana", username = "ana_trails", following = listOf("joao"))
        val ownProfile = ProfileUiState(userId = "ana", currentUser = me)
        val followedProfile = ProfileUiState(userId = "joao", currentUser = me)
        val strangerProfile = ProfileUiState(userId = "ines", currentUser = me)

        assertTrue(ownProfile.isSelf)
        assertFalse(ownProfile.isFollowing)
        assertTrue(followedProfile.isFollowing)
        assertFalse(strangerProfile.isFollowing)
    }
}
