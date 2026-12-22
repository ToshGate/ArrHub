package com.arrhub.app.ui.arr

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrhub.app.data.arr.ArrKind
import com.arrhub.app.data.arr.MediaItem
import com.arrhub.app.data.arr.QueueEntry
import com.arrhub.app.data.arr.UpcomingEntry
import com.arrhub.app.data.settings.PosterSize
import com.arrhub.app.ui.common.AddFab
import com.arrhub.app.ui.common.AppTopBar
import com.arrhub.app.ui.common.ConfirmDialog
import com.arrhub.app.ui.common.EmptyView
import com.arrhub.app.ui.common.ErrorView
import com.arrhub.app.ui.common.InlineMessage
import com.arrhub.app.ui.common.Load
import com.arrhub.app.ui.common.LoadingView
import com.arrhub.app.ui.common.NotConfiguredView
import com.arrhub.app.ui.common.Poster
import com.arrhub.app.ui.common.SearchField
import com.arrhub.app.ui.common.SegmentedTabs
import com.arrhub.app.ui.common.StatTile
import com.arrhub.app.ui.common.StatusPill
import com.arrhub.app.ui.common.ThickProgress
import com.arrhub.app.ui.common.Tone
import com.arrhub.app.ui.common.dataOrNull
import com.arrhub.app.ui.theme.success
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

val ArrKind.placeholderIcon: ImageVector
    get() = if (this == ArrKind.RADARR) Icons.Default.Movie else Icons.Default.LiveTv

@Composable
fun ArrScreen(
    kind: ArrKind,
    viewModel: ArrViewModel,
    onMenu: (() -> Unit)?,
    onAdd: () -> Unit,
    onOpenSettings: () -> Unit,
    /** Abre o ecrã de detalhe do filme/série. */
    onOpenItem: (MediaItem) -> Unit,
    /** Abre as definições do servidor (indexers, clientes, notificações, sistema…). */
    onOpenServerSettings: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior()

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }

    val library = state.library.dataOrNull
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            AppTopBar(
                title = kind.label,
                subtitle = library?.let { "${it.size} ${kind.libraryLabel.lowercase()}" },
                onMenu = onMenu,
                scrollBehavior = scroll,
            ) {
                if (state.configured == true) {
                    IconButton(onClick = viewModel::refresh) { Icon(Icons.Default.Refresh, "Atualizar") }
                    if (onOpenServerSettings != null) {
                        IconButton(onClick = onOpenServerSettings) { Icon(Icons.Default.Tune, "Definições do ${kind.label}") }
                    }
                }
            }
        },
        floatingActionButton = {
            if (state.configured == true && tab == 0) {
                AddFab(onClick = onAdd, contentDescription = kind.addTitle)
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        when (state.configured) {
            null -> LoadingView(Modifier.padding(padding))
            false -> NotConfiguredView(kind.label, onOpenSettings, Modifier.padding(padding))
            true -> Column(Modifier.padding(padding).fillMaxSize()) {
                val queueCount = state.queue.dataOrNull?.size ?: 0
                SegmentedTabs(
                    tabs = listOf(kind.libraryLabel, if (queueCount > 0) "Fila · $queueCount" else "Fila", "Calendário"),
                    selected = tab,
                    onSelect = { tab = it },
                )
                PullToRefreshBox(
                    isRefreshing = state.refreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    when (tab) {
                        0 -> LibraryTab(kind, state, viewModel, onOpenItem)
                        1 -> QueueTab(state.queue, viewModel::refresh, viewModel::removeFromQueue)
                        else -> UpcomingTab(kind, state.upcoming, viewModel::refresh)
                    }
                }
            }
        }
    }
}

// =====================================================================
// Biblioteca
// =====================================================================

@Composable
private fun LibraryTab(
    kind: ArrKind,
    state: ArrViewModel.State,
    viewModel: ArrViewModel,
    onClick: (MediaItem) -> Unit,
) {
    val posterSize = state.posterSize
    val compact = posterSize == PosterSize.SMALL
    when (val library = state.library) {
        Load.Loading -> LoadingView()
        is Load.Failed -> ErrorView(library.message, viewModel::refresh)
        is Load.Ready -> {
            val all = library.data
            val filter = state.filter
            val items = remember(all, filter, state.quickFilter) {
                all.filter(state.quickFilter.matches)
                    .filter { filter.isBlank() || it.title.contains(filter.trim(), ignoreCase = true) }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = posterSize.minWidthDp.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "stats", contentType = "stats") {
                    // Mesma largura (weight) e mesma altura (IntrinsicSize.Min + fillMaxHeight).
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(all.size.toString(), "Total", Modifier.weight(1f).fillMaxHeight())
                        StatTile(
                            all.count { it.downloaded }.toString(),
                            if (kind == ArrKind.RADARR) "Descarregados" else "Completas",
                            Modifier.weight(1f).fillMaxHeight(),
                            Tone.SUCCESS,
                        )
                        val missing = all.count { it.missing }
                        StatTile(missing.toString(), "Em falta", Modifier.weight(1f).fillMaxHeight(), if (missing > 0) Tone.ERROR else Tone.NEUTRAL)
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "search", contentType = "search") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SearchField(
                            value = filter,
                            onValueChange = viewModel::setFilter,
                            placeholder = "Procurar na biblioteca",
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(4.dp))
                        FilterMenu(all, state.quickFilter, viewModel::setQuickFilter)
                    }
                }
                if (items.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "no-results", contentType = "empty") {
                        when {
                            all.isEmpty() -> InlineMessage("Ainda não há ${kind.libraryLabel.lowercase()} na biblioteca")
                            filter.isNotBlank() -> InlineMessage("Nenhum resultado para \"${filter.trim()}\"", icon = Icons.Default.SearchOff)
                            else -> InlineMessage("Nada neste filtro", icon = Icons.Default.SearchOff)
                        }
                    }
                }
                items(items, key = { it.id }, contentType = { "poster" }) { item ->
                    PosterCard(kind, item, compact) { onClick(item) }
                }
            }
        }
    }
}

/** Botão de filtro: fica destacado quando há um filtro ativo. */
@Composable
private fun FilterMenu(all: List<MediaItem>, current: LibraryFilter, onSelect: (LibraryFilter) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val active = current != LibraryFilter.ALL
    Box {
        FilledTonalIconButton(
            onClick = { open = true },
            colors = if (active) {
                IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                IconButtonDefaults.filledTonalIconButtonColors()
            },
        ) { Icon(Icons.Default.FilterList, "Filtrar") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                "Mostrar",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LibraryFilter.entries.forEach { f ->
                DropdownMenuItem(
                    text = { Text("${f.label} · ${all.count(f.matches)}") },
                    onClick = { open = false; onSelect(f) },
                    trailingIcon = {
                        if (f == current) Icon(Icons.Default.Check, "Selecionado", tint = MaterialTheme.colorScheme.primary)
                    },
                )
            }
        }
    }
}

@Composable
private fun PosterCard(kind: ArrKind, item: MediaItem, compact: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable(onClick = onClick)
        ) {
            Poster(item.posterUrl, Modifier.fillMaxWidth(), kind.placeholderIcon)
            StatusBadge(item, Modifier.align(Alignment.TopStart).padding(6.dp))
            item.progress?.let { p ->
                // Séries: progresso de episódios na base da capa.
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                        .padding(start = 8.dp, end = 8.dp, top = 18.dp, bottom = 8.dp)
                ) {
                    ThickProgress(
                        p,
                        Modifier.fillMaxWidth(),
                        color = if (p >= 1f) MaterialTheme.colorScheme.success else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            item.title,
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall,
            maxLines = if (compact) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.year > 0 && !compact) {
            Text(item.year.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StatusBadge(item: MediaItem, modifier: Modifier = Modifier) {
    val (icon, bg, fg) = when {
        item.downloaded -> Triple(Icons.Default.Check, MaterialTheme.colorScheme.success, MaterialTheme.colorScheme.background)
        item.missing -> Triple(Icons.Default.PriorityHigh, MaterialTheme.colorScheme.error, Color.White)
        !item.monitored -> Triple(Icons.Default.BookmarkBorder, Color.Black.copy(alpha = 0.6f), Color.White.copy(alpha = 0.8f))
        else -> Triple(Icons.Default.Schedule, Color.Black.copy(alpha = 0.6f), Color.White.copy(alpha = 0.85f))
    }
    Box(
        modifier.size(24.dp).clip(CircleShape).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, item.status, tint = fg, modifier = Modifier.size(15.dp))
    }
}

// =====================================================================
// Fila
// =====================================================================

@Composable
private fun QueueTab(queue: Load<List<QueueEntry>>, onRetry: () -> Unit, onRemove: (QueueEntry, Boolean) -> Unit) {
    var toRemove by remember { mutableStateOf<QueueEntry?>(null) }
    when (queue) {
        Load.Loading -> LoadingView()
        is Load.Failed -> ErrorView(queue.message, onRetry)
        is Load.Ready -> if (queue.data.isEmpty()) {
            EmptyView("A fila está vazia")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(queue.data, key = { it.id }) { entry ->
                    QueueCard(entry, Modifier.animateItem()) { toRemove = entry }
                }
            }
        }
    }
    toRemove?.let { entry ->
        ConfirmDialog(
            title = "Remover da fila?",
            text = entry.subtitle.ifBlank { entry.title },
            checkboxLabel = "Adicionar à blocklist (não voltar a descarregar esta release)",
            confirmLabel = "Remover",
            onConfirm = { block -> toRemove = null; onRemove(entry, block) },
            onDismiss = { toRemove = null },
        )
    }
}

@Composable
private fun QueueCard(entry: QueueEntry, modifier: Modifier = Modifier, onRemove: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp)) {
            Poster(entry.posterUrl, Modifier.width(52.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(entry.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            entry.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, "Remover", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(10.dp))
                ThickProgress(entry.progress, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${(entry.progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    StatusPill(entry.status, if (entry.error != null) Tone.WARNING else Tone.NEUTRAL)
                    Spacer(Modifier.weight(1f))
                    entry.timeLeft?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                entry.error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary, maxLines = 3)
                }
            }
        }
    }
}

// =====================================================================
// Calendário (agrupado por dia)
// =====================================================================

private val dayFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)

private fun dayLabel(date: LocalDate?): String {
    if (date == null) return "Sem data"
    val today = LocalDate.now()
    return when (date) {
        today -> "Hoje"
        today.plusDays(1) -> "Amanhã"
        today.minusDays(1) -> "Ontem"
        else -> dayFormatter.format(date).replaceFirstChar { it.uppercase() }
    }
}

@Composable
private fun UpcomingTab(kind: ArrKind, upcoming: Load<List<UpcomingEntry>>, onRetry: () -> Unit) {
    when (upcoming) {
        Load.Loading -> LoadingView()
        is Load.Failed -> ErrorView(upcoming.message, onRetry)
        is Load.Ready -> if (upcoming.data.isEmpty()) {
            EmptyView("Nada agendado para os próximos dias")
        } else {
            val zone = remember { ZoneId.systemDefault() }
            val groups = remember(upcoming.data) {
                upcoming.data.groupBy { it.date?.atZone(zone)?.toLocalDate() }.toList()
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                groups.forEach { (date, entries) ->
                    item(key = "day-${date ?: "none"}") {
                        val isToday = date == LocalDate.now()
                        Text(
                            dayLabel(date),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                        )
                    }
                    items(entries, key = { it.id }) { e -> UpcomingCard(kind, e) }
                }
            }
        }
    }
}

@Composable
private fun UpcomingCard(kind: ArrKind, e: UpcomingEntry) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Poster(e.posterUrl, Modifier.width(44.dp), kind.placeholderIcon)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    e.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                if (e.downloaded) Icons.Default.CheckCircle else Icons.Default.CalendarMonth,
                contentDescription = if (e.downloaded) "Descarregado" else "Agendado",
                tint = if (e.downloaded) MaterialTheme.colorScheme.success else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
