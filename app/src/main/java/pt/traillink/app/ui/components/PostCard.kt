package pt.traillink.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pt.traillink.app.domain.model.Post
import pt.traillink.app.domain.model.PostType
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.User
import pt.traillink.app.domain.model.Visibility
import pt.traillink.app.util.formatCompact
import pt.traillink.app.util.relativeTime

@Composable
fun PostCard(
    post: Post,
    author: User?,
    modifier: Modifier = Modifier,
    trail: Trail? = null,
    liked: Boolean = false,
    likeBusy: Boolean = false,
    onOpen: () -> Unit,
    onToggleLike: (() -> Unit)? = null,
    onComment: () -> Unit,
    onShare: () -> Unit,
    onOpenAuthor: (() -> Unit)? = null,
    onMore: (() -> Unit)? = null,
) {
    Card(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(user = author, size = 42.dp)
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (onOpenAuthor != null) {
                            Modifier.clickable(onClick = onOpenAuthor)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Text(
                    author?.username ?: "TrailLink",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        relativeTime(post.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (trail != null) {
                        Text(
                            " · ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            Icons.Rounded.Route,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            trail.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (post.visibility != Visibility.PUBLIC) {
                VisibilityTag(post.visibility)
                Spacer(Modifier.width(2.dp))
            }
            if (onMore != null) {
                IconButton(onClick = onMore, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.MoreHoriz,
                        contentDescription = "Mais opções",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        when {
            post.imageUrl.isNotBlank() -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (post.type == PostType.STORY) 380.dp else 280.dp),
            ) {
                TrailImage(
                    url = post.imageUrl,
                    contentDescription = post.caption.ifBlank { "Momento partilhado" },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            post.type == PostType.NOTE -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .background(
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        RoundedCornerShape(18.dp),
                    )
                    .padding(20.dp),
            ) {
                Text(
                    post.caption,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }

        if (post.caption.isNotBlank() && post.type != PostType.NOTE) {
            Text(
                post.caption,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        } else if (post.caption.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            IconButton(
                onClick = { onToggleLike?.invoke() },
                enabled = onToggleLike != null && !likeBusy,
            ) {
                if (likeBusy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (liked) "Retirar gosto" else "Gostar",
                        tint = if (liked) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            Text(
                formatCompact(post.stats.likes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onComment) {
                Icon(
                    Icons.Rounded.ChatBubbleOutline,
                    contentDescription = "Comentar",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "Comentar",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            MetricPill(
                icon = Icons.Rounded.Route,
                text = formatCompact(post.stats.views),
                modifier = Modifier.padding(end = 4.dp),
            )
            IconButton(onClick = onShare) {
                Icon(
                    Icons.Rounded.Share,
                    contentDescription = "Partilhar",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
