package pt.traillink.app.ui.traildetail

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
import pt.traillink.app.domain.model.Post
import pt.traillink.app.domain.model.Rating
import pt.traillink.app.domain.model.ReviewSummary
import pt.traillink.app.domain.model.TargetType
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.User

data class TrailDetailUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val trail: Trail? = null,
    val creator: User? = null,
    val users: Map<String, User> = emptyMap(),
    val posts: List<Post> = emptyList(),
    val reviews: ReviewSummary = ReviewSummary(),
    val myRating: Rating? = null,
    val currentUser: User? = null,
    val fromCache: Boolean = false,
    val error: String? = null,
    val joining: Boolean = false,
    val ratingBusy: Boolean = false,
    val ratingSaved: Boolean = false,
    val message: String? = null,
) {
    val isJoined: Boolean get() = trail?.isJoinedBy(currentUser?.id) == true
    val myStars: Int get() = myRating?.stars ?: 0
    val myLiked: Boolean get() = myRating?.liked ?: false
}

class TrailDetailViewModel(
    private val repository: TrailLinkRepository,
    private val trailId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(
        TrailDetailUiState(currentUser = repository.currentUser),
    )
    val state: StateFlow<TrailDetailUiState> = _state.asStateFlow()

    private var loadedForUser: String? = repository.currentUserId()

    init {
        load(initial = true)
        // Reload when changes made offline reach the server.
        viewModelScope.launch { repository.syncEvents.collect { load() } }
    }

    /** Called by the screen when the session changes (e.g. after signing in from here). */
    fun onSessionChanged() {
        val id = repository.currentUserId()
        if (id == loadedForUser) return
        loadedForUser = id
        load(initial = _state.value.trail == null)
    }

    fun load(initial: Boolean = false) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = initial || it.trail == null,
                    refreshing = !initial && it.trail != null,
                    error = null,
                    currentUser = repository.currentUser,
                )
            }
            val trailResult = repository.getTrail(trailId)
            if (trailResult is LoadResult.Error) {
                _state.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        error = trailResult.message,
                        currentUser = repository.currentUser,
                    )
                }
                return@launch
            }
            val trail = (trailResult as LoadResult.Success).data

            coroutineScope {
                val reviewsDeferred = async {
                    repository.getReviews(TargetType.TRAIL, trailId)
                }
                val myRatingDeferred = async {
                    repository.getMyRating(TargetType.TRAIL, trailId)
                }
                val postsDeferred = async { repository.getPosts(trailId) }
                val creatorDeferred = async { repository.getUser(trail.creatorId) }

                val reviews = (reviewsDeferred.await() as? LoadResult.Success)?.data
                    ?: ReviewSummary()
                val myRating = when (val result = myRatingDeferred.await()) {
                    is LoadResult.Success -> result.data
                    is LoadResult.Error -> _state.value.myRating
                }
                val postsResult = postsDeferred.await()
                val posts = (postsResult as? LoadResult.Success)?.data.orEmpty()
                // Only the people shown on this screen, not every account.
                val userIds = trail.joiners + posts.map { post -> post.authorId } +
                    reviews.reviews.map { review -> review.userId } + trail.creatorId
                val users = (repository.getUsersByIds(userIds) as? LoadResult.Success)?.data.orEmpty()
                val creator = (creatorDeferred.await() as? LoadResult.Success)?.data
                    ?: users.firstOrNull { it.id == trail.creatorId }

                _state.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        trail = trail,
                        creator = creator,
                        users = users.associateBy { user -> user.id },
                        posts = posts,
                        reviews = reviews,
                        myRating = myRating,
                        currentUser = repository.currentUser,
                        fromCache = trailResult.fromCache,
                        error = null,
                    )
                }
            }
        }
    }

    fun join(onJoined: () -> Unit = {}) {
        val me = repository.currentUser ?: run {
            _state.update { it.copy(message = "Inicia sessão para te juntares a este trilho.") }
            return
        }
        if (_state.value.joining || _state.value.isJoined) {
            if (_state.value.isJoined) onJoined()
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(joining = true, message = null) }
            when (val result = repository.joinTrail(trailId)) {
                is ActionResult.Ok -> {
                    _state.update {
                        it.copy(
                            joining = false,
                            trail = result.data,
                            currentUser = repository.currentUser,
                            message = "Estás dentro! O grupo deste trilho já está disponível.",
                        )
                    }
                    loadedForUser = me.id
                    onJoined()
                }
                is ActionResult.Error -> _state.update {
                    it.copy(joining = false, message = result.message)
                }
            }
        }
    }

    fun rate(stars: Int, liked: Boolean, review: String, improvement: String) {
        if (_state.value.ratingBusy) return
        viewModelScope.launch {
            _state.update { it.copy(ratingBusy = true, message = null) }
            when (
                val result = repository.rate(
                    targetType = TargetType.TRAIL,
                    targetId = trailId,
                    stars = stars,
                    liked = liked,
                    review = review,
                    improvement = improvement,
                )
            ) {
                is ActionResult.Ok -> {
                    val aggregate = result.data.aggregate
                    _state.update { current ->
                        current.copy(
                            ratingBusy = false,
                            ratingSaved = true,
                            myRating = result.data.rating,
                            trail = current.trail?.copy(
                                stats = current.trail.stats.copy(
                                    avgRating = aggregate.avg,
                                    ratingCount = aggregate.count,
                                    likes = aggregate.likes,
                                ),
                            ),
                            message = "Avaliação guardada. Obrigado pelo contributo!",
                        )
                    }
                    loadReviews()
                }
                is ActionResult.Error -> _state.update {
                    it.copy(ratingBusy = false, message = result.message)
                }
            }
        }
    }

    private fun loadReviews() {
        viewModelScope.launch {
            when (val result = repository.getReviews(TargetType.TRAIL, trailId)) {
                is LoadResult.Success -> _state.update { it.copy(reviews = result.data) }
                is LoadResult.Error -> Unit
            }
        }
    }

    fun consumeRatingSaved() = _state.update { it.copy(ratingSaved = false) }
    fun consumeMessage() = _state.update { it.copy(message = null) }

    companion object {
        fun factory(
            repository: TrailLinkRepository,
            trailId: String,
        ) = viewModelFactory {
            initializer { TrailDetailViewModel(repository, trailId) }
        }
    }
}
