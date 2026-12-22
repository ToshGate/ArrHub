package com.arrhub.app.data.seerr

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** API v1 do Seerr / Overseerr / Jellyseerr. Caminhos relativos para respeitar o URL base. */
interface SeerrApi {
    @GET("api/v1/status")
    suspend fun status(): SeerrStatus

    /** Utilizador da API key. Ao contrário do /status (público), exige uma API key válida. */
    @GET("api/v1/auth/me")
    suspend fun me(): SeerrUser

    @GET("api/v1/request")
    suspend fun requests(
        @Query("take") take: Int,
        @Query("skip") skip: Int,
        @Query("filter") filter: String,
        @Query("sort") sort: String = "added",
    ): RequestPage

    @POST("api/v1/request/{id}/{action}")
    suspend fun setStatus(@Path("id") id: Int, @Path("action") action: String): Response<Unit>

    @DELETE("api/v1/request/{id}")
    suspend fun deleteRequest(@Path("id") id: Int): Response<Unit>

    @POST("api/v1/request")
    suspend fun createRequest(@Body body: NewRequest): Response<Unit>

    /** O Seerr rejeita alguns caracteres se não vierem codificados: a query já vem codificada. */
    @GET("api/v1/search")
    suspend fun search(@Query("query", encoded = true) query: String, @Query("page") page: Int = 1): SearchPage

    @GET("api/v1/discover/{path}")
    suspend fun discover(@Path("path", encoded = true) path: String, @Query("page") page: Int = 1): SearchPage

    /** /discover/movies e /discover/tv: os únicos que aceitam sortBy (valores do TMDB). */
    @GET("api/v1/discover/{path}")
    suspend fun catalog(
        @Path("path") path: String,
        @Query("page") page: Int,
        @Query("sortBy") sortBy: String,
        @Query("voteCountGte") voteCountGte: Int? = null,
    ): SearchPage

    @GET("api/v1/discover/genreslider/{type}")
    suspend fun genreSlider(@Path("type") type: String): List<GenreSlider>

    @GET("api/v1/studio/{id}")
    suspend fun studio(@Path("id") id: Int): Company

    @GET("api/v1/network/{id}")
    suspend fun network(@Path("id") id: Int): Company

    /** service = "radarr" ou "sonarr" */
    @GET("api/v1/service/{service}")
    suspend fun servers(@Path("service") service: String): List<SeerrServer>

    @GET("api/v1/service/{service}/{id}")
    suspend fun serverDetails(@Path("service") service: String, @Path("id") id: Int): SeerrServerDetails

    @GET("api/v1/movie/{id}")
    suspend fun movie(@Path("id") id: Int): MovieDetails

    @GET("api/v1/tv/{id}")
    suspend fun tv(@Path("id") id: Int): TvDetails
}
