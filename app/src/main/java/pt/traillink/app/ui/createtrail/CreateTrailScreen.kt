package pt.traillink.app.ui.createtrail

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import pt.traillink.app.data.hardware.ImageStore
import pt.traillink.app.data.hardware.LocationTracker
import pt.traillink.app.data.hardware.RouteRecordingController
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.Category
import pt.traillink.app.domain.model.Difficulty
import pt.traillink.app.domain.model.Permission
import pt.traillink.app.ui.components.LocalNotify
import pt.traillink.app.ui.components.TrailImage
import pt.traillink.app.ui.components.TrailMap
import pt.traillink.app.util.formatDistance
import java.io.File

private enum class LocationAction { ADD_POINT, RECORD, LOCATE }

@Composable
fun CreateTrailScreen(
    repository: TrailLinkRepository,
    imageStore: ImageStore,
    locationTracker: LocationTracker,
    routeRecording: RouteRecordingController,
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
    onRequireAuth: () -> Unit,
) {
    val viewModel: CreateTrailViewModel = viewModel(
        factory = CreateTrailViewModel.factory(repository, imageStore, locationTracker, routeRecording),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notify = LocalNotify.current
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var locationAction by remember { mutableStateOf<LocationAction?>(null) }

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

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants.values.any { it } || locationTracker.hasLocationPermission()
        val action = locationAction
        locationAction = null
        if (!granted) {
            notify("Sem permissão de localização. Podes marcar o percurso tocando no mapa.")
            return@rememberLauncherForActivityResult
        }
        when (action) {
            LocationAction.ADD_POINT -> viewModel.addCurrentLocation()
            LocationAction.RECORD -> viewModel.startRecording()
            LocationAction.LOCATE -> viewModel.locateMe()
            null -> Unit
        }
    }

    fun withLocation(action: LocationAction) {
        if (locationTracker.hasLocationPermission()) {
            when (action) {
                LocationAction.ADD_POINT -> viewModel.addCurrentLocation()
                LocationAction.RECORD -> viewModel.startRecording()
                LocationAction.LOCATE -> viewModel.locateMe()
            }
        } else {
            locationAction = action
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    LaunchedEffect(state.createdTrailId) {
        val trailId = state.createdTrailId ?: return@LaunchedEffect
        notify("Trilho criado! Já podes convidar pessoas para o grupo.")
        onCreated(trailId)
    }

    if (repository.currentUser == null) {
        Column(Modifier.fillMaxSize()) {
            CreateTrailTopBar(onBack = onBack)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    Icons.Rounded.Route,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp),
                )
                Spacer(Modifier.height(16.dp))
                Text("Entra para criar um trilho", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Os trilhos ficam ligados à tua conta e criam automaticamente um grupo de conversa.",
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
        CreateTrailTopBar(onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = state.name,
                onValueChange = viewModel::setName,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Nome do trilho") },
                placeholder = { Text("Ex.: Rota das Fragas") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
            )
            OutlinedTextField(
                value = state.area,
                onValueChange = viewModel::setArea,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Zona / ponto de partida") },
                placeholder = { Text("Ex.: Serra da Estrela, Manteigas") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Percurso", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                Text(
                    "${state.waypoints.size} pontos · ${formatDistance(state.distanceKm)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(290.dp)
                            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
                    ) {
                        TrailMap(
                            waypoints = state.waypoints,
                            modifier = Modifier.fillMaxSize(),
                            onMapTap = { lat, lng -> viewModel.addWaypoint(lat, lng) },
                            highlightedPoint = state.currentLocation,
                        )
                        if (state.recording) {
                            Surface(
                                color = Color(0xFF173B2A).copy(alpha = 0.9f),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFE0574A)),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "A gravar percurso",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                        if (state.waypoints.isEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(12.dp),
                            ) {
                                Text(
                                    "Toca no mapa para marcar o início e o fim.",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = { withLocation(LocationAction.ADD_POINT) },
                                enabled = !state.locating,
                                modifier = Modifier.weight(1f),
                            ) {
                                if (state.locating) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        Icons.Rounded.MyLocation,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Ponto GPS")
                            }
                            OutlinedButton(
                                onClick = {
                                    if (state.recording) {
                                        viewModel.stopRecording()
                                    } else {
                                        withLocation(LocationAction.RECORD)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    Icons.Rounded.FiberManualRecord,
                                    contentDescription = null,
                                    tint = if (state.recording) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (state.recording) "Parar" else "Gravar")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(
                                onClick = { withLocation(LocationAction.LOCATE) },
                                enabled = !state.locating,
                            ) {
                                Icon(
                                    Icons.Rounded.Place,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Onde estou")
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(
                                onClick = viewModel::removeLastWaypoint,
                                enabled = state.waypoints.isNotEmpty(),
                            ) {
                                Icon(
                                    Icons.Rounded.Undo,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Desfazer")
                            }
                            TextButton(
                                onClick = viewModel::clearWaypoints,
                                enabled = state.waypoints.isNotEmpty(),
                            ) {
                                Text("Limpar")
                            }
                        }
                    }
                }
            }
            Text(
                "O primeiro ponto é o início e o último é o fim. Os pontos intermédios desenham o caminho, por isso podes adicionar tantos quantos precisares.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("Categoria", style = MaterialTheme.typography.titleMedium)
            LazyRow(
                contentPadding = PaddingValues(vertical = 1.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(Category.entries) { category ->
                    FilterChip(
                        selected = state.category == category,
                        onClick = { viewModel.setCategory(category) },
                        label = { Text(category.label) },
                        leadingIcon = { Text(category.emoji) },
                    )
                }
            }

            Text("Dificuldade", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Difficulty.entries.forEach { difficulty ->
                    FilterChip(
                        selected = state.difficulty == difficulty,
                        onClick = { viewModel.setDifficulty(difficulty) },
                        label = { Text(difficulty.label) },
                    )
                }
            }

            OutlinedTextField(
                value = state.elevationInput,
                onValueChange = viewModel::setElevation,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Desnível acumulado (m)") },
                placeholder = { Text("0") },
                supportingText = { Text("Opcional. Ajuda as pessoas a perceber o esforço do trilho.") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(16.dp),
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Quem pode ver o grupo", style = MaterialTheme.typography.titleMedium)
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Permission.entries) { permission ->
                    FilterChip(
                        selected = state.permission == permission,
                        onClick = { viewModel.setPermission(permission) },
                        label = { Text(permission.label) },
                    )
                }
            }
            Text(
                state.permission.hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = state.description,
                onValueChange = viewModel::setDescription,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Descrição") },
                placeholder = {
                    Text("O que torna este caminho especial? Avisos, terreno, melhor altura do dia…")
                },
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(16.dp),
            )

            Text("Foto de capa", style = MaterialTheme.typography.titleMedium)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (state.coverUrl.isBlank()) 150.dp else 210.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                if (state.coverUrl.isBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        openCamera()
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                            ) {
                                Icon(
                                    Icons.Rounded.PhotoCamera,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp),
                                )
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
                                Icon(
                                    Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Galeria")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Opcional — mostra o ambiente do trilho.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    TrailImage(
                        url = state.coverUrl,
                        contentDescription = "Capa do trilho",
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
                                contentDescription = "Trocar capa",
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
                                contentDescription = "Remover capa",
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
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "A preparar a imagem…",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }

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
                onClick = viewModel::createTrail,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                enabled = !state.submitting && !state.processingImage,
                shape = RoundedCornerShape(16.dp),
            ) {
                if (state.submitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(
                        Icons.Rounded.Route,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Criar trilho", style = MaterialTheme.typography.titleMedium)
                }
            }
            Text(
                "Ao criar o trilho abre-se automaticamente um grupo de conversa, com as permissões que escolheres.",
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
private fun CreateTrailTopBar(onBack: () -> Unit) {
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
            Text("Novo trilho", style = MaterialTheme.typography.titleLarge)
            Text(
                "MAPA · GPS · GRUPO",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
