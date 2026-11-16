package pt.traillink.app.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.ui.components.AppBrandBar
import pt.traillink.app.ui.components.InfoBanner
import pt.traillink.app.ui.components.PageHeading

@Composable
fun CreateHubScreen(
    repository: TrailLinkRepository,
    unreadCount: Int,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onCreateTrail: () -> Unit,
    onCreateMoment: () -> Unit,
) {
    val session = repository.session.collectAsStateWithLifecycle().value

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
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
                eyebrow = "PARTILHAR CAMINHOS",
                title = "Criar",
                subtitle = "Marca um trilho novo ou guarda um momento do caminho. Escolhe por onde começar.",
                modifier = Modifier.padding(top = 2.dp),
            )
        }

        item {
            CreateActionCard(
                title = "Novo trilho",
                description = "Desenha o percurso no mapa ou grava-o com GPS. O grupo de conversa nasce contigo.",
                icon = Icons.Rounded.Route,
                colors = listOf(
                    MaterialTheme.colorScheme.primary,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.82f),
                ),
                onClick = onCreateTrail,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        item {
            CreateActionCard(
                title = "Novo momento",
                description = "Uma foto ou nota ligada a um trilho. Decide se é pública, só para seguidores ou só para o grupo.",
                icon = Icons.Rounded.PhotoCamera,
                colors = listOf(
                    MaterialTheme.colorScheme.secondary,
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.82f),
                ),
                onClick = onCreateMoment,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }

        if (session == null) {
            item {
                InfoBanner(
                    text = "Estás em modo visitante. Podes explorar tudo, mas criar um trilho ou publicar um momento pede uma conta.",
                    icon = Icons.Rounded.Lock,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }

        item {
            Text(
                "Como funciona",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(22.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    TipRow(
                        icon = Icons.Rounded.TouchApp,
                        title = "Toca no mapa",
                        body = "O primeiro ponto é o início e o último é o fim. Os restantes desenham o percurso.",
                    )
                    TipRow(
                        icon = Icons.Rounded.GpsFixed,
                        title = "Grava com GPS",
                        body = "Durante a caminhada, a app regista os pontos automaticamente de 12 em 12 metros.",
                    )
                    TipRow(
                        icon = Icons.Rounded.Lock,
                        title = "Escolhe a privacidade",
                        body = "Cada trilho tem um grupo com permissões à escolha, e cada momento tem a sua visibilidade.",
                        last = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateActionCard(
    title: String,
    description: String,
    icon: ImageVector,
    colors: List<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(colors))
            .clickable(onClick = onClick)
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.17f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.86f),
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
            )
        }
    }
}

@Composable
private fun TipRow(
    icon: ImageVector,
    title: String,
    body: String,
    last: Boolean = false,
) {
    Row(Modifier.padding(vertical = 9.dp)) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (!last) {
        androidx.compose.material3.HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
            modifier = Modifier.padding(start = 45.dp),
        )
    }
}
