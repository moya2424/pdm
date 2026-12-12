package pt.traillink.app.ui.profile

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
import pt.traillink.app.domain.model.FavouriteList
import pt.traillink.app.domain.model.Post
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.User
import pt.traillink.app.domain.model.UserStats

enum class ProfileTab(val label: String) {
    TRAILS("Trilhos"),
    MOMENTS("Momentos"),
    LISTS("Listas"),
}

data class ProfileUiState(
    val userId: String = "",
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val profile: User? = null,
    val stats: UserStats = UserStats(""),
    val trails: List<Trail> = emptyList(),
    val posts: List<Post> = emptyList(),
    val lists: List<FavouriteList> = emptyList(),
    val trailsById: Map<String, Trail> = emptyMap(),
    val currentUser: User? = null,
    val followBusy: Boolean = false,
    val savingProfile: Boolean = false,
    val profileSaved: Boolean = false,
    val fromCache: Boolean = false,
    val error: String? = null,
    val message: String? = null,
) {
    val isSelf: Boolean get() = currentUser != null && currentUser.id == userId
    val isFollowing: Boolean get() = currentUser?.following?.contains(userId) == true
    val ratingAverage: Double
        get() {
            if (stats.avgRating > 0) return stats.avgRating
            val rated = trails.map { it.stats.avgRating }.filter { it > 0 }
            return if (rated.isEmpty()) 0.0 else rated.average()
        }
    val totalViews: Int get() = if (stats.totalViews > 0) stats.totalViews else trails.sumOf { it.stats.views } + posts.sumOf { it.stats.views }
    val totalLikes: Int get() = if (stats.totalLikes > 0) stats.totalLikes else trails.sumOf { it.stats.likes } + posts.sumOf { it.stats.likes }
    val publishedCount: Int get() = if (stats.publishedCount > 0) stats.publishedCount else trails.size + posts.size
}

class ProfileViewModel(
    private val repository: TrailLinkRepository,
    private val userId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(
        ProfileUiState(userId = userId, currentUser = repository.currentUser),
    )
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

    init {
        load()
        // Reload when changes made offline reach the server.
        viewModelScope.launch { repository.syncEvents.collect { load() } }
    }

    fun load() {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = it.profile == null,
                    refreshing = it.profile != null,
                    error = null,
                    currentUser = repository.currentUser,
                )
            }
            val profileResult = repository.getUser(userId)
            if (profileResult is LoadResult.Error) {
                _state.update {
                    it.copy(loading = false, refreshing = false, error = profileResult.message)
                }
                return@launch
            }
            val profile = (profileResult as LoadResult.Success).data

            coroutineScope {
                val statsDeferred = async { repository.getStats(userId) }
                val trailsDeferred = async { repository.getAllTrails() }
                val postsDeferred = async { repository.getUserPosts(userId) }
                val listsDeferred = async { repository.getLists(userId) }

                val stats = (statsDeferred.await() as? LoadResult.Success)?.data
                    ?: UserStats(userId)
                val trails = (trailsDeferred.await() as? LoadResult.Success)?.data.orEmpty()
                val posts = (postsDeferred.await() as? LoadResult.Success)?.data.orEmpty()
                val lists = (listsDeferred.await() as? LoadResult.Success)?.data.orEmpty()

                _state.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        profile = profile,
                        stats = stats,
                        trails = trails.filter { trail -> trail.creatorId == userId },
                        posts = posts,
                        lists = lists,
                        trailsById = trails.associateBy { trail -> trail.id },
                        currentUser = repository.currentUser,
                        fromCache = profileResult.fromCache,
                        error = null,
                    )
                }
            }
        }
    }

    fun toggleFollow() {
        val me = repository.currentUser ?: run {
            _state.update { it.copy(message = "Inicia sessão para seguir esta pessoa.") }
            return
        }
        val profile = _state.value.profile ?: return
        if (profile.id == me.id || _state.value.followBusy) return
        val unfollow = _state.value.isFollowing
        viewModelScope.launch {
            _state.update { it.copy(followBusy = true, message = null) }
            when (val result = repository.follow(profile.id, unfollow = unfollow)) {
                is ActionResult.Ok -> _state.update { current ->
                    current.copy(
                        followBusy = false,
                        currentUser = repository.currentUser,
                        profile = current.profile?.copy(
                            followers = if (unfollow) {
                                current.profile.followers - me.id
                            } else {
                                current.profile.followers + me.id
                            },
                        ),
                        message = if (unfollow) {
                            "Deixaste de seguir ${profile.tag}."
                        } else {
                            "Estás a seguir ${profile.tag}."
                        },
                    )
                }
                is ActionResult.Error -> _state.update {
                    it.copy(followBusy = false, message = result.message)
                }
            }
        }
    }

    fun updateProfile(description: String, interests: String) {
        if (_state.value.savingProfile) return
        val interestList = interests
            .split(',', ';', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        viewModelScope.launch {
            _state.update { it.copy(savingProfile = true, message = null) }
            when (val result = repository.updateProfile(description, interestList)) {
                is ActionResult.Ok -> _state.update {
                    it.copy(
                        savingProfile = false,
                        profileSaved = true,
                        profile = result.data,
                        currentUser = repository.currentUser,
                        message = "Perfil atualizado.",
                    )
                }
                is ActionResult.Error -> _state.update {
                    it.copy(savingProfile = false, message = result.message)
                }
            }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }
    fun consumeProfileSaved() = _state.update { it.copy(profileSaved = false) }

    companion object {
        fun factory(repository: TrailLinkRepository, userId: String) = viewModelFactory {
            initializer { ProfileViewModel(repository, userId) }
        }
    }
}
