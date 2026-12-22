package com.arrhub.app.ui.qbit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrhub.app.data.network.safeCall
import com.arrhub.app.data.network.userMessage
import com.arrhub.app.data.qbit.QbitRepository
import com.arrhub.app.data.qbit.Torrent
import com.arrhub.app.data.qbit.TorrentFilter
import com.arrhub.app.data.qbit.TransferInfo
import com.arrhub.app.ui.common.Load
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 60 amostras × 2 s = último minuto (e pouco) de velocidades. */
private const val HISTORY_SIZE = 60

class QbitViewModel(private val repo: QbitRepository) : ViewModel() {

    data class State(
        val configured: Boolean? = null,
        val torrents: Load<List<Torrent>> = Load.Loading,
        val transfer: TransferInfo? = null,
        val categories: List<String> = emptyList(),
        val filter: TorrentFilter = TorrentFilter.ALL,
        /** null = todas; "" = sem categoria; outro = essa categoria. */
        val category: String? = null,
        val query: String = "",
        val refreshing: Boolean = false,
        val message: String? = null,
        /** Últimas velocidades globais (B/s), para o gráfico. */
        val dlHistory: List<Long> = emptyList(),
        val upHistory: List<Long> = emptyList(),
    ) {
        val visible: List<Torrent>
            get() = (torrents as? Load.Ready)?.data.orEmpty()
                .filter(filter.matches)
                .filter { category == null || it.category == category }
                .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }

        /** Categorias do servidor + as que aparecem nos torrents, com contagem (respeita o filtro de estado). */
        val categoryCounts: List<Pair<String, Int>>
            get() {
                val list = (torrents as? Load.Ready)?.data.orEmpty().filter(filter.matches)
                val names = (categories + list.map { it.category }.filter { it.isNotBlank() }).distinct().sortedBy { it.lowercase() }
                return names.map { name -> name to list.count { it.category == name } }
            }

        val uncategorizedCount: Int
            get() = (torrents as? Load.Ready)?.data.orEmpty().filter(filter.matches).count { it.category.isBlank() }
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private val pollLock = Mutex()

    init {
        viewModelScope.launch {
            repo.configured.collect { c ->
                _state.update { it.copy(configured = c, torrents = if (c) it.torrents else Load.Loading) }
                if (c) {
                    poll()
                    loadCategories()
                }
            }
        }
    }

    /** Chamado em ciclo pelo ecrã enquanto está visível (ver QbitScreen). */
    suspend fun poll() {
        if (_state.value.configured != true) return
        if (pollLock.isLocked) return
        pollLock.withLock {
            safeCall {
                coroutineScope {
                    val t = async { repo.torrents() }
                    val i = async { repo.transferInfo() }
                    t.await() to i.await()
                }
            }.onSuccess { (torrents, info) ->
                _state.update {
                    it.copy(
                        torrents = Load.Ready(torrents),
                        transfer = info,
                        dlHistory = (it.dlHistory + info.dlSpeed).takeLast(HISTORY_SIZE),
                        upHistory = (it.upHistory + info.upSpeed).takeLast(HISTORY_SIZE),
                    )
                }
            }.onFailure { e ->
                _state.update {
                    if (it.torrents is Load.Ready) it.copy(message = e.userMessage())
                    else it.copy(torrents = Load.Failed(e.userMessage()))
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true) }
            loadCategories()
            poll()
            _state.update { it.copy(refreshing = false) }
        }
    }

    fun setFilter(f: TorrentFilter) = _state.update { it.copy(filter = f) }
    fun setCategory(c: String?) = _state.update { it.copy(category = c) }
    fun setQuery(q: String) = _state.update { it.copy(query = q) }
    fun messageShown() = _state.update { it.copy(message = null) }

    fun togglePause(t: Torrent) =
        action(if (t.isPaused) "Retomado" else "Em pausa") { if (t.isPaused) repo.resume(t.hash) else repo.pause(t.hash) }

    fun recheck(t: Torrent) = action("A verificar ${t.name}") { repo.recheck(t.hash) }
    fun reannounce(t: Torrent) = action("Reanunciado aos trackers") { repo.reannounce(t.hash) }
    fun delete(t: Torrent, deleteFiles: Boolean) = action("Torrent eliminado") { repo.delete(t.hash, deleteFiles) }
    fun addLink(urls: String, category: String?) = action("Torrent adicionado") { repo.addUrls(urls, category) }

    fun changeCategory(t: Torrent, category: String) = action(
        if (category.isBlank()) "Categoria removida" else "Categoria alterada para $category"
    ) { repo.setCategory(t.hash, category) }

    private suspend fun loadCategories() {
        safeCall { repo.categories() }.onSuccess { cats -> _state.update { it.copy(categories = cats) } }
    }

    private fun action(success: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            safeCall { block() }
                .onSuccess { _state.update { it.copy(message = success) }; poll() }
                .onFailure { e -> _state.update { it.copy(message = e.userMessage()) } }
        }
    }
}
