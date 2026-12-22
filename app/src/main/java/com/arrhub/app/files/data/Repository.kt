package com.arrhub.app.files.data

import kotlinx.coroutines.flow.StateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Erros que não vale a pena repetir (permissões, conflitos, sessão expirada…). */
open class FatalApiException(message: String) : IOException(message)
open class SessionExpiredException(
    message: String = "A sessão expirou. Inicia sessão novamente.",
) : FatalApiException(message)
class ConflictException(message: String = "Já existe um item com esse nome.") : FatalApiException(message)
class NotFoundException : FatalApiException("O item já não existe no servidor.")

/** Converte um código HTTP numa excepção. 5xx é tratado como transitório (IOException simples). */
fun httpError(code: Int): IOException = when (code) {
    401 -> SessionExpiredException()
    403 -> FatalApiException("Sem permissão para esta operação.")
    404 -> NotFoundException()
    409 -> ConflictException()
    413 -> FatalApiException("O servidor recusou o ficheiro por ser demasiado grande.")
    in 500..599 -> IOException("Erro no servidor ($code).")
    else -> FatalApiException("Pedido rejeitado pelo servidor ($code).")
}

/** Mensagem compreensível para falhas de ligação (servidor desligado, endereço errado, certificado…). */
fun friendlyError(e: Throwable): String = when (e) {
    is FatalApiException -> e.message ?: "O pedido falhou."
    is UnknownHostException -> "Não foi possível encontrar o servidor. Confirma o endereço e a ligação à rede."
    is ConnectException -> "O servidor não respondeu. Confirma o endereço, a porta e se o servidor está ligado."
    is SocketTimeoutException -> "O servidor demorou demasiado a responder."
    is SSLException -> "Não foi possível estabelecer uma ligação segura. Se o servidor não tiver HTTPS, " +
        "usa um endereço começado por http://."
    else -> e.message ?: "O pedido falhou."
}

/** O servidor File Browser configurado na ArrHub e as operações sobre ele. */
class FileBrowserRepository(
    private val servers: ServerStore,
    private val credentials: CredentialStore,
    private val connections: ConnectionManager,
) {
    val activeServer: ServerProfile? get() = servers.active

    fun active(): ServerConnection {
        val id = servers.activeId ?: throw SessionExpiredException("Configura o File Browser nas Definições.")
        return connections.get(id)
    }

    fun hasSession(serverId: String): Boolean =
        servers.token(serverId).isNotBlank() || credentials.hasPassword(serverId)

    /** Descarta só o token; as credenciais das definições permitem voltar a entrar. */
    fun dropToken(serverId: String) = servers.clearToken(serverId)

    // --- Atalhos para o servidor ---

    suspend fun renewIfNeeded() = active().renewIfNeeded()
    suspend fun list(path: String) = active().list(path)
    suspend fun delete(path: String) = active().delete(path)
    suspend fun createFolder(parent: String, name: String) = active().createFolder(parent, name)
    suspend fun rename(path: String, newName: String) = active().rename(path, newName)
    suspend fun copyOrMove(path: String, destinationDir: String, copy: Boolean, policy: ConflictPolicy) =
        active().copyOrMove(path, destinationDir, copy, policy)
    fun thumbnailUrl(item: Resource): String? = runCatching { active().thumbnailUrl(item) }.getOrNull()
}
