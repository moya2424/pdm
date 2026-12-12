package pt.traillink.app.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.traillink.app.data.repository.LoadResult
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.AppNotification
import pt.traillink.app.ui.components.EmptyPane
import pt.traillink.app.ui.components.ErrorPane
import pt.traillink.app.ui.components.LoadingPane
import pt.traillink.app.ui.components.LocalNotify
import pt.traillink.app.ui.components.VisitorGate
import pt.traillink.app.util.relativeTime

data class NotificationsUiState(
    val loading: Boolean = true,
    val notifications: List<AppNotification> = emptyList(),
    val error: String? = null,
    val message: String? = null,
) {
    val unread: Int get() = notifications.count { !it.read }
}

class NotificationsViewModel(
    private val repository: TrailLinkRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(NotificationsUiState())
    val state: StateFlow<NotificationsUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        if (repository.currentUser == null) {
            _state.update { it.copy(loading = false) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = it.notifications.isEmpty(), error = null) }
            when (val result = repository.getNotifications()) {
                is LoadResult.Success -> _state.update {
                    it.copy(
                        loading = false,
                        notifications = result.data,
                        error = null,
                    )
                }
                is LoadResult.Error -> _state.update {
                    it.copy(loading = false, error = result.message)
                }
            }
        }
    }

    fun markRead(notification: AppNotification) {
        if (notification.read) return
        _state.update { current ->
            current.copy(
                notifications = current.notifications.map {
                    if (it.id == notification.id) it.copy(read = true) else it
                },
            )
        }
        viewModelScope.launch {
            when (val result = repository.markNotificationRead(notification.id)) {
                is pt.traillink.app.data.repository.ActionResult.Ok -> Unit
                is pt.traillink.app.data.repository.ActionResult.Error -> _state.update {
                    it.copy(message = result.message)
                }
            }
        }
    }

    fun markAllRead() {
        val unread = _state.value.notifications.filter { !it.read }
        if (unread.isEmpty()) return
        _state.update { current ->
            current.copy(notifications = current.notifications.map { it.copy(read = true) })
        }
        viewModelScope.launch {
            unread.forEach { notification ->
                repository.markNotificationRead(notification.id)
            }
            _state.update { it.copy(message = "Notificações marcadas como lidas.") }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    companion object {
        fun factory(repository: TrailLinkRepository) = viewModelFactory {
            initializer { NotificationsViewModel(repository) }
        }
    }
}

@Composable
fun NotificationsScreen(
    repository: TrailLinkRepository,
    onBack: () -> Unit,
    onRequireAuth: () -> Unit,
) {
    val viewModel: NotificationsViewModel = viewModel(
        factory = NotificationsViewModel.factory(repository),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val session by repository.session.collectAsStateWithLifecycle()
    val notify = LocalNotify.current
    var seenUserId = remember { repository.currentUserId() }

    LaunchedEffect(session?.user?.id) {
        val id = session?.user?.id
        if (id != seenUserId) {
            seenUserId = id
            viewModel.load()
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            notify(it)
            viewModel.consumeMessage()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar")
            }
            Column(Modifier.weight(1f)) {
                Text("Notificações", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (state.unread > 0) "${state.unread} por ler" else "Tudo em dia",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.unread > 0) {
                TextButton(onClick = viewModel::markAllRead) {
                    Text("Marcar todas")
                }
            }
        }

        when {
            repository.currentUser == null -> VisitorGate(
                title = "Entra para ver as novidades",
                body = "As notificações mostram quem interagiu contigo, mensagens dos grupos e novos momentos.",
                onLogin = onRequireAuth,
            )
            state.loading -> LoadingPane(message = "A ver o que há de novo…")
            state.error != null && state.notifications.isEmpty() -> ErrorPane(
                state.error.orEmpty(),
                onRetry = { viewModel.load() },
            )
            state.notifications.isEmpty() -> EmptyPane(
                icon = Icons.Rounded.Notifications,
                title = "Sem novidades",
                body = "Quando alguém avaliar os teus trilhos, comentar ou entrar num grupo, vês aqui.",
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.notifications, key = { it.id }) { notification ->
                    NotificationCard(
                        notification = notification,
                        onClick = { viewModel.markRead(notification) },
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationCard(
    notification: AppNotification,
    onClick: () -> Unit,
) {
    val icon: ImageVector = when (notification.type) {
        "like", "rating" -> Icons.Rounded.Star
        "comment" -> Icons.Rounded.ChatBubbleOutline
        "follow" -> Icons.Rounded.PersonAdd
        "join" -> Icons.Rounded.Groups
        "message" -> Icons.Rounded.ChatBubbleOutline
        "share" -> Icons.Rounded.Share
        "publish" -> Icons.Rounded.Publish
        else -> Icons.Rounded.Favorite
    }
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        color = if (notification.read) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        },
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = Modifier.padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (notification.read) {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (notification.read) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    },
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    notification.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (notification.read) FontWeight.Medium else FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (notification.body.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        notification.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    relativeTime(notification.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            if (!notification.read) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}
