package pt.traillink.app.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.traillink.app.data.repository.ActionResult
import pt.traillink.app.data.repository.LoadResult
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.Category
import pt.traillink.app.domain.model.Post
import pt.traillink.app.domain.model.PostType
import pt.traillink.app.domain.model.TargetType
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.User

enum class FeedMode(val label: String) {
    FOR_YOU("Para ti"),
    FOLLOWING("Seguindo"),
    ALL("Tudo"),
}

data class FeedUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val mode: FeedMode = FeedMode.FOR_YOU,
    val type: PostType? = null,
    val posts: List<Post> = emptyList(),
    val users: Map<String, User> = emptyMap(),
    val trails: Map<String, Trail> = emptyMap(),
    val likedPosts: Set<String> = emptySet(),
    val likeBusy: Set<String> = emptySet(),
    val currentUser: User? = null,
    val fromCache: Boolean = false,
    val error: String? = null,
    val message: String? = null,
) {
    private val interests: Set<Category>
        get() = currentUser?.interests.orEmpty().mapNotNull { interest ->
            Category.entries.firstOrNull {
                interest.contains(it.label, ignoreCase = true) ||
                    it.name.replace('_', ' ').contains(interest, ignoreCase = true)
            }
        }.toSet()

    val visiblePosts: List<Post>
        get() {
            val followed = currentUser?.following?.toSet().orEmpty()
            val joined = trails.values
                .filter { currentUser != null && currentUser.id in it.joiners }
                .map { it.id }
                .toSet()
            val filtered = posts
                .filter { type == null || it.type == type }
                .filter {
                    when (mode) {
                        FeedMode.ALL -> true
                        FeedMode.FOLLOWING -> it.authorId in followed || it.authorId == currentUser?.id
                        FeedMode.FOR_YOU -> {
                            currentUser == null ||
                                it.authorId in followed ||
                                it.authorId == currentUser.id ||
                                it.trailId in joined ||
                                trails[it.trailId]?.category in interests ||
                                it.visibility == pt.traillink.app.domain.model.Visibility.PUBLIC
                        }
                    }
                }
            return if (mode == FeedMode.FOR_YOU && currentUser != null) {
                filtered.sortedWith(
                    compareByDescending<Post> { post ->
                        var score = 0.0
                        if (post.authorId in followed) score += 2.0
                        if (post.authorId == currentUser.id) score += 1.7
                        if (post.trailId in joined) score += 1.2
                        if (trails[post.trailId]?.category in interests) score += 0.8
                        score + post.stats.likes / 1000.0
                    }.thenByDescending { it.createdAt },
                )
            } else {
                filtered.sortedByDescending { it.createdAt }
            }
        }
}

class FeedViewModel(private val repository: TrailLinkRepository) : ViewModel() {
    private val _state = MutableStateFlow(FeedUiState(currentUser = repository.currentUser))
    val state: StateFlow<FeedUiState> = _state.asStateFlow()

    init {
        load()
        // Reload when changes made offline reach the server.
        viewModelScope.launch { repository.syncEvents.collect { load() } }
    }

    fun load() {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = it.posts.isEmpty(),
                    refreshing = it.posts.isNotEmpty(),
                    error = null,
                    currentUser = repository.currentUser,
                )
            }
            coroutineScope {
                val postsDeferred = async { repository.getVisiblePosts() }
                val trailsDeferred = async { repository.getAllTrails() }
                val postsResult = postsDeferred.await()
                val trailsResult = trailsDeferred.await()

                // Only the authors of the posts shown (plus the current user).
                val authorIds = (postsResult as? LoadResult.Success)?.data.orEmpty().map { post -> post.authorId } +
                    listOfNotNull(repository.currentUserId())
                val users = (repository.getUsersByIds(authorIds) as? LoadResult.Success)?.data.orEmpty()
                val trails = (trailsResult as? LoadResult.Success)?.data.orEmpty()
                when (postsResult) {
                    is LoadResult.Success -> _state.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            posts = postsResult.data,
                            users = users.associateBy { user -> user.id },
                            trails = trails.associateBy { trail -> trail.id },
                            currentUser = repository.currentUser,
                            fromCache = postsResult.fromCache,
                            error = null,
                        )
                    }
                    is LoadResult.Error -> _state.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            users = users.associateBy { user -> user.id },
                            trails = trails.associateBy { trail -> trail.id },
                            currentUser = repository.currentUser,
                            error = postsResult.message,
                        )
                    }
                }
            }
        }
    }

    fun setMode(mode: FeedMode) = _state.update { it.copy(mode = mode) }

    fun setType(type: PostType?) = _state.update { it.copy(type = type) }

    fun toggleLike(post: Post) {
        if (repository.currentUser == null) {
            _state.update { it.copy(message = "Inicia sessão para gostar dos momentos da comunidade.") }
            return
        }
        if (post.id in _state.value.likeBusy) return
        val liked = post.id in _state.value.likedPosts
        viewModelScope.launch {
            _state.update { it.copy(likeBusy = it.likeBusy + post.id, message = null) }
            val result = repository.rate(
                targetType = TargetType.POST,
                targetId = post.id,
                stars = 0,
                liked = !liked,
                review = "",
                improvement = "",
            )
            when (result) {
                is ActionResult.Ok -> _state.update { current ->
                    current.copy(
                        likeBusy = current.likeBusy - post.id,
                        likedPosts = if (liked) {
                            current.likedPosts - post.id
                        } else {
                            current.likedPosts + post.id
                        },
                        posts = current.posts.map {
                            if (it.id == post.id) {
                                it.copy(stats = it.stats.copy(likes = result.data.aggregate.likes))
                            } else {
                                it
                            }
                        },
                    )
                }
                is ActionResult.Error -> _state.update {
                    it.copy(likeBusy = it.likeBusy - post.id, message = result.message)
                }
            }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    companion object {
        fun factory(repository: TrailLinkRepository) = viewModelFactory {
            initializer { FeedViewModel(repository) }
        }
    }
}
