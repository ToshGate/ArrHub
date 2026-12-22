package com.arrhub.app.data.network

import com.arrhub.app.data.arr.ArrKind
import com.arrhub.app.data.arr.RadarrApi
import com.arrhub.app.data.manage.ArrManageApi
import com.arrhub.app.data.arr.SonarrApi
import com.arrhub.app.data.qbit.QbitApi
import com.arrhub.app.data.settings.InMemoryQbitCookieStore
import com.arrhub.app.data.settings.QbitCookieStore
import com.arrhub.app.data.settings.ServiceConfig
import kotlinx.serialization.json.Json
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.ConcurrentHashMap

/**
 * Cria (e reutiliza) clientes Retrofit por configuração. Todos partilham o mesmo pool de
 * ligações/threads do OkHttp base; só muda o interceptor de autenticação.
 */
class ApiProvider(
    private val baseClient: OkHttpClient,
    json: Json,
    private val qbitCookies: QbitCookieStore,
) {
    private val converter = json.asConverterFactory("application/json; charset=UTF-8".toMediaType())
    private val cache = ConcurrentHashMap<String, Any>()

    fun radarr(cfg: ServiceConfig): RadarrApi =
        cached("radarr", cfg) { build(RadarrApi::class.java, cfg, arrAuth(cfg), "radarr") }

    fun sonarr(cfg: ServiceConfig): SonarrApi =
        cached("sonarr", cfg) { build(SonarrApi::class.java, cfg, arrAuth(cfg), "sonarr") }

    /** Endpoints de gestão (providers e sistema): mesma autenticação que o Radarr/Sonarr. */
    fun arrManage(kind: ArrKind, cfg: ServiceConfig): ArrManageApi =
        cached("${kind.name.lowercase()}-manage", cfg) { build(ArrManageApi::class.java, cfg, arrAuth(cfg), kind.name.lowercase()) }

    /** Seerr: X-Api-Key, como o Radarr/Sonarr. */
    fun seerr(cfg: ServiceConfig): com.arrhub.app.data.seerr.SeerrApi =
        cached("seerr", cfg) { build(com.arrhub.app.data.seerr.SeerrApi::class.java, cfg, arrAuth(cfg), "seerr") }

    fun qbit(cfg: ServiceConfig): QbitApi =
        cached("qbit", cfg) {
            build(QbitApi::class.java, cfg, QbitAuthInterceptor(normalizeBaseUrl(cfg.baseUrl), cfg, qbitCookies, proxyBasic(cfg)), "qbittorrent")
        }

    /** Cliente descartável (para testar ligação sem mexer na sessão guardada). */
    fun qbitEphemeral(cfg: ServiceConfig): QbitApi =
        build(QbitApi::class.java, cfg, QbitAuthInterceptor(normalizeBaseUrl(cfg.baseUrl), cfg, InMemoryQbitCookieStore(), proxyBasic(cfg)), "qbittorrent")

    /** Radarr/Sonarr: API key + (opcional) autenticação básica do proxy. */
    private fun arrAuth(cfg: ServiceConfig): Interceptor {
        // Compatibilidade: versões anteriores guardavam as credenciais do proxy em username/password.
        val legacy = if (cfg.proxyUsername.isBlank()) cfg.copy(proxyUsername = cfg.username, proxyPassword = cfg.password) else cfg
        return ArrAuthInterceptor(cleanApiKey(cfg.apiKey), proxyBasic(legacy))
    }

    /**
     * Header `Authorization: Basic …` para um reverse proxy com auth_basic.
     * Usa os campos do proxy ou credenciais embutidas no URL (https://user:pass@exemplo.pt).
     */
    private fun proxyBasic(cfg: ServiceConfig): String? {
        val url = normalizeBaseUrl(cfg.baseUrl)
        val user = cfg.proxyUsername.ifBlank { url.username }
        val pass = cfg.proxyPassword.ifBlank { url.password }
        return if (user.isNotBlank()) Credentials.basic(user, pass) else null
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> cached(prefix: String, cfg: ServiceConfig, create: () -> T): T {
        // Inclui TODOS os campos: se as credenciais do proxy mudarem, o cliente tem de ser recriado.
        val key = "$prefix|${cfg.baseUrl}|${cfg.apiKey}|${cfg.username}|${cfg.password}|${cfg.proxyUsername}|${cfg.proxyPassword}"
        cache.keys.removeIf { it.startsWith("$prefix|") && it != key }
        return cache.getOrPut(key, create) as T
    }

    private fun <T> build(service: Class<T>, cfg: ServiceConfig, auth: Interceptor, slug: String): T {
        // As credenciais do URL (user:pass@) vão no header, não no URL.
        val baseUrl = normalizeBaseUrl(cfg.baseUrl).newBuilder().username("").password("").build()
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(
                baseClient.newBuilder().apply {
                    // Primeiro de todos: marca o pedido com o serviço, para as mensagens de erro.
                    interceptors().add(0, ServiceTagInterceptor(slug))
                    addInterceptor(auth)
                }.build()
            )
            .addConverterFactory(converter)
            .build()
            .create(service)
    }
}

/** Remove espaços, quebras de linha e caracteres invisíveis que vêm ao copiar/colar no telemóvel. */
fun cleanApiKey(raw: String): String =
    raw.filterNot { it.isWhitespace() || it == '\u200B' || it == '\u200C' || it == '\u200D' || it == '\uFEFF' }

private val IPV4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

/**
 * Aceita "radarr.exemplo.pt", "192.168.1.x:7878", "https://exemplo.pt/radarr", e corrige erros comuns:
 *  - sem esquema: IP → http://, domínio → https://
 *  - URL colado com "/api/v3" ou "/api" no fim
 */
fun normalizeBaseUrl(input: String): HttpUrl {
    var s = input.trim()
    require(s.isNotEmpty()) { "URL em falta" }
    if (!s.startsWith("http://", true) && !s.startsWith("https://", true)) {
        val host = s.substringBefore('/').substringAfter('@').substringBefore(':')
        s = (if (IPV4.matches(host) || host.equals("localhost", true)) "http://" else "https://") + s
    }
    s = s.trimEnd('/')
    s = s.replace(Regex("""/api(/v\d+)?$""", RegexOption.IGNORE_CASE), "")
    s += "/"
    return s.toHttpUrlOrNull() ?: throw IllegalArgumentException("URL inválido: $input")
}
