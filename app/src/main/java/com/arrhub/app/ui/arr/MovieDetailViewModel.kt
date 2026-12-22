package com.arrhub.app.ui.arr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrhub.app.data.arr.MovieDetail
import com.arrhub.app.data.arr.RadarrRepository
import com.arrhub.app.data.network.safeCall
import com.arrhub.app.data.network.userMessage
import com.arrhub.app.ui.common.Load
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MovieDetailViewModel(
    private val repo: RadarrRepository,
    private val movieId: Int,
) : ViewModel() {

    data class State(
        val detail: Load<MovieDetail> = Load.Loading,
        val refreshing: Boolean = false,
        val message: String? = null,
        /** true depois de eliminar o filme → o ecrã fecha. */
        val closed: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var loadJob: Job? = null

    init { load() }

    fun load(pull: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (pull) _state.update { it.copy(refreshing = true) }
            safeCall { repo.movieDetail(movieId) }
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

    fun search() = fire("Pesquisa iniciada") { repo.search(movieId) }

    fun toggleMonitored() {
        val d = (_state.value.detail as? Load.Ready)?.data ?: return
        val target = !d.monitored
        // Atualização otimista: muda já no ecrã e confirma com o servidor.
        _state.update { it.copy(detail = Load.Ready(d.copy(monitored = target))) }
        fire(if (target) "Filme monitorizado" else "Filme não monitorizado", reload = true) {
            repo.setMonitored(movieId, target)
            repo.libraryChanged()
        }
    }

    fun delete(deleteFiles: Boolean) {
        viewModelScope.launch {
            safeCall { repo.delete(movieId, deleteFiles) }
                .onSuccess {
                    repo.libraryChanged()
                    _state.update { it.copy(closed = true) }
                }
                .onFailure { e -> _state.update { it.copy(message = e.userMessage()) } }
        }
    }

    fun deleteFile() {
        val fileId = (_state.value.detail as? Load.Ready)?.data?.file?.id ?: return
        fire("Ficheiro eliminado", reload = true) { repo.deleteMovieFile(fileId) }
    }

    private fun fire(success: String, reload: Boolean = false, block: suspend () -> Unit) {
        viewModelScope.launch {
            safeCall { block() }
                .onSuccess {
                    _state.update { it.copy(message = success) }
                    if (reload) load()
                }
                .onFailure { e ->
                    _state.update { it.copy(message = e.userMessage()) }
                    load()
                }
        }
    }
}
