package com.arrhub.app.ui.arr

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrhub.app.data.arr.MovieDetail
import com.arrhub.app.ui.common.CircleAction
import com.arrhub.app.ui.common.ConfirmDialog
import com.arrhub.app.ui.common.ErrorView
import com.arrhub.app.ui.common.ExpandableText
import com.arrhub.app.ui.common.GroupCard
import com.arrhub.app.ui.common.HeroHeader
import com.arrhub.app.ui.common.InfoRow
import com.arrhub.app.ui.common.Load
import com.arrhub.app.ui.common.LoadingView
import com.arrhub.app.ui.common.Pill
import com.arrhub.app.ui.common.SectionHeader
import com.arrhub.app.ui.common.StatusPill
import com.arrhub.app.ui.common.Tone
import com.arrhub.app.util.formatBytes
import com.arrhub.app.util.formatDate
import com.arrhub.app.util.parseInstant
import java.util.Locale

@Composable
fun MovieDetailScreen(
    viewModel: MovieDetailViewModel,
    onBack: () -> Unit,
    onInteractiveSearch: (title: String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmDeleteFile by remember { mutableStateOf(false) }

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
                    onRefresh = { viewModel.load(pull = true) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    MovieContent(
                        movie = d.data,
                        onSearch = viewModel::search,
                        onInteractive = { onInteractiveSearch(d.data.title) },
                        onToggleMonitored = viewModel::toggleMonitored,
                        onDelete = { confirmDelete = true },
                        onDeleteFile = { confirmDeleteFile = true },
                    )
                }
            }
            // Barra flutuante por cima do fundo de arte.
            FloatingTopBar(onBack = onBack, onRefresh = { viewModel.load(pull = true) })
        }
    }

    val movie = (state.detail as? Load.Ready)?.data
    if (confirmDelete && movie != null) {
        ConfirmDialog(
            title = "Eliminar ${movie.title}?",
            text = "Será removido do Radarr.",
            checkboxLabel = "Eliminar também os ficheiros do disco",
            onConfirm = { files -> confirmDelete = false; viewModel.delete(files) },
            onDismiss = { confirmDelete = false },
        )
    }
    if (confirmDeleteFile && movie != null) {
        ConfirmDialog(
            title = "Eliminar o ficheiro?",
            text = "O ficheiro é apagado do disco. Se o filme estiver monitorizado, o Radarr pode voltar a descarregá-lo.",
            onConfirm = { confirmDeleteFile = false; viewModel.deleteFile() },
            onDismiss = { confirmDeleteFile = false },
        )
    }
}

/** Botões "voltar" e "atualizar" sobre o fundo, com fundo translúcido para se lerem sobre qualquer imagem. */
@Composable
fun FloatingTopBar(onBack: () -> Unit, onRefresh: (() -> Unit)? = null) {
    val colors = IconButtonDefaults.filledIconButtonColors(
        containerColor = Color.Black.copy(alpha = 0.45f),
        contentColor = Color.White,
    )
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledIconButton(onClick = onBack, colors = colors) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") }
        Spacer(Modifier.weight(1f))
        if (onRefresh != null) {
            FilledIconButton(onClick = onRefresh, colors = colors) { Icon(Icons.Default.Refresh, "Atualizar") }
        }
    }
}

@Composable
private fun MovieContent(
    movie: MovieDetail,
    onSearch: () -> Unit,
    onInteractive: () -> Unit,
    onToggleMonitored: () -> Unit,
    onDelete: () -> Unit,
    onDeleteFile: () -> Unit,
) {
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 40.dp + navBar),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "hero") {
            HeroHeader(
                title = movie.title,
                posterUrl = movie.posterUrl,
                backdropUrl = movie.fanartUrl,
                placeholder = Icons.Default.Movie,
                meta = movie.meta,
                chips = movie.genres,
            )
        }

        item(key = "status") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                StatusPill(
                    movie.status,
                    when {
                        movie.downloaded -> Tone.SUCCESS
                        movie.status == "Em falta" -> Tone.ERROR
                        else -> Tone.NEUTRAL
                    },
                )
                movie.qualityProfile?.let { Pill(it) }
                movie.ratings.forEach { (source, value) ->
                    Pill("$source $value", icon = Icons.Default.Star, contentColor = MaterialTheme.colorScheme.primary)
                }
            }
        }

        item(key = "actions") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                CircleAction(Icons.Default.Search, "Pesquisar", onSearch, highlighted = true)
                CircleAction(Icons.Default.TravelExplore, "Pesquisa interativa", onInteractive)
                CircleAction(
                    if (movie.monitored) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    if (movie.monitored) "Monitorizado" else "Monitorizar",
                    onToggleMonitored,
                )
                CircleAction(Icons.Default.Delete, "Eliminar", onDelete, destructive = true)
            }
        }

        if (!movie.overview.isNullOrBlank()) {
            item(key = "overview") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SectionHeader("Sinopse")
                    Spacer(Modifier.height(6.dp))
                    ExpandableText(movie.overview)
                }
            }
        }

        movie.file?.let { f ->
            item(key = "file") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SectionHeader("Ficheiro") {
                        TextButton(
                            onClick = onDeleteFile,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        ) { Text("Eliminar ficheiro") }
                    }
                    GroupCard {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            f.quality?.quality?.name?.takeIf { it.isNotBlank() }?.let { InfoRow("Qualidade", it) }
                            if (f.size > 0) InfoRow("Tamanho", formatBytes(f.size))
                            f.mediaInfo?.let { m ->
                                val video = listOfNotNull(m.videoCodec, m.resolution, m.videoDynamicRangeType?.takeIf { it.isNotBlank() })
                                if (video.isNotEmpty()) InfoRow("Vídeo", video.joinToString(" · "))
                                val channels = m.audioChannels?.let { String.format(Locale.ROOT, "%.1f", it) }
                                val audio = listOfNotNull(m.audioCodec, channels, m.audioLanguages?.takeIf { it.isNotBlank() })
                                if (audio.isNotEmpty()) InfoRow("Áudio", audio.joinToString(" · "))
                                m.subtitles?.takeIf { it.isNotBlank() }?.let { InfoRow("Legendas", it) }
                            }
                            if (f.languages.isNotEmpty()) InfoRow("Idiomas", f.languages.joinToString(", ") { it.name })
                            f.edition?.takeIf { it.isNotBlank() }?.let { InfoRow("Edição", it) }
                            f.releaseGroup?.takeIf { it.isNotBlank() }?.let { InfoRow("Grupo", it) }
                            parseInstant(f.dateAdded)?.let { InfoRow("Importado", formatDate(it)) }
                            f.relativePath?.let { InfoRow("Ficheiro", it) }
                        }
                    }
                }
            }
        }

        if (movie.releases.isNotEmpty() || movie.path != null || movie.originalTitle != null) {
            item(key = "info") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SectionHeader("Informação")
                    Spacer(Modifier.height(6.dp))
                    GroupCard {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            movie.originalTitle?.let { InfoRow("Título original", it) }
                            movie.releases.forEach { (label, date) -> InfoRow(label, formatDate(date)) }
                            movie.path?.let { InfoRow("Pasta", it) }
                        }
                    }
                }
            }
        }
    }
}
