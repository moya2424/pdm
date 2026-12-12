package pt.traillink.app.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import pt.traillink.app.BuildConfig
import pt.traillink.app.data.repository.TrailLinkRepository
import pt.traillink.app.ui.components.Avatar
import pt.traillink.app.ui.components.LocalNotify

@Composable
fun SettingsScreen(
    repository: TrailLinkRepository,
    onBack: () -> Unit,
    onRequireAuth: () -> Unit,
    onLoggedOut: () -> Unit,
) {
    val viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(repository))
    val state by viewModel.state.collectAsStateWithLifecycle()
    val session by repository.session.collectAsStateWithLifecycle()
    val notificationsEnabled by repository.notificationsEnabled.collectAsStateWithLifecycle()
    val online by repository.isOnline.collectAsStateWithLifecycle()
    val pendingOperations by repository.pendingOperationCount.collectAsStateWithLifecycle(initialValue = 0)
    val notify = LocalNotify.current
    val context = LocalContext.current
    var logoutConfirm by remember { mutableStateOf(false) }
    var cacheConfirm by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.setNotificationsEnabled(true)
        } else {
            viewModel.setNotificationsEnabled(false)
            notify("Sem permissão de notificações. Podes ativá-la nas definições do sistema.")
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            notify(it)
            viewModel.consumeMessage()
        }
    }
    LaunchedEffect(state.loggedOut) {
        if (state.loggedOut) {
            notify("Sessão terminada.")
            onLoggedOut()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(bottom = 30.dp),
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
                    Text("Definições", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "CONTA · REDE · DADOS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            SettingsSection(
                icon = Icons.Rounded.Person,
                title = "Conta",
                modifier = Modifier.padding(horizontal = 20.dp),
            ) {
                val user = session?.user
                if (user == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceContainerHighest,
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = null)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Sessão de visitante", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Exploras livremente; publicar e conversar pede login.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onRequireAuth, modifier = Modifier.fillMaxWidth()) {
                        Text("Entrar ou criar conta")
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(user = user, size = 48.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(user.username, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${user.tag} · ${user.email ?: "sem email"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { logoutConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text("Terminar sessão")
                    }
                }
            }
        }

        item {
            SettingsSection(
                icon = Icons.Rounded.Dns,
                title = "Servidor",
                subtitle = if (online) "Ligado à rede" else "Sem rede — a usar cache local",
                modifier = Modifier.padding(horizontal = 20.dp),
            ) {
                OutlinedTextField(
                    value = state.apiInput,
                    onValueChange = viewModel::setApiInput,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Endereço da API") },
                    placeholder = { Text("http://10.0.2.2:8080/") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    shape = RoundedCornerShape(14.dp),
                    isError = state.error != null,
                )
                Text(
                    "No emulador, 10.0.2.2 aponta para o teu computador. Num telemóvel usa o IP local do gateway.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 5.dp),
                )
                if (state.error != null) {
                    Text(
                        state.error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 5.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = viewModel::saveApiBase,
                        enabled = !state.busy,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (state.busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text("Guardar")
                        }
                    }
                    OutlinedButton(
                        onClick = viewModel::useDefaultApiBase,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Predefinição")
                    }
                }
            }
        }

        item {
            SettingsSection(
                icon = Icons.Rounded.Notifications,
                title = "Notificações",
                modifier = Modifier.padding(horizontal = 20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Atividade da comunidade", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (session == null) {
                                "Entra para receber novidades dos teus trilhos."
                            } else {
                                "Novos gostos, comentários, mensagens e membros nos grupos."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = notificationsEnabled,
                        onCheckedChange = { enabled ->
                            if (!enabled) {
                                viewModel.setNotificationsEnabled(false)
                            } else if (
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(
                                    Manifest.permission.POST_NOTIFICATIONS,
                                )
                            } else {
                                viewModel.setNotificationsEnabled(true)
                            }
                        },
                        enabled = session != null,
                    )
                }
            }
        }

        item {
            SettingsSection(
                icon = Icons.Rounded.CloudOff,
                title = "Dados offline",
                modifier = Modifier.padding(horizontal = 20.dp),
            ) {
                Text(
                    "A app guarda trilhos, perfis, momentos, grupos e notificações numa base de dados local para funcionar sem rede. O que publicares offline fica em fila e é enviado quando a ligação voltar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    if (pendingOperations == 0) {
                        "Sem alterações por enviar."
                    } else {
                        "$pendingOperations ${if (pendingOperations == 1) "alteração" else "alterações"} por enviar."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (pendingOperations > 0) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.syncNow() },
                        enabled = online && !state.syncing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (state.syncing) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Sincronizar agora")
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { cacheConfirm = true },
                    enabled = !state.clearingCache,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (state.clearingCache) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Restaurar cache offline")
                    }
                }
            }
        }

        item {
            SettingsSection(
                icon = Icons.Rounded.Info,
                title = "Sobre",
                modifier = Modifier.padding(horizontal = 20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Landscape,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("TrailLink", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Versão ${BuildConfig.VERSION_NAME} · PDM 2026",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "App nativa Android em Kotlin/Compose, apoiada por microserviços Node independentes. Funciona em modo degradado quando o servidor não responde.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            Text(
                "Feito para quem prefere o caminho mais longo.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(top = 8.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }

    if (logoutConfirm) {
        AlertDialog(
            onDismissRequest = { logoutConfirm = false },
            title = { Text("Terminar sessão?") },
            text = { Text("Voltas a navegar como visitante. Os teus conteúdos continuam guardados na conta.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        logoutConfirm = false
                        viewModel.logout()
                    },
                ) { Text("Terminar sessão", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { logoutConfirm = false }) { Text("Cancelar") }
            },
        )
    }

    if (cacheConfirm) {
        AlertDialog(
            onDismissRequest = { cacheConfirm = false },
            title = { Text("Restaurar cache offline?") },
            text = { Text("O conteúdo local atual é substituído pelo pacote de demonstração. A sessão, o endereço do servidor e as alterações por enviar mantêm-se.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        cacheConfirm = false
                        viewModel.clearCache()
                    },
                ) { Text("Restaurar") }
            },
            dismissButton = {
                TextButton(onClick = { cacheConfirm = false }) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun SettingsSection(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}
