package pt.traillink.app.ui.components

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.domain.model.TargetType
import pt.traillink.app.domain.model.User

data class ShareState(
    val users: List<User> = emptyList(),
    val loading: Boolean = true,
    val sendingTo: String? = null,
    val sentTo: User? = null,
    val error: String? = null,
)

class ShareViewModel(
    private val repository: TrailLinkRepository,
    private val targetType: TargetType,
    private val targetId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(ShareState())
    val state: StateFlow<ShareState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            when (val result = repository.getUsers()) {
                is pt.traillink.app.data.repository.LoadResult.Success -> {
                    val me = repository.currentUserId()
                    _state.update {
                        it.copy(
                            loading = false,
                            users = result.data.filter { user -> user.id != me },
                        )
                    }
                }
                is pt.traillink.app.data.repository.LoadResult.Error -> {
                    _state.update { it.copy(loading = false, error = result.message) }
                }
            }
        }
    }

    fun share(user: User) {
        if (_state.value.sendingTo != null) return
        viewModelScope.launch {
            _state.update { it.copy(sendingTo = user.id, error = null) }
            when (val result = repository.share(targetType, targetId, user.id)) {
                is ActionResult.Ok -> _state.update {
                    it.copy(sendingTo = null, sentTo = user)
                }
                is ActionResult.Error -> _state.update {
                    it.copy(sendingTo = null, error = result.message)
                }
            }
        }
    }

    fun consumeSent() {
        _state.update { it.copy(sentTo = null) }
    }

    companion object {
        fun factory(
            repository: TrailLinkRepository,
            targetType: TargetType,
            targetId: String,
        ) = viewModelFactory {
            initializer { ShareViewModel(repository, targetType, targetId) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheet(
    repository: TrailLinkRepository,
    targetType: TargetType,
    targetId: String,
    onDismiss: () -> Unit,
) {
    val viewModel: ShareViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        key = "share-${targetType.wire}-$targetId",
        factory = ShareViewModel.factory(repository, targetType, targetId),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notify = LocalNotify.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    LaunchedEffect(state.sentTo) {
        val user = state.sentTo ?: return@LaunchedEffect
        notify("Partilha enviada para ${user.tag}.")
        viewModel.consumeSent()
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                "Partilhar",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                "Envia este conteúdo para alguém da comunidade.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Procurar pessoa") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
            )
            Spacer(Modifier.height(10.dp))

            if (state.loading) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            } else {
                val filtered = state.users.filter {
                    query.isBlank() ||
                        it.username.contains(query, ignoreCase = true) ||
                        it.tag.contains(query, ignoreCase = true)
                }
                if (filtered.isEmpty()) {
                    Text(
                        if (state.error != null) state.error!! else "Nenhuma pessoa encontrada.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 18.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filtered, key = { it.id }) { user ->
                            UserRow(
                                user = user,
                                onClick = { viewModel.share(user) },
                                trailing = {
                                    if (state.sendingTo == user.id) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        TextButton(onClick = { viewModel.share(user) }) {
                                            Text("Enviar", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
            if (state.error != null && !state.loading) {
                Spacer(Modifier.height(8.dp))
                Text(
                    state.error!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
