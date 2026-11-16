package pt.traillink.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import pt.traillink.app.data.repository.TrailLinkRepository

data class SettingsUiState(
    val apiInput: String = "",
    val busy: Boolean = false,
    val clearingCache: Boolean = false,
    val syncing: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val loggedOut: Boolean = false,
)

class SettingsViewModel(
    private val repository: TrailLinkRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(
        SettingsUiState(apiInput = repository.apiBase.value),
    )
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    fun setApiInput(value: String) = _state.update { it.copy(apiInput = value, error = null) }

    fun saveApiBase() {
        val raw = _state.value.apiInput.trim()
        if (raw.isBlank()) {
            _state.update { it.copy(error = "Introduz o endereço do servidor.") }
            return
        }
        val withScheme = when {
            raw.startsWith("http://", ignoreCase = true) ||
                raw.startsWith("https://", ignoreCase = true) -> raw
            else -> "http://$raw"
        }
        val parsed = withScheme.toHttpUrlOrNull()
        if (parsed == null) {
            _state.update {
                it.copy(error = "Endereço inválido. Exemplo: http://10.0.2.2:8080/")
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching { repository.updateApiBase(parsed.toString()) }
                .onSuccess {
                    _state.update {
                        it.copy(
                            busy = false,
                            apiInput = parsed.toString(),
                            message = "Servidor atualizado. As próximas chamadas usam este endereço.",
                        )
                    }
                }
                .onFailure {
                    _state.update {
                        it.copy(busy = false, error = "Não foi possível guardar o endereço.")
                    }
                }
        }
    }

    fun useDefaultApiBase() {
        _state.update {
            it.copy(apiInput = pt.traillink.app.BuildConfig.DEFAULT_API_BASE, error = null)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setNotificationsEnabled(enabled)
            _state.update {
                it.copy(
                    message = if (enabled) {
                        "Notificações ativadas."
                    } else {
                        "Notificações desativadas."
                    },
                )
            }
        }
    }

    fun clearCache() {
        if (_state.value.clearingCache) return
        viewModelScope.launch {
            _state.update { it.copy(clearingCache = true, error = null) }
            runCatching { repository.clearOfflineCacheAndReseed() }
                .onSuccess {
                    _state.update {
                        it.copy(
                            clearingCache = false,
                            message = "Conteúdo offline restaurado para a demonstração.",
                        )
                    }
                }
                .onFailure {
                    _state.update {
                        it.copy(clearingCache = false, error = "Não foi possível limpar a cache.")
                    }
                }
        }
    }

    fun syncNow() {
        if (_state.value.syncing) return
        viewModelScope.launch {
            _state.update { it.copy(syncing = true, error = null) }
            val report = repository.syncPendingOperations()
            _state.update {
                it.copy(
                    syncing = false,
                    message = when {
                        report.interrupted -> "Servidor indisponível. As alterações continuam em fila."
                        report.rejected > 0 ->
                            "Enviadas ${report.sent}; ${report.rejected} recusadas pelo servidor."
                        else -> "Alterações enviadas (${report.sent})."
                    },
                )
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            repository.logout()
            _state.update { it.copy(loggedOut = true) }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }
    fun consumeError() = _state.update { it.copy(error = null) }

    companion object {
        fun factory(repository: TrailLinkRepository) = viewModelFactory {
            initializer { SettingsViewModel(repository) }
        }
    }
}
