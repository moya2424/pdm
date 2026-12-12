package pt.traillink.app.ui.chat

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
import pt.traillink.app.domain.model.Conversation
import pt.traillink.app.domain.model.Message
import pt.traillink.app.domain.model.Permission
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.User

data class ChatUiState(
    val loading: Boolean = true,
    val conversation: Conversation? = null,
    val trail: Trail? = null,
    val users: Map<String, User> = emptyMap(),
    val currentUser: User? = null,
    val fromCache: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val sending: Boolean = false,
    val actionBusy: Boolean = false,
) {
    val isMember: Boolean
        get() = conversation?.members?.any { it.id == currentUser?.id } == true
    val isCreator: Boolean
        get() = conversation?.creatorId == currentUser?.id
    val canPost: Boolean
        get() = isMember &&
            (conversation?.permission != Permission.BROADCAST || isCreator)
    val messages: List<Message>
        get() = conversation?.messages.orEmpty().sortedBy { it.createdAt }
}

class ChatViewModel(
    private val repository: TrailLinkRepository,
    private val trailId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(ChatUiState(currentUser = repository.currentUser))
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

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
                    loading = it.conversation == null,
                    error = null,
                    currentUser = repository.currentUser,
                )
            }
            val conversationResult = repository.getConversation(trailId)
            if (conversationResult is LoadResult.Error) {
                _state.update {
                    it.copy(loading = false, error = conversationResult.message)
                }
                return@launch
            }
            val conversation = (conversationResult as LoadResult.Success).data
            coroutineScope {
                val trailDeferred = async { repository.getTrail(trailId) }
                val userIds = conversation.members.map { member -> member.id } +
                    conversation.messages.map { message -> message.authorId }
                val usersDeferred = async { repository.getUsersByIds(userIds) }
                val trail = (trailDeferred.await() as? LoadResult.Success)?.data
                val users = (usersDeferred.await() as? LoadResult.Success)?.data.orEmpty()
                _state.update {
                    it.copy(
                        loading = false,
                        conversation = conversation,
                        trail = trail,
                        users = users.associateBy { user -> user.id },
                        currentUser = repository.currentUser,
                        fromCache = conversationResult.fromCache,
                        error = null,
                    )
                }
            }
        }
    }

    /** Silent refresh used by the polling loop while the chat is visible. */
    fun refresh() {
        if (_state.value.currentUser == null || _state.value.sending) return
        viewModelScope.launch {
            val result = repository.getConversation(trailId)
            if (result is LoadResult.Success) {
                _state.update { it.copy(conversation = result.data) }
            }
        }
    }

    fun send(body: String) {
        val text = body.trim()
        val conversation = _state.value.conversation ?: return
        if (text.isBlank() || _state.value.sending) return
        if (!_state.value.canPost) {
            _state.update {
                it.copy(
                    message = if (!it.isMember) {
                        "Entra no grupo para participar."
                    } else {
                        "Só o criador pode publicar neste grupo (modo anúncios)."
                    },
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(sending = true, message = null) }
            when (val result = repository.sendMessage(conversation.id, text)) {
                is ActionResult.Ok -> _state.update {
                    it.copy(sending = false, conversation = result.data)
                }
                is ActionResult.Error -> _state.update {
                    it.copy(sending = false, message = result.message)
                }
            }
        }
    }

    fun join() {
        val conversation = _state.value.conversation ?: return
        val me = repository.currentUser ?: return
        if (_state.value.actionBusy) return
        viewModelScope.launch {
            _state.update { it.copy(actionBusy = true, message = null) }
            when (val result = repository.joinConversation(conversation.id, me.tag)) {
                is ActionResult.Ok -> _state.update {
                    it.copy(actionBusy = false, conversation = result.data)
                }
                is ActionResult.Error -> _state.update {
                    it.copy(actionBusy = false, message = result.message)
                }
            }
        }
    }

    fun addMember(tag: String) {
        val conversation = _state.value.conversation ?: return
        val clean = tag.trim()
        if (clean.isBlank() || _state.value.actionBusy) return
        viewModelScope.launch {
            _state.update { it.copy(actionBusy = true, message = null) }
            when (val result = repository.addMember(conversation.id, clean)) {
                is ActionResult.Ok -> _state.update {
                    it.copy(
                        actionBusy = false,
                        conversation = result.data,
                        message = "Membro adicionado ao grupo.",
                    )
                }
                is ActionResult.Error -> _state.update {
                    it.copy(actionBusy = false, message = result.message)
                }
            }
        }
    }

    fun removeMember(memberId: String) {
        val conversation = _state.value.conversation ?: return
        if (_state.value.actionBusy) return
        viewModelScope.launch {
            _state.update { it.copy(actionBusy = true, message = null) }
            when (val result = repository.removeMember(conversation.id, memberId)) {
                is ActionResult.Ok -> _state.update {
                    it.copy(
                        actionBusy = false,
                        conversation = result.data,
                        message = "Membro removido do grupo.",
                    )
                }
                is ActionResult.Error -> _state.update {
                    it.copy(actionBusy = false, message = result.message)
                }
            }
        }
    }

    fun setPermission(permission: Permission) {
        val conversation = _state.value.conversation ?: return
        if (_state.value.actionBusy) return
        viewModelScope.launch {
            _state.update { it.copy(actionBusy = true, message = null) }
            when (val result = repository.setConversationPermission(conversation.id, permission)) {
                is ActionResult.Ok -> _state.update {
                    it.copy(
                        actionBusy = false,
                        conversation = result.data,
                        message = "Permissões do grupo atualizadas.",
                    )
                }
                is ActionResult.Error -> _state.update {
                    it.copy(actionBusy = false, message = result.message)
                }
            }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    companion object {
        fun factory(repository: TrailLinkRepository, trailId: String) = viewModelFactory {
            initializer { ChatViewModel(repository, trailId) }
        }
    }
}
