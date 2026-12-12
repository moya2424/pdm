package pt.traillink.app.ui.postdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.TargetType
import pt.traillink.app.ui.components.Avatar
import pt.traillink.app.ui.components.EmptyPane
import pt.traillink.app.ui.components.ErrorPane
import pt.traillink.app.ui.components.LoadingPane
import pt.traillink.app.ui.components.LocalNotify
import pt.traillink.app.ui.components.OfflineNotice
import pt.traillink.app.ui.components.PostCard
import pt.traillink.app.ui.components.SectionHeader
import pt.traillink.app.ui.components.ShareSheet
import pt.traillink.app.util.relativeTime

@Composable
fun PostDetailScreen(
    repository: TrailLinkRepository,
    postId: String,
    onBack: () -> Unit,
    onOpenPerson: (String) -> Unit,
    onOpenTrail: (String) -> Unit,
    onRequireAuth: () -> Unit,
) {
    val viewModel: PostDetailViewModel = viewModel(
        key = "post-detail-$postId",
        factory = PostDetailViewModel.factory(repository, postId),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notify = LocalNotify.current
    var commentText by remember { mutableStateOf("") }
    var shareOpen by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(state.message) {
        state.message?.let {
            notify(it)
            viewModel.consumeMessage()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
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
            Column {
                Text("Momento", style = MaterialTheme.typography.titleLarge)
                Text(
                    "CONVERSA DA COMUNIDADE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        when {
            state.loading -> LoadingPane(message = "A abrir o momento…")
            state.error != null && state.post == null -> ErrorPane(
                state.error.orEmpty(),
                onRetry = { viewModel.load() },
            )
            state.post != null -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        OfflineNotice(
                            visible = state.fromCache,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    item {
                        val post = state.post ?: return@item
                        PostCard(
                            post = post,
                            author = state.author,
                            trail = state.trail,
                            liked = state.liked,
                            likeBusy = state.likeBusy,
                            onOpen = {},
                            onToggleLike = {
                                if (state.currentUser == null) onRequireAuth() else viewModel.toggleLike()
                            },
                            onComment = {
                                focusRequester.requestFocus()
                                keyboard?.show()
                            },
                            onShare = {
                                if (state.currentUser == null) onRequireAuth() else shareOpen = true
                            },
                            onOpenAuthor = {
                                state.post?.authorId?.let(onOpenPerson)
                            },
                            onMore = {
                                state.post?.trailId?.let(onOpenTrail)
                            },
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    item {
                        SectionHeader(
                            title = "Comentários",
                            action = "${state.comments.size}",
                            icon = Icons.Rounded.ChatBubbleOutline,
                        )
                    }
                    if (state.comments.isEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(18.dp),
                            ) {
                                Text(
                                    "Ainda não há comentários. Diz alguma coisa sobre este momento.",
                                    modifier = Modifier.padding(16.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        items(state.comments, key = { it.id }) { comment ->
                            val author = state.users[comment.authorId]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Avatar(user = author, size = 36.dp)
                                Spacer(Modifier.width(10.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = RoundedCornerShape(
                                        topStart = 4.dp,
                                        topEnd = 16.dp,
                                        bottomEnd = 16.dp,
                                        bottomStart = 16.dp,
                                    ),
                                ) {
                                    Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                author?.username ?: "Membro TrailLink",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                relativeTime(comment.createdAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text(comment.body, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding(),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                ) {
                    if (state.currentUser == null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Entra para comentar este momento.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onRequireAuth) { Text("Entrar") }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = commentText,
                                onValueChange = { commentText = it.take(500) },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(focusRequester),
                                placeholder = { Text("Escreve um comentário…") },
                                maxLines = 3,
                                shape = RoundedCornerShape(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            IconButton(
                                onClick = {
                                    viewModel.addComment(commentText)
                                    commentText = ""
                                    keyboard?.hide()
                                },
                                enabled = commentText.isNotBlank() && !state.commentBusy,
                                modifier = Modifier
                                    .size(46.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                            ) {
                                if (state.commentBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Enviar comentário",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (shareOpen && state.post != null) {
        ShareSheet(
            repository = repository,
            targetType = TargetType.POST,
            targetId = postId,
            onDismiss = { shareOpen = false },
        )
    }
}
