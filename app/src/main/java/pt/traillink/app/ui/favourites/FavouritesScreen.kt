package pt.traillink.app.ui.favourites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.traillink.app.data.repository.LoadResult
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.FavouriteList
import pt.traillink.app.domain.model.Trail
import pt.traillink.app.ui.components.EmptyPane
import pt.traillink.app.ui.components.ErrorPane
import pt.traillink.app.ui.components.LoadingPane
import pt.traillink.app.ui.components.SectionHeader
import pt.traillink.app.ui.components.TrailCard
import pt.traillink.app.util.plural

data class FavouritesUiState(
    val loading: Boolean = true,
    val list: FavouriteList? = null,
    val trails: List<Trail> = emptyList(),
    val users: Map<String, pt.traillink.app.domain.model.User> = emptyMap(),
    val error: String? = null,
)

class FavouritesViewModel(
    private val repository: TrailLinkRepository,
    private val ownerId: String,
    private val listId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(FavouritesUiState())
    val state: StateFlow<FavouritesUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val listsResult = repository.getLists(ownerId)
            if (listsResult is LoadResult.Error) {
                _state.update { it.copy(loading = false, error = listsResult.message) }
                return@launch
            }
            val list = (listsResult as LoadResult.Success).data.firstOrNull { it.id == listId }
            if (list == null) {
                _state.update {
                    it.copy(loading = false, error = "Esta lista já não existe.")
                }
                return@launch
            }
            coroutineScope {
                val trailsDeferred = async { repository.getAllTrails() }
                val usersDeferred = async { repository.getUsers() }
                val trails = (trailsDeferred.await() as? LoadResult.Success)?.data.orEmpty()
                val users = (usersDeferred.await() as? LoadResult.Success)?.data.orEmpty()
                _state.update {
                    it.copy(
                        loading = false,
                        list = list,
                        trails = list.trailIds.mapNotNull { id -> trails.firstOrNull { it.id == id } },
                        users = users.associateBy { user -> user.id },
                        error = null,
                    )
                }
            }
        }
    }

    companion object {
        fun factory(
            repository: TrailLinkRepository,
            ownerId: String,
            listId: String,
        ) = viewModelFactory {
            initializer { FavouritesViewModel(repository, ownerId, listId) }
        }
    }
}

@Composable
fun FavouritesScreen(
    repository: TrailLinkRepository,
    ownerId: String,
    listId: String,
    onBack: () -> Unit,
    onOpenTrail: (String) -> Unit,
    onExplore: () -> Unit,
) {
    val viewModel: FavouritesViewModel = viewModel(
        key = "favourites-$ownerId-$listId",
        factory = FavouritesViewModel.factory(repository, ownerId, listId),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val list = state.list

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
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
                    Text(
                        list?.name ?: "Lista guardada",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        "GUARDADO PARA DEPOIS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        when {
            state.loading -> item { LoadingPane(message = "A abrir a lista…") }
            state.error != null -> item {
                ErrorPane(state.error.orEmpty(), onRetry = { viewModel.load() })
            }
            list != null -> {
                item {
                    SectionHeader(
                        title = list.name,
                        icon = Icons.Rounded.Bookmarks,
                        action = "${state.trails.size}",
                    )
                }
                if (state.trails.isEmpty()) {
                    item {
                        EmptyPane(
                            icon = Icons.Rounded.Explore,
                            title = "Lista vazia",
                            body = "Guarda trilhos nesta lista a partir de qualquer página de trilho.",
                            actionLabel = "Explorar trilhos",
                            onAction = onExplore,
                        )
                    }
                } else {
                    item {
                        Text(
                            "${state.trails.size} ${plural(state.trails.size, "trilho", "trilhos")} para a próxima saída",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    items(state.trails, key = { it.id }) { trail ->
                        TrailCard(
                            trail = trail,
                            creator = state.users[trail.creatorId],
                            onClick = { onOpenTrail(trail.id) },
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }
            }
        }
    }
}
