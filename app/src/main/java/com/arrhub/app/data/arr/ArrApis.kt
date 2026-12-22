package com.arrhub.app.data.arr

import kotlinx.serialization.json.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

// Caminhos relativos (sem "/" inicial) para respeitar URL base com sub-path, ex.: https://exemplo.pt/radarr/

interface RadarrApi {
    @GET("api/v3/system/status")
    suspend fun status(): SystemStatus

    @GET("api/v3/movie")
    suspend fun movies(): List<RadarrMovie>

    @GET("api/v3/movie/{id}")
    suspend fun movieById(@Path("id") id: Int): RadarrMovieFull

    @DELETE("api/v3/moviefile/{id}")
    suspend fun deleteMovieFile(@Path("id") id: Int): Response<Unit>

    @GET("api/v3/movie/lookup")
    suspend fun lookup(@Query("term") term: String): List<RadarrMovie>

    @POST("api/v3/movie")
    suspend fun add(@Body body: RadarrAddRequest): RadarrMovie

    @PUT("api/v3/movie/editor")
    suspend fun editor(@Body body: RadarrMovieEditor): Response<Unit>

    @DELETE("api/v3/movie/{id}")
    suspend fun delete(
        @Path("id") id: Int,
        @Query("deleteFiles") deleteFiles: Boolean,
        @Query("addImportExclusion") addImportExclusion: Boolean = false,
    ): Response<Unit>

    @GET("api/v3/qualityprofile")
    suspend fun qualityProfiles(): List<QualityProfile>

    @GET("api/v3/rootfolder")
    suspend fun rootFolders(): List<RootFolder>

    @GET("api/v3/queue")
    suspend fun queue(
        @Query("pageSize") pageSize: Int = 200,
        @Query("includeMovie") includeMovie: Boolean = true,
    ): Page<ArrQueueRecord>

    @DELETE("api/v3/queue/{id}")
    suspend fun removeFromQueue(
        @Path("id") id: Int,
        @Query("removeFromClient") removeFromClient: Boolean = true,
        @Query("blocklist") blocklist: Boolean = false,
    ): Response<Unit>

    @GET("api/v3/calendar")
    suspend fun calendar(@Query("start") start: String, @Query("end") end: String): List<RadarrMovie>

    /** Pesquisa interativa: consulta todos os indexers (pode demorar). */
    @GET("api/v3/release")
    suspend fun releases(@Query("movieId") movieId: Int): List<ArrRelease>

    @POST("api/v3/release")
    suspend fun grab(@Body body: ReleaseGrab): Response<Unit>

    @POST("api/v3/command")
    suspend fun command(@Body body: JsonObject): Response<Unit>
}

interface SonarrApi {
    @GET("api/v3/system/status")
    suspend fun status(): SystemStatus

    @GET("api/v3/series")
    suspend fun series(): List<SonarrSeries>

    @GET("api/v3/series/{id}")
    suspend fun seriesById(@Path("id") id: Int): SonarrSeries

    /** Objeto completo, para fazer PUT sem perder campos que a app não modela. */
    @GET("api/v3/series/{id}")
    suspend fun seriesRaw(@Path("id") id: Int): JsonObject

    @PUT("api/v3/series/{id}")
    suspend fun updateSeries(
        @Path("id") id: Int,
        @Body body: JsonObject,
        @Query("moveFiles") moveFiles: Boolean = false,
    ): Response<Unit>

    @GET("api/v3/episode")
    suspend fun episodes(@Query("seriesId") seriesId: Int): List<SonarrEpisode>

    @GET("api/v3/episodefile")
    suspend fun episodeFiles(@Query("seriesId") seriesId: Int): List<SonarrEpisodeFile>

    @PUT("api/v3/episode/monitor")
    suspend fun monitorEpisodes(@Body body: SonarrEpisodeMonitor): Response<Unit>

    @DELETE("api/v3/episodefile/{id}")
    suspend fun deleteEpisodeFile(@Path("id") id: Int): Response<Unit>

    @GET("api/v3/series/lookup")
    suspend fun lookup(@Query("term") term: String): List<SonarrSeries>

    @POST("api/v3/series")
    suspend fun add(@Body body: SonarrAddRequest): SonarrSeries

    @PUT("api/v3/series/editor")
    suspend fun editor(@Body body: SonarrSeriesEditor): Response<Unit>

    @DELETE("api/v3/series/{id}")
    suspend fun delete(
        @Path("id") id: Int,
        @Query("deleteFiles") deleteFiles: Boolean,
        @Query("addImportListExclusion") addImportListExclusion: Boolean = false,
    ): Response<Unit>

    @GET("api/v3/qualityprofile")
    suspend fun qualityProfiles(): List<QualityProfile>

    @GET("api/v3/rootfolder")
    suspend fun rootFolders(): List<RootFolder>

    @GET("api/v3/queue")
    suspend fun queue(
        @Query("pageSize") pageSize: Int = 200,
        @Query("includeSeries") includeSeries: Boolean = true,
        @Query("includeEpisode") includeEpisode: Boolean = true,
    ): Page<ArrQueueRecord>

    @DELETE("api/v3/queue/{id}")
    suspend fun removeFromQueue(
        @Path("id") id: Int,
        @Query("removeFromClient") removeFromClient: Boolean = true,
        @Query("blocklist") blocklist: Boolean = false,
    ): Response<Unit>

    @GET("api/v3/calendar")
    suspend fun calendar(
        @Query("start") start: String,
        @Query("end") end: String,
        @Query("includeSeries") includeSeries: Boolean = true,
    ): List<SonarrEpisode>

    /** Pesquisa interativa por episódio (episodeId) ou por temporada (seriesId + seasonNumber). */
    @GET("api/v3/release")
    suspend fun releases(
        @Query("seriesId") seriesId: Int? = null,
        @Query("seasonNumber") seasonNumber: Int? = null,
        @Query("episodeId") episodeId: Int? = null,
    ): List<ArrRelease>

    @POST("api/v3/release")
    suspend fun grab(@Body body: ReleaseGrab): Response<Unit>

    @POST("api/v3/command")
    suspend fun command(@Body body: JsonObject): Response<Unit>
}
