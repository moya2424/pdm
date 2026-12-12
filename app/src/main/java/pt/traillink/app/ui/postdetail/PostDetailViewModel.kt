package pt.traillink.app.ui.postdetail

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
import pt.traillink.app.domain.model.Comment
import pt.traillink.app.domain.model.Post
import pt.traillink.app.domain.model.Rating
import pt.traillink.app.domain.model.TargetType
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.User

data class PostDetailUiState(
    val loading: Boolean = true,
    val post: Post? = null,
    val author: User? = null,
    val trail: Trail? = null,
    val users: Map<String, User> = emptyMap(),
    val comments: List<Comment> = emptyList(),
    val myRating: Rating? = null,
    val liked: Boolean = false,
    val likeBusy: Boolean = false,
    val commentBusy: Boolean = false,
    val currentUser: User? = null,
    val fromCache: Boolean = false,
    val error: String? = null,
    val message: String? = null,
)

class PostDetailViewModel(
    private val repository: TrailLinkRepository,
    private val postId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(PostDetailUiState(currentUser = repository.currentUser))
    val state: StateFlow<PostDetailUiState> = _state.asStateFlow()

    init {
        load()
        // Reload when changes made offline reach the server.
        viewModelScope.launch { repository.syncEvents.collect { load() } }
    }

    fun load() {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = it.post == null,
                    error = null,
                    currentUser = repository.currentUser,
                )
            }
            val postResult = repository.getPost(postId)
            if (postResult is LoadResult.Error) {
                _state.update {
                    it.copy(loading = false, error = postResult.message)
                }
                return@launch
            }
            val post = (postResult as LoadResult.Success).data

            coroutineScope {
                val commentsDeferred = async { repository.getComments(post.id) }
                val trailDeferred = async { repository.getTrail(post.trailId) }
                val ratingDeferred = async {
                    repository.getMyRating(TargetType.POST, post.id)
                }

                val comments = (commentsDeferred.await() as? LoadResult.Success)?.data.orEmpty()
                val userIds = comments.map { comment -> comment.authorId } + post.authorId
                val users = (repository.getUsersByIds(userIds) as? LoadResult.Success)?.data.orEmpty()
                val trail = (trailDeferred.await() as? LoadResult.Success)?.data
                val myRating = (ratingDeferred.await() as? LoadResult.Success)?.data

                _state.update {
                    it.copy(
                        loading = false,
                        post = post,
                        author = users.firstOrNull { user -> user.id == post.authorId },
                        trail = trail,
                        users = users.associateBy { user -> user.id },
                        comments = comments,
                        myRating = myRating,
                        liked = myRating?.liked == true,
                        currentUser = repository.currentUser,
                        fromCache = postResult.fromCache,
                        error = null,
                    )
                }
            }
        }
    }

    fun toggleLike() {
        val post = _state.value.post ?: return
        if (repository.currentUser == null) {
            _state.update { it.copy(message = "Inicia sessão para gostar deste momento.") }
            return
        }
        if (_state.value.likeBusy) return
        val liked = _state.value.liked
        val rating = _state.value.myRating
        viewModelScope.launch {
            _state.update { it.copy(likeBusy = true, message = null) }
            when (
                val result = repository.rate(
                    targetType = TargetType.POST,
                    targetId = post.id,
                    stars = rating?.stars ?: 0,
                    liked = !liked,
                    review = rating?.review.orEmpty(),
                    improvement = rating?.improvement.orEmpty(),
                )
            ) {
                is ActionResult.Ok -> _state.update { current ->
                    current.copy(
                        likeBusy = false,
                        liked = !liked,
                        myRating = result.data.rating,
                        post = current.post?.copy(
                            stats = current.post.stats.copy(likes = result.data.aggregate.likes),
                        ),
                    )
                }
                is ActionResult.Error -> _state.update {
                    it.copy(likeBusy = false, message = result.message)
                }
            }
        }
    }

    fun addComment(body: String) {
        val text = body.trim()
        if (text.isBlank() || _state.value.commentBusy) return
        val post = _state.value.post ?: return
        viewModelScope.launch {
            _state.update { it.copy(commentBusy = true, message = null) }
            when (val result = repository.addComment(post.id, text)) {
                is ActionResult.Ok -> _state.update {
                    it.copy(
                        commentBusy = false,
                        comments = it.comments + result.data,
                        message = "Comentário publicado.",
                    )
                }
                is ActionResult.Error -> _state.update {
                    it.copy(commentBusy = false, message = result.message)
                }
            }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    companion object {
        fun factory(repository: TrailLinkRepository, postId: String) = viewModelFactory {
            initializer { PostDetailViewModel(repository, postId) }
        }
    }
}
