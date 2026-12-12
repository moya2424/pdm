package pt.traillink.app.data.remote

import pt.traillink.app.domain.model.*
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface TrailLinkApi {

    // ---------- Auth & users ----------
    @POST("api/users/login")
    suspend fun login(@Body body: LoginRequest): AuthResponse

    @POST("api/users/register")
    suspend fun register(@Body body: RegisterRequest): AuthResponse

    @GET("api/users")
    suspend fun getUsers(
        @Query("q") query: String? = null,
        /** Comma-separated ids: only those users are returned. */
        @Query("ids") ids: String? = null,
    ): List<User>

    @GET("api/users/me")
    suspend fun me(): User

    @GET("api/users/{id}")
    suspend fun getUser(@Path("id") id: String): User

    @PUT("api/users/{id}")
    suspend fun updateProfile(@Path("id") id: String, @Body body: UpdateProfileRequest): User

    @POST("api/users/{id}/follow")
    suspend fun follow(@Path("id") id: String): OkResponse

    @POST("api/users/{id}/unfollow")
    suspend fun unfollow(@Path("id") id: String): OkResponse

    @GET("api/users/{id}/followers")
    suspend fun followers(@Path("id") id: String): List<String>

    @GET("api/users/{id}/following")
    suspend fun following(@Path("id") id: String): List<String>

    // ---------- Trails ----------
    @GET("api/trails")
    suspend fun getTrails(
        @Query("q") query: String? = null,
        @Query("category") category: String? = null,
        @Query("area") area: String? = null,
        @Query("sort") sort: String = "date",
        @Query("lat") lat: Double? = null,
        @Query("lng") lng: Double? = null,
        @Query("radius") radius: Double? = null,
    ): List<Trail>

    @GET("api/trails/{id}")
    suspend fun getTrail(@Path("id") id: String): Trail

    // Creations send `Idempotency-Key` (the local id): a replay after a lost response
    // returns the object created the first time instead of a duplicate.
    @POST("api/trails")
    suspend fun createTrail(
        @Body body: CreateTrailRequest,
        @Header(IDEMPOTENCY_KEY) idempotencyKey: String? = null,
    ): Trail

    @POST("api/trails/{id}/join")
    suspend fun joinTrail(@Path("id") id: String): Trail

    // ---------- Posts, comments, ratings, lists ----------
    @GET("api/posts")
    suspend fun getPosts(
        @Query("trailId") trailId: String? = null,
        @Query("sort") sort: String = "date",
    ): List<Post>

    @GET("api/posts/{id}")
    suspend fun getPost(@Path("id") id: String): Post

    @POST("api/posts")
    suspend fun createPost(
        @Body body: CreatePostRequest,
        @Header(IDEMPOTENCY_KEY) idempotencyKey: String? = null,
    ): Post

    @GET("api/posts/{id}/comments")
    suspend fun getComments(@Path("id") postId: String): List<Comment>

    @POST("api/posts/{id}/comments")
    suspend fun addComment(
        @Path("id") postId: String,
        @Body body: CommentRequest,
        @Header(IDEMPOTENCY_KEY) idempotencyKey: String? = null,
    ): Comment

    @POST("api/posts/rate")
    suspend fun rate(@Body body: RateRequest): RateResponse

    @GET("api/posts/rate/me")
    suspend fun myRating(
        @Query("targetType") targetType: String,
        @Query("targetId") targetId: String,
    ): MyRatingResponse

    @GET("api/posts/reviews")
    suspend fun reviews(
        @Query("targetType") targetType: String,
        @Query("targetId") targetId: String,
    ): ReviewSummary

    @POST("api/posts/share")
    suspend fun share(@Body body: ShareRequest): OkResponse

    @GET("api/posts/lists")
    suspend fun getLists(@Query("ownerId") ownerId: String): List<FavouriteList>

    @POST("api/posts/lists")
    suspend fun createList(
        @Body body: CreateListRequest,
        @Header(IDEMPOTENCY_KEY) idempotencyKey: String? = null,
    ): FavouriteList

    @POST("api/posts/lists/{id}/add")
    suspend fun addToList(@Path("id") listId: String, @Body body: AddToListRequest): FavouriteList

    // ---------- Chat ----------
    @GET("api/chat")
    suspend fun getConversations(): List<Conversation>

    @GET("api/chat/trail/{trailId}")
    suspend fun getConversation(@Path("trailId") trailId: String): Conversation

    @POST("api/chat/{id}/join")
    suspend fun joinConversation(@Path("id") id: String, @Body body: JoinConversationRequest): Conversation

    @POST("api/chat/{id}/messages")
    suspend fun sendMessage(
        @Path("id") id: String,
        @Body body: SendMessageRequest,
        @Header(IDEMPOTENCY_KEY) idempotencyKey: String? = null,
    ): Message

    @GET("api/chat/{id}/messages")
    suspend fun getMessages(@Path("id") id: String): List<Message>

    @POST("api/chat/{id}/members")
    suspend fun addMember(@Path("id") id: String, @Body body: AddMemberRequest): Conversation

    @DELETE("api/chat/{id}/members/{memberId}")
    suspend fun removeMember(
        @Path("id") id: String,
        @Path("memberId") memberId: String,
    ): Conversation

    @PUT("api/chat/{id}/permission")
    suspend fun setPermission(
        @Path("id") id: String,
        @Body body: SetPermissionRequest,
    ): Conversation

    // ---------- Notifications ----------
    @GET("api/notifications")
    suspend fun getNotifications(): List<AppNotification>

    @POST("api/notifications/{id}/read")
    suspend fun markNotificationRead(@Path("id") id: String): AppNotification

    // ---------- Stats ----------
    @GET("api/stats/users/{id}")
    suspend fun getStats(@Path("id") userId: String): UserStats

    @GET("health")
    suspend fun health(): HealthResponse

    companion object {
        const val IDEMPOTENCY_KEY = "Idempotency-Key"
    }
}
