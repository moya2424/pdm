package pt.traillink.app.ui.traildetail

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
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.Rating
import pt.traillink.app.domain.model.TargetType
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.User
import pt.traillink.app.domain.model.Visibility
import pt.traillink.app.ui.components.Avatar
import pt.traillink.app.ui.components.DifficultyTag
import pt.traillink.app.ui.components.ErrorPane
import pt.traillink.app.ui.components.LoadingPane
import pt.traillink.app.ui.components.LocalNotify
import pt.traillink.app.ui.components.MetricPill
import pt.traillink.app.ui.components.OfflineNotice
import pt.traillink.app.ui.components.PermissionTag
import pt.traillink.app.ui.components.PostCard
import pt.traillink.app.ui.components.SaveToListDialog
import pt.traillink.app.ui.components.SectionHeader
import pt.traillink.app.ui.components.ShareSheet
import pt.traillink.app.ui.components.StarDisplay
import pt.traillink.app.ui.components.StarPicker
import pt.traillink.app.ui.components.Tag
import pt.traillink.app.ui.components.TrailImage
import pt.traillink.app.ui.components.TrailMap
import pt.traillink.app.ui.components.UserRow
import pt.traillink.app.util.formatCompact
import pt.traillink.app.util.formatDistance
import pt.traillink.app.util.formattedDate
import pt.traillink.app.util.relativeTime
import pt.traillink.app.util.ratingText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrailDetailScreen(
    repository: TrailLinkRepository,
    trailId: String,
    onBack: () -> Unit,
    onOpenPerson: (String) -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenCreatePost: (String) -> Unit,
    onOpenPost: (String) -> Unit,
    onRequireAuth: () -> Unit,
) {
    val viewModel: TrailDetailViewModel = viewModel(
        key = "trail-detail-$trailId",
        factory = TrailDetailViewModel.factory(repository, trailId),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val session by repository.session.collectAsStateWithLifecycle()
    val notify = LocalNotify.current

    var shareTarget by remember { mutableStateOf<Pair<TargetType, String>?>(null) }
    var saveOpen by remember { mutableStateOf(false) }
    var ratingOpen by remember { mutableStateOf(false) }

    LaunchedEffect(session?.user?.id) {
        viewModel.onSessionChanged()
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            notify(it)
            viewModel.consumeMessage()
        }
    }
    LaunchedEffect(state.ratingSaved) {
        if (state.ratingSaved) {
            ratingOpen = false
            viewModel.consumeRatingSaved()
        }
    }

    val trail = state.trail
    val creator = state.creator
    when {
        state.loading && trail == null -> {
            Column(Modifier.fillMaxSize()) {
                DetailBackBar(title = "Trilho", onBack = onBack)
                LoadingPane(message = "A abrir o trilho…")
            }
        }

        state.error != null && trail == null -> {
            Column(Modifier.fillMaxSize()) {
                DetailBackBar(title = "Trilho", onBack = onBack)
                ErrorPane(state.error.orEmpty(), onRetry = { viewModel.load(initial = true) })
            }
        }

        trail != null -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    TrailHero(
                        trail = trail,
                        onBack = onBack,
                        onShare = {
                            if (state.currentUser == null) onRequireAuth()
                            else shareTarget = TargetType.TRAIL to trail.id
                        },
                        onSave = {
                            if (state.currentUser == null) onRequireAuth() else saveOpen = true
                        },
                    )
                }
                item {
                    OfflineNotice(visible = state.fromCache)
                }
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            MetricPill(Icons.Rounded.Route, formatDistance(trail.distanceKm))
                            MetricPill(Icons.Rounded.TrendingUp, "D+ ${trail.elevationGainM} m")
                            MetricPill(Icons.Rounded.Visibility, formatCompact(trail.stats.views))
                            MetricPill(Icons.Rounded.Favorite, formatCompact(trail.stats.likes))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DifficultyTag(trail.difficulty)
                            PermissionTag(trail.permission)
                            Tag(text = "${trail.category.emoji} ${trail.category.label}")
                            Tag(text = "${trail.waypoints.size} pontos")
                        }
                        if (trail.description.isNotBlank()) {
                            Text(
                                trail.description,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    when {
                                        state.currentUser == null -> onRequireAuth()
                                        state.isJoined -> onOpenChat(trail.id)
                                        else -> viewModel.join { onOpenChat(trail.id) }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                                shape = RoundedCornerShape(15.dp),
                                enabled = !state.joining,
                            ) {
                                if (state.joining) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(19.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Icon(
                                        if (state.isJoined) Icons.Rounded.Groups else Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Text(if (state.isJoined) "Abrir grupo" else "Juntar-me")
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    if (state.currentUser == null) onRequireAuth() else ratingOpen = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                                shape = RoundedCornerShape(15.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.RateReview,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(if (state.myRating == null) "Avaliar" else "Editar avaliação")
                            }
                        }
                        if (state.isJoined) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Fazes parte deste grupo. Fala com quem vai contigo no separador Grupos.",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                }

                if (creator != null) {
                    item {
                        SectionHeader(title = "Organizado por", icon = Icons.Rounded.Flag)
                    }
                    item {
                        UserRow(
                            user = creator,
                            onClick = { onOpenPerson(creator.id) },
                            modifier = Modifier.padding(horizontal = 20.dp),
                            subtitle = creator.description.ifBlank { creator.tag },
                            trailing = {
                                Text(
                                    "Ver perfil",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            },
                        )
                    }
                }

                item {
                    SectionHeader(
                        title = "Percurso",
                        icon = Icons.Rounded.Route,
                        action = "${trail.waypoints.size} pontos",
                    )
                }
                item {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .fillMaxWidth()
                            .height(260.dp)
                            .clip(RoundedCornerShape(24.dp)),
                    ) {
                        TrailMap(
                            waypoints = trail.waypoints,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                item { WaypointSummary(trail) }

                item {
                    SectionHeader(
                        title = "Avaliações",
                        icon = Icons.Rounded.Star,
                        action = when {
                            state.currentUser == null -> "Entrar"
                            state.myRating != null -> "Editar a minha"
                            else -> "Avaliar"
                        },
                        onAction = {
                            if (state.currentUser == null) onRequireAuth() else ratingOpen = true
                        },
                    )
                }
                item {
                    ReviewSummaryCard(
                        reviews = state.reviews.reviews,
                        avg = state.reviews.avg,
                        count = state.reviews.count,
                        likes = state.reviews.likes,
                    )
                }
                if (state.reviews.reviews.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Text(
                                "Ainda não há avaliações. Sê a primeira pessoa a deixar uma opinião e uma sugestão de melhoria.",
                                modifier = Modifier.padding(16.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(state.reviews.reviews, key = { "review-${it.id}" }) { review ->
                        ReviewCard(
                            review = review,
                            author = state.users[review.userId],
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }

                item {
                    SectionHeader(
                        title = "Momentos",
                        icon = Icons.Rounded.PhotoCamera,
                        action = "Publicar",
                        onAction = {
                            if (state.currentUser == null) onRequireAuth() else onOpenCreatePost(trail.id)
                        },
                    )
                }
                if (state.posts.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.PhotoCamera,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    "Ainda não há fotos deste trilho. Partilha o primeiro momento.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                FilledTonalButton(
                                    onClick = {
                                        if (state.currentUser == null) onRequireAuth()
                                        else onOpenCreatePost(trail.id)
                                    },
                                ) { Text("Criar") }
                            }
                        }
                    }
                } else {
                    items(state.posts.take(6), key = { "trail-post-${it.id}" }) { post ->
                        PostCard(
                            post = post,
                            author = state.users[post.authorId],
                            trail = trail,
                            onOpen = { onOpenPost(post.id) },
                            onComment = { onOpenPost(post.id) },
                            onShare = {
                                if (state.currentUser == null) onRequireAuth()
                                else shareTarget = TargetType.POST to post.id
                            },
                            onOpenAuthor = { onOpenPerson(post.authorId) },
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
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

    if (saveOpen) {
        SaveToListDialog(
            repository = repository,
            trailId = trailId,
            onDismiss = { saveOpen = false },
        )
    }

    if (ratingOpen) {
        val initial = state.myRating
        RatingSheet(
            trail = trail,
            initialStars = initial?.stars ?: 0,
            initialLiked = initial?.liked ?: false,
            initialReview = initial?.review.orEmpty(),
            initialImprovement = initial?.improvement.orEmpty(),
            busy = state.ratingBusy,
            existing = initial != null,
            onDismiss = { ratingOpen = false },
            onSubmit = viewModel::rate,
        )
    }
}

@Composable
private fun TrailHero(
    trail: Trail,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(320.dp),
    ) {
        TrailImage(
            url = trail.coverUrl,
            contentDescription = trail.name,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.42f),
                        0.45f to Color.Black.copy(alpha = 0.05f),
                        1f to Color.Black.copy(alpha = 0.82f),
                    ),
                ),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeroIconButton(onBack, Icons.AutoMirrored.Rounded.ArrowBack, "Voltar")
            Spacer(Modifier.weight(1f))
            HeroIconButton(onShare, Icons.Rounded.Share, "Partilhar")
            Spacer(Modifier.width(8.dp))
            HeroIconButton(onSave, Icons.Rounded.BookmarkAdd, "Guardar numa lista")
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Tag(
                    text = trail.category.label,
                    containerColor = Color.White.copy(alpha = 0.2f),
                    contentColor = Color.White,
                )
                Tag(
                    text = trail.difficulty.label,
                    containerColor = Color.White.copy(alpha = 0.2f),
                    contentColor = Color.White,
                )
                if (trail.permission != pt.traillink.app.domain.model.Permission.OPEN) {
                    Tag(
                        text = trail.permission.label,
                        containerColor = Color.White.copy(alpha = 0.2f),
                        contentColor = Color.White,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                trail.name,
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.CalendarMonth,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.76f),
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    trail.area,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.9f),
                )
                Spacer(Modifier.width(12.dp))
                StarDisplay(
                    rating = trail.stats.avgRating,
                    count = trail.stats.ratingCount,
                    size = 14.dp,
                    tint = Color(0xFFF4C95D),
                )
            }
        }
    }
}

@Composable
private fun HeroIconButton(
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.background(Color.Black.copy(alpha = 0.34f), CircleShape),
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(21.dp))
    }
}

@Composable
private fun DetailBackBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar")
        }
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun WaypointSummary(trail: Trail) {
    val sorted = trail.waypoints.sortedBy { it.index }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (sorted.isEmpty()) {
                Text(
                    "Este trilho ainda não tem pontos de percurso registados.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Início", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        sorted.first().label.ifBlank { "Ponto de partida" },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.tertiary),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Fim", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        sorted.last().label.ifBlank { "Ponto de chegada" },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Percurso com ${sorted.size} pontos registados · ${formatDistance(trail.distanceKm)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ReviewSummaryCard(
    reviews: List<Rating>,
    avg: Double,
    count: Int,
    likes: Int,
) {
    val histogram = (1..5).associateWith { star -> reviews.count { it.stars == star } }
    val maxCount = histogram.values.maxOrNull()?.coerceAtLeast(1) ?: 1
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(22.dp),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (avg <= 0) "—" else ratingText(avg),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                StarDisplay(rating = avg, showValue = false, size = 13.dp)
                Text(
                    "$count ${if (count == 1) "avaliação" else "avaliações"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (likes > 0) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "$likes gostos",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (5 downTo 1).forEach { star ->
                    val value = histogram[star] ?: 0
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
                        Spacer(Modifier.width(5.dp))
                        LinearProgressIndicator(
                            progress = { value.toFloat() / maxCount },
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(CircleShape),
                            color = Color(0xFFDDA63A),
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "$value",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewCard(review: Rating, author: User?, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(user = author, size = 36.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        author?.username ?: "Membro TrailLink",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        relativeTime(review.createdAt).ifBlank { formattedDate(review.createdAt) },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (review.liked) {
                    Icon(
                        Icons.Rounded.Favorite,
                        contentDescription = "Gostou",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                StarDisplay(rating = review.stars.toDouble(), showValue = false, size = 13.dp)
            }
            if (review.review.isNotBlank()) {
                Spacer(Modifier.height(9.dp))
                Text(review.review, style = MaterialTheme.typography.bodyMedium)
            }
            if (review.improvement.isNotBlank()) {
                Spacer(Modifier.height(9.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            RoundedCornerShape(12.dp),
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        Icons.Rounded.Lightbulb,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        review.improvement,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RatingSheet(
    trail: Trail?,
    initialStars: Int,
    initialLiked: Boolean,
    initialReview: String,
    initialImprovement: String,
    busy: Boolean,
    existing: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (Int, Boolean, String, String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var stars by remember { mutableIntStateOf(initialStars) }
    var liked by remember { mutableStateOf(initialLiked) }
    var review by remember { mutableStateOf(initialReview) }
    var improvement by remember { mutableStateOf(initialImprovement) }
    var validation by remember { mutableStateOf<String?>(null) }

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
            Text(
                if (existing) "Editar avaliação" else "Avaliar trilho",
                style = MaterialTheme.typography.headlineMedium,
            )
            if (trail != null) {
                Text(
                    trail.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "Que tal foi a experiência?",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(8.dp))
            StarPicker(value = stars, onValueChange = { stars = it }, size = 38.dp)
            Spacer(Modifier.height(12.dp))
            FilterChip(
                selected = liked,
                onClick = { liked = !liked },
                label = { Text("Gostei deste trilho") },
                leadingIcon = {
                    Icon(
                        if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                },
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = review,
                onValueChange = { review = it.take(600) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("A tua opinião") },
                placeholder = { Text("Como estava o caminho? O que mais gostaste?") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(15.dp),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = improvement,
                onValueChange = { improvement = it.take(400) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("O que podia ser melhor?") },
                placeholder = { Text("Sinalização, limpeza, acessos…") },
                leadingIcon = {
                    Icon(Icons.Rounded.Lightbulb, contentDescription = null)
                },
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(15.dp),
            )
            if (validation != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    validation.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    if (stars == 0 && !liked && review.isBlank() && improvement.isBlank()) {
                        validation = "Dá pelo menos uma estrela, gosta ou escreve um comentário."
                        return@Button
                    }
                    validation = null
                    onSubmit(stars, liked, review, improvement)
                },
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
                    Text(if (existing) "Guardar alterações" else "Publicar avaliação")
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "A avaliação e as sugestões ficam visíveis para o grupo deste trilho.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
