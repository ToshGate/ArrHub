package com.arrhub.app.ui.seerr

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrhub.app.data.seerr.CatalogSort
import com.arrhub.app.data.seerr.MOVIE
import com.arrhub.app.data.settings.PosterSize
import com.arrhub.app.ui.common.*

/**
 * Separador Filmes/Séries: mesma disposição da biblioteca do Radarr/Sonarr (pesquisa + botão à
 * direita como primeiro item da grelha), aqui com o menu de ordenação.
 */
@Composable
fun CatalogTab(viewModel: SeerrCatalogViewModel, onOpenMedia: (String, Int) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val grid = viewModel.grid
    val compact = state.posterSize == PosterSize.SMALL
    val searching = state.results != null

    LaunchedEffect(Unit) { viewModel.ensureLoaded() }
    val nearEnd by remember {
        derivedStateOf {
            val info = grid.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 8
        }
    }
    LaunchedEffect(nearEnd, state.hasMore, searching) {
        if (nearEnd && state.hasMore && !searching) viewModel.loadMore()
    }

    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = viewModel::refresh, modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = grid,
            columns = GridCells.Adaptive(minSize = state.posterSize.minWidthDp.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "search", contentType = "search") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SearchField(
                        value = state.query,
                        onValueChange = viewModel::setQuery,
                        placeholder = if (viewModel.type == MOVIE) "Pesquisar filmes" else "Pesquisar séries",
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(4.dp))
                    SortMenu(state.sort, enabled = !searching, onSelect = viewModel::setSort)
                }
            }
            val list = state.results ?: state.items
            when (list) {
                Load.Loading -> item(span = { GridItemSpan(maxLineSpan) }, key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { CircularProgressIndicator() }
                }
                is Load.Failed -> item(span = { GridItemSpan(maxLineSpan) }, key = "error") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        InlineMessage(list.message, Modifier.padding(top = 24.dp), icon = Icons.Default.CloudOff)
                        if (!searching) TextButton(onClick = { viewModel.load() }) { Text("Tentar de novo") }
                    }
                }
                is Load.Ready -> {
                    if (list.data.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                            InlineMessage("Sem resultados", Modifier.padding(top = 24.dp))
                        }
                    }
                    items(list.data, key = { "${if (searching) "s" else "c"}:${it.id}" }) { r ->
                        MediaTile(r, Modifier.fillMaxWidth()) { onOpenMedia(r.mediaType, r.id) }
                    }
                    if (state.loadingMore && !searching) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "more") {
                            Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }
                        }
                    }
                }
            }
        }
    }
}

/** Botão de ordenação com as opções do Seerr (lista com botões de opção, como no Seerr). */
@Composable
private fun SortMenu(selected: CatalogSort, enabled: Boolean, onSelect: (CatalogSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val active = selected != CatalogSort.POPULARITY_DESC
    Box {
        FilledTonalIconButton(
            onClick = { open = true },
            enabled = enabled,
            colors = if (active) IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) else IconButtonDefaults.filledTonalIconButtonColors(),
        ) { Icon(Icons.AutoMirrored.Filled.Sort, "Ordenar") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                "Ordenar por",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            CatalogSort.entries.forEach { s ->
                DropdownMenuItem(
                    text = { Text(s.label) },
                    trailingIcon = { RadioButton(selected = s == selected, onClick = null) },
                    onClick = { onSelect(s); open = false },
                )
            }
        }
    }
}
