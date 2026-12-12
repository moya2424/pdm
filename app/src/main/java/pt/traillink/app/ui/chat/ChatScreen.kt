package pt.traillink.app.ui.chat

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.Member
import pt.traillink.app.domain.model.Message
import pt.traillink.app.domain.model.Permission
import pt.traillink.app.domain.model.User
import pt.traillink.app.ui.components.Avatar
import pt.traillink.app.ui.components.EmptyPane
import pt.traillink.app.ui.components.ErrorPane
import pt.traillink.app.ui.components.InfoBanner
import pt.traillink.app.ui.components.LoadingPane
import pt.traillink.app.ui.components.LocalNotify
import pt.traillink.app.ui.components.PermissionTag
import pt.traillink.app.ui.components.Tag
import pt.traillink.app.ui.components.TrailImage
import pt.traillink.app.util.formattedDate
import pt.traillink.app.util.formattedDateTime

@Composable
fun ChatScreen(
    repository: TrailLinkRepository,
    trailId: String,
    onBack: () -> Unit,
    onOpenTrail: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
    onRequireAuth: () -> Unit,
) {
    val viewModel: ChatViewModel = viewModel(
        key = "chat-$trailId",
        factory = ChatViewModel.factory(repository, trailId),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val session by repository.session.collectAsStateWithLifecycle()
    val notify = LocalNotify.current
    val listState = rememberLazyListState()
    var text by remember { mutableStateOf("") }
    var membersOpen by remember { mutableStateOf(false) }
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
    LaunchedEffect(Unit) {
        while (true) {
            delay(7_000)
            viewModel.refresh()
        }
    }
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        ChatTopBar(
            title = state.trail?.name ?: "Grupo do trilho",
            coverUrl = state.trail?.coverUrl,
            memberCount = state.conversation?.members?.size ?: 0,
            permission = state.conversation?.permission ?: Permission.OPEN,
            onBack = onBack,
            onMembers = { membersOpen = true },
            onOpenTrail = { onOpenTrail(trailId) },
        )

        when {
            state.currentUser == null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                    Text("Este grupo é privado", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Entra na tua conta para conversar com as pessoas deste trilho.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(onClick = onRequireAuth) { Text("Entrar ou criar conta") }
                }
            }

            state.loading -> LoadingPane(message = "A abrir a conversa…")
            state.error != null && state.conversation == null -> ErrorPane(
                message = state.error.orEmpty(),
                onRetry = { viewModel.load() },
            )

            state.conversation != null -> {
                if (!state.isMember) {
                    EmptyPane(
                        icon = Icons.Rounded.Groups,
                        title = "Ainda não estás no grupo",
                        body = "Entra na conversa para acompanhar os planos deste trilho.",
                        actionLabel = if (state.actionBusy) null else "Entrar no grupo",
                        onAction = viewModel::join,
                    )
                } else {
                    if (state.sending) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state.messages.isEmpty()) {
                            item {
                                EmptyPane(
                                    icon = Icons.Rounded.Groups,
                                    title = "Começa a conversa",
                                    body = "Combina o ponto de encontro, o horário ou o que levar. O grupo é só de quem vai.",
                                )
                            }
                        }
                        itemsIndexed(state.messages, key = { _, message -> message.id }) { index, message ->
                            val previous = state.messages.getOrNull(index - 1)
                            if (previous == null ||
                                formattedDate(previous.createdAt) != formattedDate(message.createdAt)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Tag(text = formattedDate(message.createdAt))
                                }
                            }
                            MessageBubble(
                                message = message,
                                own = message.authorId == state.currentUser?.id,
                                author = state.users[message.authorId],
                                onOpenAuthor = { onOpenPerson(message.authorId) },
                            )
                        }
                    }

                    if (!state.canPost) {
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            InfoBanner(
                                text = "Modo anúncios: só o criador do grupo pode publicar. Podes continuar a ler tudo.",
                                icon = Icons.Rounded.Lock,
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .imePadding()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = text,
                                onValueChange = { text = it.take(1000) },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text("Mensagem para o grupo…") },
                                maxLines = 4,
                                shape = RoundedCornerShape(20.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            IconButton(
                                onClick = {
                                    viewModel.send(text)
                                    text = ""
                                },
                                enabled = text.isNotBlank() && !state.sending,
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                            ) {
                                if (state.sending) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Enviar mensagem",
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

    val openConversation = state.conversation
    if (membersOpen && openConversation != null) {
        MembersSheet(
            conversation = openConversation,
            members = openConversation.members,
            users = state.users,
            creator = state.isCreator,
            currentUserId = state.currentUser?.id,
            busy = state.actionBusy,
            onDismiss = { membersOpen = false },
            onAddMember = viewModel::addMember,
            onRemoveMember = viewModel::removeMember,
            onPermission = viewModel::setPermission,
        )
    }
}

@Composable
private fun ChatTopBar(
    title: String,
    coverUrl: String?,
    memberCount: Int,
    permission: Permission,
    onBack: () -> Unit,
    onMembers: () -> Unit,
    onOpenTrail: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar")
            }
            TrailImage(
                url = coverUrl,
                contentDescription = title,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "$memberCount membros",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(6.dp))
                    PermissionTag(permission)
                }
            }
            IconButton(onClick = onOpenTrail) {
                Icon(Icons.Rounded.Route, contentDescription = "Abrir trilho")
            }
            IconButton(onClick = onMembers) {
                Icon(Icons.Rounded.Groups, contentDescription = "Membros do grupo")
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: Message,
    own: Boolean,
    author: User?,
    onOpenAuthor: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (own) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!own) {
            Avatar(user = author, size = 30.dp, modifier = Modifier)
            Spacer(Modifier.width(7.dp))
        }
        Column(
            modifier = Modifier.widthIn(max = 310.dp),
            horizontalAlignment = if (own) Alignment.End else Alignment.Start,
        ) {
            if (!own) {
                Text(
                    message.authorTag,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
                )
            }
            Surface(
                color = if (own) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = if (own) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                shape = RoundedCornerShape(
                    topStart = if (own) 18.dp else 4.dp,
                    topEnd = if (own) 4.dp else 18.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 18.dp,
                ),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(message.body, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        formattedDateTime(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (own) {
                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.align(Alignment.End),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MembersSheet(
    conversation: pt.traillink.app.domain.model.Conversation,
    members: List<Member>,
    users: Map<String, User>,
    creator: Boolean,
    currentUserId: String?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onAddMember: (String) -> Unit,
    onRemoveMember: (String) -> Unit,
    onPermission: (Permission) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var inviteTag by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 18.dp),
        ) {
            Text("Membros do grupo", style = MaterialTheme.typography.headlineMedium)
            Text(
                "${members.size} pessoas neste trilho",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            if (creator) {
                Text("Quem pode publicar", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Permission.entries.forEach { permission ->
                        FilterChip(
                            selected = conversation.permission == permission,
                            onClick = { onPermission(permission) },
                            label = { Text(permission.label) },
                            enabled = !busy,
                        )
                    }
                }
                Text(
                    conversation.permission.hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = inviteTag,
                        onValueChange = { inviteTag = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("Adicionar por @utilizador") },
                        placeholder = { Text("@ana_trails") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            onAddMember(inviteTag)
                            inviteTag = ""
                        },
                        enabled = inviteTag.isNotBlank() && !busy,
                        modifier = Modifier
                            .size(46.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = "Adicionar membro")
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider()
            } else {
                InfoBanner(
                    text = "Só o criador do grupo pode adicionar membros e alterar as permissões.",
                    icon = Icons.Rounded.Lock,
                )
                Spacer(Modifier.height(10.dp))
            }
            Spacer(Modifier.height(6.dp))
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(members, key = { it.id }) { member ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(user = users[member.id], size = 40.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                member.tag,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                if (member.isCreator) "Criador do grupo" else {
                                    if (member.id == currentUserId) "Tu" else "Membro"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (member.isCreator) {
                            Tag(text = "Criador", containerColor = MaterialTheme.colorScheme.primaryContainer)
                        } else if (creator) {
                            IconButton(
                                onClick = { onRemoveMember(member.id) },
                                enabled = !busy,
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Remover ${member.tag}",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
