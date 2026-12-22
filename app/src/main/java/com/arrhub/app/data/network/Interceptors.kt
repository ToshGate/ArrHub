package com.arrhub.app.data.network

import com.arrhub.app.data.settings.QbitCookieStore
import com.arrhub.app.data.settings.ServiceConfig
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

/** Exceções lançadas dentro de interceptors têm de ser IOException. */
class QbitAuthException(message: String) : IOException(message)

/** O servidor respondeu com HTML (página de login de um proxy, URL base errado…) em vez da API. */
class UnexpectedHtmlException(message: String) : IOException(message)

/**
 * Radarr / Sonarr: autenticação por header `X-Api-Key`.
 *  - Se houver um reverse proxy com autenticação básica à frente, envia também `Authorization: Basic`.
 *  - Se o servidor responder 401, repete uma vez com `?apikey=` (alguns proxies/CDNs removem
 *    headers personalizados; o Radarr e o Sonarr aceitam a key também na query string).
 */
class ArrAuthInterceptor(
    private val apiKey: String,
    private val proxyAuthorization: String?,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request().newBuilder()
            .header("X-Api-Key", apiKey)
            .header("Accept", "application/json")
            .apply { proxyAuthorization?.let { header("Authorization", it) } }
            .build()

        // A pesquisa interativa consulta todos os indexers e pode demorar bastante.
        val effectiveChain = if (request.url.encodedPath.endsWith("/api/v3/release") && request.method == "GET") {
            chain.withReadTimeout(180, java.util.concurrent.TimeUnit.SECONDS)
        } else chain

        val response = effectiveChain.proceed(request)
        if (response.code != 401 || request.url.queryParameter("apikey") != null) return response

        response.close()
        val withQuery = request.url.newBuilder().setQueryParameter("apikey", apiKey).build()
        return effectiveChain.proceed(request.newBuilder().url(withQuery).build())
    }
}

/** User-Agent próprio: o do OkHttp por omissão é bloqueado por algumas regras anti-bot (ex.: Cloudflare). */
class UserAgentInterceptor(private val userAgent: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
}

/** Identifica o serviço de um pedido (radarr, sonarr, qbittorrent…) para as mensagens de erro. */
data class ServiceTag(val slug: String)

class ServiceTagInterceptor(private val slug: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(chain.request().newBuilder().tag(ServiceTag::class.java, ServiceTag(slug)).build())
}

/** Exemplo de URL com sub-caminho adequado ao serviço do pedido. */
fun urlExample(request: okhttp3.Request?): String =
    "https://exemplo.pt/" + (request?.tag(ServiceTag::class.java)?.slug ?: "servico")

/**
 * Deteta quando um pedido à API devolve uma página HTML (sinal clássico de proxy com login,
 * Cloudflare Access/Authelia/Authentik, ou URL base em falta) e transforma isso num erro claro,
 * em vez de um erro de parsing genérico.
 */
class ApiResponseGuardInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (!chain.request().url.encodedPath.contains("/api/")) return response
        val contentType = response.header("Content-Type").orEmpty()
        if (response.isSuccessful && contentType.contains("text/html", ignoreCase = true)) {
            val finalUrl = response.request.url
            val redirected = finalUrl.host != chain.request().url.host ||
                !finalUrl.encodedPath.contains("/api/")
            response.close()
            throw UnexpectedHtmlException(
                buildString {
                    append("O servidor devolveu uma página web em vez da API")
                    append(" (${finalUrl.host}${finalUrl.encodedPath}). ")
                    if (redirected) {
                        append("Houve um redirecionamento: parece um login de proxy (Authelia, Authentik, Cloudflare Access…). ")
                        append("Cria uma exceção no proxy para o caminho /api/ ou usa autenticação básica do proxy.")
                    } else {
                        append("Verifica se o URL inclui o URL Base configurado no serviço (ex.: ${urlExample(chain.request())}).")
                    }
                }
            )
        }
        return response
    }
}

/**
 * qBittorrent:
 *  - Com API key (qBittorrent ≥ 5.2): `Authorization: Bearer qbt_...`, sem login nem cookies.
 *  - Sem API key: login com utilizador/palavra-passe, guarda o cookie de sessão (cifrado) e
 *    volta a fazer login automaticamente se o servidor responder 401/403 (sessão expirada).
 */
class QbitAuthInterceptor(
    private val baseUrl: HttpUrl,
    private val config: ServiceConfig,
    private val cookies: QbitCookieStore,
    /** `Authorization: Basic …` para um reverse proxy com autenticação básica (opcional). */
    private val proxyAuthorization: String? = null,
) : Interceptor {

    private val lock = Any()

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request().let { req ->
            if (proxyAuthorization == null) req
            else req.newBuilder().header("Authorization", proxyAuthorization).build()
        }

        if (config.apiKey.isNotBlank() && proxyAuthorization != null && config.username.isBlank()) {
            // A API key e a autenticação básica usam ambas o header Authorization.
            throw QbitAuthException(
                "Com login no proxy não é possível usar a API key do qBittorrent (ambos usam o header Authorization). " +
                    "Preenche o utilizador/palavra-passe do qBittorrent, ou configura o proxy para não pedir login em /api/."
            )
        }

        if (config.apiKey.isNotBlank() && proxyAuthorization == null) {
            return chain.proceed(
                original.newBuilder().header("Authorization", "Bearer ${config.apiKey.trim()}").build()
            )
        }

        if (config.username.isBlank()) {
            // Sem login do qBittorrent: envia o pedido tal como está (com a auth do proxy, se houver).
            val response = chain.proceed(original)
            val proxyChallenge = response.header("WWW-Authenticate").orEmpty().contains("Basic", ignoreCase = true)
            if ((response.code == 401 || response.code == 403) && !proxyChallenge) {
                response.close()
                throw QbitAuthException(
                    "O qBittorrent pede login (HTTP ${response.code}). Nas definições, preenche o Utilizador e a " +
                        "Palavra-passe do qBittorrent (os do formulário de login da WebUI, não os do proxy)."
                )
            }
            return response
        }

        val sentCookie = cookies.get() ?: login(chain, original)
        val response = chain.proceed(original.withCookie(sentCookie))
        if (response.code != 401 && response.code != 403) return response

        // Sessão expirada → novo login (só um de cada vez) e repete o pedido.
        response.close()
        val fresh = synchronized(lock) {
            val now = cookies.get()
            if (now != null && now != sentCookie) now else login(chain, original)
        }
        return chain.proceed(original.withCookie(fresh))
    }

    private fun Request.withCookie(cookie: String): Request =
        newBuilder().header("Cookie", cookie).build()

    private sealed interface LoginResult {
        data class Success(val cookie: String) : LoginResult
        data object BadCredentials : LoginResult
        data object Banned : LoginResult
        data class Rejected(
            val code: Int,
            val body: String,
            val withReferer: Boolean,
            /** O 401 veio de um proxy com autenticação básica (nginx auth_basic, etc.). */
            val proxyBasicChallenge: Boolean = false,
            val server: String? = null,
        ) : LoginResult
    }

    /**
     * 1.ª tentativa sem Origin/Referer (evita erros de CSRF quando um proxy altera o Host).
     * 2.ª tentativa com Referer/Origin iguais ao URL configurado, como pede a documentação da API.
     * Só "Fails." significa credenciais erradas; 401 sem "Fails." é o qBittorrent a recusar
     * o pedido ANTES de verificar a palavra-passe (validação do Host header / CSRF).
     */
    private fun login(chain: Interceptor.Chain, original: Request): String = synchronized(lock) {
        val loginUrl = baseUrl.resolve("api/v2/auth/login") ?: throw QbitAuthException("URL inválido")
        val userAgent = original.header("User-Agent")
        var last: LoginResult.Rejected? = null

        for (withReferer in listOf(false, true)) {
            when (val result = attemptLogin(chain, loginUrl, userAgent, withReferer)) {
                is LoginResult.Success -> {
                    cookies.set(result.cookie)
                    return result.cookie
                }
                LoginResult.BadCredentials -> throw QbitAuthException(
                    "Utilizador ou palavra-passe errados (o qBittorrent respondeu \"Fails.\"). " +
                        "Atenção às maiúsculas e a espaços no fim da palavra-passe."
                )
                LoginResult.Banned -> throw QbitAuthException(
                    "O qBittorrent bloqueou temporariamente o teu IP por demasiadas tentativas falhadas. " +
                        "Espera (por omissão 1 h) ou reinicia o qBittorrent."
                )
                is LoginResult.Rejected -> last = result
            }
        }
        throw QbitAuthException(describe(last))
    }

    private fun attemptLogin(
        chain: Interceptor.Chain,
        url: HttpUrl,
        userAgent: String?,
        withReferer: Boolean,
    ): LoginResult {
        val form = FormBody.Builder()
            .add("username", config.username)
            .add("password", config.password)
            .build()
        val request = Request.Builder()
            .url(url)
            .post(form)
            .apply {
                userAgent?.let { header("User-Agent", it) }
                proxyAuthorization?.let { header("Authorization", it) }
                if (withReferer) {
                    val origin = baseUrl.origin()
                    header("Referer", "$origin/")
                    header("Origin", origin)
                }
            }
            .build()

        chain.proceed(request).use { resp ->
            val text = resp.body.string().trim()
            if (text.equals("Fails.", ignoreCase = true)) return LoginResult.BadCredentials
            if (resp.code == 403 && text.contains("banned", ignoreCase = true)) return LoginResult.Banned
            if (!resp.isSuccessful) {
                val challenge = resp.header("WWW-Authenticate").orEmpty().contains("Basic", ignoreCase = true) ||
                    text.contains("Authorization Required", ignoreCase = true)
                val rejected = LoginResult.Rejected(resp.code, text, withReferer, challenge, resp.header("Server"))
                // Se é o proxy a pedir login, não vale a pena repetir com Referer.
                if (challenge) throw QbitAuthException(describe(rejected))
                return rejected
            }

            // O nome do cookie pode ser "SID" ou, desde a v5.2, "QBT_SID_<porta>".
            val cookie = resp.headers("Set-Cookie")
                .map { it.substringBefore(';').trim() }
                .firstOrNull { it.substringBefore('=').contains("SID", ignoreCase = true) }
            return when {
                cookie != null -> LoginResult.Success(cookie)
                // Sem cookie mas "Ok.": autenticação dispensada (ex.: IP na whitelist do qBittorrent).
                text.equals("Ok.", ignoreCase = true) -> LoginResult.Success(NO_AUTH_COOKIE)
                else -> LoginResult.Rejected(resp.code, text, withReferer)
            }
        }
    }

    private fun describe(r: LoginResult.Rejected?): String {
        if (r == null) return "Não foi possível autenticar no qBittorrent"
        val snippet = r.body.take(80).replace(Regex("\\s+"), " ").takeIf { it.isNotBlank() }?.let { " Resposta: \"$it\"" }.orEmpty()
        if (r.proxyBasicChallenge) {
            val server = r.server?.let { " ($it)" }.orEmpty()
            return if (proxyAuthorization == null) {
                "Quem está a pedir login é o reverse proxy$server à frente do qBittorrent (autenticação básica), " +
                    "não o próprio qBittorrent. Nas definições do qBittorrent, toca em \"O proxy (nginx…) pede " +
                    "utilizador/palavra-passe?\" e preenche as credenciais do proxy (as do auth_basic)."
            } else {
                "O reverse proxy$server rejeitou o utilizador/palavra-passe do proxy (autenticação básica). " +
                    "Confirma as credenciais do auth_basic (não são as do qBittorrent)."
            }
        }
        return when (r.code) {
            401 -> "O qBittorrent recusou o pedido antes de verificar a palavra-passe (HTTP 401). " +
                "Isto acontece com a validação do Host header ou a proteção CSRF quando se acede por domínio, " +
                "IP público ou proxy. No qBittorrent: Opções → WebUI → adiciona o teu domínio/IP em " +
                "\"Server domains\" (ou desativa \"Enable Host header validation\"). " +
                "Se usas reverse proxy, ativa \"Enable reverse proxy support\" e reencaminha o Host original.$snippet"
            403 -> "Acesso negado (HTTP 403) antes do login. Pode ser um firewall/WAF/Cloudflare à frente do qBittorrent.$snippet"
            404 -> "Endpoint de login não encontrado (HTTP 404). Verifica o URL e o sub-caminho do proxy.$snippet"
            200 -> "Resposta inesperada do login (sem sessão). Pode haver um proxy com página de login à frente.$snippet"
            else -> "Login no qBittorrent falhou (HTTP ${r.code}).$snippet"
        }
    }

    private fun HttpUrl.origin(): String {
        val defaultPort = HttpUrl.defaultPort(scheme)
        return if (port == defaultPort) "$scheme://$host" else "$scheme://$host:$port"
    }

    private companion object {
        /** Cookie inofensivo para quando o qBittorrent não exige sessão (whitelist). */
        const val NO_AUTH_COOKIE = "ARRHUB_NOAUTH=1"
    }
}
