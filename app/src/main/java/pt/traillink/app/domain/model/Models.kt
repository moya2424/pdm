package pt.traillink.app.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Category(val label: String, val emoji: String) {
    @SerialName("hiking")
    HIKING("Caminhada", "🥾"),

    @SerialName("trail-running")
    TRAIL_RUNNING("Trail running", "🏃"),

    @SerialName("cycling")
    CYCLING("Ciclismo", "🚵"),

    @SerialName("mountaineering")
    MOUNTAINEERING("Montanhismo", "⛰️"),

    @SerialName("family")
    FAMILY("Família", "🌿");

    companion object {
        fun fromWire(value: String?): Category =
            entries.firstOrNull { it.name.equals(value?.replace('-', '_'), ignoreCase = true) } ?: HIKING
    }
}

@Serializable
enum class Difficulty(val label: String) {
    @SerialName("easy")
    EASY("Fácil"),

    @SerialName("moderate")
    MODERATE("Moderado"),

    @SerialName("hard")
    HARD("Difícil"),
}

@Serializable
enum class Permission(val label: String, val hint: String) {
    @SerialName("open")
    OPEN("Aberto", "Qualquer pessoa pode entrar e falar"),

    @SerialName("friends")
    FRIENDS("Amigos", "Pensado para círculos de amigos"),

    @SerialName("broadcast")
    BROADCAST("Anúncios", "Só o criador pode publicar"),
}

@Serializable
enum class PostType(val label: String) {
    @SerialName("story")
    STORY("Story"),

    @SerialName("photo")
    PHOTO("Foto"),

    @SerialName("note")
    NOTE("Nota"),
}

@Serializable
enum class Visibility(val label: String, val hint: String) {
    @SerialName("public")
    PUBLIC("Pública", "Todos podem ver"),

    @SerialName("followers")
    FOLLOWERS("Seguidores", "Só quem te segue vê"),

    @SerialName("group")
    GROUP("Só o grupo", "Apenas membros deste trilho"),
}

@Serializable
enum class SortOption(val wire: String, val label: String) {
    DATE("date", "Recentes"),
    RATING("rating", "Melhor avaliados"),
    VIEWS("views", "Mais vistos"),
    LIKES("likes", "Mais gostados"),
}

@Serializable
data class User(
    val id: String,
    val username: String,
    val tag: String = "@$username",
    val email: String? = null,
    val password: String? = null,
    val description: String = "",
    val avatarUrl: String? = null,
    val interests: List<String> = emptyList(),
    val followers: List<String> = emptyList(),
    val following: List<String> = emptyList(),
    val createdAt: String = "",
) {
    val initials: String
        get() = username
            .split('_', '-', ' ')
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.take(1).uppercase() }
            .ifBlank { username.take(1).uppercase() }
}

@Serializable
data class Waypoint(
    val index: Int,
    val lat: Double,
    val lng: Double,
    val label: String = "",
)

@Serializable
data class TrailStats(
    val views: Int = 0,
    val likes: Int = 0,
    val avgRating: Double = 0.0,
    val ratingCount: Int = 0,
)

@Serializable
data class Trail(
    val id: String,
    val creatorId: String,
    val name: String,
    val area: String,
    val category: Category = Category.HIKING,
    val difficulty: Difficulty = Difficulty.MODERATE,
    val description: String = "",
    val waypoints: List<Waypoint> = emptyList(),
    val distanceKm: Double = 0.0,
    val elevationGainM: Int = 0,
    val permission: Permission = Permission.OPEN,
    val createdAt: String = "",
    val stats: TrailStats = TrailStats(),
    val joiners: List<String> = emptyList(),
    val coverUrl: String = "",
) {
    fun isJoinedBy(userId: String?): Boolean = userId != null && userId in joiners
}

@Serializable
data class PostStats(
    val views: Int = 0,
    val likes: Int = 0,
)

@Serializable
data class Post(
    val id: String,
    val trailId: String,
    val authorId: String,
    val type: PostType = PostType.STORY,
    val imageUrl: String = "",
    val caption: String = "",
    val createdAt: String = "",
    val stats: PostStats = PostStats(),
    val visibility: Visibility = Visibility.PUBLIC,
)

@Serializable
data class Comment(
    val id: String,
    val postId: String,
    val authorId: String,
    val body: String,
    val createdAt: String = "",
)

@Serializable
enum class TargetType(val wire: String) {
    @SerialName("trail")
    TRAIL("trail"),

    @SerialName("post")
    POST("post"),
}

@Serializable
data class Rating(
    val id: String,
    val targetType: TargetType,
    val targetId: String,
    val userId: String,
    val stars: Int,
    val liked: Boolean = false,
    val review: String = "",
    val improvement: String = "",
    val createdAt: String = "",
)

@Serializable
data class Aggregate(
    val avg: Double = 0.0,
    val count: Int = 0,
    val likes: Int = 0,
)

@Serializable
data class RateResponse(
    val rating: Rating,
    val aggregate: Aggregate,
)

@Serializable
data class ReviewSummary(
    val avg: Double = 0.0,
    val count: Int = 0,
    val likes: Int = 0,
    val reviews: List<Rating> = emptyList(),
)

@Serializable
data class MyRatingResponse(
    val rating: Rating? = null,
)

@Serializable
data class FavouriteList(
    val id: String,
    val ownerId: String,
    val name: String,
    val trailIds: List<String> = emptyList(),
)

@Serializable
data class Member(
    val id: String,
    val tag: String,
    val role: String = "member",
) {
    val isCreator: Boolean get() = role == "creator"
}

@Serializable
data class Message(
    val id: String,
    val authorId: String,
    val authorTag: String,
    val body: String,
    val createdAt: String = "",
)

@Serializable
data class Conversation(
    val id: String,
    val trailId: String,
    val creatorId: String,
    val permission: Permission = Permission.OPEN,
    val members: List<Member> = emptyList(),
    val messages: List<Message> = emptyList(),
)

@Serializable
data class AppNotification(
    val id: String,
    val userId: String,
    val type: String,
    val title: String,
    val body: String = "",
    val read: Boolean = false,
    val createdAt: String = "",
)

@Serializable
data class UserStats(
    val userId: String,
    val publishedCount: Int = 0,
    val totalViews: Int = 0,
    val totalComments: Int = 0,
    val totalLikes: Int = 0,
    val avgRating: Double = 0.0,
    val ratingHistogram: Map<String, Int> = emptyMap(),
    val activityByMonth: Map<String, Int> = emptyMap(),
)

@Serializable
data class AuthResponse(
    val token: String,
    val user: User,
)

@Serializable
data class LoginRequest(
    val username: String,
    val password: String,
)

@Serializable
data class RegisterRequest(
    val username: String,
    val email: String,
    val password: String,
    val description: String = "",
)

@Serializable
data class UpdateProfileRequest(
    val description: String,
    val interests: List<String>,
)

@Serializable
data class CreateTrailRequest(
    val name: String,
    val area: String,
    val category: Category,
    val difficulty: Difficulty,
    val description: String,
    val waypoints: List<Waypoint>,
    val permission: Permission,
    val elevationGainM: Int = 0,
    val coverUrl: String = "",
)

@Serializable
data class CreatePostRequest(
    val trailId: String,
    val type: PostType,
    val imageUrl: String,
    val caption: String,
    val visibility: Visibility,
)

@Serializable
data class CommentRequest(val body: String)

@Serializable
data class RateRequest(
    val targetType: TargetType,
    val targetId: String,
    val stars: Int,
    val liked: Boolean,
    val review: String = "",
    val improvement: String = "",
)

@Serializable
data class ShareRequest(
    val targetType: TargetType,
    val targetId: String,
    val toUserId: String,
)

@Serializable
data class CreateListRequest(
    val name: String,
    val trailIds: List<String> = emptyList(),
)

@Serializable
data class AddToListRequest(val trailId: String)

@Serializable
data class SetPermissionRequest(val permission: Permission)

@Serializable
data class JoinConversationRequest(val tag: String)

@Serializable
data class AddMemberRequest(val tag: String, val userId: String)

@Serializable
data class SendMessageRequest(val body: String)

@Serializable
data class CreateNotificationRequest(
    val userId: String,
    val type: String,
    val title: String,
    val body: String,
)

@Serializable
data class ApiError(val error: String? = null, val message: String? = null)

/** Common acknowledgement returned by follow/unfollow and share endpoints. */
@Serializable
data class OkResponse(val ok: Boolean = false)

@Serializable
data class HealthResponse(
    val status: String = "",
    val services: List<String> = emptyList(),
)

@Serializable
data class SeedBundle(
    val users: List<User> = emptyList(),
    val trails: List<Trail> = emptyList(),
    val posts: List<Post> = emptyList(),
    val comments: List<Comment> = emptyList(),
    val ratings: List<Rating> = emptyList(),
    val lists: List<FavouriteList> = emptyList(),
    val conversations: List<Conversation> = emptyList(),
    val notifications: List<AppNotification> = emptyList(),
    val stats: List<UserStats> = emptyList(),
)

data class TrailQuery(
    val q: String = "",
    val category: Category? = null,
    val area: String = "",
    val sort: SortOption = SortOption.DATE,
    val lat: Double? = null,
    val lng: Double? = null,
    val radiusKm: Double = 40.0,
)

data class Session(
    val token: String,
    val user: User,
)

data class UserSearchResult(
    val user: User,
    val isFollowing: Boolean,
)
