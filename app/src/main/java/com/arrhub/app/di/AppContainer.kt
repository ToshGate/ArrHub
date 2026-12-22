package com.arrhub.app.di

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import com.arrhub.app.BuildConfig
import com.arrhub.app.data.arr.ArrKind
import com.arrhub.app.data.arr.RadarrRepository
import com.arrhub.app.data.manage.ArrManageRepository
import com.arrhub.app.data.artwork.ArtworkCache
import com.arrhub.app.data.arr.SonarrRepository
import com.arrhub.app.data.network.ApiProvider
import com.arrhub.app.data.network.ApiResponseGuardInterceptor
import com.arrhub.app.data.network.UserAgentInterceptor
import com.arrhub.app.data.qbit.QbitRepository
import com.arrhub.app.data.settings.PersistentQbitCookieStore
import com.arrhub.app.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit

/** Injeção de dependências manual: leve, sem anotações nem geração de código. */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext

    /** File Browser (separador Ficheiros): criado só quando é usado. */
    val files: com.arrhub.app.files.AppGraph by lazy { com.arrhub.app.files.AppGraph.get(appContext) }

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        encodeDefaults = true
        isLenient = true
    }

    val settings = SettingsRepository(context.applicationContext, appScope)

    val qbitCookies = PersistentQbitCookieStore(settings, appScope)

    val okHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(UserAgentInterceptor("ArrHub/${BuildConfig.VERSION_NAME} (Android)"))
        .addInterceptor(ApiResponseGuardInterceptor())
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                    redactHeader("X-Api-Key")
                    redactHeader("Authorization")
                    redactHeader("Cookie")
                })
            }
        }
        .build()

    private val apiProvider = ApiProvider(okHttp, json, qbitCookies)

    val artwork = ArtworkCache(context.applicationContext, appScope, settings)

    val radarr = RadarrRepository(settings, apiProvider, artwork)
    val sonarr = SonarrRepository(settings, apiProvider, artwork)

    val radarrManage = ArrManageRepository(ArrKind.RADARR, settings, apiProvider)
    val sonarrManage = ArrManageRepository(ArrKind.SONARR, settings, apiProvider)
    fun manage(kind: ArrKind) = if (kind == ArrKind.RADARR) radarrManage else sonarrManage
    val qbit = QbitRepository(settings, apiProvider)
    val seerr = com.arrhub.app.data.seerr.SeerrRepository(settings, apiProvider)
}

val LocalAppContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer não disponível") }
