package com.arrhub.app.ui.seerr

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import com.arrhub.app.data.seerr.CastMember
import com.arrhub.app.data.seerr.tmdbProfile
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrhub.app.data.seerr.MediaState
import com.arrhub.app.data.seerr.RequestState
import com.arrhub.app.data.seerr.SeerrRequest
import com.arrhub.app.data.seerr.tmdbBackdrop
import com.arrhub.app.data.seerr.tmdbPoster
import com.arrhub.app.ui.arr.FloatingTopBar
import com.arrhub.app.ui.arr.Picker
import com.arrhub.app.data.seerr.RequestOptions
import com.arrhub.app.data.seerr.ServerOptions
import com.arrhub.app.data.settings.SeerrDefaults
import com.arrhub.app.util.formatBytes
import com.arrhub.app.ui.common.*

@Composable
fun SeerrMediaScreen(viewModel: SeerrMediaViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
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
                is Load.Failed -> ErrorView(d.message, onRetry = { viewModel.load() })
                is Load.Ready -> Content(d.data, state, viewModel)
            }
            FloatingTopBar(onBack = onBack, onRefresh = { viewModel.load(silent = true) })
        }
    }
}

@Composable
private fun Content(d: SeerrDetail, state: SeerrMediaViewModel.State, viewModel: SeerrMediaViewModel) {
    val busy = state.busy
    // Temporadas escolhidas para pedir (por omissão, todas as que ainda se podem pedir).
    var selected by remember(d.seasons) { mutableStateOf(d.seasons.filter { it.requestable }.map { it.number }.toSet()) }
    var showRequest by remember { mutableStateOf(false) }
    if (showRequest) {
        RequestDialog(
            title = d.title,
            subtitle = if (d.isMovie) null else seasonsLabel(selected.toList()),
            options = state.options,
            defaults = state.defaults,
            onRetry = { viewModel.loadOptions() },
            onDismiss = { showRequest = false },
            onConfirm = { opts, save ->
                showRequest = false
                viewModel.request(selected.toList(), opts, save)
            },
        )
    }
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 40.dp + navBar),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "hero") {
            HeroHeader(
                title = d.title,
                posterUrl = tmdbPoster(d.posterPath),
                backdropUrl = tmdbBackdrop(d.backdropPath),
                placeholder = if (d.isMovie) Icons.Default.Movie else Icons.Default.LiveTv,
                meta = listOfNotNull(
                    if (d.isMovie) "Filme" else "Série",
                    d.year,
                    d.runtime?.takeIf { it > 0 }?.let { "${it / 60}h ${it % 60}min".removePrefix("0h ") },
                    d.rating?.takeIf { it > 0 }?.let { "★ %.1f".format(it) },
                ).joinToString(" · "),
                chips = d.genres.take(3),
            ) {
                Spacer(Modifier.height(8.dp))
                MediaStatePill(d.state, d.downloads)
            }
        }
        item(key = "action") {
            Column(Modifier.padding(horizontal = 16.dp)) {
                when {
                    d.isMovie && d.canRequest -> Button(
                        onClick = { viewModel.loadOptions(); showRequest = true },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Pedir filme")
                    }
                    !d.isMovie && d.canRequest -> Button(
                        onClick = { viewModel.loadOptions(); showRequest = true },
                        enabled = !busy && selected.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp))
                        Text(
                            when (selected.size) {
                                0 -> "Escolhe as temporadas"
                                d.seasons.count { it.requestable } -> "Pedir todas as temporadas"
                                1 -> "Pedir 1 temporada"
                                else -> "Pedir ${selected.size} temporadas"
                            }
                        )
                    }
                    else -> Text(
                        if (d.state == MediaState.AVAILABLE) "Já está disponível na biblioteca." else "Já foi pedido.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
        d.tagline?.takeIf { it.isNotBlank() }?.let { t ->
            item(key = "tagline") {
                Text(
                    t, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        d.overview?.takeIf { it.isNotBlank() }?.let { o ->
            item(key = "overview") { ExpandableText(o, Modifier.padding(horizontal = 16.dp)) }
        }
        if (d.crew.isNotEmpty()) {
            item(key = "crew") {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    d.crew.forEach { (role, names) ->
                        Row {
                            Text(
                                role, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(96.dp),
                            )
                            Text(names, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        if (d.cast.isNotEmpty()) {
            item(key = "cast") {
                Column {
                    SectionHeader("Elenco", Modifier.padding(horizontal = 16.dp))
                    Spacer(Modifier.height(8.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(d.cast, key = { "cast-${it.id}-${it.order}" }) { c -> CastCard(c) }
                    }
                }
            }
        }
        if (d.requests.isNotEmpty()) {
            item(key = "req-header") { SectionHeader("Pedidos", Modifier.padding(horizontal = 16.dp)) }
            items(d.requests.sortedByDescending { it.id }, key = { "req-${it.id}" }) { r ->
                MediaRequestRow(r, busy, onApprove = { viewModel.approve(r) }, onDecline = { viewModel.decline(r) })
            }
        }
        if (!d.isMovie && d.seasons.isNotEmpty()) {
            item(key = "seasons-header") {
                SectionHeader("Temporadas", Modifier.padding(horizontal = 16.dp)) {
                    val requestable = d.seasons.filter { it.requestable }.map { it.number }.toSet()
                    if (requestable.isNotEmpty()) {
                        TextButton(onClick = { selected = if (selected == requestable) emptySet() else requestable }) {
                            Text(if (selected == requestable) "Nenhuma" else "Todas")
                        }
                    }
                }
            }
            item(key = "seasons") {
                GroupCard(Modifier.padding(horizontal = 16.dp)) {
                    d.seasons.forEach { s ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = s.requestable) {
                                    selected = if (s.number in selected) selected - s.number else selected + s.number
                                }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = !s.requestable || s.number in selected,
                                onCheckedChange = { c -> selected = if (c) selected + s.number else selected - s.number },
                                enabled = s.requestable,
                            )
                            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                Text(s.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    listOfNotNull("${s.episodes} episódios", s.airYear).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!s.requestable) MediaStatePill(s.state)
                            Spacer(Modifier.width(8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaRequestRow(r: SeerrRequest, busy: Boolean, onApprove: () -> Unit, onDecline: () -> Unit) {
    GroupCard(Modifier.padding(horizontal = 16.dp)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.requestedBy?.name ?: "Pedido #${r.id}", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        listOfNotNull(formatSeerrDate(r.createdAt), seasonsLabel(r.seasons.map { it.seasonNumber }), if (r.is4k) "4K" else null)
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val (label, tone) = requestStatus(r)
                StatusPill(label, tone)
            }
            if (RequestState.of(r.status) == RequestState.PENDING) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDecline, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Recusar") }
                    Button(onClick = onApprove, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Aprovar") }
                }
            }
        }
    }
}

/**
 * Opções do pedido, vindas dos servidores Radarr/Sonarr configurados no Seerr:
 * servidor (se houver mais de um), perfil de qualidade e pasta raiz.
 */
@Composable
private fun RequestDialog(
    title: String,
    subtitle: String?,
    options: Load<List<ServerOptions>>?,
    defaults: SeerrDefaults,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (RequestOptions?, saveAsDefault: Boolean) -> Unit,
) {
    val servers = (options as? Load.Ready)?.data.orEmpty()
    var server by remember(servers) {
        mutableStateOf(servers.firstOrNull { it.server.id == defaults.serverId } ?: servers.firstOrNull())
    }
    val sameServer = server?.server?.id == defaults.serverId
    var profile by remember(server) {
        mutableStateOf(
            server?.let { s ->
                s.profiles.firstOrNull { sameServer && it.id == defaults.profileId }
                    ?: s.profiles.firstOrNull { it.id == s.server.activeProfileId }
                    ?: s.profiles.firstOrNull()
            }
        )
    }
    var root by remember(server) {
        mutableStateOf(
            server?.let { s ->
                s.rootFolders.firstOrNull { sameServer && it.path == defaults.rootFolder }
                    ?: s.rootFolders.firstOrNull { it.path == s.server.activeDirectory }
                    ?: s.rootFolders.firstOrNull()
            }
        )
    }
    var saveAsDefault by remember { mutableStateOf(false) }
    val chosen = if (server != null && profile != null && root != null) {
        RequestOptions(server!!.server.id, profile!!.id, root!!.path)
    } else null
    val differs = chosen != null &&
        (chosen.serverId != defaults.serverId || chosen.profileId != defaults.profileId || chosen.rootFolder != defaults.rootFolder)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(title)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (options) {
                    null, Load.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("A carregar perfis e pastas…")
                    }
                    is Load.Failed -> {
                        Text(
                            "Não foi possível carregar os perfis e pastas: ${options.message}\nPodes pedir na mesma com as predefinições do Seerr.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(onClick = onRetry) { Text("Tentar de novo") }
                    }
                    is Load.Ready -> if (servers.isEmpty()) {
                        Text("O Seerr não tem servidores configurados para este tipo de pedido.", color = MaterialTheme.colorScheme.error)
                    } else {
                        if (servers.size > 1) {
                            Picker("Servidor", server?.server?.name, servers, { o -> o.server.name + if (o.server.isDefault) " (predefinido)" else "" }) {
                                server = it
                            }
                        }
                        Picker("Perfil de qualidade", profile?.name, server?.profiles.orEmpty(), { it.name }) { profile = it }
                        Picker(
                            "Pasta raiz",
                            root?.path,
                            server?.rootFolders.orEmpty(),
                            { f -> f.path + (f.freeSpace?.let { " (${formatBytes(it)} livres)" } ?: "") },
                        ) { root = it }
                        if (differs) {
                            Row(
                                Modifier.fillMaxWidth().clickable { saveAsDefault = !saveAsDefault },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = saveAsDefault, onCheckedChange = { saveAsDefault = it })
                                Column {
                                    Text("Guardar como predefinição")
                                    Text(
                                        "Da próxima vez estas opções já vêm escolhidas.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = chosen != null || options is Load.Failed,
                onClick = { onConfirm(chosen, saveAsDefault && differs) },
            ) { Text("Pedir") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun CastCard(c: CastMember) {
    Column(Modifier.width(88.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(76.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Person, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(36.dp))
            tmdbProfile(c.profilePath)?.let { url ->
                AsyncImage(model = url, contentDescription = c.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            c.name, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        c.character?.takeIf { it.isNotBlank() }?.let {
            Text(
                it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
