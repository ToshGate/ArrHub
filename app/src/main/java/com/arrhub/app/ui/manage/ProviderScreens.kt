package com.arrhub.app.ui.manage

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.arrhub.app.ui.common.GroupCard
import com.arrhub.app.ui.common.IconBadge
import com.arrhub.app.ui.common.StatusPill
import com.arrhub.app.ui.common.Tone
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrhub.app.data.arr.ArrKind
import com.arrhub.app.data.manage.NOTIFICATION_TRIGGER
import com.arrhub.app.data.manage.ProviderSummary
import com.arrhub.app.data.manage.ProviderTemplate
import com.arrhub.app.data.manage.ProviderType
import com.arrhub.app.data.manage.ValidationIssue
import com.arrhub.app.data.manage.bool
import com.arrhub.app.data.manage.fields
import com.arrhub.app.data.manage.humanize
import com.arrhub.app.data.manage.int
import com.arrhub.app.data.manage.str
import com.arrhub.app.data.manage.withFieldValue
import com.arrhub.app.data.manage.withKey
import com.arrhub.app.data.settings.ArrPreferences
import com.arrhub.app.data.settings.PosterSize
import com.arrhub.app.ui.common.AddFab
import com.arrhub.app.ui.common.AppTopBar
import com.arrhub.app.ui.common.ConfirmDialog
import com.arrhub.app.ui.common.EmptyView
import com.arrhub.app.ui.common.ErrorView
import com.arrhub.app.ui.common.InlineMessage
import com.arrhub.app.ui.common.Load
import com.arrhub.app.ui.common.LoadingView
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

val ProviderType.icon: ImageVector
    get() = when (this) {
        ProviderType.INDEXER -> Icons.Default.TravelExplore
        ProviderType.DOWNLOAD_CLIENT -> Icons.Default.CloudDownload
        ProviderType.IMPORT_LIST -> Icons.AutoMirrored.Filled.List
        ProviderType.NOTIFICATION -> Icons.Default.Notifications
        ProviderType.METADATA -> Icons.AutoMirrored.Filled.Label
    }

// =====================================================================
// Entrada: "Definições do Radarr/Sonarr"
// =====================================================================

@Composable
fun ServerSettingsScreen(
    kind: ArrKind,
    viewModel: ServerSettingsViewModel,
    onBack: () -> Unit,
    onOpenType: (ProviderType) -> Unit,
    onOpenSystem: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { AppTopBar(title = "Definições do ${kind.label}", subtitle = "Servidor", onBack = onBack) }) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = { viewModel.load(pull = true) },
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
                val problems = state.health.orEmpty().filter { it.isError || it.isWarning }
                if (problems.isNotEmpty()) {
                    item(key = "health") {
                        val errors = problems.count { it.isError }
                        Card(
                            onClick = onOpenSystem,
                            colors = CardDefaults.cardColors(
                                containerColor = if (errors > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
                            ),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                                Icon(if (errors > 0) Icons.Default.Error else Icons.Default.Warning, null)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        if (problems.size == 1) "1 problema de saúde" else "${problems.size} problemas de saúde",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    problems.take(2).forEach {
                                        Text(it.message, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "defaults") {
                    DefaultsCard(
                        kind = kind,
                        state = state,
                        onUpdate = viewModel::updatePreferences,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                item(key = "server-title") {
                    Text(
                        "SERVIDOR",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 28.dp, top = 12.dp, bottom = 6.dp),
                    )
                }
                item(key = "server-group") {
                    GroupCard(Modifier.padding(horizontal = 16.dp)) {
                        ProviderType.entries.forEachIndexed { i, type ->
                            val count = state.counts[type]
                            SettingsRow(
                                icon = type.icon,
                                title = type.label,
                                subtitle = when (count) {
                                    is Load.Ready -> if (count.data == 1) "1 configurado" else "${count.data} configurados"
                                    is Load.Failed -> count.message
                                    else -> "A carregar…"
                                },
                                onClick = { onOpenType(type) },
                            )
                            if (i < ProviderType.entries.lastIndex) {
                                HorizontalDivider(Modifier.padding(start = 72.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
                item(key = "system") {
                    GroupCard(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                        SettingsRow(
                            icon = Icons.Default.Memory,
                            title = "Sistema",
                            subtitle = "Estado, saúde, disco, tarefas, backups e logs",
                            onClick = onOpenSystem,
                        )
                    }
                }
            }
        }
    }
}

/** Linha de definições: ícone colorido + título + subtítulo + seta. */
@Composable
private fun SettingsRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, MaterialTheme.colorScheme.primary, size = 40.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun Modifier.clickableListItem(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)

/** Predefinições desta app (não do servidor): opções escolhidas ao adicionar e tamanho das capas. */
@Composable
private fun DefaultsCard(
    kind: ArrKind,
    state: ServerSettingsViewModel.State,
    onUpdate: ((ArrPreferences) -> ArrPreferences) -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs = state.preferences
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Predefinições da app", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text(
                "Usadas ao adicionar ${if (kind == ArrKind.RADARR) "filmes" else "séries"} pela app. Continuas a poder mudar em cada caso.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val profile = state.profiles.firstOrNull { it.id == prefs.defaultQualityProfileId }
            SelectBox(
                label = "Perfil de qualidade",
                selectedText = profile?.name ?: if (state.profiles.isEmpty()) "A carregar…" else "Automático (o primeiro: ${state.profiles.first().name})",
                help = null,
                options = listOf("Automático" to null) + state.profiles.map { it.name to null },
                onSelect = { i ->
                    val id = if (i == 0) null else state.profiles[i - 1].id
                    onUpdate { it.copy(defaultQualityProfileId = id) }
                },
            )
            SelectBox(
                label = "Pasta raiz",
                selectedText = prefs.defaultRootFolder?.takeIf { p -> state.rootFolders.any { it.path == p } }
                    ?: if (state.rootFolders.isEmpty()) "A carregar…" else "Automático (a primeira: ${state.rootFolders.first().path})",
                help = null,
                options = listOf("Automático" to null) + state.rootFolders.map { it.path to null },
                onSelect = { i ->
                    val path = if (i == 0) null else state.rootFolders[i - 1].path
                    onUpdate { it.copy(defaultRootFolder = path) }
                },
            )
            SwitchRow(
                label = if (kind == ArrKind.RADARR) "Pesquisar o filme ao adicionar" else "Pesquisar episódios em falta ao adicionar",
                help = null,
                checked = prefs.defaultSearchNow,
                onCheckedChange = { v -> onUpdate { it.copy(defaultSearchNow = v) } },
            )
            SelectBox(
                label = "Tamanho das capas na biblioteca",
                selectedText = prefs.posterSize.label,
                help = null,
                options = PosterSize.entries.map { it.label to null },
                onSelect = { i -> onUpdate { it.copy(posterSize = PosterSize.entries[i]) } },
            )
        }
    }
}

// =====================================================================
// Lista de um tipo
// =====================================================================

@Composable
fun ProviderListScreen(
    kind: ArrKind,
    viewModel: ProviderListViewModel,
    onBack: () -> Unit,
    onOpen: (id: Int) -> Unit,
    onCreate: (ProviderTemplate) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val type = viewModel.type
    val snackbar = remember { SnackbarHostState() }
    var showTemplates by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }

    Scaffold(
        topBar = {
            AppTopBar(title = type.label, subtitle = kind.label, onBack = onBack) {
                if (type.canTestAll) {
                    if (state.testingAll) {
                        CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(onClick = viewModel::testAll) { Icon(Icons.Default.NetworkCheck, "Testar todos") }
                    }
                }
            }
        },
        floatingActionButton = {
            if (type.canAdd) {
                AddFab(
                    onClick = { showTemplates = true; viewModel.loadTemplates() },
                    contentDescription = "Adicionar ${type.singular}",
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = { viewModel.load(pull = true) },
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            when (val items = state.items) {
                Load.Loading -> LoadingView()
                is Load.Failed -> ErrorView(items.message, { viewModel.load() })
                is Load.Ready -> if (items.data.isEmpty()) {
                    EmptyView("Ainda não há ${type.label.lowercase()} configurados")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(items.data, key = { it.id }) { item ->
                            ProviderCard(
                                item = item,
                                status = state.indexerStatus[item.id],
                                testResult = state.testResults[item.id],
                                tested = state.testResults.containsKey(item.id),
                                onClick = { onOpen(item.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTemplates) {
        TemplatePickerSheet(
            type = type,
            templates = state.templates,
            onRetry = viewModel::loadTemplates,
            onDismiss = { showTemplates = false },
            onPick = { showTemplates = false; onCreate(it) },
        )
    }
}

@Composable
private fun ProviderCard(
    item: ProviderSummary,
    status: String?,
    testResult: List<ValidationIssue>?,
    tested: Boolean,
    onClick: () -> Unit,
) {
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Avatar com a inicial da implementação.
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (item.enabled) 0.18f else 0.06f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        (item.name.ifBlank { item.implementation }).take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (item.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.name.ifBlank { item.implementation }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.implementation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(if (item.enabled) "Ativo" else "Inativo", if (item.enabled) Tone.SUCCESS else Tone.NEUTRAL)
            }
            if (item.badges.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(item.badges.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (status != null) {
                Spacer(Modifier.height(6.dp))
                IssueLine(status, warning = true)
            }
            if (tested) {
                Spacer(Modifier.height(6.dp))
                val errors = testResult.orEmpty()
                if (errors.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text("Teste OK", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    errors.take(3).forEach { IssueLine(it.message, it.warning) }
                }
            }
        }
    }
}

@Composable
private fun IssueLine(text: String, warning: Boolean) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            if (warning) Icons.Default.Warning else Icons.Default.Error,
            null,
            Modifier.size(16.dp),
            tint = if (warning) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = if (warning) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun TemplatePickerSheet(
    type: ProviderType,
    templates: Load<List<ProviderTemplate>>?,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onPick: (ProviderTemplate) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text(
            "Adicionar ${type.singular}",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Procurar") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Clear, "Limpar") } },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        when (templates) {
            null, Load.Loading -> Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is Load.Failed -> Column(Modifier.padding(20.dp)) {
                Text(templates.message, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onRetry) { Text("Tentar novamente") }
            }
            is Load.Ready -> {
                val filtered = templates.data.filter {
                    query.isBlank() || it.title.contains(query, true) || it.subtitle.contains(query, true)
                }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (filtered.isEmpty()) item { InlineMessage("Sem resultados") }
                    items(filtered, key = { "${it.implementation}|${it.preset}" }) { t ->
                        ListItem(
                            headlineContent = { Text(t.title) },
                            supportingContent = { Text(t.subtitle) },
                            modifier = Modifier.clickableListItem { onPick(t) },
                        )
                    }
                }
            }
        }
    }
}

// =====================================================================
// Editor
// =====================================================================

@Composable
fun ProviderEditScreen(
    kind: ArrKind,
    viewModel: ProviderEditViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val type = viewModel.type
    val snackbar = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val obj = (state.obj as? Load.Ready)?.data

    LaunchedEffect(state.closed) { if (state.closed) onBack() }
    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }

    val busy = state.saving || state.testing || state.deleting
    fun goBack() {
        if (state.dirty) confirmDiscard = true else onBack()
    }
    // Gesto/botão "voltar" do sistema também pede confirmação se houver alterações.
    BackHandler(enabled = state.dirty) { confirmDiscard = true }

    Scaffold(
        topBar = {
            AppTopBar(
                title = obj?.str("name")?.takeIf { it.isNotBlank() } ?: if (state.isNew) "Novo ${type.singular}" else type.singular,
                subtitle = obj?.str("implementationName") ?: kind.label,
                onBack = { goBack() },
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                } else if (obj != null) {
                    if (type != ProviderType.METADATA) {
                        TextButton(onClick = viewModel::test) { Text("Testar") }
                    }
                    TextButton(onClick = { viewModel.save() }) { Text("Guardar") }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        when (val o = state.obj) {
            Load.Loading -> LoadingView(Modifier.padding(padding))
            is Load.Failed -> ErrorView(o.message, onBack, Modifier.padding(padding))
            is Load.Ready -> EditorContent(
                type = type,
                obj = o.data,
                state = state,
                onUpdate = viewModel::update,
                onShowAdvanced = viewModel::setShowAdvanced,
                onForceSave = { viewModel.save(force = true) },
                onDelete = { confirmDelete = true },
                modifier = Modifier.padding(padding),
            )
        }
    }

    if (confirmDelete && obj != null) {
        ConfirmDialog(
            title = "Eliminar ${obj.str("name").orEmpty()}?",
            text = "Esta ${type.singular} será removida do ${kind.label}.",
            onConfirm = { confirmDelete = false; viewModel.delete() },
            onDismiss = { confirmDelete = false },
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(
            title = "Descartar alterações?",
            text = "As alterações que fizeste não foram guardadas.",
            confirmLabel = "Descartar",
            onConfirm = { confirmDiscard = false; onBack() },
            onDismiss = { confirmDiscard = false },
        )
    }
}

@Composable
private fun EditorContent(
    type: ProviderType,
    obj: JsonObject,
    state: ProviderEditViewModel.State,
    onUpdate: ((JsonObject) -> JsonObject) -> Unit,
    onShowAdvanced: (Boolean) -> Unit,
    onForceSave: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fields = remember(obj) { obj.fields().filter { it.isVisible } }
    val advancedCount = fields.count { it.advanced }
    val visibleFields = if (state.showAdvanced) fields else fields.filter { !it.advanced }
    val fieldErrors = remember(state.issues) {
        state.issues.filter { it.property.isNotBlank() }.associate { it.property.substringAfterLast('.').lowercase() to it.message }
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Problemas de validação (do teste ou ao guardar)
        if (state.issues.isNotEmpty() || state.testPassed) {
            IssuesCard(state.issues, state.testPassed, state.canForceSave, onForceSave)
        }

        // ---- Geral ----
        SectionTitle("Geral")
        var name by remember(obj.int("id")) { mutableStateOf(obj.str("name").orEmpty()) }
        OutlinedTextField(
            value = name,
            onValueChange = { v -> name = v; onUpdate { it.withKey("name", JsonPrimitive(v)) } },
            label = { Text("Nome") },
            isError = fieldErrors.containsKey("name"),
            supportingText = textSlot(fieldErrors["name"]),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        topLevelToggles(type, obj).forEach { (key, label) ->
            SwitchRow(label, null, obj.bool(key) == true) { v -> onUpdate { it.withKey(key, JsonPrimitive(v)) } }
        }

        if (obj.int("priority") != null && type != ProviderType.NOTIFICATION) {
            PriorityField(obj.int("priority") ?: 25) { v -> onUpdate { it.withKey("priority", JsonPrimitive(v)) } }
        }

        if (type == ProviderType.IMPORT_LIST) {
            ImportListOptions(obj, state, onUpdate)
        }

        // ---- Campos específicos da implementação ----
        if (visibleFields.isNotEmpty()) {
            SectionTitle("Ligação e opções")
            visibleFields.forEach { f ->
                key(f.name) {
                    DynamicField(f, fieldErrors[f.name.substringAfterLast('.').lowercase()]) { value ->
                        onUpdate { it.withFieldValue(f.name, value) }
                    }
                }
            }
        }
        if (advancedCount > 0) {
            SwitchRow(
                label = "Mostrar opções avançadas",
                help = "$advancedCount opção(ões) avançada(s)",
                checked = state.showAdvanced,
                onCheckedChange = onShowAdvanced,
            )
        }

        if (!state.isNew && type.canAdd) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onDelete,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Delete, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text("Eliminar")
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp),
    )
}

@Composable
private fun IssuesCard(issues: List<ValidationIssue>, testPassed: Boolean, canForce: Boolean, onForceSave: () -> Unit) {
    val hasErrors = issues.any { !it.warning }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = when {
                hasErrors -> MaterialTheme.colorScheme.errorContainer
                issues.isNotEmpty() -> MaterialTheme.colorScheme.tertiaryContainer
                else -> MaterialTheme.colorScheme.primaryContainer
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (issues.isEmpty() && testPassed) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Teste concluído com sucesso", style = MaterialTheme.typography.titleSmall)
                }
            }
            issues.forEach { issue ->
                Row(verticalAlignment = Alignment.Top) {
                    Icon(if (issue.warning) Icons.Default.Warning else Icons.Default.Error, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        listOfNotNull(issue.property.takeIf { it.isNotBlank() }?.let { humanize(it) }, issue.message).joinToString(": "),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (canForce && issues.isNotEmpty()) {
                TextButton(onClick = onForceSave) { Text("Guardar mesmo assim") }
            }
        }
    }
}

@Composable
private fun PriorityField(value: Int, onChange: (Int) -> Unit) {
    var text by remember { mutableStateOf(value.toString()) }
    val parsed = text.toIntOrNull()
    val invalid = parsed == null || parsed !in 1..50
    OutlinedTextField(
        value = text,
        onValueChange = { v -> text = v; v.toIntOrNull()?.takeIf { it in 1..50 }?.let(onChange) },
        label = { Text("Prioridade") },
        supportingText = { Text(if (invalid) "Entre 1 e 50" else "1 = mais alta, 50 = mais baixa. Por omissão: 25.") },
        isError = invalid,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ImportListOptions(
    obj: JsonObject,
    state: ProviderEditViewModel.State,
    onUpdate: ((JsonObject) -> JsonObject) -> Unit,
) {
    if (obj.containsKey("qualityProfileId") && state.profiles.isNotEmpty()) {
        val current = obj.int("qualityProfileId")
        SelectBox(
            label = "Perfil de qualidade",
            selectedText = state.profiles.firstOrNull { it.id == current }?.name ?: "—",
            help = null,
            options = state.profiles.map { it.name to null },
            onSelect = { i -> onUpdate { it.withKey("qualityProfileId", JsonPrimitive(state.profiles[i].id)) } },
        )
    }
    if (obj.containsKey("rootFolderPath") && state.rootFolders.isNotEmpty()) {
        SelectBox(
            label = "Pasta raiz",
            selectedText = obj.str("rootFolderPath")?.takeIf { it.isNotBlank() } ?: "—",
            help = null,
            options = state.rootFolders.map { it.path to null },
            onSelect = { i -> onUpdate { it.withKey("rootFolderPath", JsonPrimitive(state.rootFolders[i].path)) } },
        )
    }
    ENUM_OPTIONS.forEach { (key, options) ->
        val current = obj.str(key) ?: return@forEach
        SelectBox(
            label = TOP_LABELS[key] ?: humanize(key),
            selectedText = options.firstOrNull { it.first == current }?.second ?: current,
            help = null,
            options = options.map { it.second to null },
            onSelect = { i -> onUpdate { it.withKey(key, JsonPrimitive(options[i].first)) } },
        )
    }
}

// =====================================================================
// Campos de topo (fora de "fields"): toggles, prioridade, opções de listas
// =====================================================================

private fun topLevelToggles(type: ProviderType, obj: JsonObject): List<Pair<String, String>> {
    val keys: List<String> = when (type) {
        ProviderType.INDEXER -> buildList {
            if (obj.bool("supportsRss") != false) add("enableRss")
            if (obj.bool("supportsSearch") != false) {
                add("enableAutomaticSearch"); add("enableInteractiveSearch")
            }
        }
        ProviderType.DOWNLOAD_CLIENT -> listOf("enable", "removeCompletedDownloads", "removeFailedDownloads")
        ProviderType.IMPORT_LIST -> listOf(
            "enabled", "enableAuto", "enableAutomaticAdd", "searchOnAdd", "searchForMissingEpisodes", "seasonFolder",
        )
        ProviderType.NOTIFICATION -> obj.keys
            .filter { k -> NOTIFICATION_TRIGGER.matches(k) || k == "includeHealthWarnings" }
            .filter { k ->
                val supportsKey = if (k == "includeHealthWarnings") "supportsOnHealthIssue"
                else "supports" + k.replaceFirstChar { it.uppercase() }
                obj.bool(supportsKey) != false
            }
            .sortedBy { k -> NOTIFICATION_ORDER.indexOf(k).let { if (it < 0) Int.MAX_VALUE else it } }
        ProviderType.METADATA -> listOf("enable")
    }
    return keys
        .filter { k -> (obj[k] as? JsonPrimitive)?.let { !it.isString && obj.bool(k) != null } == true }
        .map { it to (TOP_LABELS[it] ?: humanize(it)) }
}

private val NOTIFICATION_ORDER = listOf(
    "onGrab", "onDownload", "onImportComplete", "onUpgrade", "onRename",
    "onMovieAdded", "onSeriesAdd", "onMovieDelete", "onSeriesDelete",
    "onMovieFileDelete", "onEpisodeFileDelete", "onMovieFileDeleteForUpgrade", "onEpisodeFileDeleteForUpgrade",
    "onHealthIssue", "includeHealthWarnings", "onHealthRestored", "onApplicationUpdate", "onManualInteractionRequired",
)

private val TOP_LABELS = mapOf(
    "enableRss" to "RSS",
    "enableAutomaticSearch" to "Pesquisa automática",
    "enableInteractiveSearch" to "Pesquisa interativa",
    "enable" to "Ativo",
    "enabled" to "Ativa",
    "removeCompletedDownloads" to "Remover downloads concluídos",
    "removeFailedDownloads" to "Remover downloads falhados",
    "enableAuto" to "Adicionar automaticamente",
    "enableAutomaticAdd" to "Adicionar automaticamente",
    "searchOnAdd" to "Pesquisar ao adicionar",
    "searchForMissingEpisodes" to "Pesquisar episódios em falta",
    "seasonFolder" to "Usar pasta por temporada",
    "onGrab" to "Ao capturar (grab)",
    "onDownload" to "Ao importar",
    "onImportComplete" to "Importação concluída",
    "onUpgrade" to "Ao fazer upgrade",
    "onRename" to "Ao renomear",
    "onMovieAdded" to "Filme adicionado",
    "onSeriesAdd" to "Série adicionada",
    "onMovieDelete" to "Filme eliminado",
    "onSeriesDelete" to "Série eliminada",
    "onMovieFileDelete" to "Ficheiro eliminado",
    "onEpisodeFileDelete" to "Ficheiro de episódio eliminado",
    "onMovieFileDeleteForUpgrade" to "Ficheiro eliminado por upgrade",
    "onEpisodeFileDeleteForUpgrade" to "Ficheiro eliminado por upgrade",
    "onHealthIssue" to "Problema de saúde",
    "includeHealthWarnings" to "Incluir avisos de saúde",
    "onHealthRestored" to "Saúde restaurada",
    "onApplicationUpdate" to "Atualização da aplicação",
    "onManualInteractionRequired" to "Intervenção manual necessária",
    "minimumAvailability" to "Disponibilidade mínima",
    "monitor" to "Monitorizar",
    "shouldMonitor" to "Monitorizar",
    "monitorNewItems" to "Monitorizar novos itens",
    "seriesType" to "Tipo de série",
)

/** Opções conhecidas para campos de topo das listas de importação (valor da API → texto). */
private val ENUM_OPTIONS: List<Pair<String, List<Pair<String, String>>>> = listOf(
    "minimumAvailability" to listOf("announced" to "Anunciado", "inCinemas" to "Nos cinemas", "released" to "Lançado"),
    "monitor" to listOf("movieOnly" to "Só o filme", "movieAndCollection" to "Filme e coleção", "none" to "Nenhum"),
    "shouldMonitor" to listOf(
        "all" to "Todos os episódios", "future" to "Episódios futuros", "missing" to "Episódios em falta",
        "existing" to "Episódios existentes", "recent" to "Episódios recentes", "pilot" to "Piloto",
        "firstSeason" to "Primeira temporada", "lastSeason" to "Última temporada", "none" to "Nenhum",
    ),
    "monitorNewItems" to listOf("all" to "Todos", "none" to "Nenhum"),
    "seriesType" to listOf("standard" to "Normal", "daily" to "Diária", "anime" to "Anime"),
)
