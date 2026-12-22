package com.arrhub.app.ui.seerr

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrhub.app.data.seerr.RequestFilter
import com.arrhub.app.data.seerr.BrowseKind
import com.arrhub.app.data.seerr.Company
import com.arrhub.app.data.seerr.DiscoverRow
import com.arrhub.app.data.seerr.GenreSlider
import com.arrhub.app.data.seerr.tmdbGenreBackdrop
import com.arrhub.app.data.seerr.tmdbLogo
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import coil3.compose.AsyncImage
import com.arrhub.app.data.seerr.RequestItem
import com.arrhub.app.data.seerr.SearchResult
import com.arrhub.app.data.seerr.SeerrRequest
import com.arrhub.app.data.seerr.TV
import com.arrhub.app.data.seerr.MediaState
import com.arrhub.app.data.seerr.tmdbPoster
import com.arrhub.app.ui.common.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeerrScreen(
    viewModel: SeerrViewModel,
    moviesViewModel: SeerrCatalogViewModel,
    tvViewModel: SeerrCatalogViewModel,
    onMenu: (() -> Unit)?,
    onOpenSettings: () -> Unit,
    onOpenMedia: (type: String, tmdbId: Int) -> Unit,
    onBrowse: (kind: BrowseKind, id: Int, title: String) -> Unit,
    onCollection: (CollectionKind) -> Unit,
    onOpenSeerrSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var toDelete by remember { mutableStateOf<SeerrRequest?>(null) }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }
    val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            AppTopBar(title = "Seerr", onMenu = onMenu, scrollBehavior = scroll) {
                if (state.configured == true) {
                    IconButton(onClick = onOpenSeerrSettings) { Icon(Icons.Default.Tune, "Definições do Seerr") }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        when (state.configured) {
            null -> LoadingView(Modifier.padding(padding))
            false -> NotConfiguredView(
                "Seerr", onOpenSettings, Modifier.padding(padding),
                hint = "Indica o URL e a API key do Seerr (ou Overseerr/Jellyseerr) nas definições e carrega em Guardar.",
            )
            true -> Column(Modifier.padding(padding).fillMaxSize()) {
                SegmentedTabs(
                    tabs = listOf("Descobrir", "Filmes", "Séries", "Pedidos"),
                    selected = state.tab,
                    onSelect = viewModel::selectTab,
                )
                when (state.tab) {
                    TAB_MOVIES -> CatalogTab(moviesViewModel, onOpenMedia)
                    TAB_TV -> CatalogTab(tvViewModel, onOpenMedia)
                    else -> PullToRefreshBox(
                        isRefreshing = state.refreshing,
                        onRefresh = viewModel::refresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (state.tab == TAB_REQUESTS) {
                            RequestsTab(state, viewModel, onOpenMedia, onDelete = { toDelete = it })
                        } else {
                            DiscoverTab(state, viewModel, onOpenMedia, onBrowse, onCollection)
                        }
                    }
                }
            }
        }
    }

    toDelete?.let { r ->
        ConfirmDialog(
            title = "Apagar pedido?",
            text = "O pedido é removido do Seerr. O que já foi descarregado não é apagado.",
            confirmLabel = "Apagar",
            onConfirm = { viewModel.delete(r); toDelete = null },
            onDismiss = { toDelete = null },
        )
    }
}

@Composable
private fun RequestsTab(
    state: SeerrViewModel.State,
    viewModel: SeerrViewModel,
    onOpenMedia: (String, Int) -> Unit,
    onDelete: (SeerrRequest) -> Unit,
) {
    val listState = viewModel.requestsList
    // Carrega a página seguinte quando faltam poucos itens para o fim.
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearEnd, state.hasMore) { if (nearEnd && state.hasMore) viewModel.loadMore() }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "filters") {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RequestFilter.entries.forEach { f ->
                    FilterChip(
                        selected = state.filter == f,
                        onClick = { viewModel.setFilter(f) },
                        label = { Text(f.label) },
                    )
                }
            }
        }
        when (val r = state.requests) {
            Load.Loading -> item(key = "loading") { Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { CircularProgressIndicator() } }
            is Load.Failed -> item(key = "error") {
                InlineMessage(r.message, Modifier.padding(top = 24.dp), icon = Icons.Default.CloudOff)
                Box(Modifier.fillMaxWidth(), Alignment.Center) { TextButton(onClick = { viewModel.loadRequests() }) { Text("Tentar de novo") } }
            }
            is Load.Ready -> {
                if (r.data.isEmpty()) {
                    item(key = "empty") { InlineMessage("Sem pedidos neste filtro", Modifier.padding(top = 24.dp)) }
                }
                items(r.data, key = { it.request.id }) { item ->
                    RequestCard(
                        item,
                        busy = item.request.id in state.busy,
                        onOpen = { item.request.media?.tmdbId?.takeIf { it > 0 }?.let { onOpenMedia(item.request.type, it) } },
                        onApprove = { viewModel.approve(item.request) },
                        onDecline = { viewModel.decline(item.request) },
                        onDelete = { onDelete(item.request) },
                    )
                }
                if (state.loadingMore) {
                    item(key = "more") { Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) } }
                }
            }
        }
    }
}

@Composable
private fun RequestCard(
    item: RequestItem,
    busy: Boolean,
    onOpen: () -> Unit,
    onApprove: () -> Unit,
    onDecline: () -> Unit,
    onDelete: () -> Unit,
) {
    val r = item.request
    val s = item.summary
    val pending = r.status == 1
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable(onClick = onOpen),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row {
                Poster(
                    tmdbPoster(s?.posterPath),
                    Modifier.width(64.dp),
                    if (r.type == TV) Icons.Default.LiveTv else Icons.Default.Movie,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        s?.title ?: "TMDB ${r.media?.tmdbId ?: "?"}",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = listOfNotNull(
                        if (r.type == TV) "Série" else "Filme",
                        s?.year,
                        seasonsLabel(r.seasons.map { it.seasonNumber }),
                        if (r.is4k) "4K" else null,
                    ).joinToString(" · ")
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        listOfNotNull(r.requestedBy?.name, formatSeerrDate(r.createdAt)).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    val (label, tone) = requestStatus(r)
                    StatusPill(label, tone)
                }
                IconButton(onClick = onDelete, enabled = !busy) { Icon(Icons.Default.DeleteOutline, "Apagar pedido") }
            }
            if (pending) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDecline, enabled = !busy, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Close, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Recusar")
                    }
                    Button(onClick = onApprove, enabled = !busy, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Check, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Aprovar")
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverTab(
    state: SeerrViewModel.State,
    viewModel: SeerrViewModel,
    onOpenMedia: (String, Int) -> Unit,
    onBrowse: (BrowseKind, Int, String) -> Unit,
    onCollection: (CollectionKind) -> Unit,
) {
    val tileWidth = state.posterSize.minWidthDp.dp
    val compact = state.posterSize == com.arrhub.app.data.settings.PosterSize.SMALL
    // Uma só grelha, como na biblioteca do Radarr/Sonarr: o campo de pesquisa é o primeiro item e
    // sobe com o conteúdo (a barra de topo colapsa ao mesmo tempo). Manter o mesmo item "search"
    // entre o Descobrir e os resultados evita perder o foco/teclado enquanto se escreve.
    LazyVerticalGrid(
        state = viewModel.discoverGrid,
        columns = GridCells.Adaptive(minSize = tileWidth),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "search", contentType = "search") {
            SearchField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                placeholder = "Pesquisar filmes e séries",
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val results = state.results
        if (results != null) {
            when (results) {
                Load.Loading -> item(span = { GridItemSpan(maxLineSpan) }, key = "r-loading") {
                    Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { CircularProgressIndicator() }
                }
                is Load.Failed -> item(span = { GridItemSpan(maxLineSpan) }, key = "r-error") {
                    InlineMessage(results.message, Modifier.padding(top = 24.dp), icon = Icons.Default.CloudOff)
                }
                is Load.Ready -> if (results.data.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "r-empty") {
                        InlineMessage("Sem resultados", Modifier.padding(top = 24.dp))
                    }
                } else {
                    items(results.data, key = { "r:${it.mediaType}:${it.id}" }) { r ->
                        MediaTile(r, Modifier.fillMaxWidth()) { onOpenMedia(r.mediaType, r.id) }
                    }
                }
            }
            return@LazyVerticalGrid
        }
        when (val d = state.discover) {
            Load.Loading -> item(span = { GridItemSpan(maxLineSpan) }, key = "d-loading") {
                Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { CircularProgressIndicator() }
            }
            is Load.Failed -> item(span = { GridItemSpan(maxLineSpan) }, key = "d-error") {
                InlineMessage(d.message, Modifier.padding(top = 24.dp), icon = Icons.Default.CloudOff)
            }
            is Load.Ready -> {
                val rows = d.data.toMap()
                // As filas horizontais ocupam a largura toda (anulam o padding lateral da grelha).
                fun row(key: String, content: @Composable () -> Unit) =
                    item(span = { GridItemSpan(maxLineSpan) }, key = key) {
                        Box(Modifier.layout { measurable, constraints ->
                            val extra = 32.dp.roundToPx()
                            val p = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra, minWidth = constraints.minWidth + extra))
                            layout(constraints.maxWidth, p.height) { p.place(-extra / 2, 0) }
                        }) { content() }
                    }
                fun mediaRow(r: DiscoverRow) {
                    val list = rows[r] ?: return
                    row(r.name) {
                        DiscoverSection(r.label, actionLabel = "Ver mais", onAction = { onBrowse(r.browse, 0, r.label) }) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(list, key = { "${it.mediaType}:${it.id}" }) { m ->
                                    MediaTile(m, Modifier.width(tileWidth + 4.dp)) { onOpenMedia(m.mediaType, m.id) }
                                }
                            }
                        }
                    }
                }
                mediaRow(DiscoverRow.TRENDING)
                mediaRow(DiscoverRow.MOVIES)
                mediaRow(DiscoverRow.UPCOMING_MOVIES)
                if (state.movieGenres.isNotEmpty()) row("movie-genres") {
                    GenreRow("Géneros de filmes", state.movieGenres, onAll = { onCollection(CollectionKind.MOVIE_GENRES) }) {
                        onBrowse(BrowseKind.MOVIE_GENRE, it.id, it.name)
                    }
                }
                row("studios") {
                    CompanyRow("Estúdios", state.studios, onAll = { onCollection(CollectionKind.STUDIOS) }) {
                        onBrowse(BrowseKind.STUDIO, it.id, it.name)
                    }
                }
                mediaRow(DiscoverRow.TV_SHOWS)
                mediaRow(DiscoverRow.UPCOMING_TV)
                if (state.tvGenres.isNotEmpty()) row("tv-genres") {
                    GenreRow("Géneros de séries", state.tvGenres, onAll = { onCollection(CollectionKind.TV_GENRES) }) {
                        onBrowse(BrowseKind.TV_GENRE, it.id, it.name)
                    }
                }
                row("networks") {
                    CompanyRow("Canais e plataformas", state.networks, onAll = { onCollection(CollectionKind.NETWORKS) }) {
                        onBrowse(BrowseKind.NETWORK, it.id, it.name)
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverSection(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column {
        SectionHeader(
            title,
            Modifier.padding(start = 16.dp, end = 4.dp),
            action = if (actionLabel != null && onAction != null) ({
                TextButton(onClick = onAction) { Text(actionLabel) }
            }) else null,
        )
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** Cartões de género com uma imagem de fundo, como no Seerr. */
@Composable
private fun GenreRow(title: String, genres: List<GenreSlider>, onAll: () -> Unit, onOpen: (GenreSlider) -> Unit) {
    DiscoverSection(title, "Ver todos", onAll) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(genres, key = { it.id }) { g ->
                ImageCard(
                    label = g.name,
                    image = tmdbGenreBackdrop(g.backdrops.firstOrNull()),
                    isLogo = false,
                    onClick = { onOpen(g) },
                )
            }
        }
    }
}

/** Estúdios / canais: logótipo em branco sobre fundo escuro (ou o nome, se não houver logótipo). */
@Composable
private fun CompanyRow(title: String, companies: List<Company>, onAll: () -> Unit, onOpen: (Company) -> Unit) {
    DiscoverSection(title, "Ver todos", onAll) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(companies, key = { it.id }) { c ->
                ImageCard(label = c.name, image = tmdbLogo(c.logoPath), isLogo = true, onClick = { onOpen(c) })
            }
        }
    }
}

@Composable
internal fun ImageCard(
    label: String,
    image: String?,
    isLogo: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.size(width = 180.dp, height = 100.dp),
) {
    val shape = MaterialTheme.shapes.medium
    Box(
        modifier
            .clip(shape)
            .background(Color(0xFF1B2030))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            AsyncImage(
                model = image,
                contentDescription = label,
                contentScale = if (isLogo) ContentScale.Fit else ContentScale.Crop,
                modifier = if (isLogo) Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 22.dp) else Modifier.fillMaxSize(),
            )
        }
        if (!isLogo) {
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.15f), Color.Black.copy(alpha = 0.7f)))))
        }
        if (!isLogo || image == null) {
            Text(
                label,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
        }
    }
}

@Composable
internal fun MediaTile(r: SearchResult, modifier: Modifier, onClick: () -> Unit) {
    val state = MediaState.of(r.mediaInfo?.status)
    Column(modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick)) {
        Box {
            Poster(tmdbPoster(r.posterPath), Modifier.fillMaxWidth(), if (r.mediaType == TV) Icons.Default.LiveTv else Icons.Default.Movie)
            if (state != MediaState.UNKNOWN) {
                val (label, tone) = mediaStatus(state, r.mediaInfo?.downloadStatus.orEmpty())
                Surface(
                    color = tone.color(),
                    contentColor = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                ) {
                    Text(
                        if (state == MediaState.AVAILABLE) "✓" else label,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(r.displayTitle, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            listOfNotNull(if (r.mediaType == TV) "Série" else "Filme", r.year).joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
