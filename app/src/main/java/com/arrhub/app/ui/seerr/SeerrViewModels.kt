package com.arrhub.app.ui.seerr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrhub.app.data.network.safeCall
import com.arrhub.app.data.network.userMessage
import com.arrhub.app.data.seerr.DiscoverRow
import com.arrhub.app.data.seerr.RequestOptions
import com.arrhub.app.data.seerr.ServerOptions
import com.arrhub.app.data.settings.PosterSize
import com.arrhub.app.data.settings.SeerrDefaults
import com.arrhub.app.data.seerr.BrowseKind
import com.arrhub.app.data.seerr.Company
import com.arrhub.app.data.seerr.GenreSlider
import com.arrhub.app.data.seerr.NETWORKS
import com.arrhub.app.data.seerr.STUDIOS
import com.arrhub.app.data.seerr.TV
import com.arrhub.app.data.seerr.MOVIE
import com.arrhub.app.data.seerr.MediaState
import com.arrhub.app.data.seerr.RequestFilter
import com.arrhub.app.data.seerr.RequestItem
import com.arrhub.app.data.seerr.RequestState
import com.arrhub.app.data.seerr.SearchResult
import com.arrhub.app.data.seerr.SeerrRepository
import com.arrhub.app.data.seerr.SeerrRequest
import com.arrhub.app.ui.common.Load
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val TAB_DISCOVER = 0
const val TAB_MOVIES = 1
const val TAB_TV = 2
const val TAB_REQUESTS = 3

class SeerrViewModel(private val repo: SeerrRepository) : ViewModel() {

    /** Posições das listas: vivem no ViewModel para não voltarem ao topo ao abrir um título ou trocar de separador. */
    val discoverGrid = androidx.compose.foundation.lazy.grid.LazyGridState()
    val requestsList = androidx.compose.foundation.lazy.LazyListState()

    data class State(
        val configured: Boolean? = null,
        val tab: Int = 0,
        val filter: RequestFilter = RequestFilter.ALL,
        val requests: Load<List<RequestItem>> = Load.Loading,
        val hasMore: Boolean = false,
        val loadingMore: Boolean = false,
        val refreshing: Boolean = false,
        val discover: Load<List<Pair<DiscoverRow, List<SearchResult>>>> = Load.Loading,
        val movieGenres: List<GenreSlider> = emptyList(),
        val tvGenres: List<GenreSlider> = emptyList(),
        val studios: List<Company> = STUDIOS,
        val networks: List<Company> = NETWORKS,
        val query: String = "",
        val results: Load<List<SearchResult>>? = null,
        val busy: Set<Int> = emptySet(),
        val message: String? = null,
        val posterSize: PosterSize = PosterSize.MEDIUM,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var requestsJob: Job? = null
    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            repo.configured.collect { configured ->
                _state.update { it.copy(configured = configured) }
                if (configured) { loadRequests(); loadDiscover() }
            }
        }
        viewModelScope.launch { repo.changes.collect { loadRequests(silent = true) } }
        viewModelScope.launch { repo.preferences.collect { p -> _state.update { it.copy(posterSize = p.posterSize) } } }
    }

    fun selectTab(i: Int) = _state.update { it.copy(tab = i) }

    fun setFilter(f: RequestFilter) {
        if (f == _state.value.filter) return
        _state.update { it.copy(filter = f, requests = Load.Loading) }
        loadRequests()
    }

    fun refresh() {
        _state.update { it.copy(refreshing = true) }
        if (_state.value.tab == TAB_REQUESTS) loadRequests(silent = true) else loadDiscover(silent = true)
    }

    fun loadRequests(silent: Boolean = false) {
        requestsJob?.cancel()
        requestsJob = viewModelScope.launch {
            if (!silent) _state.update { it.copy(requests = Load.Loading) }
            val filter = _state.value.filter
            safeCall { repo.requests(filter, skip = 0) }
                .onSuccess { (items, more) -> _state.update { it.copy(requests = Load.Ready(items), hasMore = more, refreshing = false) } }
                .onFailure { e ->
                    _state.update {
                        // Atualizações em segundo plano não apagam a lista já mostrada.
                        if (silent && it.requests is Load.Ready) it.copy(refreshing = false, message = e.userMessage())
                        else it.copy(requests = Load.Failed(e.userMessage()), refreshing = false)
                    }
                }
        }
    }

    fun loadMore() {
        val s = _state.value
        val current = (s.requests as? Load.Ready)?.data ?: return
        if (!s.hasMore || s.loadingMore) return
        _state.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            safeCall { repo.requests(s.filter, skip = current.size) }
                .onSuccess { (items, more) ->
                    _state.update { st ->
                        val existing = (st.requests as? Load.Ready)?.data.orEmpty()
                        val ids = existing.map { it.request.id }.toSet()
                        st.copy(requests = Load.Ready(existing + items.filter { it.request.id !in ids }), hasMore = more, loadingMore = false)
                    }
                }
                .onFailure { e -> _state.update { it.copy(loadingMore = false, message = e.userMessage()) } }
        }
    }

    fun loadDiscover(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) _state.update { it.copy(discover = Load.Loading) }
            val movieGenres = async { safeCall { repo.genres(MOVIE) }.getOrNull() }
            val tvGenres = async { safeCall { repo.genres(TV) }.getOrNull() }
            val studios = async { safeCall { repo.companies(studios = true) }.getOrNull() }
            val networks = async { safeCall { repo.companies(studios = false) }.getOrNull() }
            val rows = DiscoverRow.entries.map { row -> row to async { safeCall { repo.discover(row) } } }
                .map { (row, d) -> row to d.await() }
            val ok = rows.mapNotNull { (row, r) -> r.getOrNull()?.takeIf { it.isNotEmpty() }?.let { row to it } }
            val firstError = rows.firstNotNullOfOrNull { it.second.exceptionOrNull() }
            _state.update {
                it.copy(
                    discover = if (ok.isEmpty() && firstError != null) Load.Failed(firstError.userMessage()) else Load.Ready(ok),
                    refreshing = false,
                )
            }
            val mg = movieGenres.await(); val tg = tvGenres.await()
            val st = studios.await(); val nw = networks.await()
            _state.update {
                it.copy(
                    movieGenres = mg ?: it.movieGenres,
                    tvGenres = tg ?: it.tvGenres,
                    studios = st ?: it.studios,
                    networks = nw ?: it.networks,
                )
            }
        }
    }

    fun setQuery(q: String) {
        _state.update { it.copy(query = q) }
        searchJob?.cancel()
        if (q.isBlank()) { _state.update { it.copy(results = null) }; return }
        searchJob = viewModelScope.launch {
            delay(450)
            _state.update { it.copy(results = Load.Loading) }
            safeCall { repo.search(q) }
                .onSuccess { r -> _state.update { it.copy(results = Load.Ready(r)) } }
                .onFailure { e -> _state.update { it.copy(results = Load.Failed(e.userMessage())) } }
        }
    }

    fun approve(r: SeerrRequest) = act(r.id, "Pedido aprovado") { repo.approve(r.id) }
    fun decline(r: SeerrRequest) = act(r.id, "Pedido recusado") { repo.decline(r.id) }
    fun delete(r: SeerrRequest) = act(r.id, "Pedido apagado") { repo.delete(r.id) }

    private fun act(id: Int, ok: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = it.busy + id) }
            val msg = safeCall { block() }.fold({ ok }, { it.userMessage() })
            _state.update { it.copy(busy = it.busy - id, message = msg) }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
}

/** Uma temporada no ecrã de detalhe: estado atual e se ainda pode ser pedida. */
data class SeasonRow(
    val number: Int,
    val name: String,
    val episodes: Int,
    val airYear: String?,
    val state: MediaState,
) {
    val requestable: Boolean get() = state == MediaState.UNKNOWN || state == MediaState.DELETED
}

data class SeerrDetail(
    val type: String,
    val tmdbId: Int,
    val title: String,
    val year: String?,
    val tagline: String?,
    val overview: String?,
    val posterPath: String?,
    val backdropPath: String?,
    val runtime: Int?,
    val rating: Double?,
    val genres: List<String>,
    val state: MediaState,
    val seasons: List<SeasonRow>,
    val requests: List<SeerrRequest>,
    val downloads: List<com.arrhub.app.data.seerr.DownloadStatus> = emptyList(),
    val cast: List<com.arrhub.app.data.seerr.CastMember> = emptyList(),
    /** "Realização" (filmes) ou "Criação" (séries), com os nomes. */
    val crew: List<Pair<String, String>> = emptyList(),
) {
    val isMovie: Boolean get() = type == MOVIE
    val canRequest: Boolean
        get() = if (isMovie) state == MediaState.UNKNOWN || state == MediaState.DELETED else seasons.any { it.requestable }
}

class SeerrMediaViewModel(
    private val repo: SeerrRepository,
    private val type: String,
    private val tmdbId: Int,
) : ViewModel() {

    data class State(
        val detail: Load<SeerrDetail> = Load.Loading,
        val busy: Boolean = false,
        val message: String? = null,
        /** Servidores/perfis/pastas para o diálogo de pedido (null = ainda não pedidos). */
        val options: Load<List<ServerOptions>>? = null,
        val defaults: SeerrDefaults = SeerrDefaults(),
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch { repo.changes.collect { load(silent = true) } }
        viewModelScope.launch {
            repo.preferences.collect { p -> _state.update { it.copy(defaults = if (type == MOVIE) p.movie else p.tv) } }
        }
    }

    /** Carrega as opções do pedido (uma vez; volta a tentar se falhou). */
    fun loadOptions() {
        if (_state.value.options is Load.Ready || _state.value.options == Load.Loading) return
        viewModelScope.launch {
            _state.update { it.copy(options = Load.Loading) }
            val r = safeCall { repo.requestOptions(type) }
            _state.update { it.copy(options = r.fold({ o -> Load.Ready(o) }, { e -> Load.Failed(e.userMessage()) })) }
        }
    }

    fun request(seasons: List<Int>, opts: RequestOptions?, saveAsDefault: Boolean) {
        if (saveAsDefault && opts != null) {
            viewModelScope.launch {
                val d = SeerrDefaults(opts.serverId, opts.profileId, opts.rootFolder)
                repo.updatePreferences { p -> if (type == MOVIE) p.copy(movie = d) else p.copy(tv = d) }
            }
        }
        if (type == MOVIE) act("Pedido enviado") { repo.requestMovie(tmdbId, opts) }
        else act("Pedido enviado") { repo.requestTv(tmdbId, seasons, opts) }
    }

    fun load(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) _state.update { it.copy(detail = Load.Loading) }
            safeCall { fetch() }
                .onSuccess { d -> _state.update { it.copy(detail = Load.Ready(d)) } }
                .onFailure { e ->
                    _state.update {
                        if (silent && it.detail is Load.Ready) it.copy(message = e.userMessage())
                        else it.copy(detail = Load.Failed(e.userMessage()))
                    }
                }
        }
    }

    private suspend fun fetch(): SeerrDetail = if (type == MOVIE) {
        val m = repo.movie(tmdbId)
        SeerrDetail(
            type, tmdbId, m.title, m.releaseDate?.take(4), m.tagline, m.overview, m.posterPath, m.backdropPath,
            m.runtime, m.voteAverage, m.genres.map { it.name },
            MediaState.of(m.mediaInfo?.status), emptyList(), m.mediaInfo?.requests.orEmpty(),
            m.mediaInfo?.downloadStatus.orEmpty(),
            cast = m.credits.cast.sortedBy { it.order }.take(30),
            crew = listOfNotNull(
                m.credits.crew.filter { it.job == "Director" }.map { it.name }.distinct().takeIf { it.isNotEmpty() }
                    ?.let { "Realização" to it.joinToString(", ") },
                m.credits.crew.filter { it.job == "Screenplay" || it.job == "Writer" }.map { it.name }.distinct().take(3)
                    .takeIf { it.isNotEmpty() }?.let { "Argumento" to it.joinToString(", ") },
            ),
        )
    } else {
        val t = repo.tv(tmdbId)
        val info = t.mediaInfo
        // Temporadas com pedido ativo contam como pendentes, mesmo que o media ainda não o reflita.
        val requested = info?.requests.orEmpty()
            .filter { RequestState.of(it.status) == RequestState.PENDING || RequestState.of(it.status) == RequestState.APPROVED }
            .flatMap { r -> r.seasons.map { it.seasonNumber } }
            .toSet()
        val seasons = t.seasons
            .filter { it.seasonNumber > 0 }
            .sortedByDescending { it.seasonNumber }
            .map { s ->
                var st = MediaState.of(info?.seasons?.firstOrNull { it.seasonNumber == s.seasonNumber }?.status)
                if (st == MediaState.UNKNOWN && s.seasonNumber in requested) st = MediaState.PENDING
                SeasonRow(s.seasonNumber, s.name.ifBlank { "Temporada ${s.seasonNumber}" }, s.episodeCount, s.airDate?.take(4), st)
            }
        SeerrDetail(
            type, tmdbId, t.name, t.firstAirDate?.take(4), t.tagline, t.overview, t.posterPath, t.backdropPath,
            null, t.voteAverage, t.genres.map { it.name },
            MediaState.of(info?.status), seasons, info?.requests.orEmpty(),
            info?.downloadStatus.orEmpty(),
            cast = t.credits.cast.sortedBy { it.order }.take(30),
            crew = listOfNotNull(
                t.createdBy.map { it.name }.distinct().takeIf { it.isNotEmpty() }?.let { "Criação" to it.joinToString(", ") },
            ),
        )
    }

    fun approve(r: SeerrRequest) = act("Pedido aprovado") { repo.approve(r.id) }
    fun decline(r: SeerrRequest) = act("Pedido recusado") { repo.decline(r.id) }

    private fun act(ok: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val msg = safeCall { block() }.fold({ ok }, { it.userMessage() })
            _state.update { it.copy(busy = false, message = msg) }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
}

/** Lista paginada de um género, estúdio ou canal. */
class SeerrBrowseViewModel(
    private val repo: SeerrRepository,
    private val kind: BrowseKind,
    private val id: Int,
) : ViewModel() {

    val grid = androidx.compose.foundation.lazy.grid.LazyGridState()

    data class State(
        val items: Load<List<SearchResult>> = Load.Loading,
        val hasMore: Boolean = false,
        val loadingMore: Boolean = false,
        val page: Int = 0,
        val posterSize: PosterSize = PosterSize.MEDIUM,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch { repo.preferences.collect { p -> _state.update { it.copy(posterSize = p.posterSize) } } }
    }

    fun load() {
        viewModelScope.launch {
            _state.update { State(posterSize = it.posterSize) }
            safeCall { repo.browse(kind, id, 1) }
                .onSuccess { (r, more) -> _state.update { it.copy(items = Load.Ready(r), hasMore = more, page = 1) } }
                .onFailure { e -> _state.update { it.copy(items = Load.Failed(e.userMessage())) } }
        }
    }

    fun loadMore() {
        val s = _state.value
        val current = (s.items as? Load.Ready)?.data ?: return
        if (!s.hasMore || s.loadingMore) return
        _state.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            safeCall { repo.browse(kind, id, s.page + 1) }
                .onSuccess { (r, more) ->
                    val seen = current.map { "${it.mediaType}:${it.id}" }.toSet()
                    _state.update {
                        it.copy(
                            items = Load.Ready(current + r.filter { x -> "${x.mediaType}:${x.id}" !in seen }),
                            hasMore = more, loadingMore = false, page = s.page + 1,
                        )
                    }
                }
                .onFailure { _state.update { it.copy(loadingMore = false, hasMore = false) } }
        }
    }
}

/** "Ver todos" dos géneros, estúdios ou canais. */
enum class CollectionKind(val title: String, val browse: BrowseKind) {
    MOVIE_GENRES("Géneros de filmes", BrowseKind.MOVIE_GENRE),
    TV_GENRES("Géneros de séries", BrowseKind.TV_GENRE),
    STUDIOS("Estúdios", BrowseKind.STUDIO),
    NETWORKS("Canais e plataformas", BrowseKind.NETWORK),
}

/** Cartão de uma coleção: imagem (fundo de género ou logótipo) e nome. */
data class CollectionEntry(val id: Int, val name: String, val image: String?, val isLogo: Boolean)

class SeerrCollectionViewModel(private val repo: SeerrRepository, val kind: CollectionKind) : ViewModel() {
    private val _items = MutableStateFlow<Load<List<CollectionEntry>>>(Load.Loading)
    val items: StateFlow<Load<List<CollectionEntry>>> = _items.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _items.value = Load.Loading
            _items.value = safeCall {
                when (kind) {
                    CollectionKind.MOVIE_GENRES, CollectionKind.TV_GENRES ->
                        repo.genres(if (kind == CollectionKind.MOVIE_GENRES) MOVIE else TV)
                            .map { CollectionEntry(it.id, it.name, com.arrhub.app.data.seerr.tmdbGenreBackdrop(it.backdrops.firstOrNull()), false) }
                    CollectionKind.STUDIOS, CollectionKind.NETWORKS ->
                        repo.companies(studios = kind == CollectionKind.STUDIOS)
                            .map { CollectionEntry(it.id, it.name, com.arrhub.app.data.seerr.tmdbLogo(it.logoPath), true) }
                }
            }.fold({ Load.Ready(it) }, { Load.Failed(it.userMessage()) })
        }
    }
}

/** Separador Filmes ou Séries: catálogo ordenado, com pesquisa só desse tipo e páginas ao deslizar. */
class SeerrCatalogViewModel(private val repo: SeerrRepository, val type: String) : ViewModel() {

    val grid = androidx.compose.foundation.lazy.grid.LazyGridState()

    data class State(
        val sort: com.arrhub.app.data.seerr.CatalogSort = com.arrhub.app.data.seerr.CatalogSort.POPULARITY_DESC,
        val items: Load<List<SearchResult>> = Load.Loading,
        val page: Int = 0,
        val hasMore: Boolean = false,
        val loadingMore: Boolean = false,
        val refreshing: Boolean = false,
        val query: String = "",
        val results: Load<List<SearchResult>>? = null,
        val posterSize: PosterSize = PosterSize.MEDIUM,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private var started = false

    init {
        viewModelScope.launch {
            repo.preferences.collect { p ->
                val saved = runCatching {
                    com.arrhub.app.data.seerr.CatalogSort.valueOf(if (type == MOVIE) p.movieSort else p.tvSort)
                }.getOrDefault(com.arrhub.app.data.seerr.CatalogSort.POPULARITY_DESC)
                val changed = saved != _state.value.sort
                _state.update { it.copy(posterSize = p.posterSize, sort = saved) }
                if (started && changed) load()
            }
        }
    }

    /** Só carrega quando o separador é aberto pela primeira vez (não gasta pedidos ao abrir a app). */
    fun ensureLoaded() {
        if (started) return
        started = true
        load()
    }

    fun setSort(sort: com.arrhub.app.data.seerr.CatalogSort) {
        if (sort == _state.value.sort) return
        // Nova ordenação começa no topo (só aqui; voltar de um detalhe mantém a posição).
        viewModelScope.launch { grid.scrollToItem(0) }
        // Guardada nas preferências; o collect acima recarrega a lista.
        viewModelScope.launch {
            repo.updatePreferences { if (type == MOVIE) it.copy(movieSort = sort.name) else it.copy(tvSort = sort.name) }
        }
    }

    fun refresh() {
        _state.update { it.copy(refreshing = true) }
        load(silent = true)
    }

    fun load(silent: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (!silent) _state.update { it.copy(items = Load.Loading, page = 0, hasMore = false) }
            val sort = _state.value.sort
            safeCall { repo.catalog(type, sort, 1) }
                .onSuccess { (r, more) -> _state.update { it.copy(items = Load.Ready(r), page = 1, hasMore = more, refreshing = false) } }
                .onFailure { e -> _state.update { it.copy(items = Load.Failed(e.userMessage()), refreshing = false) } }
        }
    }

    fun loadMore() {
        val s = _state.value
        val current = (s.items as? Load.Ready)?.data ?: return
        if (!s.hasMore || s.loadingMore) return
        _state.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            safeCall { repo.catalog(type, s.sort, s.page + 1) }
                .onSuccess { (r, more) ->
                    _state.update { st ->
                        // Se entretanto mudou a ordenação, descarta esta página.
                        if (st.sort != s.sort) return@update st.copy(loadingMore = false)
                        val have = (st.items as? Load.Ready)?.data ?: current
                        val seen = have.map { it.id }.toSet()
                        st.copy(items = Load.Ready(have + r.filter { it.id !in seen }), page = s.page + 1, hasMore = more, loadingMore = false)
                    }
                }
                .onFailure { _state.update { it.copy(loadingMore = false, hasMore = false) } }
        }
    }

    fun setQuery(q: String) {
        _state.update { it.copy(query = q) }
        searchJob?.cancel()
        if (q.isBlank()) { _state.update { it.copy(results = null) }; return }
        searchJob = viewModelScope.launch {
            delay(450)
            _state.update { it.copy(results = Load.Loading) }
            safeCall { repo.searchType(type, q) }
                .onSuccess { r -> _state.update { it.copy(results = Load.Ready(r)) } }
                .onFailure { e -> _state.update { it.copy(results = Load.Failed(e.userMessage())) } }
        }
    }
}
