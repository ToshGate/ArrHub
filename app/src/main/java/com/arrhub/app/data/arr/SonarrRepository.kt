package com.arrhub.app.data.arr

import com.arrhub.app.data.artwork.ArtworkCache
import com.arrhub.app.data.network.ApiProvider
import com.arrhub.app.data.network.NotConfiguredException
import com.arrhub.app.data.network.ensureSuccess
import com.arrhub.app.data.settings.ArrPreferences
import com.arrhub.app.data.settings.ServiceConfig
import com.arrhub.app.data.settings.SettingsRepository
import com.arrhub.app.util.formatBytes
import com.arrhub.app.util.formatDateTime
import com.arrhub.app.util.parseInstant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Locale

class SonarrRepository(
    private val settings: SettingsRepository,
    private val provider: ApiProvider,
    private val artwork: ArtworkCache,
) : ArrRepository() {

    override val kind = ArrKind.SONARR

    override val configured: Flow<Boolean> =
        settings.settings.map { it?.sonarr?.isArrConfigured == true }.distinctUntilChanged()

    private suspend fun api(): SonarrApi {
        val cfg = settings.current().let { it.effective(it.sonarr) }
        if (!cfg.isArrConfigured) throw NotConfiguredException()
        return provider.sonarr(cfg)
    }

    override val preferences: Flow<ArrPreferences> = settings.arrPrefs(radarr = false)
    override suspend fun updatePreferences(transform: (ArrPreferences) -> ArrPreferences) =
        settings.updateArrPrefs(radarr = false, transform)

    override suspend fun test(cfg: ServiceConfig): String {
        val s = provider.sonarr(cfg).status()
        return "${s.appName ?: "Sonarr"} v${s.version}"
    }

    override suspend fun library(): List<MediaItem> {
        val items = api().series().sortedBy { it.title.lowercase() }.map { it.toMediaItem() }
        // Biblioteca completa carregada → estas são as imagens que interessa manter em cache.
        artwork.reportLive(ArtworkCache.SOURCE_SONARR, items.flatMap { listOfNotNull(it.posterUrl, it.fanartUrl) })
        return items
    }

    override suspend fun queue(): List<QueueEntry> =
        api().queue().records.map { r ->
            val ep = r.episode
            val sub = if (ep != null) "${ep.code()} · ${ep.title.orEmpty()}" else r.title.orEmpty()
            r.toEntry(title = r.series?.title ?: r.title.orEmpty(), subtitle = sub)
                .copy(posterUrl = r.series?.images?.urlFor("poster"))
        }

    override suspend fun upcoming(): List<UpcomingEntry> {
        val now = Instant.now()
        val start = now.minus(1, ChronoUnit.DAYS)
        val end = now.plus(30, ChronoUnit.DAYS)
        return api().calendar(start.toString(), end.toString()).map { ep ->
            val date = parseInstant(ep.airDateUtc)
            UpcomingEntry(
                id = ep.id.toString(),
                title = ep.series?.title ?: "Série #${ep.seriesId}",
                subtitle = buildString {
                    append(ep.code())
                    ep.title?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
                    date?.let { append(" · ").append(formatDateTime(it)) }
                },
                date = date,
                posterUrl = ep.series?.images?.urlFor("poster"),
                downloaded = ep.hasFile,
            )
        }.sortedBy { it.date }
    }

    override suspend fun lookup(term: String): List<LookupResult> =
        api().lookup(term).map { s ->
            LookupResult(
                key = "tvdb-${s.tvdbId}",
                title = s.title,
                year = s.year,
                posterUrl = s.images.urlFor("poster"),
                overview = s.overview,
                existingId = s.id.takeIf { it > 0 },
                payload = s,
            )
        }

    override suspend fun qualityProfiles() = api().qualityProfiles()
    override suspend fun rootFolders() = api().rootFolders()

    override suspend fun add(result: LookupResult, qualityProfileId: Int, rootFolder: String, searchNow: Boolean) {
        val s = result.payload as SonarrSeries
        api().add(
            SonarrAddRequest(
                title = s.title,
                tvdbId = s.tvdbId,
                year = s.year,
                titleSlug = s.titleSlug,
                images = s.images,
                seasons = s.seasons.map { it.copy(monitored = it.seasonNumber > 0, statistics = null) },
                qualityProfileId = qualityProfileId,
                rootFolderPath = rootFolder,
                seriesType = s.seriesType ?: "standard",
                addOptions = SonarrAddOptions(searchForMissingEpisodes = searchNow),
            )
        )
        notifyChanged()
    }

    override suspend fun search(id: Int) {
        api().command(buildJsonObject {
            put("name", "SeriesSearch")
            put("seriesId", id)
        }).ensureSuccess()
    }

    override suspend fun setMonitored(id: Int, monitored: Boolean) {
        api().editor(SonarrSeriesEditor(listOf(id), monitored)).ensureSuccess()
    }

    override suspend fun delete(id: Int, deleteFiles: Boolean) {
        api().delete(id, deleteFiles).ensureSuccess()
    }

    override suspend fun removeFromQueue(id: Int, blocklist: Boolean) {
        api().removeFromQueue(id, blocklist = blocklist).ensureSuccess()
    }

    // ---------- Detalhe da série: temporadas e episódios ----------

    suspend fun seriesDetail(id: Int): SeriesDetail = coroutineScope {
        val api = api()
        val seriesD = async { api.seriesById(id) }
        val episodesD = async { api.episodes(id) }
        val filesD = async { api.episodeFiles(id) }
        val series = seriesD.await()
        val files = filesD.await().associateBy { it.id }
        val episodes = episodesD.await()

        val byseason = episodes.groupBy { it.seasonNumber }
        val seasonNumbers = (series.seasons.map { it.seasonNumber } + byseason.keys).distinct()
        val seasons = seasonNumbers.map { n ->
            val meta = series.seasons.firstOrNull { it.seasonNumber == n }
            // Do mais recente para o mais antigo: nº do episódio e, em empate, data de emissão.
            val eps = byseason[n].orEmpty()
                .sortedWith(compareByDescending<SonarrEpisode> { it.episodeNumber }.thenByDescending { it.airDateUtc.orEmpty() })
                .map { e ->
                EpisodeDetail(
                    id = e.id,
                    seasonNumber = e.seasonNumber,
                    number = e.episodeNumber,
                    title = e.title?.takeIf { it.isNotBlank() } ?: "Episódio ${e.episodeNumber}",
                    overview = e.overview,
                    airDate = parseInstant(e.airDateUtc),
                    runtime = e.runtime,
                    monitored = e.monitored,
                    hasFile = e.hasFile,
                    file = files[e.episodeFileId],
                )
            }
            SeasonDetail(
                number = n,
                monitored = meta?.monitored ?: false,
                episodes = eps,
                sizeOnDisk = meta?.statistics?.sizeOnDisk ?: eps.sumOf { it.file?.size ?: 0L },
            )
        }
            // Temporada mais recente em cima; especiais no fim.
            .sortedWith(compareBy<SeasonDetail> { it.number == 0 }.thenByDescending { it.number })

        val item = series.toMediaItem()
        SeriesDetail(
            id = series.id,
            title = series.title,
            year = series.year,
            overview = series.overview,
            posterUrl = item.posterUrl,
            fanartUrl = item.fanartUrl,
            monitored = series.monitored,
            status = item.status,
            facts = buildList {
                series.network?.takeIf { it.isNotBlank() }?.let { add(it) }
                if (series.runtime > 0) add("${series.runtime} min")
                series.certification?.takeIf { it.isNotBlank() }?.let { add(it) }
                if (series.genres.isNotEmpty()) add(series.genres.take(3).joinToString(", "))
                series.statistics?.sizeOnDisk?.takeIf { it > 0 }?.let { add(formatBytes(it)) }
            },
            nextAiring = parseInstant(series.nextAiring),
            seasons = seasons,
        )
    }

    suspend fun searchSeason(seriesId: Int, seasonNumber: Int) {
        api().command(buildJsonObject {
            put("name", "SeasonSearch")
            put("seriesId", seriesId)
            put("seasonNumber", seasonNumber)
        }).ensureSuccess()
    }

    suspend fun searchEpisodes(episodeIds: List<Int>) {
        api().command(buildJsonObject {
            put("name", "EpisodeSearch")
            putJsonArray("episodeIds") { episodeIds.forEach { add(it) } }
        }).ensureSuccess()
    }

    suspend fun setEpisodesMonitored(episodeIds: List<Int>, monitored: Boolean) {
        api().monitorEpisodes(SonarrEpisodeMonitor(episodeIds, monitored)).ensureSuccess()
        notifyChanged()
    }

    /**
     * Monitorizar uma temporada: lê a série completa em JSON, altera só essa temporada e faz PUT.
     * O Sonarr propaga a alteração aos episódios dessa temporada.
     */
    suspend fun setSeasonMonitored(seriesId: Int, seasonNumber: Int, monitored: Boolean) {
        val api = api()
        val raw = api.seriesRaw(seriesId)
        val seasons = raw["seasons"]?.jsonArray ?: JsonArray(emptyList())
        val updated = JsonArray(seasons.map { el ->
            val obj = el.jsonObject
            if (obj["seasonNumber"]?.jsonPrimitive?.intOrNull == seasonNumber) {
                JsonObject(obj + ("monitored" to JsonPrimitive(monitored)))
            } else obj
        })
        api.updateSeries(seriesId, JsonObject(raw + ("seasons" to updated))).ensureSuccess()
        notifyChanged()
    }

    suspend fun deleteEpisodeFile(fileId: Int) {
        api().deleteEpisodeFile(fileId).ensureSuccess()
        notifyChanged()
    }

    /** Pesquisa interativa de uma temporada (packs e episódios) ou de um episódio. */
    fun releaseSource(displayTitle: String, seriesId: Int, seasonNumber: Int?, episodeId: Int?): ReleaseSource =
        object : ReleaseSource {
            override val title: String = displayTitle
            override suspend fun search(): List<ReleaseItem> {
                val list = if (episodeId != null) api().releases(episodeId = episodeId)
                else api().releases(seriesId = seriesId, seasonNumber = seasonNumber)
                return list.map { it.toItem() }
            }
            override suspend fun grab(release: ReleaseItem) {
                api().grab(ReleaseGrab(release.guid, release.indexerId)).ensureSuccess()
                notifyChanged()
            }
        }


    private fun SonarrEpisode.code() =
        String.format(Locale.ROOT, "S%02dE%02d", seasonNumber, episodeNumber)

    private fun SonarrSeries.toMediaItem(): MediaItem {
        val st = statistics
        val complete = st != null && st.episodeCount > 0 && st.percentOfEpisodes >= 100.0
        return MediaItem(
            id = id,
            title = title,
            year = year,
            posterUrl = images.urlFor("poster"),
            fanartUrl = images.urlFor("fanart"),
            overview = overview,
            monitored = monitored,
            downloaded = complete,
            status = when {
                complete -> "Completa"
                !monitored -> "Não monitorizada"
                status == "continuing" -> "Em exibição"
                status == "upcoming" -> "Em breve"
                status == "ended" -> "Terminada"
                else -> "Em falta"
            },
            detail = buildList {
                st?.let {
                    add("${it.seasonCount} temp.")
                    add("${it.episodeFileCount}/${it.episodeCount} episódios")
                }
                network?.takeIf { it.isNotBlank() }?.let { add(it) }
                st?.sizeOnDisk?.takeIf { it > 0 }?.let { add(formatBytes(it)) }
            }.joinToString(" · "),
            progress = st?.takeIf { it.episodeCount > 0 }?.let { (it.percentOfEpisodes / 100.0).toFloat().coerceIn(0f, 1f) },
            missing = monitored && st != null && st.episodeFileCount < st.episodeCount,
        )
    }
}
