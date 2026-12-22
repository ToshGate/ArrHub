package com.arrhub.app.ui.settings

import com.arrhub.app.ui.theme.tint
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.rotate
import com.arrhub.app.ui.common.GroupCard
import com.arrhub.app.ui.common.SegmentedTabs
import com.arrhub.app.data.settings.ThemeMode
import com.arrhub.app.data.settings.SharedProxy
import androidx.compose.material3.Switch
import androidx.compose.material.icons.filled.Palette
import com.arrhub.app.ui.common.IconBadge
import com.arrhub.app.ui.common.StatusPill
import com.arrhub.app.ui.common.Tone
import com.arrhub.app.ui.theme.Accent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrhub.app.BuildConfig
import com.arrhub.app.ui.common.AppTopBar
import com.arrhub.app.ui.common.LoadingView
import com.arrhub.app.util.formatBytes

private val ServiceKind.icon: ImageVector
    get() = when (this) {
        ServiceKind.RADARR -> Icons.Default.Movie
        ServiceKind.SONARR -> Icons.Default.LiveTv
        ServiceKind.SEERR -> Icons.Default.Explore
        ServiceKind.QBIT -> Icons.Default.CloudDownload
        ServiceKind.FILEBROWSER -> Icons.Default.Folder
    }

private val ServiceKind.accent: Accent
    get() = when (this) {
        ServiceKind.RADARR -> Accent.RADARR
        ServiceKind.SONARR -> Accent.SONARR
        ServiceKind.SEERR -> Accent.SEERR
        ServiceKind.QBIT -> Accent.QBIT
        ServiceKind.FILEBROWSER -> Accent.FILES
    }

private val ServiceKind.urlHint: String
    get() = when (this) {
        ServiceKind.RADARR -> "https://radarr.exemplo.pt ou http://192.168.1.x:7878"
        ServiceKind.SONARR -> "https://sonarr.exemplo.pt ou http://192.168.1.x:8989"
        ServiceKind.SEERR -> "https://pedidos.exemplo.pt ou http://192.168.1.x:5055"
        ServiceKind.QBIT -> "https://qbit.exemplo.pt ou http://192.168.1.x:8080"
        ServiceKind.FILEBROWSER -> "https://ficheiros.exemplo.pt ou http://192.168.1.x:8080"
    }

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onMenu: (() -> Unit)?) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }

    Scaffold(
        topBar = { AppTopBar(title = "Definições", onMenu = onMenu) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (!state.loaded) {
            LoadingView(Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "shared-proxy") {
                SharedProxyCard(
                    value = state.sharedProxy,
                    savedValue = state.savedSharedProxy,
                    dirty = state.sharedProxyDirty,
                    onChange = viewModel::editSharedProxy,
                    onSave = viewModel::saveSharedProxy,
                    modifier = Modifier.widthIn(max = 640.dp),
                )
            }
            items(ServiceKind.entries, key = { it.name }) { kind ->
                ServiceCard(
                    sharedProxyActive = state.savedSharedProxy.enabled && state.savedSharedProxy.username.isNotBlank(),
                    kind = kind,
                    form = state.forms[kind] ?: ServiceForm(),
                    saved = state.saved[kind] ?: ServiceForm(),
                    dirty = state.isDirty(kind),
                    testing = kind in state.testing,
                    result = state.results[kind],
                    onChange = { viewModel.edit(kind, it) },
                    onTest = { viewModel.test(kind) },
                    onSave = { viewModel.save(kind) },
                    onClear = { viewModel.clear(kind) },
                    onLogout = if (kind == ServiceKind.QBIT) viewModel::logoutQbit else null,
                    modifier = Modifier.widthIn(max = 640.dp),
                )
            }
            item(key = "appearance") {
                GroupCard(Modifier.widthIn(max = 640.dp)) {
                    Column(Modifier.padding(vertical = 12.dp)) {
                        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Palette, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.size(12.dp))
                            Text("Aparência", style = MaterialTheme.typography.titleSmall)
                        }
                        SegmentedTabs(
                            tabs = ThemeMode.entries.map { it.label },
                            selected = state.themeMode.ordinal,
                            onSelect = { viewModel.setThemeMode(ThemeMode.entries[it]) },
                        )

                    }
                }
            }
            item(key = "artwork-cache") {
                GroupCard(Modifier.widthIn(max = 640.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Image, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.size(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Imagens em cache", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    state.cacheSize?.let { formatBytes(it) + " de 150 MB" } ?: "A calcular…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (state.cacheBusy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        }
                        Text(
                            "As capas ficam guardadas para abrir mais depressa e gastar menos dados. " +
                                "Uma vez por dia, a app apaga as que já não pertencem à biblioteca.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = viewModel::clearAllArtwork, enabled = !state.cacheBusy) { Text("Limpar tudo") }
                            OutlinedButton(onClick = viewModel::cleanUnusedArtwork, enabled = !state.cacheBusy) { Text("Limpar não usadas") }
                        }
                    }
                }
            }
            item(key = "about") {
                GroupCard(Modifier.widthIn(max = 640.dp)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.size(12.dp))
                        Column {
                            Text("Sessão e segurança", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "As API keys, credenciais e a sessão do qBittorrent ficam cifradas (AES-256-GCM, " +
                                    "Android Keystore) e são reutilizadas automaticamente — não precisas de voltar a fazer login. " +
                                    "Usa HTTPS sempre que possível: os serviços estão expostos na Internet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text("ArrHub ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

/** Mesmas credenciais de reverse proxy (auth básica) para todos os serviços. */
@Composable
private fun SharedProxyCard(
    value: SharedProxy,
    savedValue: SharedProxy,
    dirty: Boolean,
    onChange: (SharedProxy) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GroupCard(modifier) {
        Column(Modifier.padding(16.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Default.Lock, MaterialTheme.colorScheme.primary, size = 44.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Login do proxy partilhado", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Usa as mesmas credenciais do reverse proxy (nginx, Traefik, Caddy) em todos os serviços",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = value.enabled, onCheckedChange = { onChange(value.copy(enabled = it)) })
            }
            if (value.enabled) {
                OutlinedTextField(
                    value = value.username,
                    onValueChange = { onChange(value.copy(username = it)) },
                    label = { Text("Utilizador do proxy") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Next,
                        autoCorrectEnabled = false,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                SecretField(
                    value = value.password,
                    saved = savedValue.password,
                    onValueChange = { onChange(value.copy(password = it)) },
                    label = "Palavra-passe do proxy",
                    help = "Um serviço com login do proxy próprio continua a usar o seu.",
                )
            }
            if (dirty) {
                Row {
                    Spacer(Modifier.weight(1f))
                    Button(onClick = onSave) { Text("Guardar") }
                }
            }
        }
    }
}

@Composable
private fun ServiceCard(
    sharedProxyActive: Boolean,
    kind: ServiceKind,
    form: ServiceForm,
    saved: ServiceForm,
    dirty: Boolean,
    testing: Boolean,
    result: TestResult?,
    onChange: (ServiceForm) -> Unit,
    onTest: () -> Unit,
    onSave: () -> Unit,
    onClear: () -> Unit,
    onLogout: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    // Serviços já configurados começam recolhidos: o cartão mostra só o estado.
    var expanded by rememberSaveable(kind) { mutableStateOf(form.url.isBlank()) }
    val accent = kind.accent.tint()
    val host = remember(form.url) {
        runCatching { com.arrhub.app.data.network.normalizeBaseUrl(form.url).host }.getOrNull()
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.animateContentSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconBadge(kind.icon, accent, size = 44.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(kind.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        host ?: "Não configurado",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                when {
                    testing -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    result != null -> StatusPill(if (result.ok) "Ligado" else "Erro", if (result.ok) Tone.SUCCESS else Tone.ERROR)
                    dirty -> StatusPill("Por guardar", Tone.WARNING)
                    host != null -> StatusPill("Configurado", Tone.NEUTRAL)
                }
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Default.ExpandMore,
                    if (expanded) "Recolher" else "Expandir",
                    modifier = Modifier.rotate(if (expanded) 180f else 0f),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (expanded) {
            Column(
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {

            OutlinedTextField(
                value = form.url,
                onValueChange = { onChange(form.copy(url = it)) },
                label = { Text("URL") },
                placeholder = { Text(kind.urlHint) },
                supportingText = { Text("Inclui o sub-caminho se usares reverse proxy (ex.: https://exemplo.pt/${
                    when (kind) {
                        ServiceKind.RADARR -> "radarr"
                        ServiceKind.SONARR -> "sonarr"
                        ServiceKind.SEERR -> "seerr"
                        ServiceKind.QBIT -> "qbittorrent"
                        ServiceKind.FILEBROWSER -> "filebrowser"
                    }
                })") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth(),
            )

            if (kind.usesApiKey) {
                SecretField(
                    value = form.apiKey,
                    saved = saved.apiKey,
                    onValueChange = { onChange(form.copy(apiKey = it)) },
                    label = if (kind.supportsCredentials) "API key (opcional)" else "API key",
                    help = kind.apiKeyHelp,
                )
            } else {
                Text(
                    "Utilizador e palavra-passe do File Browser. Deixa-os vazios se o servidor não pedir login.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (kind.supportsCredentials) {
                OutlinedTextField(
                    value = form.username,
                    onValueChange = { onChange(form.copy(username = it)) },
                    label = { Text("Utilizador") },
                    enabled = form.apiKey.isBlank(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Next,
                        autoCorrectEnabled = false,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                SecretField(
                    value = form.password,
                    saved = saved.password,
                    onValueChange = { onChange(form.copy(password = it)) },
                    label = "Palavra-passe",
                    enabled = form.apiKey.isBlank(),
                    help = if (form.apiKey.isNotBlank()) "Ignorado: está a ser usada a API key." else null,
                )
            }

            // Credenciais opcionais de um reverse proxy com autenticação básica (ex.: nginx auth_basic).
            var showProxy by rememberSaveable(kind) { mutableStateOf(form.proxyUsername.isNotBlank()) }
            if (sharedProxyActive && form.proxyUsername.isBlank()) {
                Text(
                    "A usar o login do proxy partilhado. Preenche abaixo só se este serviço usar outro.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            TextButton(onClick = { showProxy = !showProxy }) {
                Text(
                    when {
                        showProxy -> "Ocultar autenticação do proxy"
                        sharedProxyActive -> "Usar outro login do proxy neste serviço"
                        else -> "O proxy (nginx…) pede utilizador/palavra-passe?"
                    }
                )
            }
            if (showProxy) {
                OutlinedTextField(
                    value = form.proxyUsername,
                    onValueChange = { onChange(form.copy(proxyUsername = it)) },
                    label = { Text("Utilizador do proxy") },
                    supportingText = {
                        Text("Autenticação básica do reverse proxy (nginx auth_basic, Traefik, Caddy). Não é o login do ${kind.label}.")
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Next,
                        autoCorrectEnabled = false,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                SecretField(
                    value = form.proxyPassword,
                    saved = saved.proxyPassword,
                    onValueChange = { onChange(form.copy(proxyPassword = it)) },
                    label = "Palavra-passe do proxy",
                    help = if (kind == ServiceKind.QBIT && form.apiKey.isNotBlank())
                        "Com login no proxy, a API key não pode ser usada (ambos usam o header Authorization). Usa utilizador/palavra-passe do qBittorrent."
                    else null,
                )
            }

            result?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (it.ok) Icons.Default.CheckCircle else Icons.Default.Error,
                        null,
                        tint = if (it.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        it.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (it.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (form.url.isNotBlank()) TextButton(onClick = onClear) { Text("Limpar") }
                if (onLogout != null && form.apiKey.isBlank() && form.username.isNotBlank()) {
                    TextButton(onClick = onLogout) { Text("Sair") }
                }
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = onTest, enabled = !testing && form.url.isNotBlank()) {
                    if (testing) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Text("Testar")
                }
                Button(onClick = onSave, enabled = dirty) { Text("Guardar") }
            }
            }
            }
        }
    }
}

@Composable
private fun SecretField(
    value: String,
    saved: String,
    onValueChange: (String) -> Unit,
    label: String,
    help: String? = null,
    enabled: Boolean = true,
) {
    // Um segredo já guardado nunca volta a ser mostrado: o campo fica bloqueado com uma máscara
    // fixa (não revela o tamanho nem deixa copiar) e só pode ser substituído.
    if (value.isNotEmpty() && value == saved) {
        OutlinedTextField(
            value = "••••••••••",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            enabled = enabled,
            singleLine = true,
            trailingIcon = {
                TextButton(onClick = { onValueChange("") }, enabled = enabled) { Text("Alterar") }
            },
            supportingText = { Text("Guardada. Por segurança não pode ser vista; carrega em Alterar para a substituir.") },
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    var visible by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        enabled = enabled,
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            keyboardType = KeyboardType.Password,
            autoCorrectEnabled = false,
        ),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (visible) "Ocultar" else "Mostrar",
                )
            }
        },
        supportingText = if (help != null) ({ Text(help) }) else null,
        modifier = Modifier.fillMaxWidth(),
    )
}
