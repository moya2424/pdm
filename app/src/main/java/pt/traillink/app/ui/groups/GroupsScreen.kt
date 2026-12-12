package pt.traillink.app.ui.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.Conversation
import pt.traillink.app.domain.model.Permission
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.ui.components.AppBrandBar
import pt.traillink.app.ui.components.EmptyPane
import pt.traillink.app.ui.components.ErrorPane
import pt.traillink.app.ui.components.LoadingPane
import pt.traillink.app.ui.components.LocalNotify
import pt.traillink.app.ui.components.OfflineNotice
import pt.traillink.app.ui.components.PageHeading
import pt.traillink.app.ui.components.PermissionTag
import pt.traillink.app.ui.components.SectionHeader
import pt.traillink.app.ui.components.TrailImage
import pt.traillink.app.ui.components.VisitorGate
import pt.traillink.app.util.formatCompact
import pt.traillink.app.util.relativeTime

@Composable
fun GroupsScreen(
    repository: TrailLinkRepository,
    unreadCount: Int,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenTrail: (String) -> Unit,
    onRequireAuth: () -> Unit,
    onExplore: () -> Unit,
) {
    val viewModel: GroupsViewModel = viewModel(factory = GroupsViewModel.factory(repository))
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            AppBrandBar(
                unreadCount = unreadCount,
                onNotifications = onOpenNotifications,
                onSettings = onOpenSettings,
                settingsIcon = Icons.Rounded.Settings,
            )
        }
        item {
            PageHeading(
                eyebrow = "ENTRE CAMINHANTES",
                title = "Grupos",
                subtitle = "Combina detalhes, combina horários e combina o próximo passo.",
            )
        }

        if (state.currentUser == null) {
            item {
                VisitorGate(
                    title = "Os grupos são para membros",
                    body = "Entra na tua conta para veres as conversas dos trilhos em que participas e combinares a caminhada.",
                    onLogin = onRequireAuth,
                )
            }
        } else {
            item { OfflineNotice(visible = state.fromCache) }
            if (state.refreshing) {
                item {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    )
                }
            }
            when {
                state.loading -> item { LoadingPane(message = "A abrir os teus grupos…") }
                state.error != null && state.conversations.isEmpty() -> {
                    item { ErrorPane(state.error.orEmpty(), onRetry = { viewModel.load() }) }
                }
                state.sortedConversations.isEmpty() -> {
                    item {
                        EmptyPane(
                            icon = Icons.Rounded.Groups,
                            title = "Ainda não tens grupos",
                            body = "Junta-te a um trilho na aba Explorar. O grupo de conversa desse trilho aparece aqui automaticamente.",
                            actionLabel = "Explorar trilhos",
                            onAction = onExplore,
                        )
                    }
                }
                else -> {
                    item {
                        SectionHeader(
                            title = "As tuas conversas",
                            icon = Icons.Rounded.ChatBubbleOutline,
                            action = "Atualizar",
                            onAction = { viewModel.load() },
                        )
                    }
                    items(state.sortedConversations, key = { it.id }) { conversation ->
                        val trail = state.trails[conversation.trailId]
                        GroupCard(
                            conversation = conversation,
                            trail = trail,
                            onOpen = { onOpenChat(conversation.trailId) },
                            onOpenTrail = trail?.let {
                                { onOpenTrail(it.id) }
                            },
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupCard(
    conversation: Conversation,
    trail: Trail?,
    onOpen: () -> Unit,
    onOpenTrail: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val last = conversation.messages.maxByOrNull { it.createdAt }
    Card(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrailImage(
                url = trail?.coverUrl,
                contentDescription = trail?.name,
                modifier = Modifier
                    .size(82.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        trail?.name ?: "Grupo de trilho",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    PermissionTag(conversation.permission)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "${conversation.members.size} membros · ${formatCompact(conversation.messages.size)} mensagens",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(7.dp))
                Text(
                    if (last == null) {
                        "Ainda sem mensagens. Diz olá ao grupo."
                    } else {
                        "${last.authorTag}: ${last.body}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (last != null) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        relativeTime(last.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp),
                )
                if (onOpenTrail != null) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = onOpenTrail,
                        contentPadding = PaddingValues(horizontal = 4.dp),
                    ) {
                        Text("Trilho", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
