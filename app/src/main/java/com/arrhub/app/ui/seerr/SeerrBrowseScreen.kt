package com.arrhub.app.ui.seerr

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrhub.app.ui.common.*

/** Grelha de um género, estúdio ou canal, com mais páginas ao deslizar. */
@Composable
fun SeerrBrowseScreen(
    title: String,
    subtitle: String,
    viewModel: SeerrBrowseViewModel,
    onBack: () -> Unit,
    onOpenMedia: (String, Int) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val grid = viewModel.grid
    val nearEnd by remember {
        derivedStateOf {
            val info = grid.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 6
        }
    }
    LaunchedEffect(nearEnd, state.hasMore) { if (nearEnd && state.hasMore) viewModel.loadMore() }

    Scaffold(topBar = { AppTopBar(title = title, subtitle = subtitle, onBack = onBack) }) { padding ->
        when (val items = state.items) {
            Load.Loading -> LoadingView(Modifier.padding(padding))
            is Load.Failed -> ErrorView(items.message, onRetry = viewModel::load, modifier = Modifier.padding(padding))
            is Load.Ready -> if (items.data.isEmpty()) {
                InlineMessage("Sem resultados", Modifier.padding(padding).padding(top = 24.dp), icon = Icons.Default.CloudOff)
            } else {
                LazyVerticalGrid(
                    state = grid,
                    columns = GridCells.Adaptive(state.posterSize.minWidthDp.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(padding).fillMaxSize(),
                ) {
                    items(items.data, key = { "${it.mediaType}:${it.id}" }) { r ->
                        MediaTile(r, Modifier.fillMaxWidth()) { onOpenMedia(r.mediaType, r.id) }
                    }
                    if (state.loadingMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }
                        }
                    }
                }
            }
        }
    }
}

/** "Ver todos": grelha com todos os géneros, estúdios ou canais. */
@Composable
fun SeerrCollectionScreen(
    viewModel: SeerrCollectionViewModel,
    onBack: () -> Unit,
    onOpen: (CollectionEntry) -> Unit,
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    Scaffold(topBar = { AppTopBar(title = viewModel.kind.title, onBack = onBack) }) { padding ->
        when (val l = items) {
            Load.Loading -> LoadingView(Modifier.padding(padding))
            is Load.Failed -> ErrorView(l.message, onRetry = viewModel::load, modifier = Modifier.padding(padding))
            is Load.Ready -> LazyVerticalGrid(
                columns = GridCells.Adaptive(160.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                items(l.data, key = { it.id }) { e ->
                    ImageCard(
                        label = e.name,
                        image = e.image,
                        isLogo = e.isLogo,
                        onClick = { onOpen(e) },
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                    )
                }
            }
        }
    }
}
