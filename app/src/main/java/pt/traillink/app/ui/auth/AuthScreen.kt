package pt.traillink.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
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

enum class AuthMode { LOGIN, REGISTER }

data class AuthUiState(
    val mode: AuthMode = AuthMode.LOGIN,
    val username: String = "",
    val email: String = "",
    val password: String = "",
    val description: String = "",
    val passwordVisible: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
)

class AuthViewModel(private val repository: TrailLinkRepository) : ViewModel() {
    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    fun setMode(mode: AuthMode) {
        _state.update { it.copy(mode = mode, error = null) }
    }

    fun setUsername(value: String) = _state.update { it.copy(username = value, error = null) }
    fun setEmail(value: String) = _state.update { it.copy(email = value, error = null) }
    fun setPassword(value: String) = _state.update { it.copy(password = value, error = null) }
    fun setDescription(value: String) = _state.update { it.copy(description = value, error = null) }
    fun togglePasswordVisibility() = _state.update { it.copy(passwordVisible = !it.passwordVisible) }

    fun fillDemo(username: String, password: String) {
        _state.update {
            it.copy(
                mode = AuthMode.LOGIN,
                username = username,
                password = password,
                error = null,
            )
        }
    }

    fun submit() {
        val current = _state.value
        if (current.loading) return
        if (current.username.isBlank() || current.password.isBlank()) {
            _state.update { it.copy(error = "Preenche o utilizador e a palavra-passe.") }
            return
        }
        if (current.mode == AuthMode.REGISTER) {
            if (!current.username.matches(Regex("^[A-Za-z0-9_]{3,20}$"))) {
                _state.update {
                    it.copy(error = "O utilizador deve ter 3–20 caracteres (letras, números ou _).")
                }
                return
            }
            if (!current.email.contains("@") || current.email.length < 5) {
                _state.update { it.copy(error = "Introduz um email válido.") }
                return
            }
            if (current.password.length < 6) {
                _state.update { it.copy(error = "A palavra-passe deve ter pelo menos 6 caracteres.") }
                return
            }
        }

        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val result = if (current.mode == AuthMode.LOGIN) {
                repository.login(current.username, current.password)
            } else {
                repository.register(
                    username = current.username,
                    email = current.email,
                    password = current.password,
                    description = current.description,
                )
            }
            when (result) {
                is ActionResult.Ok -> _state.update { it.copy(loading = false, done = true) }
                is ActionResult.Error -> _state.update {
                    it.copy(loading = false, error = result.message)
                }
            }
        }
    }

    companion object {
        fun factory(repository: TrailLinkRepository) = viewModelFactory {
            initializer { AuthViewModel(repository) }
        }
    }
}

@Composable
fun AuthScreen(
    repository: TrailLinkRepository,
    onAuthenticated: () -> Unit,
    onBack: () -> Unit,
    onContinueAsVisitor: () -> Unit,
) {
    val viewModel: AuthViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = AuthViewModel.factory(repository),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val primary = MaterialTheme.colorScheme.primary

    LaunchedEffect(state.done) {
        if (state.done) onAuthenticated()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .imePadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(primary, primary.copy(alpha = 0.92f)),
                    ),
                )
                .padding(horizontal = 20.dp),
        ) {
            Column(Modifier.statusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Voltar",
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            "BEM-VINDO",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.17f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Landscape,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(27.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "TrailLink",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    "O teu próximo caminho\ncomeça aqui.",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Descobre trilhos, junta-te a grupos e partilha os momentos que ficam.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f),
                )
                Spacer(Modifier.height(52.dp))
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = (-34).dp)
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
        ) {
            Column(Modifier.padding(22.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceContainer,
                            RoundedCornerShape(14.dp),
                        )
                        .padding(4.dp),
                ) {
                    AuthModeButton(
                        label = "Entrar",
                        selected = state.mode == AuthMode.LOGIN,
                        onClick = { viewModel.setMode(AuthMode.LOGIN) },
                        modifier = Modifier.weight(1f),
                    )
                    AuthModeButton(
                        label = "Criar conta",
                        selected = state.mode == AuthMode.REGISTER,
                        onClick = { viewModel.setMode(AuthMode.REGISTER) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(20.dp))

                Text(
                    if (state.mode == AuthMode.LOGIN) "Que bom ver-te outra vez" else "Junta-te à comunidade",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (state.mode == AuthMode.LOGIN) {
                        "Entra para continuar os teus caminhos."
                    } else {
                        "Cria um perfil para publicar e juntar-te a grupos."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(18.dp))

                OutlinedTextField(
                    value = state.username,
                    onValueChange = viewModel::setUsername,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Utilizador") },
                    placeholder = { Text("ex.: ana_trails") },
                    singleLine = true,
                    shape = RoundedCornerShape(15.dp),
                )
                if (state.mode == AuthMode.REGISTER) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = state.email,
                        onValueChange = viewModel::setEmail,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Email") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        shape = RoundedCornerShape(15.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.password,
                    onValueChange = viewModel::setPassword,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Palavra-passe") },
                    singleLine = true,
                    visualTransformation = if (state.passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = viewModel::togglePasswordVisibility) {
                            Icon(
                                if (state.passwordVisible) {
                                    Icons.Rounded.VisibilityOff
                                } else {
                                    Icons.Rounded.Visibility
                                },
                                contentDescription = "Mostrar palavra-passe",
                            )
                        }
                    },
                    shape = RoundedCornerShape(15.dp),
                )
                if (state.mode == AuthMode.REGISTER) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = state.description,
                        onValueChange = viewModel::setDescription,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Sobre ti (opcional)") },
                        placeholder = { Text("Onde gostas de caminhar?") },
                        minLines = 2,
                        shape = RoundedCornerShape(15.dp),
                    )
                }

                if (state.error != null) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            state.error.orEmpty(),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = viewModel::submit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    enabled = !state.loading,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    if (state.loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(
                            if (state.mode == AuthMode.LOGIN) "Entrar" else "Criar conta",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }

                if (state.mode == AuthMode.LOGIN) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "CONTAS DE DEMONSTRAÇÃO",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DemoAccountChip(
                            label = "ana_trails",
                            onClick = { viewModel.fillDemo("ana_trails", "ana123") },
                            modifier = Modifier.weight(1f),
                        )
                        DemoAccountChip(
                            label = "joao_outdoor",
                            onClick = { viewModel.fillDemo("joao_outdoor", "joao123") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Palavras-passe: ana123 / joao123 · sem rede, só depois de entrares uma vez com ligação.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(12.dp))
                TextButton(
                    onClick = onContinueAsVisitor,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Continuar como visitante", textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun AuthModeButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(11.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.surface
        } else {
            Color.Transparent
        },
        tonalElevation = if (selected) 1.dp else 0.dp,
    ) {
        Text(
            label,
            modifier = Modifier.padding(vertical = 9.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun DemoAccountChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(12.dp),
    ) {
        Text(
            "@$label",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            textAlign = TextAlign.Center,
        )
    }
}
