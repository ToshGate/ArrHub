package com.arrhub.app.data.seerr

import com.arrhub.app.data.network.ApiProvider
import com.arrhub.app.data.network.NotConfiguredException
import com.arrhub.app.data.network.ensureSuccess
import com.arrhub.app.data.settings.ServiceConfig
import com.arrhub.app.data.settings.SeerrPreferences
import com.arrhub.app.data.settings.SettingsRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/** Secções do separador Descobrir. */
enum class DiscoverRow(val path: String, val label: String, val browse: BrowseKind) {
    TRENDING("trending", "Tendências", BrowseKind.TRENDING),
    MOVIES("movies", "Filmes populares", BrowseKind.POPULAR_MOVIES),
    UPCOMING_MOVIES("movies/upcoming", "Brevemente nos cinemas", BrowseKind.UPCOMING_MOVIES),
    TV_SHOWS("tv", "Séries populares", BrowseKind.POPULAR_TV),
    UPCOMING_TV("tv/upcoming", "Novas séries em breve", BrowseKind.UPCOMING_TV),
}

/** Um servidor Radarr/Sonarr do Seerr com os perfis e pastas disponíveis. */
data class ServerOptions(val server: SeerrServer, val profiles: List<SeerrProfile>, val rootFolders: List<SeerrRootFolder>)

/** Listas que se abrem a partir do Descobrir ("Ver mais", género, estúdio ou canal). */
enum class BrowseKind(val mediaType: String) {
    TRENDING(""), POPULAR_MOVIES(MOVIE), UPCOMING_MOVIES(MOVIE), POPULAR_TV(TV), UPCOMING_TV(TV),
    MOVIE_GENRE(MOVIE), TV_GENRE(TV), STUDIO(MOVIE), NETWORK(TV);

    fun path(id: Int) = when (this) {
        TRENDING -> "trending"
        POPULAR_MOVIES -> "movies"
        UPCOMING_MOVIES -> "movies/upcoming"
        POPULAR_TV -> "tv"
        UPCOMING_TV -> "tv/upcoming"
        MOVIE_GENRE -> "movies/genre/$id"
        TV_GENRE -> "tv/genre/$id"
        STUDIO -> "movies/studio/$id"
        NETWORK -> "tv/network/$id"
    }
}

/** Os mesmos estúdios e canais que o Seerr mostra no Descobrir (IDs de empresa/canal do TMDB). */
val STUDIOS = listOf(
    Company(2, "Disney"), Company(127928, "20th Century Studios"), Company(34, "Sony Pictures"),
    Company(174, "Warner Bros. Pictures"), Company(33, "Universal"), Company(4, "Paramount"),
    Company(3, "Pixar"), Company(521, "DreamWorks"), Company(420, "Marvel Studios"),
    Company(9993, "DC"), Company(41077, "A24"), Company(1632, "Lionsgate"),
)

val NETWORKS = listOf(
    Company(213, "Netflix"), Company(2739, "Disney+"), Company(1024, "Prime Video"),
    Company(2552, "Apple TV+"), Company(3186, "HBO Max"), Company(49, "HBO"),
    Company(453, "Hulu"), Company(4330, "Paramount+"), Company(3353, "Peacock"),
    Company(4353, "Discovery+"), Company(4, "BBC One"), Company(2, "ABC"),
    Company(6, "NBC"), Company(16, "CBS"), Company(19, "FOX"), Company(174, "AMC"),
    Company(67, "Showtime"), Company(318, "Starz"), Company(71, "The CW"),
    Company(56, "Cartoon Network"), Company(80, "Adult Swim"), Company(13, "Nickelodeon"),
)

class SeerrRepository(
    private val settings: SettingsRepository,
    private val provider: ApiProvider,
) {
    val configured: Flow<Boolean> =
        settings.settings.map { it?.seerr?.isArrConfigured == true }.distinctUntilChanged()

    /** Avisa os ecrãs quando um pedido é criado/aprovado/recusado/apagado. */
    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val changes: SharedFlow<Unit> = _changes

    /** Títulos/capas por "tipo:tmdbId": não mudam, por isso ficam em memória. */
    private val summaries = ConcurrentHashMap<String, MediaSummary>()
    private val lookups = Semaphore(6)

    private suspend fun api(): SeerrApi {
        val cfg = settings.current().let { it.effective(it.seerr) }
        if (!cfg.isArrConfigured) throw NotConfiguredException()
        return provider.seerr(cfg)
    }

    suspend fun test(cfg: ServiceConfig): String {
        val api = provider.seerr(cfg)
        // 1) chega ao servidor? (o /status responde mesmo sem API key)
        val status = api.status()
        // 2) a API key é aceite? Sem isto, o teste passava com uma chave errada e os
        //    separadores davam 403 "You do not have permission to access this endpoint".
        val user = try {
            api.me()
        } catch (e: retrofit2.HttpException) {
            if (e.code() == 401 || e.code() == 403) {
                throw IllegalArgumentException(
                    "O Seerr ${status.version} respondeu, mas recusou a API key (HTTP ${e.code()}). " +
                        "Copia-a de novo de Definições → Geral → API Key (sem espaços)."
                )
            }
            throw e
        }
        return "Seerr ${status.version} · ${user.name}".trim()
    }

    suspend fun requests(filter: RequestFilter, skip: Int, take: Int = 20): Pair<List<RequestItem>, Boolean> {
        val page = api().requests(take = take, skip = skip, filter = filter.api)
        val items = coroutineScope {
            page.results.map { r ->
                async { RequestItem(r, runCatching { summary(r) }.getOrNull()) }
            }.awaitAll()
        }
        val hasMore = skip + page.results.size < page.pageInfo.results
        return items to hasMore
    }

    private suspend fun summary(r: SeerrRequest): MediaSummary? {
        val tmdbId = r.media?.tmdbId?.takeIf { it > 0 } ?: return null
        val key = "${r.type}:$tmdbId"
        summaries[key]?.let { return it }
        return lookups.withPermit {
            val s = if (r.type == TV) {
                api().tv(tmdbId).let { MediaSummary(it.name, it.firstAirDate?.take(4), it.posterPath, it.backdropPath) }
            } else {
                api().movie(tmdbId).let { MediaSummary(it.title, it.releaseDate?.take(4), it.posterPath, it.backdropPath) }
            }
            summaries[key] = s
            s
        }
    }

    suspend fun approve(id: Int) = action { api().setStatus(id, "approve").ensureSuccess() }
    suspend fun decline(id: Int) = action { api().setStatus(id, "decline").ensureSuccess() }
    suspend fun delete(id: Int) = action { api().deleteRequest(id).ensureSuccess() }

    suspend fun requestMovie(tmdbId: Int, opts: RequestOptions?) = action {
        api().createRequest(
            NewRequest(MOVIE, tmdbId, serverId = opts?.serverId, profileId = opts?.profileId, rootFolder = opts?.rootFolder)
        ).ensureSuccess()
    }

    suspend fun requestTv(tmdbId: Int, seasons: List<Int>, opts: RequestOptions?) = action {
        api().createRequest(
            NewRequest(
                TV, tmdbId, seasons = seasons.sorted(),
                serverId = opts?.serverId, profileId = opts?.profileId, rootFolder = opts?.rootFolder,
            )
        ).ensureSuccess()
    }

    /** Servidores (não-4K) do Radarr (filmes) ou Sonarr (séries) configurados no Seerr, com perfis e pastas. */
    suspend fun requestOptions(type: String): List<ServerOptions> = coroutineScope {
        val service = if (type == TV) "sonarr" else "radarr"
        val servers = api().servers(service).filter { !it.is4k }
            .sortedWith(compareByDescending<SeerrServer> { it.isDefault }.thenBy { it.name })
        servers.map { s ->
            async {
                val d = api().serverDetails(service, s.id)
                ServerOptions(s, d.profiles, d.rootFolders)
            }
        }.awaitAll()
    }

    val preferences: Flow<SeerrPreferences> =
        settings.settings.map { it?.seerrPrefs ?: SeerrPreferences() }.distinctUntilChanged()

    suspend fun updatePreferences(transform: (SeerrPreferences) -> SeerrPreferences) =
        settings.update { it.copy(seerrPrefs = transform(it.seerrPrefs)) }

    suspend fun search(query: String, page: Int = 1): List<SearchResult> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
        return api().search(encoded, page).results.filter { it.isMedia }
    }

    suspend fun discover(row: DiscoverRow): List<SearchResult> =
        api().discover(row.path).results.filter { it.isMedia || row != DiscoverRow.TRENDING }
            .map { r ->
                // /discover/movies e /discover/tv nem sempre indicam o tipo.
                if (r.mediaType.isNotBlank()) r
                else r.copy(mediaType = if (row == DiscoverRow.MOVIES || row == DiscoverRow.UPCOMING_MOVIES) MOVIE else TV)
            }

    suspend fun genres(type: String): List<GenreSlider> = api().genreSlider(type)

    /** Completa estúdios/canais com o nome e o logótipo vindos do Seerr (em cache). */
    private val companyCache = ConcurrentHashMap<String, Company>()

    suspend fun companies(studios: Boolean): List<Company> = coroutineScope {
        val base = if (studios) STUDIOS else NETWORKS
        base.map { c ->
            async {
                val key = "${if (studios) "s" else "n"}:${c.id}"
                companyCache[key] ?: runCatching {
                    lookups.withPermit { if (studios) api().studio(c.id) else api().network(c.id) }
                }.getOrNull()?.let { full ->
                    c.copy(name = full.name.ifBlank { c.name }, logoPath = full.logoPath).also { companyCache[key] = it }
                } ?: c
            }
        }.awaitAll()
    }

    /** Página de um género/estúdio/canal; devolve também se há mais páginas. */
    suspend fun browse(kind: BrowseKind, id: Int, page: Int): Pair<List<SearchResult>, Boolean> {
        val p = api().discover(kind.path(id), page)
        val results = p.results.map { if (it.mediaType.isBlank() && kind.mediaType.isNotBlank()) it.copy(mediaType = kind.mediaType) else it }
            .filter { it.isMedia }
        return results to (p.page < p.totalPages)
    }

    /** Separadores Filmes/Séries: catálogo completo do TMDB com ordenação. */
    suspend fun catalog(type: String, sort: CatalogSort, page: Int): Pair<List<SearchResult>, Boolean> {
        val p = api().catalog(if (type == TV) "tv" else "movies", page, sort.api(type), sort.minVotes)
        val results = p.results.map { if (it.mediaType.isBlank()) it.copy(mediaType = type) else it }
        return results to (p.page < p.totalPages)
    }

    suspend fun searchType(type: String, query: String): List<SearchResult> = search(query).filter { it.mediaType == type }

    suspend fun movie(id: Int): MovieDetails = api().movie(id)
    suspend fun tv(id: Int): TvDetails = api().tv(id)

    private suspend fun action(block: suspend () -> Unit) {
        block()
        _changes.tryEmit(Unit)
    }
}
