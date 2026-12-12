package pt.traillink.app.ui.feed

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.PostType
import pt.traillink.app.domain.model.TargetType
import pt.traillink.app.ui.components.AppBrandBar
import pt.traillink.app.ui.components.EmptyPane
import pt.traillink.app.ui.components.ErrorPane
import pt.traillink.app.ui.components.LoadingPane
import pt.traillink.app.ui.components.LocalNotify
import pt.traillink.app.ui.components.OfflineNotice
import pt.traillink.app.ui.components.PageHeading
import pt.traillink.app.ui.components.PostCard
import pt.traillink.app.ui.components.SectionHeader
import pt.traillink.app.ui.components.ShareSheet

@Composable
fun FeedScreen(
    repository: TrailLinkRepository,
    unreadCount: Int,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenTrail: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
    onRequireAuth: () -> Unit,
    onCreatePost: (String?) -> Unit,
) {
    val viewModel: FeedViewModel = viewModel(factory = FeedViewModel.factory(repository))
    val state by viewModel.state.collectAsStateWithLifecycle()
    val session by repository.session.collectAsStateWithLifecycle()
    val notify = LocalNotify.current
    var shareTarget by remember { mutableStateOf<Pair<TargetType, String>?>(null) }
    var seenUserId by remember { mutableStateOf(repository.currentUserId()) }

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
                eyebrow = "A COMUNIDADE",
                title = "Momentos",
                subtitle = "Fotos, notas e histórias de quem caminha por aí.",
            )
        }
        if (state.currentUser == null) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            "Estás a ver os momentos públicos. Entra para seguir pessoas e publicar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRequireAuth) { Text("Entrar") }
                    }
                }
            }
        }
        item {
            Surface(
                onClick = {
                    if (state.currentUser == null) onRequireAuth() else onCreatePost(null)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(20.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.AddAPhoto,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Partilhar um momento",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "Usa a câmara ou escolhe uma foto da caminhada.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        )
                    }
                    Text(
                        "Publicar",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FeedModeSwitch(
                    mode = state.mode,
                    onChange = viewModel::setMode,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                IconButton(onClick = { viewModel.load() }, enabled = !state.refreshing) {
                    if (state.refreshing) {
                        CircularProgressIndicator(Modifier.size(19.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Atualizar")
                    }
                }
            }
        }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = state.type == null,
                        onClick = { viewModel.setType(null) },
                        label = { Text("Tudo") },
                    )
                }
                items(PostType.entries) { type ->
                    FilterChip(
                        selected = state.type == type,
                        onClick = {
                            viewModel.setType(if (state.type == type) null else type)
                        },
                        label = { Text(type.label) },
                    )
                }
            }
        }
        item { OfflineNotice(visible = state.fromCache) }
        if (state.refreshing && state.posts.isNotEmpty()) {
            item {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                )
            }
        }

        when {
            state.loading -> item { LoadingPane(message = "A juntar os momentos…") }
            state.error != null && state.posts.isEmpty() -> {
                item {
                    ErrorPane(state.error.orEmpty(), onRetry = { viewModel.load() })
                }
            }
            state.visiblePosts.isEmpty() -> {
                item {
                    EmptyPane(
                        icon = Icons.Rounded.PhotoLibrary,
                        title = "Sem momentos para mostrar",
                        body = "Segue mais pessoas ou muda o filtro para descobrir novas caminhadas.",
                        actionLabel = when {
                            state.currentUser == null -> "Entrar"
                            state.mode != FeedMode.ALL -> "Ver tudo"
                            else -> "Criar o primeiro momento"
                        },
                        onAction = when {
                            state.currentUser == null -> onRequireAuth
                            state.mode != FeedMode.ALL -> ({ viewModel.setMode(FeedMode.ALL) })
                            else -> ({ onCreatePost(null) })
                        },
                    )
                }
            }
            else -> {
                item {
                    SectionHeader(
                        title = when (state.mode) {
                            FeedMode.FOR_YOU -> "Escolhido para ti"
                            FeedMode.FOLLOWING -> "De quem segues"
                            FeedMode.ALL -> "Toda a comunidade"
                        },
                        action = "${state.visiblePosts.size}",
                    )
                }
                items(state.visiblePosts, key = { it.id }) { post ->
                    PostCard(
                        post = post,
                        author = state.users[post.authorId],
                        trail = state.trails[post.trailId],
                        liked = post.id in state.likedPosts,
                        likeBusy = post.id in state.likeBusy,
                        onOpen = { onOpenPost(post.id) },
                        onToggleLike = { viewModel.toggleLike(post) },
                        onComment = { onOpenPost(post.id) },
                        onShare = {
                            if (state.currentUser == null) onRequireAuth()
                            else shareTarget = TargetType.POST to post.id
                        },
                        onOpenAuthor = { onOpenPerson(post.authorId) },
                        onMore = { onOpenTrail(post.trailId) },
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            }
        }
    }

    shareTarget?.let { (type, id) ->
        ShareSheet(
            repository = repository,
            targetType = type,
            targetId = id,
            onDismiss = { shareTarget = null },
        )
    }
}

@Composable
private fun FeedModeSwitch(
    mode: FeedMode,
    onChange: (FeedMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(Modifier.padding(4.dp)) {
            FeedMode.entries.forEach { option ->
                Surface(
                    onClick = { onChange(option) },
                    modifier = Modifier.weight(1f),
                    color = if (option == mode) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    shape = RoundedCornerShape(11.dp),
                ) {
                    Text(
                        option.label,
                        modifier = Modifier.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (option == mode) FontWeight.Bold else FontWeight.Medium,
                        color = if (option == mode) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
