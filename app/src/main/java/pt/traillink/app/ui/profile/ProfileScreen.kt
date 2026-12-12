package pt.traillink.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.FavouriteList
import pt.traillink.app.domain.model.Post
import pt.traillink.app.domain.model.TargetType
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.User
import pt.traillink.app.ui.components.AppBrandBar
import pt.traillink.app.ui.components.Avatar
import pt.traillink.app.ui.components.EmptyPane
import pt.traillink.app.ui.components.ErrorPane
import pt.traillink.app.ui.components.FollowButton
import pt.traillink.app.ui.components.LoadingPane
import pt.traillink.app.ui.components.LocalNotify
import pt.traillink.app.ui.components.OfflineNotice
import pt.traillink.app.ui.components.PostCard
import pt.traillink.app.ui.components.SectionHeader
import pt.traillink.app.ui.components.ShareSheet
import pt.traillink.app.ui.components.StarDisplay
import pt.traillink.app.ui.components.Tag
import pt.traillink.app.ui.components.TrailCard
import pt.traillink.app.ui.components.TrailImage
import pt.traillink.app.ui.components.VisitorGate
import pt.traillink.app.util.formatCompact
import pt.traillink.app.util.formattedDate
import pt.traillink.app.util.plural
import pt.traillink.app.util.ratingText
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun ProfileScreen(
    repository: TrailLinkRepository,
    userId: String,
    unreadCount: Int,
    onBack: (() -> Unit)?,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTrail: (String) -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenList: (String, String) -> Unit,
    onRequireAuth: () -> Unit,
    onExplore: () -> Unit,
) {
    val me = repository.currentUser
    val effectiveId = userId.ifBlank { me?.id.orEmpty() }
    val notify = LocalNotify.current

    if (effectiveId.isBlank()) {
        Column(Modifier.fillMaxSize()) {
            AppBrandBar(
                unreadCount = unreadCount,
                onNotifications = onOpenNotifications,
                onSettings = onOpenSettings,
                settingsIcon = Icons.Rounded.Settings,
            )
            VisitorGate(
                title = "O teu perfil começa aqui",
                body = "Entra para ver o teu histórico, as tuas estatísticas e tudo o que já partilhaste.",
                onLogin = onRequireAuth,
            )
        }
        return
    }

    val viewModel: ProfileViewModel = viewModel(
        key = "profile-$effectiveId",
        factory = ProfileViewModel.factory(repository, effectiveId),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val session by repository.session.collectAsStateWithLifecycle()
    var tab by remember(effectiveId) { mutableStateOf(ProfileTab.TRAILS) }
    var editOpen by remember { mutableStateOf(false) }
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
    LaunchedEffect(state.profileSaved) {
        if (state.profileSaved) {
            editOpen = false
            viewModel.consumeProfileSaved()
        }
    }

    val profile = state.profile
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            if (onBack != null) {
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
                    Text("Perfil", style = MaterialTheme.typography.titleLarge)
                }
            } else {
                AppBrandBar(
                    unreadCount = unreadCount,
                    onNotifications = onOpenNotifications,
                    onSettings = onOpenSettings,
                    settingsIcon = Icons.Rounded.Settings,
                )
            }
        }

        when {
            state.loading && profile == null -> item { LoadingPane(message = "A abrir o perfil…") }
            state.error != null && profile == null -> {
                item { ErrorPane(state.error.orEmpty(), onRetry = { viewModel.load() }) }
            }
            profile != null -> {
                item {
                    ProfileHero(
                        user = profile,
                        isSelf = state.isSelf,
                        isFollowing = state.isFollowing,
                        followBusy = state.followBusy,
                        published = state.publishedCount,
                        onEdit = { editOpen = true },
                        onFollow = {
                            if (state.currentUser == null) onRequireAuth() else viewModel.toggleFollow()
                        },
                    )
                }
                item { OfflineNotice(visible = state.fromCache) }
                item {
                    StatsDashboard(state)
                }
                item {
                    ProfileTabSwitch(
                        selected = tab,
                        onSelect = { tab = it },
                        trails = state.trails.size,
                        posts = state.posts.size,
                        lists = state.lists.size,
                    )
                }
                when (tab) {
                    ProfileTab.TRAILS -> {
                        if (state.trails.isEmpty()) {
                            item {
                                EmptyPane(
                                    icon = Icons.Rounded.Route,
                                    title = "Sem trilhos publicados",
                                    body = if (state.isSelf) {
                                        "Cria o primeiro trilho e mostra o caminho à comunidade."
                                    } else {
                                        "Esta pessoa ainda não publicou caminhos."
                                    },
                                    actionLabel = if (state.isSelf) "Explorar trilhos" else null,
                                    onAction = if (state.isSelf) onExplore else null,
                                )
                            }
                        } else {
                            items(state.trails, key = { "profile-trail-${it.id}" }) { trail ->
                                TrailCard(
                                    trail = trail,
                                    creator = profile,
                                    onClick = { onOpenTrail(trail.id) },
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                )
                            }
                        }
                    }

                    ProfileTab.MOMENTS -> {
                        if (state.posts.isEmpty()) {
                            item {
                                EmptyPane(
                                    icon = Icons.Rounded.PhotoLibrary,
                                    title = "Sem momentos",
                                    body = if (state.isSelf) {
                                        "Publica uma foto da tua próxima caminhada."
                                    } else {
                                        "Esta pessoa ainda não partilhou nenhum momento."
                                    },
                                )
                            }
                        } else {
                            items(state.posts, key = { "profile-post-${it.id}" }) { post ->
                                PostCard(
                                    post = post,
                                    author = profile,
                                    trail = state.trailsById[post.trailId],
                                    onOpen = { onOpenPost(post.id) },
                                    onComment = { onOpenPost(post.id) },
                                    onShare = {
                                        if (state.currentUser == null) onRequireAuth()
                                        else shareTarget = TargetType.POST to post.id
                                    },
                                    onMore = { onOpenTrail(post.trailId) },
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                )
                            }
                        }
                    }

                    ProfileTab.LISTS -> {
                        if (state.lists.isEmpty()) {
                            item {
                                EmptyPane(
                                    icon = Icons.Rounded.Bookmarks,
                                    title = "Sem listas",
                                    body = "As listas pessoais guardam trilhos com um nome escolhido por ti.",
                                    actionLabel = if (state.isSelf) "Descobrir trilhos" else null,
                                    onAction = if (state.isSelf) onExplore else null,
                                )
                            }
                        } else {
                            items(state.lists, key = { "profile-list-${it.id}" }) { list ->
                                FavouriteListCard(
                                    list = list,
                                    trails = state.trailsById,
                                    onClick = { onOpenList(list.ownerId, list.id) },
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (editOpen && profile != null) {
        EditProfileSheet(
            initialDescription = profile.description,
            initialInterests = profile.interests.joinToString(", "),
            busy = state.savingProfile,
            onDismiss = { editOpen = false },
            onSave = viewModel::updateProfile,
        )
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
private fun ProfileHero(
    user: User,
    isSelf: Boolean,
    isFollowing: Boolean,
    followBusy: Boolean,
    published: Int,
    onEdit: () -> Unit,
    onFollow: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(26.dp),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.tertiary,
                            ),
                        ),
                    ),
            ) {
                Icon(
                    Icons.Rounded.Landscape,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.15f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 22.dp)
                        .size(88.dp),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 18.dp)
                        .border(4.dp, MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
                        .clip(CircleShape),
                ) {
                    Avatar(user = user, size = 84.dp)
                }
            }
            Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            user.username,
                            style = MaterialTheme.typography.headlineMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            user.tag,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (isSelf) {
                        OutlinedButton(
                            onClick = onEdit,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Editar")
                        }
                    } else if (followBusy) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    } else {
                        FollowButton(isFollowing = isFollowing, onClick = onFollow)
                    }
                }
                if (user.description.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        user.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (user.interests.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        user.interests.forEach { interest ->
                            Tag(text = interest)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceContainer,
                            RoundedCornerShape(16.dp),
                        )
                        .padding(vertical = 10.dp),
                ) {
                    ProfileCount(user.followers.size, "seguidores", Modifier.weight(1f))
                    ProfileCount(user.following.size, "a seguir", Modifier.weight(1f))
                    ProfileCount(published, "publicações", Modifier.weight(1f))
                }
                if (user.createdAt.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Na comunidade desde ${formattedDate(user.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileCount(value: Int, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            formatCompact(value),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatsDashboard(state: ProfileUiState) {
    Column(
        modifier = Modifier.padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionHeader(
            title = if (state.isSelf) "O teu painel" else "Painel de ${state.profile?.username ?: ""}",
            icon = Icons.Rounded.Visibility,
            modifier = Modifier.padding(horizontal = 0.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(
                icon = Icons.Rounded.Route,
                value = formatCompact(state.publishedCount),
                label = "publicações",
                modifier = Modifier.weight(1f),
            )
            StatTile(
                icon = Icons.Rounded.Visibility,
                value = formatCompact(state.totalViews),
                label = "visualizações",
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(
                icon = Icons.Rounded.Favorite,
                value = formatCompact(state.totalLikes),
                label = "gostos",
                modifier = Modifier.weight(1f),
            )
            StatTile(
                icon = Icons.Rounded.ChatBubbleOutline,
                value = formatCompact(state.stats.totalComments),
                label = "comentários",
                modifier = Modifier.weight(1f),
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(20.dp),
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Classificação média", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (state.ratingAverage <= 0) {
                                "Ainda sem avaliações"
                            } else {
                                "${ratingText(state.ratingAverage)} de 5 · ${state.stats.ratingHistogram.values.sum()} avaliações"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StarDisplay(rating = state.ratingAverage, showValue = false, size = 16.dp)
                }
                if (state.stats.ratingHistogram.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    RatingHistogram(state.stats.ratingHistogram)
                }
                if (state.stats.activityByMonth.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text("Atividade por mês", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    ActivityChart(state.stats.activityByMonth)
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(17.dp),
                )
            }
            Spacer(Modifier.width(9.dp))
            Column {
                Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun RatingHistogram(histogram: Map<String, Int>) {
    val values = (5 downTo 1).associateWith { star -> histogram[star.toString()] ?: 0 }
    val max = values.values.maxOrNull()?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        values.forEach { (star, count) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "$star",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.width(10.dp),
                )
                Icon(
                    Icons.Rounded.Star,
                    contentDescription = null,
                    tint = Color(0xFFDDA63A),
                    modifier = Modifier.size(11.dp),
                )
                Spacer(Modifier.width(6.dp))
                LinearProgressIndicator(
                    progress = { count.toFloat() / max },
                    modifier = Modifier
                        .weight(1f)
                        .height(7.dp)
                        .clip(CircleShape),
                    color = Color(0xFFDDA63A),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "$count",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(18.dp),
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

@Composable
private fun ActivityChart(activity: Map<String, Int>) {
    val entries = activity.entries
        .sortedBy { it.key }
        .takeLast(6)
        .ifEmpty { return }
    val max = entries.maxOf { it.value }.coerceAtLeast(1)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        entries.forEach { (month, value) ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "$value",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .width(22.dp)
                        .fillMaxHeight(value.toFloat() / max)
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    monthLabel(month),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun monthLabel(key: String): String = runCatching {
    YearMonth.parse(key)
        .month
        .getDisplayName(TextStyle.SHORT, Locale.forLanguageTag("pt-PT"))
        .trimEnd('.')
        .uppercase(Locale.forLanguageTag("pt-PT"))
}.getOrDefault(key)

@Composable
private fun ProfileTabSwitch(
    selected: ProfileTab,
    onSelect: (ProfileTab) -> Unit,
    trails: Int,
    posts: Int,
    lists: Int,
) {
    val counts = mapOf(
        ProfileTab.TRAILS to trails,
        ProfileTab.MOMENTS to posts,
        ProfileTab.LISTS to lists,
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(Modifier.padding(4.dp)) {
            ProfileTab.entries.forEach { tab ->
                Surface(
                    onClick = { onSelect(tab) },
                    modifier = Modifier.weight(1f),
                    color = if (tab == selected) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    shape = RoundedCornerShape(11.dp),
                ) {
                    Text(
                        "${tab.label} ${counts[tab] ?: 0}",
                        modifier = Modifier.padding(vertical = 9.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (tab == selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (tab == selected) {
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

@Composable
private fun FavouriteListCard(
    list: FavouriteList,
    trails: Map<String, Trail>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(
            modifier = Modifier.padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (list.trailIds.isNotEmpty()) {
                TrailImage(
                    url = trails[list.trailIds.first()]?.coverUrl,
                    contentDescription = list.name,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Bookmarks,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(list.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${list.trailIds.size} ${plural(list.trailIds.size, "trilho guardado", "trilhos guardados")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val names = list.trailIds.mapNotNull { trails[it]?.name }.take(2)
                if (names.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        names.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditProfileSheet(
    initialDescription: String,
    initialInterests: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var description by remember { mutableStateOf(initialDescription) }
    var interests by remember { mutableStateOf(initialInterests) }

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
                .imePadding()
                .padding(bottom = 18.dp),
        ) {
            Text("Editar perfil", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Conta quem és e que caminhos gostas de procurar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(500) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Sobre ti") },
                placeholder = { Text("Ex.: Caminhadas ao fim de semana, sempre à procura de vistas abertas.") },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(15.dp),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = interests,
                onValueChange = { interests = it.take(300) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Interesses") },
                placeholder = { Text("Caminhada, Montanhismo, Família") },
                supportingText = { Text("Separa os interesses com vírgulas. O feed usa-os para personalizar sugestões.") },
                leadingIcon = { Icon(Icons.Rounded.Lightbulb, contentDescription = null) },
                shape = RoundedCornerShape(15.dp),
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onSave(description, interests) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                enabled = !busy,
                shape = RoundedCornerShape(15.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text("Guardar alterações")
                }
            }
        }
    }
}
