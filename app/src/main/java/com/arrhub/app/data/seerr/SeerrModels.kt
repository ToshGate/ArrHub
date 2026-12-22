package com.arrhub.app.data.seerr

import kotlinx.serialization.Serializable

// Modelos da API v1 do Seerr (igual à do Overseerr/Jellyseerr). Tudo com valores por omissão:
// as três variantes não devolvem exatamente os mesmos campos.

@Serializable
data class SeerrStatus(val version: String = "", val commitTag: String = "")

@Serializable
data class PageInfo(val pages: Int = 1, val page: Int = 1, val results: Int = 0)

@Serializable
data class RequestPage(val pageInfo: PageInfo = PageInfo(), val results: List<SeerrRequest> = emptyList())

@Serializable
data class SeerrUser(
    val id: Int = 0,
    val displayName: String? = null,
    val username: String? = null,
    val plexUsername: String? = null,
    val jellyfinUsername: String? = null,
    val email: String? = null,
) {
    val name: String
        get() = listOf(displayName, username, plexUsername, jellyfinUsername, email)
            .firstOrNull { !it.isNullOrBlank() } ?: "Utilizador $id"
}

@Serializable
data class SeasonStatus(val seasonNumber: Int = 0, val status: Int = 1)

@Serializable
data class SeerrMediaInfo(
    val id: Int = 0,
    val tmdbId: Int = 0,
    val tvdbId: Int? = null,
    val status: Int = 1,
    val status4k: Int = 1,
    val mediaType: String = "",
    val seasons: List<SeasonStatus> = emptyList(),
    val requests: List<SeerrRequest> = emptyList(),
    /** Itens na fila do Radarr/Sonarr (o Seerr sincroniza-os periodicamente). */
    val downloadStatus: List<DownloadStatus> = emptyList(),
    val downloadStatus4k: List<DownloadStatus> = emptyList(),
)

@Serializable
data class DownloadStatus(val size: Long = 0, val sizeLeft: Long = 0, val status: String? = null, val title: String? = null) {
    val progress: Float get() = if (size > 0) ((size - sizeLeft).toFloat() / size).coerceIn(0f, 1f) else 0f
}

@Serializable
data class SeerrRequest(
    val id: Int = 0,
    val status: Int = 1,
    val type: String = "movie",
    val is4k: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val media: SeerrMediaInfo? = null,
    val requestedBy: SeerrUser? = null,
    val modifiedBy: SeerrUser? = null,
    val seasons: List<SeasonStatus> = emptyList(),
)

@Serializable
data class SearchPage(
    val page: Int = 1,
    val totalPages: Int = 1,
    val totalResults: Int = 0,
    val results: List<SearchResult> = emptyList(),
)

@Serializable
data class SearchResult(
    val id: Int = 0,
    val mediaType: String = "",
    val title: String? = null,
    val name: String? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val releaseDate: String? = null,
    val firstAirDate: String? = null,
    val overview: String? = null,
    val voteAverage: Double? = null,
    val mediaInfo: SeerrMediaInfo? = null,
) {
    val displayTitle: String get() = title ?: name ?: ""
    val year: String? get() = (releaseDate ?: firstAirDate)?.take(4)?.takeIf { it.length == 4 }
    val isMedia: Boolean get() = mediaType == MOVIE || mediaType == TV
}

@Serializable
data class Genre(val id: Int = 0, val name: String = "")

@Serializable
data class CastMember(
    val id: Int = 0,
    val name: String = "",
    val character: String? = null,
    val profilePath: String? = null,
    val order: Int = 0,
)

@Serializable
data class CrewMember(val id: Int = 0, val name: String = "", val job: String? = null, val department: String? = null)

@Serializable
data class Credits(val cast: List<CastMember> = emptyList(), val crew: List<CrewMember> = emptyList())

@Serializable
data class Creator(val id: Int = 0, val name: String = "")

@Serializable
data class MovieDetails(
    val id: Int = 0,
    val title: String = "",
    val tagline: String? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val overview: String? = null,
    val releaseDate: String? = null,
    val runtime: Int? = null,
    val voteAverage: Double? = null,
    val genres: List<Genre> = emptyList(),
    val credits: Credits = Credits(),
    val mediaInfo: SeerrMediaInfo? = null,
)

@Serializable
data class TvSeason(
    val id: Int = 0,
    val seasonNumber: Int = 0,
    val name: String = "",
    val episodeCount: Int = 0,
    val airDate: String? = null,
)

@Serializable
data class TvDetails(
    val id: Int = 0,
    val name: String = "",
    val tagline: String? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val overview: String? = null,
    val firstAirDate: String? = null,
    val numberOfSeasons: Int = 0,
    val voteAverage: Double? = null,
    val genres: List<Genre> = emptyList(),
    val seasons: List<TvSeason> = emptyList(),
    val credits: Credits = Credits(),
    val createdBy: List<Creator> = emptyList(),
    val mediaInfo: SeerrMediaInfo? = null,
)

/** Género com imagens de fundo (/discover/genreslider). */
@Serializable
data class GenreSlider(val id: Int = 0, val name: String = "", val backdrops: List<String> = emptyList())

/** Estúdio ou canal (/studio/{id}, /network/{id}). */
@Serializable
data class Company(val id: Int = 0, val name: String = "", val logoPath: String? = null)

@Serializable
data class NewRequest(
    val mediaType: String,
    val mediaId: Int,
    val seasons: List<Int>? = null,
    val is4k: Boolean = false,
    // Opções avançadas (null = o Seerr usa as do servidor predefinido).
    val serverId: Int? = null,
    val profileId: Int? = null,
    val rootFolder: String? = null,
)

/** Servidor Radarr/Sonarr configurado no Seerr (/service/radarr, /service/sonarr). */
@Serializable
data class SeerrServer(
    val id: Int = 0,
    val name: String = "",
    val is4k: Boolean = false,
    val isDefault: Boolean = false,
    val activeProfileId: Int? = null,
    val activeDirectory: String? = null,
)

@Serializable
data class SeerrProfile(val id: Int = 0, val name: String = "")

@Serializable
data class SeerrRootFolder(val id: Int = 0, val path: String = "", val freeSpace: Long? = null)

@Serializable
data class SeerrServerDetails(
    val server: SeerrServer = SeerrServer(),
    val profiles: List<SeerrProfile> = emptyList(),
    val rootFolders: List<SeerrRootFolder> = emptyList(),
)

/** Escolha feita no diálogo de pedido. */
data class RequestOptions(val serverId: Int, val profileId: Int, val rootFolder: String)

const val MOVIE = "movie"
const val TV = "tv"

/** Estado do media no Seerr (MediaStatus). */
enum class MediaState(val code: Int, val label: String) {
    UNKNOWN(1, "Por pedir"),
    PENDING(2, "Pendente"),
    // No Seerr "processing" = aprovado e enviado ao Radarr/Sonarr, mas ainda sem ficheiro.
    PROCESSING(3, "Aprovado"),
    PARTIAL(4, "Parcialmente disponível"),
    AVAILABLE(5, "Disponível"),
    BLOCKED(6, "Bloqueado"),
    DELETED(7, "Eliminado");

    companion object {
        fun of(code: Int?): MediaState = entries.firstOrNull { it.code == code } ?: UNKNOWN
    }
}

/** Estado de um pedido (MediaRequestStatus). */
enum class RequestState(val code: Int, val label: String) {
    PENDING(1, "Pendente"),
    APPROVED(2, "Aprovado"),
    DECLINED(3, "Recusado"),
    FAILED(4, "Falhou"),
    COMPLETED(5, "Concluído");

    companion object {
        fun of(code: Int): RequestState = entries.firstOrNull { it.code == code } ?: PENDING
    }
}

/** Filtros da lista de pedidos (valores do parâmetro `filter` da API). */
enum class RequestFilter(val api: String, val label: String) {
    ALL("all", "Todos"),
    PENDING("pending", "Pendentes"),
    APPROVED("approved", "Aprovados"),
    PROCESSING("processing", "Em falta"),
    AVAILABLE("available", "Disponíveis"),
    UNAVAILABLE("unavailable", "Indisponíveis"),
    FAILED("failed", "Falhados"),
}

/** Título, ano e imagens de um pedido (a lista de pedidos não traz estes dados). */
data class MediaSummary(
    val title: String,
    val year: String?,
    val posterPath: String?,
    val backdropPath: String?,
)

data class RequestItem(val request: SeerrRequest, val summary: MediaSummary?)

fun tmdbPoster(path: String?): String? = path?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w342$it" }
fun tmdbBackdrop(path: String?): String? = path?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w1280$it" }

fun tmdbGenreBackdrop(path: String?): String? = path?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w780$it" }

/** Logótipo em branco (filtro duotone do TMDB, como no próprio Seerr), para fundo escuro. */
fun tmdbLogo(path: String?): String? =
    path?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w780_filter(duotone,ffffff,bababa)$it" }

/** Ordenações do separador Filmes/Séries (as mesmas do Seerr). Valores de sort_by do TMDB. */
enum class CatalogSort(val label: String, private val movie: String, private val tv: String) {
    POPULARITY_DESC("Mais populares", "popularity.desc", "popularity.desc"),
    POPULARITY_ASC("Menos populares", "popularity.asc", "popularity.asc"),
    RELEASE_DESC("Data de estreia: mais recentes", "primary_release_date.desc", "first_air_date.desc"),
    RELEASE_ASC("Data de estreia: mais antigas", "primary_release_date.asc", "first_air_date.asc"),
    RATING_DESC("Classificação TMDB: mais alta", "vote_average.desc", "vote_average.desc"),
    RATING_ASC("Classificação TMDB: mais baixa", "vote_average.asc", "vote_average.asc"),
    TITLE_ASC("Título (A-Z)", "original_title.asc", "original_name.asc"),
    TITLE_DESC("Título (Z-A)", "original_title.desc", "original_name.desc");

    fun api(type: String) = if (type == TV) tv else movie

    /** Ordenar por classificação sem um mínimo de votos traz títulos com 1 voto de 10 (ou 0). */
    val minVotes: Int? get() = if (this == RATING_DESC || this == RATING_ASC) 100 else null
}

fun tmdbProfile(path: String?): String? = path?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w185$it" }
