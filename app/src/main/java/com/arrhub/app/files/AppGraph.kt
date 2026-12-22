package com.arrhub.app.files

import android.content.Context
import coil3.ImageLoader
import coil3.request.crossfade
import com.arrhub.app.ArrHubApp
import com.arrhub.app.BuildConfig
import com.arrhub.app.data.network.UserAgentInterceptor
import com.arrhub.app.data.network.normalizeBaseUrl
import com.arrhub.app.files.data.ARRHUB_SERVER_ID
import com.arrhub.app.files.data.AppSettings
import com.arrhub.app.files.data.ConnectionManager
import com.arrhub.app.files.data.CredentialStore
import com.arrhub.app.files.data.FileBrowserRepository
import com.arrhub.app.files.data.ServerStore
import com.arrhub.app.files.download.DownloadClient
import com.arrhub.app.files.download.DownloadManager
import com.arrhub.app.files.download.DownloadStore
import com.arrhub.app.files.upload.TusClient
import com.arrhub.app.files.upload.UploadManager
import com.arrhub.app.files.upload.UploadStore
import com.arrhub.app.data.settings.ServiceConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import okhttp3.Credentials
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Dependências do File Browser, partilhadas entre a UI e os workers (o WorkManager instancia
 * o worker sozinho, por isso precisa de um sítio onde as ir buscar).
 *
 * Integrado na ArrHub: o servidor e as credenciais vêm das definições da ArrHub (não há
 * lista de servidores, ecrã de login nem bloqueio próprios).
 */
class AppGraph private constructor(context: Context) {
    private val arrSettings = (context.applicationContext as ArrHubApp).container.settings

    val settings = AppSettings(context)
    val servers = ServerStore(context, arrSettings)
    val credentials = CredentialStore(context, arrSettings)

    /**
     * Cliente base. Acrescenta o login do reverse proxy (Basic) quando configurado: o token do
     * File Browser vai no header X-Auth, por isso o Authorization fica livre para o proxy.
     */
    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        // Depois de receber um chunk o servidor faz fsync, que pode demorar em discos lentos.
        .readTimeout(2, TimeUnit.MINUTES)
        .writeTimeout(2, TimeUnit.MINUTES)
        .addInterceptor(UserAgentInterceptor("ArrHub/${BuildConfig.VERSION_NAME} (Android)"))
        .addInterceptor(proxyAuthInterceptor())
        .build()

    private val imageCaches = ConnectionManager.sharedImageCaches(context)

    val connections = ConnectionManager(servers, credentials, baseClient) {
        ImageLoader.Builder(context)
            .memoryCache { imageCaches.first }
            .diskCache { imageCaches.second }
            .crossfade(true)
    }

    val repository = FileBrowserRepository(servers, credentials, connections)

    val uploadStore = UploadStore(context)
    val tus = TusClient(connections, context.contentResolver)
    val uploads = UploadManager(context, uploadStore, tus, connections)

    val downloadStore = DownloadStore(context)
    val downloadClient = DownloadClient(connections, context.contentResolver)
    val downloads = DownloadManager(context, downloadStore, connections)

    /** Configuração do File Browser nas definições da ArrHub. */
    val config: Flow<ServiceConfig?> = arrSettings.settings.map { it?.filebrowser }.distinctUntilChanged()

    /** Espera que as definições (cifradas) estejam carregadas: os workers podem arrancar antes da UI. */
    suspend fun ready() {
        arrSettings.current()
    }

    /** "Testar" nas definições: faz login com os dados do formulário (ainda não guardados). */
    suspend fun test(cfg: ServiceConfig): String {
        val url = normalizeBaseUrl(cfg.baseUrl).newBuilder().username("").password("").build().toString().trimEnd('/')
        val proxyUser = cfg.proxyUsername.ifBlank { normalizeBaseUrl(cfg.baseUrl).username }
        val proxyPass = cfg.proxyPassword.ifBlank { normalizeBaseUrl(cfg.baseUrl).password }
        val client = baseClient.newBuilder().apply {
            if (proxyUser.isNotBlank()) {
                addInterceptor { chain ->
                    chain.proceed(chain.request().newBuilder().header("Authorization", Credentials.basic(proxyUser, proxyPass)).build())
                }
            }
        }.build()
        com.arrhub.app.files.data.Auth.login(client, url, cfg.username.trim(), cfg.password)
        return if (cfg.username.isBlank()) "File Browser (sem login)" else "File Browser · ${cfg.username.trim()}"
    }

    /** As definições do File Browser mudaram: esquecer a sessão e a ligação antigas. */
    fun onConfigChanged() {
        servers.clearToken(ARRHUB_SERVER_ID)
        credentials.reset()
        connections.forget(ARRHUB_SERVER_ID)
    }

    private fun proxyAuthInterceptor() = Interceptor { chain ->
        val request = chain.request()
        val cfg = arrSettings.settings.value?.let { s -> s.effective(s.filebrowser) }
        val url = cfg?.takeIf { it.isFilesConfigured }?.let { runCatching { normalizeBaseUrl(it.baseUrl) }.getOrNull() }
        if (cfg == null || url == null || request.header("Authorization") != null ||
            request.url.host != url.host || request.url.port != url.port
        ) {
            return@Interceptor chain.proceed(request)
        }
        val user = cfg.proxyUsername.ifBlank { url.username }
        val pass = cfg.proxyPassword.ifBlank { url.password }
        if (user.isBlank()) return@Interceptor chain.proceed(request)
        chain.proceed(request.newBuilder().header("Authorization", Credentials.basic(user, pass)).build())
    }

    companion object {
        @Volatile private var instance: AppGraph? = null

        fun get(context: Context): AppGraph =
            instance ?: synchronized(this) {
                instance ?: AppGraph(context.applicationContext).also { instance = it }
            }
    }
}
