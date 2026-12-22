package com.arrhub.app.ui.manage

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrhub.app.data.arr.ArrKind
import com.arrhub.app.data.manage.BackupItem
import com.arrhub.app.data.manage.HealthItem
import com.arrhub.app.data.manage.LogEntry
import com.arrhub.app.data.manage.SystemTask
import com.arrhub.app.ui.common.AppTopBar
import com.arrhub.app.ui.common.ConfirmDialog
import com.arrhub.app.ui.common.ErrorView
import com.arrhub.app.ui.common.InlineMessage
import com.arrhub.app.ui.common.Load
import com.arrhub.app.ui.common.SegmentedTabs
import com.arrhub.app.ui.common.LoadingView
import com.arrhub.app.util.formatBytes
import com.arrhub.app.util.formatDateTime
import com.arrhub.app.util.parseInstant

@Composable
fun SystemScreen(kind: ArrKind, viewModel: SystemViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var confirmRestart by remember { mutableStateOf(false) }

    LaunchedEffect(tab) { viewModel.ensureTab(tab) }
    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }

    Scaffold(
        topBar = {
            AppTopBar(title = "Sistema", subtitle = kind.label, onBack = onBack) {
                if (state.busy) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                IconButton(onClick = { confirmRestart = true }) { Icon(Icons.Default.RestartAlt, "Reiniciar ${kind.label}") }
            }
        },
        floatingActionButton = {
            if (tab == 2) {
                ExtendedFloatingActionButton(
                    text = { Text("Criar backup") },
                    icon = { Icon(Icons.Default.Backup, null) },
                    onClick = { if (!state.busy) viewModel.createBackup() },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            SegmentedTabs(listOf("Estado", "Tarefas", "Backups", "Logs"), tab, { tab = it })
            PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = { viewModel.refresh(tab) },
                modifier = Modifier.fillMaxSize(),
            ) {
                when (tab) {
                    0 -> StatusTab(state)
                    1 -> TasksTab(state, onRun = viewModel::runTask, onRetry = { viewModel.refresh(1) })
                    2 -> BackupsTab(state, onDelete = viewModel::deleteBackup, onRetry = { viewModel.refresh(2) })
                    else -> LogsTab(
                        state,
                        onLevel = viewModel::setLogLevel,
                        onMore = viewModel::loadMoreLogs,
                        onRetry = { viewModel.refresh(3) },
                    )
                }
            }
        }
    }

    if (confirmRestart) {
        ConfirmDialog(
            title = "Reiniciar o ${kind.label}?",
            text = "O serviço fica indisponível durante alguns segundos. Downloads em curso no cliente não são afetados.",
            confirmLabel = "Reiniciar",
            onConfirm = { confirmRestart = false; viewModel.restart() },
            onDismiss = { confirmRestart = false },
        )
    }
}

// ---------- Estado ----------

@Composable
private fun StatusTab(state: SystemViewModel.State) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "health") {
            SectionCard("Saúde") {
                when (val h = state.health) {
                    Load.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    is Load.Failed -> Text(h.message, color = MaterialTheme.colorScheme.error)
                    is Load.Ready -> if (h.data.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Sem problemas")
                        }
                    } else {
                        h.data.forEach { HealthRow(it) }
                    }
                }
            }
        }
        if (state.disks.isNotEmpty()) {
            item(key = "disks") {
                SectionCard("Espaço em disco") {
                    state.disks.forEach { d ->
                        val used = (d.totalSpace - d.freeSpace).coerceAtLeast(0)
                        val fraction = if (d.totalSpace > 0) used.toFloat() / d.totalSpace else 0f
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Storage, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(d.label?.takeIf { it.isNotBlank() } ?: d.path, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${formatBytes(d.freeSpace)} livres", style = MaterialTheme.typography.labelMedium)
                            }
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { fraction },
                                color = if (fraction > 0.9f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                "${formatBytes(used)} de ${formatBytes(d.totalSpace)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        item(key = "status") {
            SectionCard("Informação") {
                when (val s = state.status) {
                    Load.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    is Load.Failed -> Text(s.message, color = MaterialTheme.colorScheme.error)
                    is Load.Ready -> SelectionContainer {
                        Column {
                            s.data.forEach { (label, value) ->
                                val shown = if (label == "Iniciado em") parseInstant(value)?.let { formatDateTime(it) } ?: value else value
                                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(150.dp))
                                    Text(shown, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthRow(h: HealthItem) {
    val (icon, tint) = when {
        h.isError -> Icons.Default.Error to MaterialTheme.colorScheme.error
        h.isWarning -> Icons.Default.Warning to MaterialTheme.colorScheme.tertiary
        else -> Icons.Default.Info to MaterialTheme.colorScheme.primary
    }
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, Modifier.size(18.dp), tint = tint)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(h.message, style = MaterialTheme.typography.bodyMedium)
            h.source?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

// ---------- Tarefas ----------

@Composable
private fun TasksTab(state: SystemViewModel.State, onRun: (SystemTask) -> Unit, onRetry: () -> Unit) {
    when (val t = state.tasks) {
        null, Load.Loading -> LoadingView()
        is Load.Failed -> ErrorView(t.message, onRetry)
        is Load.Ready -> LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            items(t.data, key = { it.id }) { task ->
                val running = state.activeCommands.any { it.name.equals(task.taskName, true) }
                ListItem(
                    headlineContent = { Text(task.name) },
                    supportingContent = {
                        Text(
                            buildList {
                                add(formatInterval(task.interval))
                                parseInstant(task.lastExecution)?.let { add("Última: ${formatDateTime(it)}") }
                                parseInstant(task.nextExecution)?.let { add("Próxima: ${formatDateTime(it)}") }
                            }.joinToString(" · "),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = {
                        if (running) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        } else {
                            IconButton(onClick = { onRun(task) }) { Icon(Icons.Default.PlayArrow, "Executar agora") }
                        }
                    },
                )
            }
        }
    }
}

private fun formatInterval(minutes: Int): String = when {
    minutes <= 0 -> "Manual"
    minutes < 60 -> "A cada $minutes min"
    minutes % 1440 == 0 -> if (minutes == 1440) "Diária" else "A cada ${minutes / 1440} dias"
    minutes % 60 == 0 -> "A cada ${minutes / 60} h"
    else -> "A cada ${minutes / 60} h ${minutes % 60} min"
}

// ---------- Backups ----------

@Composable
private fun BackupsTab(state: SystemViewModel.State, onDelete: (BackupItem) -> Unit, onRetry: () -> Unit) {
    var toDelete by remember { mutableStateOf<BackupItem?>(null) }
    when (val b = state.backups) {
        null, Load.Loading -> LoadingView()
        is Load.Failed -> ErrorView(b.message, onRetry)
        is Load.Ready -> LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
        ) {
            if (b.data.isEmpty()) item { InlineMessage("Ainda não há backups") }
            items(b.data, key = { it.id }) { backup ->
                ListItem(
                    headlineContent = { Text(backup.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(
                            listOfNotNull(
                                parseInstant(backup.time)?.let { formatDateTime(it) },
                                formatBytes(backup.size),
                                backupTypeLabel(backup.type),
                            ).joinToString(" · ")
                        )
                    },
                    leadingContent = { Icon(Icons.Default.Backup, null) },
                    trailingContent = {
                        IconButton(onClick = { toDelete = backup }) { Icon(Icons.Default.Delete, "Eliminar") }
                    },
                )
            }
            item {
                Text(
                    "Para restaurar um backup usa a interface web (o serviço reinicia).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
    toDelete?.let { backup ->
        ConfirmDialog(
            title = "Eliminar backup?",
            text = backup.name,
            onConfirm = { toDelete = null; onDelete(backup) },
            onDismiss = { toDelete = null },
        )
    }
}

private fun backupTypeLabel(type: String): String = when (type.lowercase()) {
    "scheduled" -> "Agendado"
    "manual" -> "Manual"
    "update" -> "Antes de atualização"
    else -> type
}

// ---------- Logs ----------

@Composable
private fun LogsTab(
    state: SystemViewModel.State,
    onLevel: (LogLevel) -> Unit,
    onMore: () -> Unit,
    onRetry: () -> Unit,
) {
    var open by remember { mutableStateOf<LogEntry?>(null) }
    Column(Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(LogLevel.entries) { level ->
                FilterChip(selected = state.logLevel == level, onClick = { onLevel(level) }, label = { Text(level.label) })
            }
        }
        when (val l = state.logs) {
            null, Load.Loading -> LoadingView()
            is Load.Failed -> ErrorView(l.message, onRetry)
            is Load.Ready -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (l.data.isEmpty()) item { InlineMessage("Sem entradas de log") }
                items(l.data, key = { it.id }) { entry ->
                    LogRow(entry) { open = entry }
                    HorizontalDivider()
                }
                if (state.logHasMore) {
                    item(key = "more") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            if (state.loadingMoreLogs) CircularProgressIndicator(Modifier.size(24.dp))
                            else OutlinedButton(onClick = onMore) { Text("Carregar mais") }
                        }
                    }
                }
            }
        }
    }
    open?.let { entry ->
        AlertDialog(
            onDismissRequest = { open = null },
            title = { Text(entry.logger ?: entry.level) },
            text = {
                SelectionContainer {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            listOfNotNull(parseInstant(entry.time)?.let { formatDateTime(it) }, entry.level).joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(entry.message, style = MaterialTheme.typography.bodyMedium)
                        if (!entry.exception.isNullOrBlank()) {
                            Spacer(Modifier.height(12.dp))
                            Text(entry.exceptionType ?: "Exceção", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                            Text(entry.exception, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = null }) { Text("Fechar") } },
        )
    }
}

@Composable
private fun LogRow(entry: LogEntry, onClick: () -> Unit) {
    val color = logColor(entry.level)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Surface(color = color.copy(alpha = 0.15f), shape = MaterialTheme.shapes.small) {
            Text(
                entry.level.uppercase().take(5),
                style = MaterialTheme.typography.labelSmall,
                color = color,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.message, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(parseInstant(entry.time)?.let { formatDateTime(it) }, entry.logger).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun logColor(level: String): Color = when (level.lowercase()) {
    "error", "fatal" -> MaterialTheme.colorScheme.error
    "warn", "warning" -> MaterialTheme.colorScheme.tertiary
    "info" -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}
