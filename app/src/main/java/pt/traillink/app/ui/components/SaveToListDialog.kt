package pt.traillink.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.traillink.app.data.repository.ActionResult
import pt.traillink.app.data.repository.LoadResult
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.FavouriteList

data class SaveToListState(
    val lists: List<FavouriteList> = emptyList(),
    val loading: Boolean = true,
    val working: Boolean = false,
    val error: String? = null,
    val savedListName: String? = null,
)

class SaveToListViewModel(
    private val repository: TrailLinkRepository,
    private val trailId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(SaveToListState())
    val state: StateFlow<SaveToListState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val me = repository.currentUserId()
            if (me == null) {
                _state.update { it.copy(loading = false, error = "Inicia sessão para guardar trilhos.") }
                return@launch
            }
            when (val result = repository.getLists(me)) {
                is LoadResult.Success -> _state.update {
                    it.copy(loading = false, lists = result.data, error = null)
                }
                is LoadResult.Error -> _state.update {
                    it.copy(loading = false, error = result.message)
                }
            }
        }
    }

    fun addTo(list: FavouriteList) {
        if (_state.value.working) return
        if (trailId in list.trailIds) {
            _state.update { it.copy(savedListName = list.name) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(working = true, error = null) }
            when (val result = repository.addToList(list.id, trailId)) {
                is ActionResult.Ok -> _state.update { current ->
                    current.copy(
                        working = false,
                        savedListName = list.name,
                        lists = current.lists.map { if (it.id == result.data.id) result.data else it },
                    )
                }
                is ActionResult.Error -> _state.update {
                    it.copy(working = false, error = result.message)
                }
            }
        }
    }

    fun createAndAdd(name: String) {
        val clean = name.trim()
        if (clean.isBlank() || _state.value.working) return
        viewModelScope.launch {
            _state.update { it.copy(working = true, error = null) }
            when (val result = repository.createList(clean, listOf(trailId))) {
                is ActionResult.Ok -> _state.update { current ->
                    current.copy(
                        working = false,
                        savedListName = clean,
                        lists = current.lists + result.data,
                    )
                }
                is ActionResult.Error -> _state.update {
                    it.copy(working = false, error = result.message)
                }
            }
        }
    }

    fun consumeSaved() {
        _state.update { it.copy(savedListName = null) }
    }

    companion object {
        fun factory(repository: TrailLinkRepository, trailId: String) = viewModelFactory {
            initializer { SaveToListViewModel(repository, trailId) }
        }
    }
}

@Composable
fun SaveToListDialog(
    repository: TrailLinkRepository,
    trailId: String,
    onDismiss: () -> Unit,
) {
    val viewModel: SaveToListViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        key = "save-list-$trailId",
        factory = SaveToListViewModel.factory(repository, trailId),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notify = LocalNotify.current
    var newListName by remember { mutableStateOf("") }

    LaunchedEffect(state.savedListName) {
        val name = state.savedListName ?: return@LaunchedEffect
        notify("Guardado em «$name».")
        viewModel.consumeSaved()
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.BookmarkAdded, contentDescription = null) },
        title = { Text("Guardar numa lista") },
        text = {
            Column {
                when {
                    state.loading -> Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    }

                    else -> {
                        if (state.lists.isEmpty()) {
                            Text(
                                "Ainda não tens listas. Cria a primeira abaixo.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                        } else {
                            Column(
                                modifier = Modifier
                                    .heightIn(max = 230.dp)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                state.lists.forEach { list ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.addTo(list) }
                                            .padding(vertical = 10.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Rounded.BookmarkAdded,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(list.name, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "${list.trailIds.size} trilhos",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (trailId in list.trailIds) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = "Já guardado",
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = newListName,
                                onValueChange = { newListName = it },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text("Nova lista") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                            )
                            IconButton(
                                onClick = {
                                    viewModel.createAndAdd(newListName)
                                    newListName = ""
                                },
                                enabled = newListName.isNotBlank() && !state.working,
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Criar lista")
                            }
                        }
                        if (state.error != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                state.error.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
        },
    )
}
