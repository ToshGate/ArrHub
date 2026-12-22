package com.arrhub.app.data.arr

import com.arrhub.app.data.artwork.ArtworkCache
import com.arrhub.app.data.network.ApiProvider
import com.arrhub.app.data.network.NotConfiguredException
import com.arrhub.app.data.network.ensureSuccess
import com.arrhub.app.data.settings.ArrPreferences
import com.arrhub.app.data.settings.ServiceConfig
import com.arrhub.app.data.settings.SettingsRepository
import com.arrhub.app.util.formatBytes
import com.arrhub.app.util.formatDate
import com.arrhub.app.util.parseInstant
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.Instant
import java.time.temporal.ChronoUnit

class RadarrRepository(
    private val settings: SettingsRepository,
    private val provider: ApiProvider,
    private val artwork: ArtworkCache,
) : ArrRepository() {

    override val kind = ArrKind.RADARR

    override val configured: Flow<Boolean> =
        settings.settings.map { it?.radarr?.isArrConfigured == true }.distinctUntilChanged()

    private suspend fun api(): RadarrApi {
        val cfg = settings.current().let { it.effective(it.radarr) }
        if (!cfg.isArrConfigured) throw NotConfiguredException()
        return provider.radarr(cfg)
    }

    override val preferences: Flow<ArrPreferences> = settings.arrPrefs(radarr = true)
    override suspend fun updatePreferences(transform: (ArrPreferences) -> ArrPreferences) =
        settings.updateArrPrefs(radarr = true, transform)

    override suspend fun test(cfg: ServiceConfig): String {
        val s = provider.radarr(cfg).status()
        return "${s.appName ?: "Radarr"} v${s.version}"
    }

    override suspend fun library(): List<MediaItem> {
        val items = api().movies().sortedBy { it.title.lowercase() }.map { it.toMediaItem() }
        // Biblioteca completa carregada → estas são as imagens que interessa manter em cache.
        artwork.reportLive(ArtworkCache.SOURCE_RADARR, items.flatMap { listOfNotNull(it.posterUrl, it.fanartUrl) })
        return items
    }

    override suspend fun queue(): List<QueueEntry> =
        api().queue().records.map { r ->
            r.toEntry(title = r.movie?.title ?: r.title.orEmpty(), subtitle = r.title.orEmpty())
                .copy(posterUrl = r.movie?.images?.urlFor("poster"))
        }

    override suspend fun upcoming(): List<UpcomingEntry> {
        val now = Instant.now()
        val start = now.minus(7, ChronoUnit.DAYS)
        val end = now.plus(90, ChronoUnit.DAYS)
        return api().calendar(start.toString(), end.toString()).flatMap { m ->
            listOf("Cinema" to m.inCinemas, "Digital" to m.digitalRelease, "Físico" to m.physicalRelease)
                .mapNotNull { (label, raw) ->
                    val date = parseInstant(raw) ?: return@mapNotNull null
                    if (date.isBefore(start) || date.isAfter(end)) return@mapNotNull null
                    UpcomingEntry(
                        id = "${m.id}-$label",
                        title = m.title,
                        subtitle = "$label · ${formatDate(date)}",
                        date = date,
                        posterUrl = m.images.urlFor("poster"),
                        downloaded = m.hasFile,
                    )
                }
        }.sortedBy { it.date }
    }

    override suspend fun lookup(term: String): List<LookupResult> =
        api().lookup(term).map { m ->
            LookupResult(
                key = "tmdb-${m.tmdbId}",
                title = m.title,
                year = m.year,
                posterUrl = m.images.urlFor("poster"),
                overview = m.overview,
                existingId = m.id.takeIf { it > 0 },
                payload = m,
            )
        }

    override suspend fun qualityProfiles() = api().qualityProfiles()
    override suspend fun rootFolders() = api().rootFolders()

    override suspend fun add(result: LookupResult, qualityProfileId: Int, rootFolder: String, searchNow: Boolean) {
        val m = result.payload as RadarrMovie
        api().add(
            RadarrAddRequest(
                title = m.title,
                tmdbId = m.tmdbId,
                year = m.year,
                titleSlug = m.titleSlug,
                images = m.images,
                qualityProfileId = qualityProfileId,
                rootFolderPath = rootFolder,
                addOptions = RadarrAddOptions(searchForMovie = searchNow),
            )
        )
        notifyChanged()
    }

    override suspend fun search(id: Int) {
        api().command(buildJsonObject {
            put("name", "MoviesSearch")
            putJsonArray("movieIds") { add(id) }
        }).ensureSuccess()
    }

    override suspend fun setMonitored(id: Int, monitored: Boolean) {
        api().editor(RadarrMovieEditor(listOf(id), monitored)).ensureSuccess()
    }

    override suspend fun delete(id: Int, deleteFiles: Boolean) {
        api().delete(id, deleteFiles).ensureSuccess()
    }

    override suspend fun removeFromQueue(id: Int, blocklist: Boolean) {
        api().removeFromQueue(id, blocklist = blocklist).ensureSuccess()
    }

    /** Detalhe completo de um filme (classificações, ficheiro, datas de lançamento). */
    suspend fun movieDetail(id: Int): MovieDetail = coroutineScope {
        val api = api()
        val movieD = async { api.movieById(id) }
        val profilesD = async { runCatching { api.qualityProfiles() }.getOrDefault(emptyList()) }
        val m = movieD.await()
        val profiles = profilesD.await()
        val status = when {
            m.hasFile -> "Descarregado"
            !m.monitored -> "Não monitorizado"
            m.isAvailable -> "Em falta"
            else -> "Não lançado"
        }
        MovieDetail(
            id = m.id,
            title = m.title,
            originalTitle = m.originalTitle?.takeIf { it.isNotBlank() && !it.equals(m.title, true) },
            year = m.year,
            overview = m.overview,
            posterUrl = m.images.urlFor("poster"),
            fanartUrl = m.images.urlFor("fanart"),
            monitored = m.monitored,
            status = status,
            downloaded = m.hasFile,
            meta = buildList {
                if (m.year > 0) add(m.year.toString())
                if (m.runtime > 0) add("${m.runtime / 60}h ${m.runtime % 60}min".removePrefix("0h "))
                m.certification?.takeIf { it.isNotBlank() }?.let { add(it) }
                m.studio?.takeIf { it.isNotBlank() }?.let { add(it) }
            }.joinToString(" · "),
            genres = m.genres.take(4),
            ratings = buildList {
                m.ratings["imdb"]?.takeIf { it.value > 0 }?.let { add("IMDb" to String.format(java.util.Locale.ROOT, "%.1f", it.value)) }
                m.ratings["tmdb"]?.takeIf { it.value > 0 }?.let { add("TMDB" to "${(it.value * 10).toInt()}%") }
                m.ratings["rottenTomatoes"]?.takeIf { it.value > 0 }?.let { add("RT" to "${it.value.toInt()}%") }
                m.ratings["metacritic"]?.takeIf { it.value > 0 }?.let { add("Metacritic" to it.value.toInt().toString()) }
            },
            releases = listOfNotNull(
                parseInstant(m.inCinemas)?.let { "Cinema" to it },
                parseInstant(m.digitalRelease)?.let { "Digital" to it },
                parseInstant(m.physicalRelease)?.let { "Físico" to it },
            ),
            qualityProfile = profiles.firstOrNull { it.id == m.qualityProfileId }?.name,
            path = m.path,
            file = m.movieFile,
        )
    }

    suspend fun deleteMovieFile(fileId: Int) {
        api().deleteMovieFile(fileId).ensureSuccess()
        notifyChanged()
    }

    /** Pesquisa interativa de um filme. */
    fun releaseSource(movieId: Int, displayTitle: String): ReleaseSource = object : ReleaseSource {
        override val title: String = displayTitle
        override suspend fun search() = api().releases(movieId).map { it.toItem() }
        override suspend fun grab(release: ReleaseItem) {
            api().grab(ReleaseGrab(release.guid, release.indexerId)).ensureSuccess()
            notifyChanged()
        }
    }

    private fun RadarrMovie.toMediaItem() = MediaItem(
        id = id,
        title = title,
        year = year,
        posterUrl = images.urlFor("poster"),
        fanartUrl = images.urlFor("fanart"),
        overview = overview,
        monitored = monitored,
        downloaded = hasFile,
        status = when {
            hasFile -> "Descarregado"
            !monitored -> "Não monitorizado"
            isAvailable -> "Em falta"
            else -> "Não lançado"
        },
        missing = monitored && !hasFile && isAvailable,
        detail = buildList {
            if (runtime > 0) add("$runtime min")
            studio?.takeIf { it.isNotBlank() }?.let { add(it) }
            if (sizeOnDisk > 0) add(formatBytes(sizeOnDisk))
        }.joinToString(" · "),
    )
}
