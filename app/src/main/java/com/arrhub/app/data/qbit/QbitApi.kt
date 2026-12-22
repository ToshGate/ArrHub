package com.arrhub.app.data.qbit

import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query

/** qBittorrent WebUI API v2 (compatível com 4.x e 5.x). */
interface QbitApi {
    @GET("api/v2/app/version")
    suspend fun version(): Response<ResponseBody>

    @GET("api/v2/torrents/info")
    suspend fun torrents(
        @Query("sort") sort: String = "added_on",
        @Query("reverse") reverse: Boolean = true,
    ): List<Torrent>

    @GET("api/v2/transfer/info")
    suspend fun transferInfo(): TransferInfo

    @GET("api/v2/torrents/categories")
    suspend fun categories(): Map<String, QbitCategory>

    // v5.x
    @FormUrlEncoded
    @POST("api/v2/torrents/stop")
    suspend fun stop(@Field("hashes") hashes: String): Response<Unit>

    @FormUrlEncoded
    @POST("api/v2/torrents/start")
    suspend fun start(@Field("hashes") hashes: String): Response<Unit>

    // v4.x (legado)
    @FormUrlEncoded
    @POST("api/v2/torrents/pause")
    suspend fun pause(@Field("hashes") hashes: String): Response<Unit>

    @FormUrlEncoded
    @POST("api/v2/torrents/resume")
    suspend fun resume(@Field("hashes") hashes: String): Response<Unit>

    @FormUrlEncoded
    @POST("api/v2/torrents/recheck")
    suspend fun recheck(@Field("hashes") hashes: String): Response<Unit>

    @FormUrlEncoded
    @POST("api/v2/torrents/reannounce")
    suspend fun reannounce(@Field("hashes") hashes: String): Response<Unit>

    @FormUrlEncoded
    @POST("api/v2/torrents/delete")
    suspend fun delete(
        @Field("hashes") hashes: String,
        @Field("deleteFiles") deleteFiles: Boolean,
    ): Response<Unit>

    @FormUrlEncoded
    @POST("api/v2/torrents/setCategory")
    suspend fun setCategory(
        @Field("hashes") hashes: String,
        @Field("category") category: String,
    ): Response<Unit>

    @Multipart
    @POST("api/v2/torrents/add")
    suspend fun addUrls(
        @Part("urls") urls: RequestBody,
        @Part("category") category: RequestBody?,
    ): Response<ResponseBody>
}
