package com.arrhub.app.data.manage

import com.arrhub.app.data.arr.QualityProfile
import com.arrhub.app.data.arr.RootFolder
import kotlinx.serialization.json.JsonObject
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Endpoints de gestão comuns ao Radarr e ao Sonarr (API v3).
 * {type} = indexer | downloadclient | importlist | notification | metadata
 */
interface ArrManageApi {

    // ---------- Providers ----------

    @GET("api/v3/{type}")
    suspend fun providers(@Path("type") type: String): List<JsonObject>

    @GET("api/v3/{type}/{id}")
    suspend fun provider(@Path("type") type: String, @Path("id") id: Int): JsonObject

    @GET("api/v3/{type}/schema")
    suspend fun schema(@Path("type") type: String): List<JsonObject>

    @POST("api/v3/{type}")
    suspend fun create(
        @Path("type") type: String,
        @Body body: JsonObject,
        @Query("forceSave") forceSave: Boolean = false,
    ): Response<ResponseBody>

    @PUT("api/v3/{type}/{id}")
    suspend fun update(
        @Path("type") type: String,
        @Path("id") id: Int,
        @Body body: JsonObject,
        @Query("forceSave") forceSave: Boolean = false,
    ): Response<ResponseBody>

    @DELETE("api/v3/{type}/{id}")
    suspend fun delete(@Path("type") type: String, @Path("id") id: Int): Response<Unit>

    @POST("api/v3/{type}/test")
    suspend fun test(
        @Path("type") type: String,
        @Body body: JsonObject,
        @Query("forceTest") forceTest: Boolean = true,
    ): Response<ResponseBody>

    @POST("api/v3/{type}/testall")
    suspend fun testAll(@Path("type") type: String): Response<ResponseBody>

    @GET("api/v3/indexerstatus")
    suspend fun indexerStatus(): List<JsonObject>

    @GET("api/v3/qualityprofile")
    suspend fun qualityProfiles(): List<QualityProfile>

    @GET("api/v3/rootfolder")
    suspend fun rootFolders(): List<RootFolder>

    // ---------- Sistema ----------

    @GET("api/v3/system/status")
    suspend fun status(): JsonObject

    @GET("api/v3/health")
    suspend fun health(): List<HealthItem>

    @GET("api/v3/diskspace")
    suspend fun diskSpace(): List<DiskSpace>

    @GET("api/v3/system/task")
    suspend fun tasks(): List<SystemTask>

    @GET("api/v3/command")
    suspend fun commands(): List<CommandItem>

    @POST("api/v3/command")
    suspend fun command(@Body body: JsonObject): Response<Unit>

    @GET("api/v3/system/backup")
    suspend fun backups(): List<BackupItem>

    @DELETE("api/v3/system/backup/{id}")
    suspend fun deleteBackup(@Path("id") id: Int): Response<Unit>

    @GET("api/v3/log")
    suspend fun logs(
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int = 50,
        @Query("sortKey") sortKey: String = "time",
        @Query("sortDirection") sortDirection: String = "descending",
        @Query("level") level: String? = null,
    ): LogPage

    @POST("api/v3/system/restart")
    suspend fun restart(): Response<Unit>
}
