package com.arrhub.app.ui.seerr

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.arrhub.app.data.network.safeCall
import com.arrhub.app.data.network.userMessage
import com.arrhub.app.data.seerr.MOVIE
import com.arrhub.app.data.seerr.SeerrRepository
import com.arrhub.app.data.seerr.ServerOptions
import com.arrhub.app.data.seerr.TV
import com.arrhub.app.data.settings.PosterSize
import com.arrhub.app.data.settings.SeerrDefaults
import com.arrhub.app.data.settings.SeerrPreferences
import com.arrhub.app.ui.common.AppTopBar
import com.arrhub.app.ui.common.Load
import com.arrhub.app.ui.manage.SelectBox
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SeerrSettingsViewModel(private val repo: SeerrRepository) : ViewModel() {
    data class State(
        val prefs: SeerrPreferences = SeerrPreferences(),
        val movies: Load<List<ServerOptions>> = Load.Loading,
        val tv: Load<List<ServerOptions>> = Load.Loading,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        viewModelScope.launch { repo.preferences.collect { p -> _state.update { it.copy(prefs = p) } } }
        viewModelScope.launch {
            val m = async { safeCall { repo.requestOptions(MOVIE) } }
            val t = async { safeCall { repo.requestOptions(TV) } }
            _state.update {
                it.copy(
                    movies = m.await().fold({ o -> Load.Ready(o) }, { e -> Load.Failed(e.userMessage()) }),
                    tv = t.await().fold({ o -> Load.Ready(o) }, { e -> Load.Failed(e.userMessage()) }),
                )
            }
        }
    }

    fun update(transform: (SeerrPreferences) -> SeerrPreferences) {
        viewModelScope.launch { repo.updatePreferences(transform) }
    }
}

/** Definições do Seerr na app: predefinições dos pedidos e tamanho das capas (como no Radarr/Sonarr). */
@Composable
fun SeerrSettingsScreen(viewModel: SeerrSettingsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { AppTopBar(title = "Definições do Seerr", onBack = onBack) }) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "view") {
                Card("Biblioteca") {
                    SelectBox(
                        label = "Tamanho das capas",
                        selectedText = state.prefs.posterSize.label,
                        help = null,
                        options = PosterSize.entries.map { it.label to null },
                        onSelect = { i -> viewModel.update { it.copy(posterSize = PosterSize.entries[i]) } },
                    )
                }
            }
            item(key = "movies") {
                DefaultsCard("Pedidos de filmes", "Radarr", state.movies, state.prefs.movie) { d ->
                    viewModel.update { it.copy(movie = d) }
                }
            }
            item(key = "tv") {
                DefaultsCard("Pedidos de séries", "Sonarr", state.tv, state.prefs.tv) { d ->
                    viewModel.update { it.copy(tv = d) }
                }
            }
        }
    }
}

@Composable
private fun Card(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun DefaultsCard(
    title: String,
    service: String,
    options: Load<List<ServerOptions>>,
    defaults: SeerrDefaults,
    onChange: (SeerrDefaults) -> Unit,
) {
    Card(title) {
        Text(
            "Vêm escolhidas no diálogo de pedido. Continuas a poder mudar em cada caso.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (options) {
            Load.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            is Load.Failed -> Text(options.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            is Load.Ready -> {
                val servers = options.data
                if (servers.isEmpty()) {
                    Text("O Seerr não tem nenhum $service configurado.", color = MaterialTheme.colorScheme.error)
                    return@Card
                }
                // "Automático" = o que o Seerr tem como predefinido.
                val server = servers.firstOrNull { it.server.id == defaults.serverId }
                val effective = server ?: servers.first()
                if (servers.size > 1) {
                    SelectBox(
                        label = "Servidor $service",
                        selectedText = server?.server?.name ?: "Automático (${effective.server.name})",
                        help = null,
                        options = listOf("Automático" to null) + servers.map { it.server.name to null },
                        onSelect = { i -> onChange(SeerrDefaults(serverId = if (i == 0) null else servers[i - 1].server.id)) },
                    )
                }
                val autoProfile = effective.profiles.firstOrNull { it.id == effective.server.activeProfileId } ?: effective.profiles.firstOrNull()
                SelectBox(
                    label = "Perfil de qualidade",
                    selectedText = effective.profiles.firstOrNull { it.id == defaults.profileId }?.name
                        ?: "Automático (${autoProfile?.name ?: "—"})",
                    help = null,
                    options = listOf("Automático" to null) + effective.profiles.map { it.name to null },
                    onSelect = { i ->
                        onChange(defaults.copy(serverId = effective.server.id, profileId = if (i == 0) null else effective.profiles[i - 1].id))
                    },
                )
                val autoRoot = effective.rootFolders.firstOrNull { it.path == effective.server.activeDirectory } ?: effective.rootFolders.firstOrNull()
                SelectBox(
                    label = "Pasta raiz",
                    selectedText = defaults.rootFolder?.takeIf { p -> effective.rootFolders.any { it.path == p } }
                        ?: "Automático (${autoRoot?.path ?: "—"})",
                    help = null,
                    options = listOf("Automático" to null) + effective.rootFolders.map { it.path to null },
                    onSelect = { i ->
                        onChange(defaults.copy(serverId = effective.server.id, rootFolder = if (i == 0) null else effective.rootFolders[i - 1].path))
                    },
                )
            }
        }
    }
}
