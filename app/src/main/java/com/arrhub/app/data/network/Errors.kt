package com.arrhub.app.data.network

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import retrofit2.Response
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

class NotConfiguredException : IllegalStateException("Serviço não configurado")

/** Como runCatching, mas não engole cancelamentos de corrotinas. */
suspend fun <T> safeCall(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }

/** Para endpoints que devolvem Response<T>: lança HttpException se não for 2xx. */
fun <T> Response<T>.ensureSuccess(): Response<T> {
    if (!isSuccessful) throw HttpException(this)
    return this
}

fun Throwable.userMessage(): String = when (this) {
    is QbitAuthException -> message ?: "Erro de autenticação"
    is UnexpectedHtmlException -> message ?: "O servidor devolveu uma página web em vez da API"
    is NotConfiguredException -> "Serviço não configurado"
    is HttpException -> httpMessage()
    is UnknownHostException -> "Servidor não encontrado. Verifica o domínio/IP."
    is SocketTimeoutException -> "Tempo de ligação esgotado"
    is ConnectException -> "Não foi possível ligar ao servidor"
    is SSLException -> "Erro SSL/TLS: certificado inválido ou não confiável"
    is SerializationException -> "Resposta inesperada do servidor"
    is IllegalArgumentException -> message ?: "Configuração inválida"
    else -> message ?: javaClass.simpleName
}

/** Mensagem com código, endpoint e a causa mais provável, para se perceber o que falhou. */
private fun HttpException.httpMessage(): String {
    val raw = response()?.raw()
    val url = raw?.request?.url
    // Mostra a porta quando não é a predefinida do esquema (a app usa sempre a porta configurada).
    val where = url?.let { u ->
        val port = if (u.port != okhttp3.HttpUrl.defaultPort(u.scheme)) ":${u.port}" else ""
        " em ${u.host}$port${u.encodedPath}"
    }.orEmpty()
    // Resposta JSON do próprio serviço (ex.: Seerr {"status":403,"error":"..."} ou {"message":"..."}).
    val serviceError = runCatching {
        val body = response()?.errorBody()?.source()?.let { src -> src.request(4096); src.buffer.clone().readUtf8() }.orEmpty()
        Regex("\"(?:error|message)\"\\s*:\\s*\"([^\"]{1,200})\"").find(body)?.groupValues?.get(1)
    }.getOrNull()
    val server = raw?.header("Server")?.let { " [servidor: $it]" }.orEmpty()
    // Se quem respondeu foi um proxy com Basic auth, vem este header.
    val proxyChallenge = raw?.header("WWW-Authenticate")?.contains("Basic", ignoreCase = true) == true
    return when (code()) {
        401 -> if (proxyChallenge) {
            "401$where$server: o proxy à frente do serviço pede autenticação básica. " +
                "Preenche \"Utilizador/palavra-passe do proxy\" nas definições."
        } else if (url?.encodedPath?.contains("/api/v2/") == true) {
            "401 Não autorizado$where. O qBittorrent rejeitou a API key/credenciais " +
                "(a API key só existe a partir da versão 5.2)."
        } else {
            "401 Não autorizado$where$server. A API key foi rejeitada: copia-a de novo de " +
                "Settings → General → Security (sem espaços) e confirma que é a deste serviço."
        }
        403 -> if (serviceError != null) {
            // Foi o próprio serviço a recusar (não um firewall).
            if (serviceError.contains("permission", ignoreCase = true)) {
                "403 Acesso negado$where: o servidor não aceitou a API key (\"$serviceError\"). " +
                    "Volta a colar a API key nas Definições e carrega em Testar."
            } else {
                "403 Acesso negado$where: o servidor respondeu \"$serviceError\"."
            }
        } else {
            "403 Acesso negado$where$server. Pode ser um firewall/WAF/Cloudflare a bloquear a app."
        }
        400 -> "400 Pedido inválido$where${serviceError?.let { ": $it" }.orEmpty()}."
        404 -> "404 Não encontrado$where. Verifica o URL e o URL Base (ex.: ${urlExample(raw?.request)})."
        in 500..599 -> "Erro do servidor (${code()})$where$server${serviceError?.let { ": $it" }.orEmpty()}"
        else -> "Erro HTTP ${code()}$where$server${serviceError?.let { ": $it" }.orEmpty()}"
    }
}
