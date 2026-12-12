package pt.traillink.app.ui.explore

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ExploreOff
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import pt.traillink.app.data.hardware.LocationTracker
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.Category
import pt.traillink.app.domain.model.SortOption
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.domain.model.User
import pt.traillink.app.ui.components.AppBrandBar
import pt.traillink.app.ui.components.EmptyPane
import pt.traillink.app.ui.components.ErrorPane
import pt.traillink.app.ui.components.FollowButton
import pt.traillink.app.ui.components.LoadingPane
import pt.traillink.app.ui.components.LocalNotify
import pt.traillink.app.ui.components.OfflineNotice
import pt.traillink.app.ui.components.PageHeading
import pt.traillink.app.ui.components.SectionHeader
import pt.traillink.app.ui.components.TrailCard
import pt.traillink.app.ui.components.UserRow

@Composable
fun ExploreScreen(
    repository: TrailLinkRepository,
    locationTracker: LocationTracker,
    unreadCount: Int,
    onOpenTrail: (String) -> Unit,
    onOpenPerson: (String) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequireAuth: () -> Unit,
) {
    val viewModel: ExploreViewModel = viewModel(
        factory = ExploreViewModel.factory(repository, locationTracker),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notify = LocalNotify.current
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.toggleNearMe()
        } else {
            notify("Sem permissão de localização não consigo mostrar trilhos perto de ti.")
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
                eyebrow = "FORA DE PORTAS",
                title = "Explorar",
                subtitle = "Encontra o próximo caminho, perto de ti ou em qualquer canto do país.",
            )
        }
        item {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                placeholder = {
                    Text(
                        if (state.mode == ExploreMode.TRAILS) {
                            "Procurar trilho, zona…"
                        } else {
                            "Procurar pessoas…"
                        },
                    )
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Limpar")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
            )
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ExploreModeSwitch(
                    mode = state.mode,
                    onChange = viewModel::setMode,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                IconButton(
                    onClick = { viewModel.refresh() },
                    enabled = !state.refreshing && !state.loading,
                ) {
                    if (state.refreshing) {
                        CircularProgressIndicator(Modifier.size(19.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Atualizar")
                    }
                }
            }
        }
        item {
            OfflineNotice(visible = state.fromCache)
        }
        if (state.refreshing && !state.loading) {
            item {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                )
            }
        }

        when {
            state.loading -> item { LoadingPane(message = "A procurar caminhos…") }
            state.error != null && state.trails.isEmpty() && state.mode == ExploreMode.TRAILS ->
                item { ErrorPane(state.error.orEmpty(), onRetry = { viewModel.refresh() }) }

            state.mode == ExploreMode.PEOPLE -> {
                item {
                    SectionHeader(
                        title = "Pessoas",
                        icon = Icons.Rounded.PersonSearch,
                    )
                }
                if (state.visiblePeople.isEmpty()) {
                    item {
                        EmptyPane(
                            icon = Icons.Rounded.PersonSearch,
                            title = "Ninguém por aqui",
                            body = "Experimenta outro nome ou volta a procurar mais tarde.",
                        )
                    }
                } else {
                    items(state.visiblePeople, key = { it.id }) { user ->
                        PeopleResult(
                            user = user,
                            currentUser = state.currentUser,
                            onOpen = { onOpenPerson(user.id) },
                            onFollow = {
                                if (state.currentUser == null) onRequireAuth() else viewModel.toggleFollow(user)
                            },
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }
            }

            else -> {
                item {
                    TrailFilterRow(
                        selectedCategory = state.category,
                        sort = state.sort,
                        nearMe = state.nearMe,
                        onCategory = viewModel::setCategory,
                        onSort = viewModel::setSort,
                        onNearMe = {
                            if (state.nearMe) {
                                viewModel.toggleNearMe()
                            } else {
                                val fine = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                ) == PackageManager.PERMISSION_GRANTED
                                val coarse = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (fine || coarse) {
                                    viewModel.toggleNearMe()
                                } else {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                        ),
                                    )
                                }
                            }
                        },
                    )
                }

                if (state.forYou.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Escolhido para ti",
                            icon = Icons.Rounded.AutoAwesome,
                        )
                    }
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(state.forYou, key = { "foryou-${it.id}" }) { trail ->
                                TrailCard(
                                    trail = trail,
                                    creator = state.creators[trail.creatorId],
                                    onClick = { onOpenTrail(trail.id) },
                                    compact = true,
                                    modifier = Modifier.width(286.dp),
                                )
                            }
                        }
                    }
                }

                item {
                    SectionHeader(
                        title = when {
                            state.nearMe -> "Perto de ti"
                            state.category != null -> "Trilhos de ${state.category?.label?.lowercase().orEmpty()}"
                            else -> "Todos os trilhos"
                        },
                        action = "${state.trails.size}",
                        icon = Icons.Rounded.Tune,
                    )
                }

                if (state.trails.isEmpty()) {
                    item {
                        EmptyPane(
                            icon = Icons.Rounded.ExploreOff,
                            title = "Nenhum trilho encontrado",
                            body = if (state.nearMe) {
                                "Não há trilhos num raio de 80 km. Alarga a pesquisa ou desativa «Perto de mim»."
                            } else {
                                "Experimenta outra categoria ou procura por uma zona diferente."
                            },
                            actionLabel = if (state.nearMe) "Desativar «Perto de mim»" else null,
                            onAction = if (state.nearMe) {
                                { viewModel.toggleNearMe() }
                            } else {
                                null
                            },
                        )
                    }
                } else {
                    items(state.trails, key = { it.id }) { trail ->
                        TrailCard(
                            trail = trail,
                            creator = state.creators[trail.creatorId],
                            onClick = { onOpenTrail(trail.id) },
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreModeSwitch(
    mode: ExploreMode,
    onChange: (ExploreMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(Modifier.padding(4.dp)) {
            ModePill(
                label = "Trilhos",
                selected = mode == ExploreMode.TRAILS,
                onClick = { onChange(ExploreMode.TRAILS) },
                modifier = Modifier.weight(1f),
            )
            ModePill(
                label = "Pessoas",
                selected = mode == ExploreMode.PEOPLE,
                onClick = { onChange(ExploreMode.PEOPLE) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(11.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = if (selected) 1.dp else 0.dp,
    ) {
        Text(
            label,
            modifier = Modifier.padding(vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun TrailFilterRow(
    selectedCategory: Category?,
    sort: SortOption,
    nearMe: Boolean,
    onCategory: (Category?) -> Unit,
    onSort: (SortOption) -> Unit,
    onNearMe: () -> Unit,
) {
    var sortOpen by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { onCategory(null) },
                    label = { Text("Tudo") },
                )
            }
            items(Category.entries) { category ->
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = {
                        onCategory(if (selectedCategory == category) null else category)
                    },
                    label = { Text(category.label) },
                    leadingIcon = {
                        Text(category.emoji, style = MaterialTheme.typography.bodyMedium)
                    },
                )
            }
        }
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = nearMe,
                onClick = onNearMe,
                label = { Text("Perto de mim") },
                leadingIcon = {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                },
            )
            Box {
                AssistChip(
                    onClick = { sortOpen = true },
                    label = { Text(sort.label) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Sort, contentDescription = null, modifier = Modifier.size(17.dp))
                    },
                )
                DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                    SortOption.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            onClick = {
                                sortOpen = false
                                onSort(option)
                            },
                            trailingIcon = if (option == sort) {
                                { Text("✓") }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PeopleResult(
    user: User,
    currentUser: User?,
    onOpen: () -> Unit,
    onFollow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isFollowing = currentUser?.following?.contains(user.id) == true
    UserRow(
        user = user,
        onClick = onOpen,
        modifier = modifier,
        subtitle = user.description.ifBlank { user.tag },
        trailing = {
            if (currentUser?.id != user.id) {
                FollowButton(
                    isFollowing = isFollowing,
                    onClick = onFollow,
                )
            }
        },
    )
}
