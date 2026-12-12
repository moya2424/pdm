package pt.traillink.app.ui.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.traillink.app.data.hardware.LocationSample
import pt.traillink.app.data.hardware.LocationTracker
import pt.traillink.app.data.repository.ActionResult
import pt.traillink.app.data.repository.LoadResult
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.Category
import pt.traillink.app.domain.model.SortOption
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.TrailQuery
import pt.traillink.app.domain.model.User

enum class ExploreMode { TRAILS, PEOPLE }

data class ExploreUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val mode: ExploreMode = ExploreMode.TRAILS,
    val trails: List<Trail> = emptyList(),
    val users: List<User> = emptyList(),
    val creators: Map<String, User> = emptyMap(),
    val query: String = "",
    val category: Category? = null,
    val sort: SortOption = SortOption.DATE,
    val nearMe: Boolean = false,
    val location: LocationSample? = null,
    val currentUser: User? = null,
    val fromCache: Boolean = false,
    val error: String? = null,
    val message: String? = null,
) {
    val forYou: List<Trail>
        get() {
            val me = currentUser ?: return emptyList()
            if (query.isNotBlank() || category != null || nearMe || trails.isEmpty()) return emptyList()
            val interests = me.interests.mapNotNull { interest ->
                Category.entries.firstOrNull {
                    interest.contains(it.label, ignoreCase = true) ||
                        it.name.replace('_', ' ').contains(interest, ignoreCase = true)
                }
            }.toSet()
            return trails
                .sortedByDescending { trail ->
                    var score = trail.stats.avgRating / 5.0 * 0.4
                    if (trail.category in interests) score += 0.8
                    if (trail.creatorId in me.following) score += 0.65
                    score
                }
                .take(5)
        }

    val visiblePeople: List<User>
        get() {
            val q = query.trim()
            val me = currentUser
            return users
                .filter { me == null || it.id != me.id }
                .filter {
                    q.isBlank() ||
                        it.username.contains(q, ignoreCase = true) ||
                        it.tag.contains(q, ignoreCase = true) ||
                        it.description.contains(q, ignoreCase = true)
                }
        }
}

class ExploreViewModel(
    private val repository: TrailLinkRepository,
    private val locationTracker: LocationTracker,
) : ViewModel() {
    private val _state = MutableStateFlow(
        ExploreUiState(currentUser = repository.currentUser),
    )
    val state: StateFlow<ExploreUiState> = _state.asStateFlow()

    private var searchJob: Job? = null

    init {
        refresh(initial = true)
        // Reload when changes made offline reach the server.
        viewModelScope.launch { repository.syncEvents.collect { refresh() } }
    }

    fun refresh(initial: Boolean = false) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = initial && it.trails.isEmpty(),
                    refreshing = !initial,
                    error = null,
                    currentUser = repository.currentUser,
                )
            }
            val current = _state.value
            val query = TrailQuery(
                q = current.query,
                category = current.category,
                sort = current.sort,
                lat = if (current.nearMe) current.location?.lat else null,
                lng = if (current.nearMe) current.location?.lng else null,
                radiusKm = 80.0,
            )

            coroutineScope {
                val trailsDeferred = async { repository.getTrails(query) }
                val usersDeferred = async { repository.getUsers() }
                val trailsResult = trailsDeferred.await()
                val usersResult = usersDeferred.await()

                val users = (usersResult as? LoadResult.Success)?.data.orEmpty()
                val fromCache = trailsResult is LoadResult.Success && trailsResult.fromCache

                when (trailsResult) {
                    is LoadResult.Success -> _state.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            trails = trailsResult.data,
                            users = users,
                            creators = users.associateBy { user -> user.id },
                            currentUser = repository.currentUser,
                            fromCache = fromCache,
                            error = null,
                        )
                    }
                    is LoadResult.Error -> _state.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            users = users,
                            currentUser = repository.currentUser,
                            error = trailsResult.message,
                        )
                    }
                }
            }
        }
    }

    fun setMode(mode: ExploreMode) = _state.update { it.copy(mode = mode) }

    fun setQuery(value: String) {
        _state.update { it.copy(query = value) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(320)
            refresh()
        }
    }

    fun setCategory(category: Category?) {
        _state.update { it.copy(category = category) }
        refresh()
    }

    fun setSort(sort: SortOption) {
        _state.update { it.copy(sort = sort) }
        refresh()
    }

    fun toggleNearMe() {
        if (_state.value.nearMe) {
            _state.update { it.copy(nearMe = false, location = null) }
            refresh()
            return
        }
        viewModelScope.launch {
            if (!locationTracker.hasLocationPermission()) {
                _state.update {
                    it.copy(message = "Dá permissão de localização para usar «Perto de mim».")
                }
                return@launch
            }
            _state.update { it.copy(refreshing = true) }
            val location = locationTracker.currentLocation()
            if (location == null) {
                _state.update {
                    it.copy(
                        refreshing = false,
                        message = "Não foi possível obter a localização. Tenta ao ar livre.",
                    )
                }
                return@launch
            }
            _state.update { it.copy(nearMe = true, location = location) }
            refresh()
        }
    }

    fun toggleFollow(user: User) {
        val me = repoUser() ?: run {
            _state.update { it.copy(message = "Inicia sessão para seguir pessoas.") }
            return
        }
        if (user.id == me.id) return
        val isFollowing = user.id in me.following
        viewModelScope.launch {
            when (val result = repository.follow(user.id, unfollow = isFollowing)) {
                is ActionResult.Ok -> _state.update {
                    it.copy(
                        currentUser = repository.currentUser,
                        message = if (isFollowing) {
                            "Deixaste de seguir @${user.username}."
                        } else {
                            "Estás a seguir @${user.username}."
                        },
                    )
                }
                is ActionResult.Error -> _state.update { it.copy(message = result.message) }
            }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    private fun repoUser(): User? = repository.currentUser

    companion object {
        fun factory(
            repository: TrailLinkRepository,
            locationTracker: LocationTracker,
        ) = viewModelFactory {
            initializer { ExploreViewModel(repository, locationTracker) }
        }
    }
}
