package com.arrhub.app.data.qbit

import com.arrhub.app.data.network.ApiProvider
import com.arrhub.app.data.network.NotConfiguredException
import com.arrhub.app.data.network.ensureSuccess
import com.arrhub.app.data.settings.ServiceConfig
import com.arrhub.app.data.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response

class QbitRepository(
    private val settings: SettingsRepository,
    private val provider: ApiProvider,
) {
    val configured: Flow<Boolean> =
        settings.settings.map { it?.qbit?.isQbitConfigured == true }.distinctUntilChanged()

    /** null = ainda não detetado; true = API 4.x (pause/resume); false = 5.x (stop/start). */
    @Volatile private var legacyApi: Boolean? = null

    private suspend fun api(): QbitApi {
        val cfg = settings.current().let { it.effective(it.qbit) }
        if (!cfg.isQbitConfigured) throw NotConfiguredException()
        return provider.qbit(cfg)
    }

    suspend fun test(cfg: ServiceConfig): String {
        val version = provider.qbitEphemeral(cfg).version().ensureSuccess().body()?.string()?.trim()
        return "qBittorrent ${version.orEmpty()}"
    }

    suspend fun torrents(): List<Torrent> = api().torrents()
    suspend fun transferInfo(): TransferInfo = api().transferInfo()
    suspend fun categories(): List<String> = api().categories().keys.sorted()

    suspend fun pause(hash: String): Unit = versioned(hash, modern = { this.stop(it) }, legacy = { this.pause(it) })
    suspend fun resume(hash: String): Unit = versioned(hash, modern = { this.start(it) }, legacy = { this.resume(it) })

    suspend fun recheck(hash: String) { api().recheck(hash).ensureSuccess() }
    suspend fun reannounce(hash: String) { api().reannounce(hash).ensureSuccess() }
    suspend fun delete(hash: String, deleteFiles: Boolean) { api().delete(hash, deleteFiles).ensureSuccess() }

    /** category = "" remove a categoria. */
    suspend fun setCategory(hash: String, category: String) { api().setCategory(hash, category).ensureSuccess() }

    suspend fun addUrls(urls: String, category: String?) {
        val resp = api().addUrls(
            urls = urls.trim().toRequestBody(),
            category = category?.takeIf { it.isNotBlank() }?.toRequestBody(),
        ).ensureSuccess()
        val body = resp.body()?.string()?.trim().orEmpty()
        if (body.equals("Fails.", ignoreCase = true)) throw IllegalArgumentException("O qBittorrent rejeitou o link")
    }

    /** Tenta o endpoint 5.x; se der 404, passa a usar o endpoint 4.x. */
    private suspend fun versioned(
        hash: String,
        modern: suspend QbitApi.(String) -> Response<Unit>,
        legacy: suspend QbitApi.(String) -> Response<Unit>,
    ) {
        val api = api()
        if (legacyApi != true) {
            val r = api.modern(hash)
            if (r.code() != 404) {
                r.ensureSuccess(); legacyApi = false; return
            }
            legacyApi = true
        }
        api.legacy(hash).ensureSuccess()
    }
}
