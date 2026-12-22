package com.arrhub.app.ui.arr

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrhub.app.data.arr.ReleaseItem
import com.arrhub.app.ui.common.AppTopBar
import com.arrhub.app.ui.common.EmptyView
import com.arrhub.app.ui.common.ErrorView
import com.arrhub.app.ui.common.Load
import com.arrhub.app.ui.common.SearchField
import com.arrhub.app.util.formatBytes

@Composable
fun InteractiveSearchScreen(serviceLabel: String, viewModel: InteractiveSearchViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var toGrab by remember { mutableStateOf<ReleaseItem?>(null) }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }

    Scaffold(
        topBar = {
            AppTopBar(title = "Pesquisa interativa", subtitle = state.title, onBack = onBack) {
                IconButton(onClick = viewModel::search, enabled = state.releases !is Load.Loading) {
                    Icon(Icons.Default.Refresh, "Pesquisar de novo")
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            when (val r = state.releases) {
                Load.Loading -> SearchingView()
                is Load.Failed -> ErrorView(r.message, viewModel::search)
                is Load.Ready -> {
                    Controls(state, viewModel)
                    val visible = state.visible
                    if (visible.isEmpty()) {
                        EmptyView(if (r.data.isEmpty()) "Os indexers não devolveram resultados" else "Nenhuma release com estes filtros")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 32.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(visible, key = { "${it.indexerId}-${it.guid}" }) { release ->
                                ReleaseCard(
                                    release = release,
                                    grabbing = state.grabbing == release.guid,
                                    grabbed = release.guid in state.grabbed,
                                    onClick = { toGrab = release },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    toGrab?.let { release ->
        GrabDialog(
            serviceLabel = serviceLabel,
            release = release,
            onConfirm = { toGrab = null; viewModel.grab(release) },
            onDismiss = { toGrab = null },
        )
    }
}

@Composable
private fun SearchingView() {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Default.TravelExplore, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        LinearProgressIndicator(Modifier.fillMaxWidth(0.6f))
        Spacer(Modifier.height(16.dp))
        Text("A consultar os indexers…", style = MaterialTheme.typography.titleMedium)
        Text(
            "Pode demorar até um minuto, conforme o número de indexers.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Controls(state: InteractiveSearchViewModel.State, viewModel: InteractiveSearchViewModel) {
    val rejectedCount = state.all.count { it.rejected }
    SearchField(
        value = state.query,
        onValueChange = viewModel::setQuery,
        placeholder = "Filtrar (ex.: 2160p, x265, grupo)",
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    )
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(ReleaseSort.entries) { sort ->
            FilterChip(
                selected = state.sort == sort,
                onClick = { viewModel.setSort(sort) },
                label = { Text(sort.label) },
            )
        }
        item {
            FilterChip(
                selected = state.hideRejected,
                onClick = { viewModel.setHideRejected(!state.hideRejected) },
                label = { Text("Ocultar rejeitadas ($rejectedCount)") },
            )
        }
    }
    Text(
        "${state.visible.size} de ${state.all.size} releases",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

@Composable
private fun ReleaseCard(
    release: ReleaseItem,
    grabbing: Boolean,
    grabbed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = !grabbing && !grabbed,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)) {
            Column(Modifier.weight(1f)) {
                Text(release.title, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (release.quality.isNotBlank()) Tag(release.quality, highlight = true)
                    Tag(formatBytes(release.size))
                    Tag(formatAge(release.ageHours))
                    if (release.isTorrent) {
                        Tag("↑${release.seeders ?: "?"} ↓${release.leechers ?: "?"}")
                    } else {
                        Tag("Usenet")
                    }
                    if (release.indexer.isNotBlank()) Tag(release.indexer)
                    if (release.customFormatScore != 0) {
                        Tag(if (release.customFormatScore > 0) "+${release.customFormatScore}" else "${release.customFormatScore}")
                    }
                    if (release.fullSeason) Tag("Pack da temporada")
                    release.languages.take(3).forEach { Tag(it) }
                }
                if (release.rejected && release.rejections.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Default.ErrorOutline, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            release.rejections.first() +
                                if (release.rejections.size > 1) " (+${release.rejections.size - 1})" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                when {
                    grabbing -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    grabbed -> Icon(Icons.Default.CheckCircle, "Enviado", tint = MaterialTheme.colorScheme.primary)
                    else -> Icon(
                        Icons.Default.Download,
                        "Descarregar",
                        tint = if (release.rejected) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun Tag(text: String, highlight: Boolean = false) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
    }
}

@Composable
private fun GrabDialog(serviceLabel: String, release: ReleaseItem, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (release.rejected) "Descarregar mesmo assim?" else "Descarregar esta release?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(release.title, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    listOf(release.quality, formatBytes(release.size), release.indexer).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (release.rejections.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "O $serviceLabel rejeitou esta release:",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                    release.rejections.forEach {
                        Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(if (release.rejected) "Forçar download" else "Descarregar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

private fun formatAge(hours: Double): String = when {
    hours < 1 -> "${(hours * 60).toInt().coerceAtLeast(1)} min"
    hours < 48 -> "${hours.toInt()} h"
    else -> "${(hours / 24).toInt()} dias"
}
