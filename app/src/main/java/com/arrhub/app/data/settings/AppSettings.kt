package com.arrhub.app.data.settings

import kotlinx.serialization.Serializable

@Serializable
data class ServiceConfig(
    val baseUrl: String = "",
    val apiKey: String = "",
    val username: String = "",
    val password: String = "",
    /** Autenticação básica de um reverse proxy (nginx auth_basic, Traefik, Caddy…). Opcional. */
    val proxyUsername: String = "",
    val proxyPassword: String = "",
) {
    /** Radarr/Sonarr: precisa de URL + API key. */
    val isArrConfigured: Boolean get() = baseUrl.isNotBlank() && apiKey.isNotBlank()

    /**
     * qBittorrent: basta o URL. O login do qBittorrent é opcional porque pode não existir
     * (ex.: só o proxy pede credenciais, ou o IP está na whitelist do qBittorrent).
     */
    val isQbitConfigured: Boolean get() = baseUrl.isNotBlank()

    /** File Browser: basta o URL (o login pode estar desativado no servidor). */
    val isFilesConfigured: Boolean get() = baseUrl.isNotBlank()

    override fun toString(): String = "ServiceConfig(baseUrl=$baseUrl, apiKey=${apiKey.hashCode()}, user=$username, pass=${password.hashCode()}, proxyUser=$proxyUsername)"
}

@Serializable
data class AppSettings(
    val radarr: ServiceConfig = ServiceConfig(),
    val sonarr: ServiceConfig = ServiceConfig(),
    val qbit: ServiceConfig = ServiceConfig(),
    /** File Browser: URL + utilizador/palavra-passe (vazios = servidor sem autenticação). */
    val filebrowser: ServiceConfig = ServiceConfig(),
    /** Seerr / Overseerr / Jellyseerr: URL + API key. */
    val seerr: ServiceConfig = ServiceConfig(),
    /** Cookie de sessão do qBittorrent (nome=valor), usado quando não há API key. */
    val qbitCookie: String = "",
    /** Última secção aberta, para reabrir a app onde ficaste. */
    val lastSection: String = "",
    /** Estado do menu lateral em ecrãs largos (expandido/colapsado). */
    val sideNavExpanded: Boolean = true,
    /** Predefinições e preferências de visualização por serviço. */
    val radarrPrefs: ArrPreferences = ArrPreferences(),
    val sonarrPrefs: ArrPreferences = ArrPreferences(),
    /** Aparência: seguir o sistema, claro ou escuro. */
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Login do reverse proxy partilhado por todos os serviços (quando o serviço não tem o seu). */
    val sharedProxy: SharedProxy = SharedProxy(),
    val seerrPrefs: SeerrPreferences = SeerrPreferences(),
) {
    /** Configuração efetiva de um serviço: as credenciais de proxy próprias têm prioridade sobre as partilhadas. */
    fun effective(cfg: ServiceConfig): ServiceConfig = sharedProxy.applyTo(cfg)
}

@Serializable
data class SharedProxy(
    val enabled: Boolean = false,
    val username: String = "",
    val password: String = "",
) {
    fun applyTo(cfg: ServiceConfig): ServiceConfig =
        if (enabled && username.isNotBlank() && cfg.proxyUsername.isBlank()) {
            cfg.copy(proxyUsername = username, proxyPassword = password)
        } else cfg
}

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("Sistema"),
    LIGHT("Claro"),
    DARK("Escuro"),
}

/** Tamanho das capas na biblioteca (largura mínima de cada coluna da grelha). */
@Serializable
enum class PosterSize(val label: String, val minWidthDp: Int) {
    SMALL("Pequenas", 84),
    MEDIUM("Médias", 112),
    LARGE("Grandes", 148),
    XLARGE("Muito grandes", 196),
}

/** Predefinições de um pedido no Seerr (servidor Radarr/Sonarr, perfil e pasta raiz). */
@Serializable
data class SeerrDefaults(val serverId: Int? = null, val profileId: Int? = null, val rootFolder: String? = null)

@Serializable
data class SeerrPreferences(
    val posterSize: PosterSize = PosterSize.MEDIUM,
    /** Ordenação escolhida nos separadores Filmes e Séries (nome de CatalogSort). */
    val movieSort: String = "POPULARITY_DESC",
    val tvSort: String = "POPULARITY_DESC",
    val movie: SeerrDefaults = SeerrDefaults(),
    val tv: SeerrDefaults = SeerrDefaults(),
)

@Serializable
data class ArrPreferences(
    /** Perfil de qualidade escolhido por omissão ao adicionar (null = o primeiro do servidor). */
    val defaultQualityProfileId: Int? = null,
    /** Pasta raiz escolhida por omissão ao adicionar (null = a primeira do servidor). */
    val defaultRootFolder: String? = null,
    /** "Pesquisar agora" vem marcado por omissão ao adicionar. */
    val defaultSearchNow: Boolean = true,
    val posterSize: PosterSize = PosterSize.MEDIUM,
)
