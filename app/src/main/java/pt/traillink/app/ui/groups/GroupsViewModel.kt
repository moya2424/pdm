package pt.traillink.app.ui.groups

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
import pt.traillink.app.data.repository.LoadResult
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.Conversation
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.User

data class GroupsUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val conversations: List<Conversation> = emptyList(),
    val trails: Map<String, Trail> = emptyMap(),
    val currentUser: User? = null,
    val fromCache: Boolean = false,
    val error: String? = null,
    val message: String? = null,
) {
    val sortedConversations: List<Conversation>
        get() = conversations.sortedByDescending { conversation ->
            conversation.messages.maxOfOrNull { it.createdAt }.orEmpty()
        }
}

class GroupsViewModel(private val repository: TrailLinkRepository) : ViewModel() {
    private val _state = MutableStateFlow(GroupsUiState(currentUser = repository.currentUser))
    val state: StateFlow<GroupsUiState> = _state.asStateFlow()

    init {
        load()
        // Reload when changes made offline reach the server.
        viewModelScope.launch { repository.syncEvents.collect { load() } }
    }

    fun load() {
        if (repository.currentUser == null) {
            _state.update { it.copy(loading = false, currentUser = null) }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = it.conversations.isEmpty(),
                    refreshing = it.conversations.isNotEmpty(),
                    error = null,
                    currentUser = repository.currentUser,
                )
            }
            coroutineScope {
                val conversationsDeferred = async { repository.getConversations() }
                val trailsDeferred = async { repository.getAllTrails() }
                val conversationsResult = conversationsDeferred.await()
                val trailsResult = trailsDeferred.await()
                val trails = (trailsResult as? LoadResult.Success)?.data.orEmpty()
                when (conversationsResult) {
                    is LoadResult.Success -> _state.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            conversations = conversationsResult.data,
                            trails = trails.associateBy { trail -> trail.id },
                            currentUser = repository.currentUser,
                            fromCache = conversationsResult.fromCache,
                            error = null,
                        )
                    }
                    is LoadResult.Error -> _state.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            error = conversationsResult.message,
                            currentUser = repository.currentUser,
                        )
                    }
                }
            }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    companion object {
        fun factory(repository: TrailLinkRepository) = viewModelFactory {
            initializer { GroupsViewModel(repository) }
        }
    }
}
