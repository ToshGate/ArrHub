package com.arrhub.app.ui.qbit

import com.arrhub.app.ui.theme.tint
import com.arrhub.app.ui.theme.success
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.arrhub.app.ui.common.InlineMessage
import com.arrhub.app.ui.common.SearchField
import com.arrhub.app.ui.common.Sparkline
import com.arrhub.app.ui.common.StatusPill
import com.arrhub.app.ui.common.ThickProgress
import com.arrhub.app.ui.common.Tone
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.arrhub.app.data.qbit.Torrent
import com.arrhub.app.data.qbit.TorrentFilter
import com.arrhub.app.ui.common.AddFab
import com.arrhub.app.ui.common.AppTopBar
import com.arrhub.app.ui.common.ConfirmDialog
import com.arrhub.app.ui.common.EmptyView
import com.arrhub.app.ui.common.ErrorView
import com.arrhub.app.ui.common.Load
import com.arrhub.app.ui.common.LoadingView
import com.arrhub.app.ui.common.NotConfiguredView
import com.arrhub.app.util.formatBytes
import com.arrhub.app.util.formatDateTime
import com.arrhub.app.util.formatEta
import com.arrhub.app.util.formatSpeed
import kotlinx.coroutines.delay
import java.time.Instant
import java.util.Locale

private const val POLL_INTERVAL_MS = 2_000L

@Composable
fun QbitScreen(
    viewModel: QbitViewModel,
    onMenu: (() -> Unit)?,
    onOpenSettings: () -> Unit,
    incomingLink: String?,
    onLinkConsumed: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var addDialogText by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedHash by rememberSaveable { mutableStateOf<String?>(null) }

    // Atualização em tempo real só enquanto o ecrã está visível (poupa bateria e dados).
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, state.configured) {
        if (state.configured == true) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    viewModel.poll()
                    delay(POLL_INTERVAL_MS)
                }
            }
        }
    }

    LaunchedEffect(incomingLink) {
        if (incomingLink != null) {
            addDialogText = incomingLink
            onLinkConsumed()
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }

    val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = { AppTopBar(title = "qBittorrent", onMenu = onMenu, scrollBehavior = scroll) },
        floatingActionButton = {
            if (state.configured == true) {
                AddFab(onClick = { addDialogText = "" }, contentDescription = "Adicionar torrent")
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        when (state.configured) {
            null -> LoadingView(Modifier.padding(padding))
            false -> NotConfiguredView(
                "qBittorrent",
                onOpenSettings,
                Modifier.padding(padding),
                hint = "Indica o URL (e as credenciais, se forem precisas) nas definições e carrega em Guardar.",
            )
            true -> PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                val all = (state.torrents as? Load.Ready)?.data.orEmpty()
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(key = "speed") { SpeedCard(state, all) }
                    item(key = "search") {
                        SearchField(
                            value = state.query,
                            onValueChange = viewModel::setQuery,
                            placeholder = "Procurar torrents",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item(key = "filters") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(TorrentFilter.entries) { f ->
                                val count = all.count(f.matches)
                                FilterChip(
                                    selected = state.filter == f,
                                    onClick = { viewModel.setFilter(f) },
                                    label = { Text(if (f == TorrentFilter.ALL) "${f.label} · $count" else "${f.label} · $count") },
                                    shape = CircleShape,
                                )
                            }
                        }
                    }
                    if (state.categoryCounts.isNotEmpty()) {
                        item(key = "categories") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item(key = "all-categories") {
                                    FilterChip(
                                        selected = state.category == null,
                                        onClick = { viewModel.setCategory(null) },
                                        leadingIcon = { Icon(Icons.Default.Folder, null, Modifier.size(FilterChipDefaults.IconSize)) },
                                        label = { Text("Todas as categorias") },
                                        shape = CircleShape,
                                    )
                                }
                                if (state.uncategorizedCount > 0) {
                                    item(key = "no-category") {
                                        FilterChip(
                                            selected = state.category == "",
                                            onClick = { viewModel.setCategory(if (state.category == "") null else "") },
                                            label = { Text("Sem categoria · ${state.uncategorizedCount}") },
                                            shape = CircleShape,
                                        )
                                    }
                                }
                                items(state.categoryCounts, key = { "cat-${it.first}" }) { (name, count) ->
                                    FilterChip(
                                        selected = state.category == name,
                                        onClick = { viewModel.setCategory(if (state.category == name) null else name) },
                                        label = { Text("$name · $count") },
                                        shape = CircleShape,
                                    )
                                }
                            }
                        }
                    }
                    when (val t = state.torrents) {
                        Load.Loading -> item(key = "loading") {
                            Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        }
                        is Load.Failed -> item(key = "error") {
                            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Não foi possível carregar", style = MaterialTheme.typography.titleMedium)
                                Text(t.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(onClick = viewModel::refresh) { Text("Tentar novamente") }
                            }
                        }
                        is Load.Ready -> {
                            val visible = state.visible
                            if (visible.isEmpty()) {
                                item(key = "empty") {
                                    InlineMessage(if (t.data.isEmpty()) "Sem torrents" else "Nenhum torrent neste filtro")
                                }
                            }
                            items(visible, key = { it.hash }) { torrent ->
                                TorrentCard(
                                    torrent = torrent,
                                    onClick = { selectedHash = torrent.hash },
                                    onTogglePause = { viewModel.togglePause(torrent) },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    addDialogText?.let { initial ->
        AddTorrentDialog(
            initial = initial,
            categories = state.categories,
            onDismiss = { addDialogText = null },
            onConfirm = { link, category -> addDialogText = null; viewModel.addLink(link, category) },
        )
    }

    val selected = selectedHash?.let { h -> (state.torrents as? Load.Ready)?.data?.firstOrNull { it.hash == h } }
    if (selected != null) {
        TorrentSheet(
            torrent = selected,
            onDismiss = { selectedHash = null },
            onTogglePause = { viewModel.togglePause(selected) },
            onRecheck = { viewModel.recheck(selected) },
            onReannounce = { viewModel.reannounce(selected) },
            onDelete = { files -> selectedHash = null; viewModel.delete(selected, files) },
            categories = state.categoryCounts.map { it.first },
            onChangeCategory = { viewModel.changeCategory(selected, it) },
        )
    }
}

@Composable
private fun stateColor(t: Torrent): Color = when {
    t.isError -> MaterialTheme.colorScheme.error
    t.isPaused -> MaterialTheme.colorScheme.outline
    t.isChecking -> MaterialTheme.colorScheme.tertiary
    t.isSeeding || t.isComplete -> MaterialTheme.colorScheme.success
    else -> MaterialTheme.colorScheme.primary
}

/** Painel do topo: velocidades globais com gráfico do último minuto e contadores. */
@Composable
private fun SpeedCard(state: QbitViewModel.State, all: List<Torrent>) {
    val transfer = state.transfer
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SpeedColumn(
                    label = "Download",
                    icon = Icons.Default.ArrowDownward,
                    value = transfer?.dlSpeed ?: 0,
                    history = state.dlHistory,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                SpeedColumn(
                    label = "Upload",
                    icon = Icons.Default.ArrowUpward,
                    value = transfer?.upSpeed ?: 0,
                    history = state.upHistory,
                    color = com.arrhub.app.ui.theme.Accent.SONARR.tint(),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill("${all.count { it.isDownloading }} a descarregar", Tone.ACCENT)
                StatusPill("${all.count { it.isSeeding }} a partilhar", Tone.SUCCESS)
                val paused = all.count { it.isPaused }
                if (paused > 0) StatusPill("$paused em pausa", Tone.NEUTRAL)
                val errors = all.count { it.isError }
                if (errors > 0) StatusPill("$errors com erro", Tone.ERROR)
                if (transfer != null && transfer.connectionStatus.isNotBlank() && transfer.connectionStatus != "connected") {
                    StatusPill(if (transfer.connectionStatus == "firewalled") "Firewall" else "Desligado", Tone.WARNING)
                }
            }
        }
    }
}

@Composable
private fun SpeedColumn(
    label: String,
    icon: ImageVector,
    value: Long,
    history: List<Long>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(16.dp), tint = color)
            Spacer(Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(formatSpeed(value), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Sparkline(history, color, Modifier.fillMaxWidth().height(36.dp))
    }
}

@Composable
private fun TorrentCard(torrent: Torrent, onClick: () -> Unit, onTogglePause: () -> Unit, modifier: Modifier = Modifier) {
    val color = stateColor(torrent)
    val total = if (torrent.size > 0) torrent.size else torrent.totalSize
    val done = (total * torrent.progress).toLong()
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            // Faixa lateral com a cor do estado.
            Box(Modifier.fillMaxHeight().width(4.dp).background(color))
            Column(Modifier.weight(1f).padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 14.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        torrent.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(top = 2.dp),
                    )
                    FilledTonalIconButton(onClick = onTogglePause, modifier = Modifier.padding(start = 4.dp).size(36.dp)) {
                        Icon(
                            if (torrent.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = if (torrent.isPaused) "Retomar" else "Pausar",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                ThickProgress(torrent.progress.toFloat(), Modifier.fillMaxWidth().padding(end = 10.dp), color = color)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        String.format(Locale.getDefault(), "%.0f%%", torrent.progress * 100),
                        style = MaterialTheme.typography.labelLarge,
                        color = color,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${formatBytes(done)} / ${formatBytes(total)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(torrent.stateLabel, style = MaterialTheme.typography.labelMedium, color = color)
                }
                if (torrent.dlspeed > 0 || torrent.upspeed > 0 || torrent.isDownloading) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ArrowDownward, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatSpeed(torrent.dlspeed), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Icon(Icons.Default.ArrowUpward, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatSpeed(torrent.upspeed), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (torrent.isDownloading) {
                            Spacer(Modifier.width(10.dp))
                            Text("ETA ${formatEta(torrent.eta)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TorrentSheet(
    torrent: Torrent,
    onDismiss: () -> Unit,
    onTogglePause: () -> Unit,
    onRecheck: () -> Unit,
    onReannounce: () -> Unit,
    onDelete: (deleteFiles: Boolean) -> Unit,
    categories: List<String>,
    onChangeCategory: (String) -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var pickCategory by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text(
                torrent.name,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(12.dp))
            val total = if (torrent.size > 0) torrent.size else torrent.totalSize
            InfoRow("Estado", torrent.stateLabel)
            InfoRow("Tamanho", formatBytes(total))
            InfoRow("Descarregado / Enviado", "${formatBytes(torrent.downloaded)} / ${formatBytes(torrent.uploaded)}")
            InfoRow("Rácio", String.format(Locale.getDefault(), "%.2f", torrent.ratio))
            InfoRow("Seeds / Peers", "${torrent.numSeeds} / ${torrent.numLeechs}")
            if (torrent.category.isNotBlank()) InfoRow("Categoria", torrent.category)
            if (torrent.savePath.isNotBlank()) InfoRow("Pasta", torrent.savePath)
            if (torrent.addedOn > 0) InfoRow("Adicionado", formatDateTime(Instant.ofEpochSecond(torrent.addedOn)))
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SheetAction(
                if (torrent.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                if (torrent.isPaused) "Retomar" else "Pausar",
            ) { onTogglePause() }
            SheetAction(Icons.Default.Sync, "Verificar novamente") { onRecheck() }
            SheetAction(Icons.Default.Campaign, "Reanunciar aos trackers") { onReannounce() }
            SheetAction(
                Icons.Default.Folder,
                "Categoria: " + torrent.category.ifBlank { "nenhuma" },
            ) { pickCategory = true }
            SheetAction(Icons.Default.Delete, "Eliminar", MaterialTheme.colorScheme.error) { confirmDelete = true }
        }
    }
    if (pickCategory) {
        CategoryDialog(
            current = torrent.category,
            categories = categories,
            onSelect = { pickCategory = false; onChangeCategory(it) },
            onDismiss = { pickCategory = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Eliminar torrent?",
            text = torrent.name,
            checkboxLabel = "Eliminar também os ficheiros descarregados",
            onConfirm = { files -> confirmDelete = false; onDelete(files) },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.45f))
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.55f))
    }
}

@Composable
private fun SheetAction(
    icon: ImageVector,
    label: String,
    color: Color = Color.Unspecified,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(label, color = color) },
        leadingContent = { Icon(icon, null, tint = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else color) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun AddTorrentDialog(
    initial: String,
    categories: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (link: String, category: String?) -> Unit,
) {
    var link by rememberSaveable { mutableStateOf(initial) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adicionar torrent") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    label = { Text("Link magnet ou URL .torrent") },
                    placeholder = { Text("magnet:?xt=urn:btih:…") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (categories.isNotEmpty()) {
                    Text("Categoria", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories) { c ->
                            FilterChip(
                                selected = category == c,
                                onClick = { category = if (category == c) null else c },
                                label = { Text(c) },
                            )
                        }
                    }
                }
                Text(
                    "Podes colar vários links, um por linha.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = link.isNotBlank(), onClick = { onConfirm(link, category) }) { Text("Adicionar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun CategoryDialog(
    current: String,
    categories: List<String>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Alterar categoria") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                (listOf("") + categories).forEach { c ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(c) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = current == c, onClick = { onSelect(c) })
                        Text(c.ifBlank { "Sem categoria" })
                    }
                }
                if (categories.isEmpty()) {
                    Text(
                        "Não há categorias no qBittorrent. Cria-as na WebUI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
    )
}
