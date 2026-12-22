package com.arrhub.app.ui.arr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrhub.app.data.arr.ArrRepository
import com.arrhub.app.data.arr.LookupResult
import com.arrhub.app.data.arr.MediaItem
import com.arrhub.app.data.arr.QualityProfile
import com.arrhub.app.data.arr.QueueEntry
import com.arrhub.app.data.arr.RootFolder
import com.arrhub.app.data.arr.UpcomingEntry
import com.arrhub.app.data.network.safeCall
import com.arrhub.app.data.settings.ArrPreferences
import com.arrhub.app.data.settings.PosterSize
import com.arrhub.app.data.network.userMessage
import com.arrhub.app.ui.common.Load
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Filtros rápidos da biblioteca. */
enum class LibraryFilter(val label: String, val matches: (MediaItem) -> Boolean) {
    ALL("Todos", { true }),
    MONITORED("Monitorizados", { it.monitored }),
    UNMONITORED("Não monitorizados", { !it.monitored }),
    DOWNLOADED("Descarregados", { it.downloaded }),
    MISSING("Em falta", { it.missing }),
}

class ArrViewModel(private val repo: ArrRepository) : ViewModel() {

    data class State(
        val configured: Boolean? = null,
        val library: Load<List<MediaItem>> = Load.Loading,
        val queue: Load<List<QueueEntry>> = Load.Loading,
        val upcoming: Load<List<UpcomingEntry>> = Load.Loading,
        val refreshing: Boolean = false,
        val filter: String = "",
        val message: String? = null,
        val posterSize: PosterSize = PosterSize.MEDIUM,
        val quickFilter: LibraryFilter = LibraryFilter.ALL,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var refreshJob: Job? = null

    init {
        viewModelScope.launch {
            repo.configured.collect { configured ->
                _state.update { it.copy(configured = configured) }
                if (configured) refresh()
            }
        }
        viewModelScope.launch { repo.changes.collect { refresh() } }
        viewModelScope.launch { repo.preferences.collect { p -> _state.update { it.copy(posterSize = p.posterSize) } } }
    }

    fun setQuickFilter(f: LibraryFilter) = _state.update { it.copy(quickFilter = f) }

    fun setPosterSize(size: PosterSize) {
        _state.update { it.copy(posterSize = size) }
        viewModelScope.launch { repo.updatePreferences { it.copy(posterSize = size) } }
    }

    fun refresh() {
        if (_state.value.configured != true) return
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _state.update { it.copy(refreshing = true) }
            val lib = launch { load({ repo.library() }) { s, v -> s.copy(library = v) } }
            val queue = launch { load({ repo.queue() }) { s, v -> s.copy(queue = v) } }
            val cal = launch { load({ repo.upcoming() }) { s, v -> s.copy(upcoming = v) } }
            lib.join(); queue.join(); cal.join()
            _state.update { it.copy(refreshing = false) }
        }
    }

    /** Em caso de erro mantém os dados antigos (se houver) e mostra um snackbar. */
    private suspend fun <T> load(fetch: suspend () -> T, set: (State, Load<T>) -> State) {
        safeCall { fetch() }
            .onSuccess { data -> _state.update { set(it, Load.Ready(data)) } }
            .onFailure { e ->
                _state.update { s ->
                    val hadData = listOf(s.library, s.queue, s.upcoming).any { it is Load.Ready }
                    if (hadData) s.copy(message = e.userMessage()) else set(s, Load.Failed(e.userMessage()))
                }
            }
    }

    fun setFilter(value: String) = _state.update { it.copy(filter = value) }
    fun messageShown() = _state.update { it.copy(message = null) }

    fun search(item: MediaItem) = action("Pesquisa iniciada: ${item.title}", refreshAfter = false) { repo.search(item.id) }

    fun toggleMonitored(item: MediaItem) = action(
        if (item.monitored) "Deixou de monitorizar ${item.title}" else "A monitorizar ${item.title}"
    ) { repo.setMonitored(item.id, !item.monitored) }

    fun delete(item: MediaItem, deleteFiles: Boolean) =
        action("${item.title} eliminado") { repo.delete(item.id, deleteFiles) }

    fun removeFromQueue(entry: QueueEntry, blocklist: Boolean) =
        action("Removido da fila") { repo.removeFromQueue(entry.id, blocklist) }

    private fun action(success: String, refreshAfter: Boolean = true, block: suspend () -> Unit) {
        viewModelScope.launch {
            safeCall { block() }
                .onSuccess {
                    _state.update { it.copy(message = success) }
                    if (refreshAfter) refresh()
                }
                .onFailure { e -> _state.update { it.copy(message = e.userMessage()) } }
        }
    }
}

class ArrSearchViewModel(private val repo: ArrRepository) : ViewModel() {

    data class State(
        val query: String = "",
        val results: Load<List<LookupResult>>? = null,
        val profiles: List<QualityProfile> = emptyList(),
        val rootFolders: List<RootFolder> = emptyList(),
        val adding: String? = null,
        val added: Set<String> = emptySet(),
        val message: String? = null,
        val preferences: ArrPreferences = ArrPreferences(),
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            safeCall { repo.qualityProfiles() to repo.rootFolders() }
                .onSuccess { (p, r) -> _state.update { it.copy(profiles = p, rootFolders = r) } }
                .onFailure { e -> _state.update { it.copy(message = e.userMessage()) } }
        }
        viewModelScope.launch { repo.preferences.collect { p -> _state.update { it.copy(preferences = p) } } }
    }

    fun setQuery(q: String) = _state.update { it.copy(query = q) }
    fun messageShown() = _state.update { it.copy(message = null) }

    fun search() {
        val term = _state.value.query.trim()
        if (term.length < 2) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _state.update { it.copy(results = Load.Loading) }
            val result: Load<List<LookupResult>> = safeCall { repo.lookup(term) }
                .fold({ Load.Ready(it) }, { Load.Failed(it.userMessage()) })
            _state.update { it.copy(results = result) }
        }
    }

    fun add(result: LookupResult, profileId: Int, rootFolder: String, searchNow: Boolean, saveAsDefault: Boolean) {
        if (saveAsDefault) {
            viewModelScope.launch {
                repo.updatePreferences {
                    it.copy(defaultQualityProfileId = profileId, defaultRootFolder = rootFolder, defaultSearchNow = searchNow)
                }
            }
        }
        viewModelScope.launch {
            _state.update { it.copy(adding = result.key) }
            safeCall { repo.add(result, profileId, rootFolder, searchNow) }
                .onSuccess { _state.update { it.copy(added = it.added + result.key, message = "Adicionado: ${result.title}") } }
                .onFailure { e -> _state.update { it.copy(message = e.userMessage()) } }
            _state.update { it.copy(adding = null) }
        }
    }
}
