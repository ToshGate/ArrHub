package com.arrhub.app.data.arr

import kotlinx.serialization.Serializable
import java.time.Instant

// ---------- Modelos de UI comuns a Radarr e Sonarr ----------

enum class ArrKind(val label: String, val libraryLabel: String, val addTitle: String, val searchHint: String) {
    RADARR("Radarr", "Filmes", "Adicionar filme", "Procurar filme (título, tmdb:123, imdb:tt…)"),
    SONARR("Sonarr", "Séries", "Adicionar série", "Procurar série (título, tvdb:123)"),
}

data class MediaItem(
    val id: Int,
    val title: String,
    val year: Int,
    val posterUrl: String?,
    val fanartUrl: String?,
    val overview: String?,
    val monitored: Boolean,
    val downloaded: Boolean,
    val status: String,
    val detail: String,
    /** Séries: fração de episódios descarregados (0..1). Filmes: null. */
    val progress: Float? = null,
    /** Monitorizado mas ainda sem ficheiro (já lançado/emitido). */
    val missing: Boolean = false,
)

data class QueueEntry(
    val id: Int,
    val title: String,
    val subtitle: String,
    val progress: Float,
    val status: String,
    val timeLeft: String?,
    val error: String?,
    val posterUrl: String? = null,
)

data class LookupResult(
    val key: String,
    val title: String,
    val year: Int,
    val posterUrl: String?,
    val overview: String?,
    val existingId: Int?,
    val payload: Any,
)

data class UpcomingEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val date: Instant?,
    val posterUrl: String?,
    val downloaded: Boolean,
)

// ---------- DTOs partilhados (API v3) ----------

@Serializable
data class SystemStatus(val version: String = "", val appName: String? = null, val instanceName: String? = null)

@Serializable
data class QualityProfile(val id: Int = 0, val name: String = "")

@Serializable
data class RootFolder(val id: Int = 0, val path: String = "", val freeSpace: Long? = null)

@Serializable
data class MediaImage(val coverType: String = "", val url: String? = null, val remoteUrl: String? = null)

fun List<MediaImage>.urlFor(type: String): String? =
    firstOrNull { it.coverType.equals(type, true) }
        ?.let { it.remoteUrl ?: it.url?.takeIf { u -> u.startsWith("http") } }
        ?.let { com.arrhub.app.data.artwork.optimizeArtworkUrl(it, type) }

@Serializable
data class Page<T>(
    val page: Int = 1,
    val pageSize: Int = 0,
    val totalRecords: Int = 0,
    val records: List<T> = emptyList(),
)

@Serializable
data class StatusMessage(val title: String? = null, val messages: List<String> = emptyList())

@Serializable
data class ArrQueueRecord(
    val id: Int = 0,
    val title: String? = null,
    val status: String? = null,
    val trackedDownloadState: String? = null,
    val trackedDownloadStatus: String? = null,
    val size: Double = 0.0,
    val sizeleft: Double = 0.0,
    val timeleft: String? = null,
    val errorMessage: String? = null,
    val downloadClient: String? = null,
    val protocol: String? = null,
    val statusMessages: List<StatusMessage> = emptyList(),
    val movie: RadarrMovie? = null,
    val series: SonarrSeries? = null,
    val episode: SonarrEpisode? = null,
)

// ---------- Radarr ----------

@Serializable
data class RadarrMovie(
    val id: Int = 0,
    val title: String = "",
    val year: Int = 0,
    val tmdbId: Int = 0,
    val imdbId: String? = null,
    val titleSlug: String? = null,
    val overview: String? = null,
    val monitored: Boolean = false,
    val hasFile: Boolean = false,
    val isAvailable: Boolean = false,
    val status: String? = null,
    val sizeOnDisk: Long = 0,
    val runtime: Int = 0,
    val studio: String? = null,
    val genres: List<String> = emptyList(),
    val images: List<MediaImage> = emptyList(),
    val qualityProfileId: Int = 0,
    val minimumAvailability: String? = null,
    val inCinemas: String? = null,
    val digitalRelease: String? = null,
    val physicalRelease: String? = null,
)

@Serializable
data class ArrRating(val value: Double = 0.0, val votes: Int = 0)

@Serializable
data class RadarrMovieFile(
    val id: Int = 0,
    val relativePath: String? = null,
    val size: Long = 0,
    val dateAdded: String? = null,
    val releaseGroup: String? = null,
    val edition: String? = null,
    val quality: SonarrQualityModel? = null,
    val languages: List<SonarrLanguage> = emptyList(),
    val mediaInfo: SonarrMediaInfo? = null,
)

/** Resposta completa de GET /api/v3/movie/{id}. */
@Serializable
data class RadarrMovieFull(
    val id: Int = 0,
    val title: String = "",
    val originalTitle: String? = null,
    val year: Int = 0,
    val overview: String? = null,
    val monitored: Boolean = false,
    val hasFile: Boolean = false,
    val isAvailable: Boolean = false,
    val status: String? = null,
    val runtime: Int = 0,
    val studio: String? = null,
    val certification: String? = null,
    val genres: List<String> = emptyList(),
    val images: List<MediaImage> = emptyList(),
    val sizeOnDisk: Long = 0,
    val inCinemas: String? = null,
    val digitalRelease: String? = null,
    val physicalRelease: String? = null,
    val path: String? = null,
    val qualityProfileId: Int = 0,
    val minimumAvailability: String? = null,
    val ratings: Map<String, ArrRating> = emptyMap(),
    val movieFile: RadarrMovieFile? = null,
    val imdbId: String? = null,
    val tmdbId: Int = 0,
)

/** Modelo de UI do ecrã de detalhe do filme. */
data class MovieDetail(
    val id: Int,
    val title: String,
    val originalTitle: String?,
    val year: Int,
    val overview: String?,
    val posterUrl: String?,
    val fanartUrl: String?,
    val monitored: Boolean,
    val status: String,
    val downloaded: Boolean,
    val meta: String,
    val genres: List<String>,
    /** ("IMDb", "7.8"), ("TMDB", "76%"), ... */
    val ratings: List<Pair<String, String>>,
    /** ("Cinema", data), ("Digital", data), ("Físico", data) */
    val releases: List<Pair<String, java.time.Instant>>,
    val qualityProfile: String?,
    val path: String?,
    val file: RadarrMovieFile?,
)

@Serializable
data class RadarrAddOptions(val searchForMovie: Boolean)

@Serializable
data class RadarrAddRequest(
    val title: String,
    val tmdbId: Int,
    val year: Int,
    val titleSlug: String? = null,
    val images: List<MediaImage> = emptyList(),
    val qualityProfileId: Int,
    val rootFolderPath: String,
    val monitored: Boolean = true,
    val minimumAvailability: String = "released",
    val addOptions: RadarrAddOptions,
)

@Serializable
data class RadarrMovieEditor(val movieIds: List<Int>, val monitored: Boolean)

// ---------- Sonarr ----------

@Serializable
data class SonarrSeason(
    val seasonNumber: Int = 0,
    val monitored: Boolean = false,
    val statistics: SonarrStatistics? = null,
)

@Serializable
data class SonarrStatistics(
    val seasonCount: Int = 0,
    val episodeFileCount: Int = 0,
    val episodeCount: Int = 0,
    val totalEpisodeCount: Int = 0,
    val sizeOnDisk: Long = 0,
    val percentOfEpisodes: Double = 0.0,
    val nextAiring: String? = null,
    val previousAiring: String? = null,
)

@Serializable
data class SonarrSeries(
    val id: Int = 0,
    val title: String = "",
    val year: Int = 0,
    val tvdbId: Int = 0,
    val titleSlug: String? = null,
    val overview: String? = null,
    val monitored: Boolean = false,
    val status: String? = null,
    val network: String? = null,
    val seasonFolder: Boolean = true,
    val seriesType: String? = null,
    val images: List<MediaImage> = emptyList(),
    val seasons: List<SonarrSeason> = emptyList(),
    val statistics: SonarrStatistics? = null,
    val qualityProfileId: Int = 0,
    val runtime: Int = 0,
    val genres: List<String> = emptyList(),
    val certification: String? = null,
    val nextAiring: String? = null,
    val path: String? = null,
)

@Serializable
data class SonarrEpisode(
    val id: Int = 0,
    val seriesId: Int = 0,
    val title: String? = null,
    val overview: String? = null,
    val seasonNumber: Int = 0,
    val episodeNumber: Int = 0,
    val absoluteEpisodeNumber: Int? = null,
    val airDateUtc: String? = null,
    val runtime: Int = 0,
    val hasFile: Boolean = false,
    val monitored: Boolean = false,
    val episodeFileId: Int = 0,
    val series: SonarrSeries? = null,
)

@Serializable
data class SonarrQualityName(val name: String = "")

@Serializable
data class SonarrQualityModel(val quality: SonarrQualityName = SonarrQualityName())

@Serializable
data class SonarrLanguage(val id: Int = 0, val name: String = "")

@Serializable
data class SonarrMediaInfo(
    val videoCodec: String? = null,
    val videoDynamicRangeType: String? = null,
    val audioCodec: String? = null,
    val audioChannels: Double? = null,
    val resolution: String? = null,
    val audioLanguages: String? = null,
    val subtitles: String? = null,
    val runTime: String? = null,
)

@Serializable
data class SonarrEpisodeFile(
    val id: Int = 0,
    val seasonNumber: Int = 0,
    val relativePath: String? = null,
    val size: Long = 0,
    val dateAdded: String? = null,
    val releaseGroup: String? = null,
    val quality: SonarrQualityModel? = null,
    val languages: List<SonarrLanguage> = emptyList(),
    val mediaInfo: SonarrMediaInfo? = null,
)

@Serializable
data class SonarrEpisodeMonitor(val episodeIds: List<Int>, val monitored: Boolean)

// ---------- Detalhe de série (modelos de UI) ----------

data class SeriesDetail(
    val id: Int,
    val title: String,
    val year: Int,
    val overview: String?,
    val posterUrl: String?,
    val fanartUrl: String?,
    val monitored: Boolean,
    val status: String,
    val facts: List<String>,
    val nextAiring: Instant?,
    val seasons: List<SeasonDetail>,
)

data class SeasonDetail(
    val number: Int,
    val monitored: Boolean,
    val episodes: List<EpisodeDetail>,
    val sizeOnDisk: Long,
) {
    val label: String get() = if (number == 0) "Especiais" else "Temporada $number"
    val downloaded: Int get() = episodes.count { it.hasFile }
    /** Só conta episódios já emitidos: os futuros não estão "em falta". */
    val aired: Int get() = episodes.count { it.aired }
    val missing: Int get() = episodes.count { it.aired && it.monitored && !it.hasFile }
}

data class EpisodeDetail(
    val id: Int,
    val seasonNumber: Int,
    val number: Int,
    val title: String,
    val overview: String?,
    val airDate: Instant?,
    val runtime: Int,
    val monitored: Boolean,
    val hasFile: Boolean,
    val file: SonarrEpisodeFile?,
) {
    val aired: Boolean get() = airDate?.isBefore(Instant.now()) == true
    val code: String get() = "S%02dE%02d".format(java.util.Locale.ROOT, seasonNumber, number)
}

@Serializable
data class SonarrAddOptions(
    val monitor: String = "all",
    val searchForMissingEpisodes: Boolean,
    val searchForCutoffUnmetEpisodes: Boolean = false,
)

@Serializable
data class SonarrAddRequest(
    val title: String,
    val tvdbId: Int,
    val year: Int,
    val titleSlug: String? = null,
    val images: List<MediaImage> = emptyList(),
    val seasons: List<SonarrSeason> = emptyList(),
    val qualityProfileId: Int,
    val rootFolderPath: String,
    val monitored: Boolean = true,
    val seasonFolder: Boolean = true,
    val seriesType: String = "standard",
    val addOptions: SonarrAddOptions,
)

@Serializable
data class SonarrSeriesEditor(val seriesIds: List<Int>, val monitored: Boolean)

// ---------- Pesquisa interativa (releases) — formato comum a Radarr e Sonarr ----------

@Serializable
data class ArrRelease(
    val guid: String = "",
    val title: String = "",
    val indexerId: Int = 0,
    val indexer: String? = null,
    val size: Long = 0,
    val age: Int = 0,
    val ageHours: Double = 0.0,
    val quality: SonarrQualityModel? = null,
    val seeders: Int? = null,
    val leechers: Int? = null,
    val protocol: String? = null,
    val rejected: Boolean = false,
    val temporarilyRejected: Boolean = false,
    /** Strings nas versões atuais; pode vir como objetos noutras — tratado em [rejectionTexts]. */
    val rejections: List<kotlinx.serialization.json.JsonElement> = emptyList(),
    val downloadAllowed: Boolean = true,
    val customFormatScore: Int = 0,
    val releaseWeight: Int = 0,
    val languages: List<SonarrLanguage> = emptyList(),
    val fullSeason: Boolean = false,
    val infoUrl: String? = null,
)

@Serializable
data class ReleaseGrab(val guid: String, val indexerId: Int)

/** Release pronta para a UI. */
data class ReleaseItem(
    val guid: String,
    val indexerId: Int,
    val title: String,
    val quality: String,
    val size: Long,
    val ageHours: Double,
    val seeders: Int?,
    val leechers: Int?,
    val isTorrent: Boolean,
    val indexer: String,
    val rejected: Boolean,
    val rejections: List<String>,
    val customFormatScore: Int,
    val languages: List<String>,
    val weight: Int,
    val fullSeason: Boolean,
    val downloadAllowed: Boolean,
)

internal fun ArrRelease.toItem(): ReleaseItem = ReleaseItem(
    guid = guid,
    indexerId = indexerId,
    title = title,
    quality = quality?.quality?.name.orEmpty(),
    size = size,
    ageHours = if (ageHours > 0) ageHours else age * 24.0,
    seeders = seeders,
    leechers = leechers,
    isTorrent = protocol.equals("torrent", ignoreCase = true),
    indexer = indexer.orEmpty(),
    rejected = rejected,
    rejections = rejectionTexts(),
    customFormatScore = customFormatScore,
    languages = languages.map { it.name }.filter { it.isNotBlank() },
    weight = releaseWeight,
    fullSeason = fullSeason,
    downloadAllowed = downloadAllowed,
)

private fun ArrRelease.rejectionTexts(): List<String> = rejections.mapNotNull { el ->
    when (el) {
        is kotlinx.serialization.json.JsonPrimitive -> el.content
        is kotlinx.serialization.json.JsonObject ->
            (el["reason"] ?: el["message"])?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
        else -> null
    }
}

/** Origem de uma pesquisa interativa (um filme, uma temporada ou um episódio). */
interface ReleaseSource {
    val title: String
    suspend fun search(): List<ReleaseItem>
    suspend fun grab(release: ReleaseItem)
}
