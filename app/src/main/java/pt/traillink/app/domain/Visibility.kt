package pt.traillink.app.domain

import pt.traillink.app.domain.model.Post
import pt.traillink.app.domain.model.Visibility

/**
 * Privacy is evaluated both server-side (where possible) and in the client. For a modular
 * microservice architecture the posts service cannot inspect follower or chat membership
 * graphs synchronously, so the app filters its feed with the viewer's social context.
 */
fun Post.isVisibleTo(
    viewerId: String?,
    followedAuthorIds: Set<String>,
    joinedTrailIds: Set<String>,
): Boolean {
    if (viewerId == null) return visibility == Visibility.PUBLIC
    if (authorId == viewerId) return true
    return when (visibility) {
        Visibility.PUBLIC -> true
        Visibility.FOLLOWERS -> authorId in followedAuthorIds
        Visibility.GROUP -> trailId in joinedTrailIds
    }
}
