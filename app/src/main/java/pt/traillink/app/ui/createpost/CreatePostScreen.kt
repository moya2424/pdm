package pt.traillink.app.ui.createpost

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import pt.traillink.app.data.hardware.ImageStore
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.PostType
import pt.traillink.app.domain.model.Visibility
import pt.traillink.app.ui.components.LocalNotify
import pt.traillink.app.ui.components.TrailImage
import java.io.File

@Composable
fun CreatePostScreen(
    repository: TrailLinkRepository,
    imageStore: ImageStore,
    initialTrailId: String?,
    onBack: () -> Unit,
    onPublished: (String) -> Unit,
    onRequireAuth: () -> Unit,
) {
    val viewModel: CreatePostViewModel = viewModel(
        key = "create-post-${initialTrailId ?: "any"}",
        factory = CreatePostViewModel.factory(repository, imageStore, initialTrailId),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notify = LocalNotify.current
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        if (success) {
            viewModel.acceptCameraFile(pendingCameraFile)
        } else {
            imageStore.delete(pendingCameraFile)
        }
        pendingCameraFile = null
    }

    fun openCamera() {
        runCatching {
            val (file, uri) = imageStore.createCameraDestination()
            pendingCameraFile = file
            takePictureLauncher.launch(uri)
        }.onFailure {
            notify("Não foi possível abrir a câmara neste dispositivo.")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) openCamera() else notify("Sem permissão de câmara. Podes usar a galeria.")
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        uri?.let { viewModel.acceptGalleryUri(it) }
    }

    LaunchedEffect(state.createdPostId) {
        val postId = state.createdPostId ?: return@LaunchedEffect
        notify("Momento publicado!")
        onPublished(postId)
    }

    if (repository.currentUser == null) {
        Column(Modifier.fillMaxSize()) {
            ComposeTopBar(onBack = onBack)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    Icons.Rounded.Landscape,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp),
                )
                Spacer(Modifier.height(16.dp))
                Text("Entra para publicar", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Os momentos ficam ligados ao teu perfil e aos trilhos por onde passas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                Button(onClick = onRequireAuth, modifier = Modifier.fillMaxWidth()) {
                    Text("Entrar ou criar conta")
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        ComposeTopBar(onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "O que queres partilhar?",
                style = MaterialTheme.typography.titleMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PostType.entries.forEach { type ->
                    FilterChip(
                        selected = state.type == type,
                        onClick = { viewModel.setType(type) },
                        label = { Text(type.label) },
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (state.imageUrl.isBlank()) 210.dp else 280.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                if (state.imageUrl.isBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape,
                        ) {
                            Icon(
                                Icons.Rounded.PhotoCamera,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .padding(14.dp)
                                    .size(30.dp),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (state.type == PostType.NOTE) {
                                "Uma nota não precisa de foto"
                            } else {
                                "Adiciona a foto da caminhada"
                            },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "A imagem fica guardada no momento, mesmo offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) openCamera() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                },
                            ) {
                                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Câmara")
                            }
                            OutlinedButton(
                                onClick = {
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Galeria")
                            }
                        }
                    }
                } else {
                    TrailImage(
                        url = state.imageUrl,
                        contentDescription = "Pré-visualização da foto",
                        modifier = Modifier.fillMaxSize(),
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            onClick = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            color = Color.Black.copy(alpha = 0.45f),
                            shape = CircleShape,
                        ) {
                            Icon(
                                Icons.Rounded.PhotoLibrary,
                                contentDescription = "Trocar foto",
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(20.dp),
                            )
                        }
                        Surface(
                            onClick = viewModel::clearImage,
                            color = Color.Black.copy(alpha = 0.45f),
                            shape = CircleShape,
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Remover foto",
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(20.dp),
                            )
                        }
                    }
                }
                if (state.processingImage) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.38f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color.White)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "A preparar a foto…",
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = state.caption,
                onValueChange = viewModel::setCaption,
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text(if (state.type == PostType.NOTE) "A tua nota" else "Legenda")
                },
                placeholder = {
                    Text(
                        if (state.type == PostType.NOTE) {
                            "Partilha uma dica, um aviso ou uma história curta…"
                        } else {
                            "Onde foi? O que tornou este caminho especial?"
                        },
                    )
                },
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(16.dp),
            )

            Text(
                "Trilho associado",
                style = MaterialTheme.typography.titleMedium,
            )
            if (state.loadingTrails) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else if (state.trails.isEmpty()) {
                Text(
                    "Ainda não há trilhos. Cria um primeiro na aba Criar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyRow(
                    contentPadding = PaddingValues(vertical = 1.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.trails, key = { it.id }) { trail ->
                        val me = repository.currentUser
                        val joined = me != null && me.id in trail.joiners
                        FilterChip(
                            selected = state.selectedTrailId == trail.id,
                            onClick = { viewModel.selectTrail(trail.id) },
                            label = { Text(trail.name) },
                            leadingIcon = {
                                Text(trail.category.emoji)
                            },
                            trailingIcon = if (joined) {
                                {
                                    Icon(
                                        Icons.Rounded.Public,
                                        contentDescription = "Participas",
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
            }

            Text(
                "Quem pode ver",
                style = MaterialTheme.typography.titleMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Visibility.entries.forEach { visibility ->
                    val me = repository.currentUser
                    val trail = state.selectedTrail
                    val groupAllowed = visibility != Visibility.GROUP ||
                        (trail != null && me != null && me.id in trail.joiners)
                    FilterChip(
                        selected = state.visibility == visibility,
                        onClick = { viewModel.setVisibility(visibility) },
                        label = { Text(visibility.label) },
                        enabled = groupAllowed || state.visibility == visibility,
                    )
                }
            }
            Text(
                state.visibility.hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (state.error != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        state.error.orEmpty(),
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            Button(
                onClick = viewModel::publish,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                enabled = !state.publishing && !state.processingImage,
                shape = RoundedCornerShape(16.dp),
            ) {
                if (state.publishing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text("Publicar momento", style = MaterialTheme.typography.titleMedium)
                }
            }
            Text(
                "Ao publicar estás a partilhar imagens e texto com a comunidade TrailLink.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ComposeTopBar(onBack: () -> Unit) {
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
            Text("Novo momento", style = MaterialTheme.typography.titleLarge)
            Text(
                "CÂMARA · GALERIA · COMUNIDADE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
