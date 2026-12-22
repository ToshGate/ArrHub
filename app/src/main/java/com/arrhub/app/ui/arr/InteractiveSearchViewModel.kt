package com.arrhub.app.ui.arr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrhub.app.data.arr.ReleaseItem
import com.arrhub.app.data.arr.ReleaseSource
import com.arrhub.app.data.network.safeCall
import com.arrhub.app.data.network.userMessage
import com.arrhub.app.ui.common.Load
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ReleaseSort(val label: String) {
    RECOMMENDED("Recomendado"),
    SEEDERS("Seeders"),
    SIZE("Tamanho"),
    AGE("Mais recentes"),
}

class InteractiveSearchViewModel(private val source: ReleaseSource) : ViewModel() {

    data class State(
        val title: String = "",
        val releases: Load<List<ReleaseItem>> = Load.Loading,
        val sort: ReleaseSort = ReleaseSort.RECOMMENDED,
        val hideRejected: Boolean = false,
        val query: String = "",
        val grabbing: String? = null,
        val grabbed: Set<String> = emptySet(),
        val message: String? = null,
    ) {
        val all: List<ReleaseItem> get() = (releases as? Load.Ready)?.data.orEmpty()

        val visible: List<ReleaseItem>
            get() {
                val filtered = all
                    .filter { !hideRejected || !it.rejected }
                    .filter { query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) }
                return when (sort) {
                    // Ordem do próprio Sonarr/Radarr: aprovadas primeiro, depois pelo "peso" (0 = melhor).
                    ReleaseSort.RECOMMENDED -> filtered.sortedWith(compareBy<ReleaseItem> { it.rejected }.thenBy { it.weight })
                    ReleaseSort.SEEDERS -> filtered.sortedByDescending { it.seeders ?: -1 }
                    ReleaseSort.SIZE -> filtered.sortedByDescending { it.size }
                    ReleaseSort.AGE -> filtered.sortedBy { it.ageHours }
                }
            }
    }

    private val _state = MutableStateFlow(State(title = source.title))
    val state: StateFlow<State> = _state.asStateFlow()
    private var searchJob: Job? = null

    init { search() }

    fun search() {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _state.update { it.copy(releases = Load.Loading) }
            val result: Load<List<ReleaseItem>> = safeCall { source.search() }
                .fold({ Load.Ready(it) }, { Load.Failed(it.userMessage()) })
            _state.update { it.copy(releases = result) }
        }
    }

    fun setSort(sort: ReleaseSort) = _state.update { it.copy(sort = sort) }
    fun setHideRejected(hide: Boolean) = _state.update { it.copy(hideRejected = hide) }
    fun setQuery(q: String) = _state.update { it.copy(query = q) }
    fun messageShown() = _state.update { it.copy(message = null) }

    fun grab(release: ReleaseItem) {
        viewModelScope.launch {
            _state.update { it.copy(grabbing = release.guid) }
            safeCall { source.grab(release) }
                .onSuccess {
                    _state.update {
                        it.copy(grabbed = it.grabbed + release.guid, message = "Enviado para o cliente de downloads")
                    }
                }
                .onFailure { e -> _state.update { it.copy(message = e.userMessage()) } }
            _state.update { it.copy(grabbing = null) }
        }
    }
}
