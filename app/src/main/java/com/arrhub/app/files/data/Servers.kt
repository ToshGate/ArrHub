package com.arrhub.app.files.data

import android.content.Context
import com.arrhub.app.data.network.normalizeBaseUrl
import com.arrhub.app.data.settings.ServiceConfig
import com.arrhub.app.data.settings.SettingsRepository
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * O servidor File Browser configurado nas definições da ArrHub.
 * Na app original havia uma lista de servidores; aqui há um só, com id fixo.
 */
data class ServerProfile(
    val id: String = "",
    val name: String = "",
    val baseUrl: String = "",
    val username: String = "",
    val addedAt: Long = 0,
) {
    val host: String get() = baseUrl.toHttpUrlOrNull()?.host ?: baseUrl
    val isHttps: Boolean get() = baseUrl.startsWith("https://", ignoreCase = true)
    val displayName: String get() = name.ifBlank { host }
    val accountLabel: String get() = if (username.isNotBlank()) "$username em $host" else host
}

const val ARRHUB_SERVER_ID = "arrhub"

/** Configuração atual do File Browser (lida das definições cifradas da ArrHub). */
internal fun SettingsRepository.filesConfig(): ServiceConfig? =
    settings.value?.filebrowser?.takeIf { it.isFilesConfigured }

/**
 * Substitui a lista de servidores da app original: devolve o único servidor (o das definições)
 * e guarda o token JWT da sessão. O token fica associado ao URL + utilizador: se mudarem nas
 * definições, o token antigo deixa de valer e faz-se novo login.
 */
class ServerStore(context: Context, private val settings: SettingsRepository) {
    private val prefs = context.getSharedPreferences("filebrowser_session", Context.MODE_PRIVATE)

    private fun owner(cfg: ServiceConfig): String = "${cfg.baseUrl.trim()}|${cfg.username.trim()}"

    val active: ServerProfile?
        get() {
            val cfg = settings.filesConfig() ?: return null
            val url = runCatching { normalizeBaseUrl(cfg.baseUrl) }.getOrNull() ?: return null
            return ServerProfile(
                id = ARRHUB_SERVER_ID,
                name = "File Browser",
                // Credenciais embutidas no URL (user:pass@) vão no header do proxy, não no URL.
                baseUrl = url.newBuilder().username("").password("").build().toString().trimEnd('/'),
                username = cfg.username.trim(),
            )
        }

    val activeId: String? get() = active?.id

    fun get(id: String): ServerProfile? = active?.takeIf { it.id == id }

    // --- Token da sessão ---

    fun token(id: String): String {
        val cfg = settings.filesConfig() ?: return ""
        if (prefs.getString("owner", null) != owner(cfg)) return ""
        return prefs.getString("token_$id", "") ?: ""
    }

    fun tokenSavedAt(id: String): Long = prefs.getLong("tokenAt_$id", 0L)

    fun saveToken(id: String, token: String) {
        val cfg = settings.filesConfig() ?: return
        prefs.edit()
            .putString("owner", owner(cfg))
            .putString("token_$id", token)
            .putLong("tokenAt_$id", System.currentTimeMillis())
            .apply()
    }

    fun clearToken(id: String) {
        prefs.edit().remove("token_$id").remove("tokenAt_$id").apply()
    }
}

/**
 * Substitui o cofre de palavras-passe da app original: as credenciais vêm das definições da
 * ArrHub (já cifradas com o Android Keystore). Não se apagam daqui; se o servidor as recusar,
 * ficam marcadas como inválidas até serem alteradas, para não repetir logins falhados.
 */
class CredentialStore(context: Context, private val settings: SettingsRepository) {
    private val prefs = context.getSharedPreferences("filebrowser_session", Context.MODE_PRIVATE)

    private fun fingerprint(cfg: ServiceConfig): String =
        "${cfg.baseUrl.trim()}|${cfg.username.trim()}|${cfg.password.hashCode()}"

    fun hasPassword(serverId: String): Boolean {
        val cfg = settings.filesConfig() ?: return false
        return prefs.getString("rejected", null) != fingerprint(cfg)
    }

    /** Palavra-passe para o login (pode ser vazia: servidor sem autenticação). */
    fun load(serverId: String): String? {
        val cfg = settings.filesConfig() ?: return null
        if (prefs.getString("rejected", null) == fingerprint(cfg)) return null
        return cfg.password
    }

    /** O servidor recusou estas credenciais: não voltar a tentar até mudarem. */
    fun forget(serverId: String) {
        val cfg = settings.filesConfig() ?: return
        prefs.edit().putString("rejected", fingerprint(cfg)).apply()
    }

    /** Novas credenciais guardadas nas definições: voltar a permitir o login. */
    fun reset() {
        prefs.edit().remove("rejected").apply()
    }
}

/** Preferências do explorador de ficheiros (ordenação). */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("filebrowser_settings", Context.MODE_PRIVATE)

    var sortBy: String
        get() = prefs.getString("sortBy", "NAME") ?: "NAME"
        set(value) = prefs.edit().putString("sortBy", value).apply()

    var sortAscending: Boolean
        get() = prefs.getBoolean("sortAscending", true)
        set(value) = prefs.edit().putBoolean("sortAscending", value).apply()
}
