package com.arrhub.app.ui.arr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrhub.app.data.arr.EpisodeDetail
import com.arrhub.app.data.arr.SeasonDetail
import com.arrhub.app.data.arr.SeriesDetail
import com.arrhub.app.data.arr.SonarrRepository
import com.arrhub.app.data.network.safeCall
import com.arrhub.app.data.network.userMessage
import com.arrhub.app.ui.common.Load
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SeriesDetailViewModel(
    private val repo: SonarrRepository,
    private val seriesId: Int,
) : ViewModel() {

    data class State(
        val detail: Load<SeriesDetail> = Load.Loading,
        val refreshing: Boolean = false,
        val message: String? = null,
        /** true depois de eliminar a série → o ecrã fecha. */
        val closed: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var loadJob: Job? = null

    init { load() }

    fun load(pullToRefresh: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (pullToRefresh) _state.update { it.copy(refreshing = true) }
            safeCall { repo.seriesDetail(seriesId) }
                .onSuccess { d -> _state.update { it.copy(detail = Load.Ready(d)) } }
                .onFailure { e ->
                    _state.update {
                        if (it.detail is Load.Ready) it.copy(message = e.userMessage())
                        else it.copy(detail = Load.Failed(e.userMessage()))
                    }
                }
            _state.update { it.copy(refreshing = false) }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }

    // ---------- Série ----------

    fun searchSeries() = fire("Pesquisa da série iniciada") { repo.search(seriesId) }

    fun toggleSeriesMonitored() {
        val d = current() ?: return
        val target = !d.monitored
        optimistic({ it.copy(monitored = target) }, if (target) "Série monitorizada" else "Série não monitorizada") {
            repo.setMonitored(seriesId, target)
            repo.libraryChanged()
        }
    }

    fun deleteSeries(deleteFiles: Boolean) {
        viewModelScope.launch {
            safeCall { repo.delete(seriesId, deleteFiles) }
                .onSuccess {
                    repo.libraryChanged()
                    _state.update { it.copy(closed = true) }
                }
                .onFailure { e -> _state.update { it.copy(message = e.userMessage()) } }
        }
    }

    // ---------- Temporadas ----------

    fun searchSeason(season: SeasonDetail) =
        fire("Pesquisa de ${season.label.lowercase()} iniciada") { repo.searchSeason(seriesId, season.number) }

    fun toggleSeasonMonitored(season: SeasonDetail) {
        val target = !season.monitored
        optimistic(
            { d ->
                d.copy(seasons = d.seasons.map { s ->
                    if (s.number != season.number) s
                    else s.copy(monitored = target, episodes = s.episodes.map { it.copy(monitored = target) })
                })
            },
            "${season.label}: ${if (target) "monitorizada" else "não monitorizada"}",
            reloadAfter = true,
        ) { repo.setSeasonMonitored(seriesId, season.number, target) }
    }

    // ---------- Episódios ----------

    fun searchEpisode(ep: EpisodeDetail) = fire("Pesquisa de ${ep.code} iniciada") { repo.searchEpisodes(listOf(ep.id)) }

    /** Pesquisa só os episódios em falta (já emitidos, monitorizados e sem ficheiro) da temporada. */
    fun searchMissing(season: SeasonDetail) {
        val ids = season.episodes.filter { it.aired && it.monitored && !it.hasFile }.map { it.id }
        if (ids.isEmpty()) {
            _state.update { it.copy(message = "Não há episódios em falta") }
            return
        }
        fire("A pesquisar ${ids.size} episódio(s) em falta") { repo.searchEpisodes(ids) }
    }

    fun toggleEpisodeMonitored(ep: EpisodeDetail) {
        val target = !ep.monitored
        optimistic(
            { d -> d.mapEpisode(ep.id) { it.copy(monitored = target) } },
            "${ep.code}: ${if (target) "monitorizado" else "não monitorizado"}",
        ) { repo.setEpisodesMonitored(listOf(ep.id), target) }
    }

    fun deleteEpisodeFile(ep: EpisodeDetail) {
        val fileId = ep.file?.id ?: return
        optimistic(
            { d -> d.mapEpisode(ep.id) { it.copy(hasFile = false, file = null) } },
            "Ficheiro de ${ep.code} eliminado",
            reloadAfter = true,
        ) { repo.deleteEpisodeFile(fileId) }
    }

    // ---------- Helpers ----------

    private fun current(): SeriesDetail? = (_state.value.detail as? Load.Ready)?.data

    private fun SeriesDetail.mapEpisode(id: Int, f: (EpisodeDetail) -> EpisodeDetail) =
        copy(seasons = seasons.map { s -> s.copy(episodes = s.episodes.map { if (it.id == id) f(it) else it }) })

    private fun fire(success: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            safeCall { block() }
                .onSuccess { _state.update { it.copy(message = success) } }
                .onFailure { e -> _state.update { it.copy(message = e.userMessage()) } }
        }
    }

    /** Aplica a alteração já no ecrã; se o servidor falhar, volta a carregar o estado real. */
    private fun optimistic(
        change: (SeriesDetail) -> SeriesDetail,
        success: String,
        reloadAfter: Boolean = false,
        block: suspend () -> Unit,
    ) {
        _state.update { s ->
            val d = (s.detail as? Load.Ready)?.data ?: return@update s
            s.copy(detail = Load.Ready(change(d)))
        }
        viewModelScope.launch {
            safeCall { block() }
                .onSuccess {
                    _state.update { it.copy(message = success) }
                    if (reloadAfter) load()
                }
                .onFailure { e ->
                    _state.update { it.copy(message = e.userMessage()) }
                    load()
                }
        }
    }
}
