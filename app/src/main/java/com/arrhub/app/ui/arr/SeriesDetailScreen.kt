package com.arrhub.app.ui.arr

import com.arrhub.app.ui.theme.success
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.arrhub.app.data.arr.EpisodeDetail
import com.arrhub.app.data.arr.SeasonDetail
import com.arrhub.app.data.arr.SeriesDetail
import com.arrhub.app.ui.common.CircleAction
import com.arrhub.app.ui.common.ExpandableText
import com.arrhub.app.ui.common.HeroHeader
import com.arrhub.app.ui.common.Pill
import com.arrhub.app.ui.common.SectionHeader
import com.arrhub.app.ui.common.ThickProgress
import com.arrhub.app.ui.common.ConfirmDialog
import com.arrhub.app.ui.common.ErrorView
import com.arrhub.app.ui.common.Load
import com.arrhub.app.ui.common.LoadingView
import com.arrhub.app.ui.common.Poster
import com.arrhub.app.util.formatBytes
import com.arrhub.app.util.formatDate
import com.arrhub.app.util.formatDateTime
import java.util.Locale

@Composable
fun SeriesDetailScreen(
    viewModel: SeriesDetailViewModel,
    onBack: () -> Unit,
    /** (título, temporada, episódio) → abre a pesquisa interativa. */
    onInteractiveSearch: (title: String, seasonNumber: Int?, episodeId: Int?) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val detail = (state.detail as? Load.Ready)?.data

    // Temporadas abertas (guardado em rotação/processo). Abre a mais recente na 1.ª carga.
    var expanded by rememberSaveable { mutableStateOf(listOf<Int>()) }
    var initialised by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(detail != null) {
        if (detail != null && !initialised) {
            // Abre a temporada mais recente (a primeira da lista).
            expanded = listOfNotNull(detail.seasons.filter { it.number != 0 }.maxByOrNull { it.number }?.number)
            initialised = true
        }
    }

    var selectedEpisodeId by rememberSaveable { mutableStateOf<Int?>(null) }
    var confirmDeleteSeries by remember { mutableStateOf(false) }

    LaunchedEffect(state.closed) { if (state.closed) onBack() }
    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
      Box(Modifier.padding(padding).fillMaxSize()) {
        when (val d = state.detail) {
            Load.Loading -> LoadingView()
            is Load.Failed -> ErrorView(d.message, { viewModel.load() }, Modifier.statusBarsPadding())
            is Load.Ready -> PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = { viewModel.load(pullToRefresh = true) },
                modifier = Modifier.fillMaxSize(),
            ) {
                SeriesContent(
                    detail = d.data,
                    expanded = expanded,
                    onToggleExpanded = { n -> expanded = if (n in expanded) expanded - n else expanded + n },
                    onSearchSeries = viewModel::searchSeries,
                    onToggleSeriesMonitored = viewModel::toggleSeriesMonitored,
                    onDeleteSeries = { confirmDeleteSeries = true },
                    onToggleSeason = viewModel::toggleSeasonMonitored,
                    onSearchSeason = viewModel::searchSeason,
                    onSearchMissing = viewModel::searchMissing,
                    onInteractiveSeason = { season -> onInteractiveSearch("${d.data.title} · ${season.label}", season.number, null) },
                    onEpisodeClick = { selectedEpisodeId = it.id },
                    onToggleEpisode = viewModel::toggleEpisodeMonitored,
                )
            }
        }
        FloatingTopBar(onBack = onBack, onRefresh = { viewModel.load(pullToRefresh = true) })
      }
    }

    val selectedEpisode = selectedEpisodeId?.let { id ->
        detail?.seasons?.asSequence()?.flatMap { it.episodes.asSequence() }?.firstOrNull { it.id == id }
    }
    if (selectedEpisode != null) {
        EpisodeSheet(
            ep = selectedEpisode,
            onDismiss = { selectedEpisodeId = null },
            onSearch = { viewModel.searchEpisode(selectedEpisode) },
            onToggleMonitored = { viewModel.toggleEpisodeMonitored(selectedEpisode) },
            onDeleteFile = { viewModel.deleteEpisodeFile(selectedEpisode) },
            onInteractiveSearch = {
                selectedEpisodeId = null
                onInteractiveSearch("${detail?.title.orEmpty()} · ${selectedEpisode.code}", null, selectedEpisode.id)
            },
        )
    }

    if (confirmDeleteSeries && detail != null) {
        ConfirmDialog(
            title = "Eliminar ${detail.title}?",
            text = "Será removida do Sonarr.",
            checkboxLabel = "Eliminar também os ficheiros do disco",
            onConfirm = { files -> confirmDeleteSeries = false; viewModel.deleteSeries(files) },
            onDismiss = { confirmDeleteSeries = false },
        )
    }
}

@Composable
private fun SeriesContent(
    detail: SeriesDetail,
    expanded: List<Int>,
    onToggleExpanded: (Int) -> Unit,
    onSearchSeries: () -> Unit,
    onToggleSeriesMonitored: () -> Unit,
    onDeleteSeries: () -> Unit,
    onToggleSeason: (SeasonDetail) -> Unit,
    onSearchSeason: (SeasonDetail) -> Unit,
    onSearchMissing: (SeasonDetail) -> Unit,
    onInteractiveSeason: (SeasonDetail) -> Unit,
    onEpisodeClick: (EpisodeDetail) -> Unit,
    onToggleEpisode: (EpisodeDetail) -> Unit,
) {
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp + navBar),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "header") {
            HeroHeader(
                title = detail.title,
                posterUrl = detail.posterUrl,
                backdropUrl = detail.fanartUrl,
                placeholder = Icons.Default.LiveTv,
                meta = listOfNotNull(detail.year.takeIf { it > 0 }?.toString(), detail.status).joinToString(" · "),
                chips = detail.facts,
            )
        }

        detail.nextAiring?.let { next ->
            item(key = "next") {
                Pill(
                    "Próximo episódio · ${formatDateTime(next)}",
                    icon = Icons.Default.Schedule,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        item(key = "actions") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                CircleAction(Icons.Default.Search, "Pesquisar tudo", onSearchSeries, highlighted = true)
                CircleAction(
                    if (detail.monitored) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    if (detail.monitored) "Monitorizada" else "Monitorizar",
                    onToggleSeriesMonitored,
                )
                CircleAction(Icons.Default.Delete, "Eliminar", onDeleteSeries, destructive = true)
            }
        }

        if (!detail.overview.isNullOrBlank()) {
            item(key = "overview") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SectionHeader("Sinopse")
                    Spacer(Modifier.height(6.dp))
                    ExpandableText(detail.overview)
                }
            }
        }

        item(key = "seasons-title") {
            SectionHeader(
                "Temporadas · ${detail.seasons.count { it.number != 0 }}",
                Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
        }

        detail.seasons.forEach { season ->
            val isOpen = season.number in expanded
            item(key = "season-${season.number}") {
                SeasonCard(
                    season = season,
                    expanded = isOpen,
                    onClick = { onToggleExpanded(season.number) },
                    onToggleMonitored = { onToggleSeason(season) },
                    onSearchSeason = { onSearchSeason(season) },
                    onSearchMissing = { onSearchMissing(season) },
                    onInteractive = { onInteractiveSeason(season) },
                    modifier = Modifier.padding(horizontal = 12.dp).animateItem(),
                )
            }
            if (isOpen) {
                if (season.episodes.isEmpty()) {
                    item(key = "season-${season.number}-empty") {
                        Text(
                            "Sem episódios conhecidos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 28.dp).animateItem(),
                        )
                    }
                }
                items(season.episodes, key = { "ep-${it.id}" }, contentType = { "episode" }) { ep ->
                    EpisodeRow(
                        ep = ep,
                        onClick = { onEpisodeClick(ep) },
                        onToggleMonitored = { onToggleEpisode(ep) },
                        modifier = Modifier.padding(start = 20.dp, end = 12.dp).animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SeasonCard(
    season: SeasonDetail,
    expanded: Boolean,
    onClick: () -> Unit,
    onToggleMonitored: () -> Unit,
    onSearchSeason: () -> Unit,
    onSearchMissing: () -> Unit,
    onInteractive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    var menu by remember { mutableStateOf(false) }
    val upcoming = season.episodes.size - season.aired

    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(season.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        buildList {
                            add("${season.downloaded}/${season.aired} episódios")
                            if (upcoming > 0) add("$upcoming por emitir")
                            if (season.missing > 0) add("${season.missing} em falta")
                            if (season.sizeOnDisk > 0) add(formatBytes(season.sizeOnDisk))
                        }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (season.missing > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onToggleMonitored) {
                    Icon(
                        if (season.monitored) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = if (season.monitored) "Deixar de monitorizar temporada" else "Monitorizar temporada",
                        tint = if (season.monitored) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.Search, "Pesquisar") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Pesquisar temporada completa") },
                            onClick = { menu = false; onSearchSeason() },
                        )
                        DropdownMenuItem(
                            text = { Text("Pesquisar só episódios em falta") },
                            enabled = season.missing > 0,
                            onClick = { menu = false; onSearchMissing() },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Pesquisa interativa…") },
                            leadingIcon = { Icon(Icons.Default.TravelExplore, null) },
                            onClick = { menu = false; onInteractive() },
                        )
                    }
                }
                Icon(
                    Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Recolher" else "Expandir",
                    modifier = Modifier.padding(end = 8.dp).rotate(rotation),
                )
            }
            Spacer(Modifier.height(8.dp))
            val fraction = if (season.aired > 0) season.downloaded.toFloat() / season.aired else 0f
            ThickProgress(
                fraction,
                Modifier.fillMaxWidth().padding(end = 12.dp),
                color = if (fraction >= 1f) MaterialTheme.colorScheme.success else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun EpisodeRow(
    ep: EpisodeDetail,
    onClick: () -> Unit,
    onToggleMonitored: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    ep.number.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(ep.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    buildList {
                        add(ep.airDate?.let { formatDate(it) } ?: "Data por anunciar")
                        ep.file?.quality?.quality?.name?.takeIf { it.isNotBlank() }?.let { add(it) }
                        ep.file?.size?.takeIf { it > 0 }?.let { add(formatBytes(it)) }
                    }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            EpisodeStatusIcon(ep)
            IconButton(onClick = onToggleMonitored) {
                Icon(
                    if (ep.monitored) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = if (ep.monitored) "Deixar de monitorizar" else "Monitorizar",
                    tint = if (ep.monitored) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EpisodeStatusIcon(ep: EpisodeDetail) {
    val (icon, tint, label) = when {
        ep.hasFile -> Triple(Icons.Default.CheckCircle, MaterialTheme.colorScheme.primary, "Descarregado")
        !ep.aired -> Triple(Icons.Default.Schedule, MaterialTheme.colorScheme.outline, "Por emitir")
        ep.monitored -> Triple(Icons.Default.ErrorOutline, MaterialTheme.colorScheme.error, "Em falta")
        else -> Triple(Icons.Default.RemoveCircleOutline, MaterialTheme.colorScheme.outline, "Em falta (não monitorizado)")
    }
    Icon(icon, label, tint = tint, modifier = Modifier.size(20.dp))
}

private fun episodeStatusText(ep: EpisodeDetail): String = when {
    ep.hasFile -> "Descarregado"
    !ep.aired -> "Por emitir"
    ep.monitored -> "Em falta"
    else -> "Em falta (não monitorizado)"
}

@Composable
private fun EpisodeSheet(
    ep: EpisodeDetail,
    onDismiss: () -> Unit,
    onSearch: () -> Unit,
    onToggleMonitored: () -> Unit,
    onDeleteFile: () -> Unit,
    onInteractiveSearch: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(ep.code, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(ep.title, style = MaterialTheme.typography.titleLarge)
            Text(
                listOfNotNull(
                    ep.airDate?.let { formatDateTime(it) },
                    ep.runtime.takeIf { it > 0 }?.let { "$it min" },
                    episodeStatusText(ep),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!ep.overview.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(ep.overview, style = MaterialTheme.typography.bodyMedium)
            }

            ep.file?.let { f ->
                Spacer(Modifier.height(16.dp))
                Text("Ficheiro", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                f.quality?.quality?.name?.takeIf { it.isNotBlank() }?.let { DetailRow("Qualidade", it) }
                if (f.size > 0) DetailRow("Tamanho", formatBytes(f.size))
                f.mediaInfo?.let { m ->
                    val video = listOfNotNull(m.videoCodec, m.resolution, m.videoDynamicRangeType?.takeIf { it.isNotBlank() })
                    if (video.isNotEmpty()) DetailRow("Vídeo", video.joinToString(" · "))
                    val channels = m.audioChannels?.let { String.format(Locale.ROOT, "%.1f", it) }
                    val audio = listOfNotNull(m.audioCodec, channels, m.audioLanguages?.takeIf { it.isNotBlank() })
                    if (audio.isNotEmpty()) DetailRow("Áudio", audio.joinToString(" · "))
                    m.subtitles?.takeIf { it.isNotBlank() }?.let { DetailRow("Legendas", it) }
                }
                if (f.languages.isNotEmpty()) DetailRow("Idiomas", f.languages.joinToString(", ") { it.name })
                f.releaseGroup?.takeIf { it.isNotBlank() }?.let { DetailRow("Grupo", it) }
                f.relativePath?.let { DetailRow("Caminho", it) }
            }

            Spacer(Modifier.height(20.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onSearch) {
                    Icon(Icons.Default.Search, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text("Pesquisar")
                }
                FilledTonalButton(onClick = onInteractiveSearch) {
                    Icon(Icons.Default.TravelExplore, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text("Pesquisa interativa")
                }
                OutlinedButton(onClick = onToggleMonitored) {
                    Icon(if (ep.monitored) Icons.Default.BookmarkBorder else Icons.Default.Bookmark, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(if (ep.monitored) "Deixar de monitorizar" else "Monitorizar")
                }
                if (ep.file != null) {
                    TextButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Icon(Icons.Default.Delete, null, Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text("Eliminar ficheiro")
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Eliminar o ficheiro de ${ep.code}?",
            text = "O ficheiro é apagado do disco. Se o episódio estiver monitorizado, o Sonarr pode voltar a descarregá-lo.",
            onConfirm = { confirmDelete = false; onDeleteFile() },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}
