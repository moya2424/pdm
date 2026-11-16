package pt.traillink.app.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.traillink.app.domain.model.Post
import pt.traillink.app.domain.model.Visibility

class VisibilityTest {

    private fun post(
        visibility: Visibility,
        authorId: String = "author",
        trailId: String = "trail-1",
    ) = Post(
        id = "post-1",
        trailId = trailId,
        authorId = authorId,
        visibility = visibility,
    )

    @Test
    fun `visitors only see public posts`() {
        assertTrue(post(Visibility.PUBLIC).isVisibleTo(null, emptySet(), emptySet()))
        assertFalse(post(Visibility.FOLLOWERS).isVisibleTo(null, emptySet(), emptySet()))
        assertFalse(post(Visibility.GROUP).isVisibleTo(null, emptySet(), emptySet()))
    }

    @Test
    fun `authors always see their own posts`() {
        val viewer = "author"
        val post = post(Visibility.GROUP, authorId = viewer)

        assertTrue(post.isVisibleTo(viewer, emptySet(), emptySet()))
        assertTrue(post(Visibility.FOLLOWERS, authorId = viewer).isVisibleTo(viewer, emptySet(), emptySet()))
        assertTrue(post(Visibility.PUBLIC, authorId = viewer).isVisibleTo(viewer, emptySet(), emptySet()))
    }

    @Test
    fun `follower-only posts require following the author`() {
        val post = post(Visibility.FOLLOWERS, authorId = "author")

        assertTrue(post.isVisibleTo("viewer", followedAuthorIds = setOf("author"), emptySet()))
        assertFalse(post.isVisibleTo("viewer", followedAuthorIds = setOf("someone-else"), emptySet()))
    }

    @Test
    fun `group-only posts require membership of the trail`() {
        val post = post(Visibility.GROUP, trailId = "trail-1")

        assertTrue(post.isVisibleTo("viewer", emptySet(), joinedTrailIds = setOf("trail-1")))
        assertFalse(post.isVisibleTo("viewer", emptySet(), joinedTrailIds = setOf("trail-2")))
    }

    @Test
    fun `public posts are visible to any signed-in user`() {
        assertTrue(post(Visibility.PUBLIC).isVisibleTo("viewer", emptySet(), emptySet()))
    }
}
