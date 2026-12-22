package com.arrhub.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrhub.app.data.network.cleanApiKey
import com.arrhub.app.data.network.normalizeBaseUrl
import com.arrhub.app.data.network.safeCall
import com.arrhub.app.data.network.userMessage
import com.arrhub.app.data.settings.ServiceConfig
import com.arrhub.app.data.settings.ThemeMode
import com.arrhub.app.data.settings.SharedProxy
import com.arrhub.app.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.arrhub.app.util.formatBytes

enum class ServiceKind(
    val label: String,
    val supportsCredentials: Boolean,
    val apiKeyHelp: String,
    val usesApiKey: Boolean = true,
) {
    SEERR("Seerr", false, "Seerr → Definições → Geral → API Key (também serve Overseerr/Jellyseerr)"),
    RADARR("Radarr", false, "Radarr → Settings → General → Security → API Key"),
    SONARR("Sonarr", false, "Sonarr → Settings → General → Security → API Key"),
    QBIT(
        "qBittorrent",
        true,
        "qBittorrent ≥ 5.2: Opções → WebUI → API Key. Em versões anteriores deixa vazio e usa utilizador/palavra-passe.",
    ),
    FILEBROWSER(
        "File Browser",
        true,
        "",
        usesApiKey = false,
    ),
}

data class ServiceForm(
    val url: String = "",
    val apiKey: String = "",
    val username: String = "",
    val password: String = "",
    val proxyUsername: String = "",
    val proxyPassword: String = "",
) {
    fun toConfig() = ServiceConfig(
        baseUrl = url.trim(),
        apiKey = cleanApiKey(apiKey),
        username = username.trim(),
        password = password,
        proxyUsername = proxyUsername.trim(),
        proxyPassword = proxyPassword,
    )
}

/**
 * Nas versões anteriores, o Radarr/Sonarr guardavam as credenciais do proxy em username/password.
 * Migra-as para os campos próprios do proxy.
 */
private fun ServiceConfig.toForm(kind: ServiceKind): ServiceForm {
    val legacyArrProxy = !kind.supportsCredentials && proxyUsername.isBlank() && username.isNotBlank()
    return if (legacyArrProxy) {
        ServiceForm(baseUrl, apiKey, "", "", username, password)
    } else {
        ServiceForm(baseUrl, apiKey, username, password, proxyUsername, proxyPassword)
    }
}

data class TestResult(val ok: Boolean, val text: String)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    data class State(
        val loaded: Boolean = false,
        val forms: Map<ServiceKind, ServiceForm> = emptyMap(),
        val saved: Map<ServiceKind, ServiceForm> = emptyMap(),
        val testing: Set<ServiceKind> = emptySet(),
        val results: Map<ServiceKind, TestResult> = emptyMap(),
        val message: String? = null,
        /** Tamanho do cache de imagens em bytes (null = a calcular). */
        val cacheSize: Long? = null,
        val cacheBusy: Boolean = false,
        val themeMode: ThemeMode = ThemeMode.SYSTEM,
        val seerrPosterSize: com.arrhub.app.data.settings.PosterSize = com.arrhub.app.data.settings.PosterSize.MEDIUM,
        /** Login do proxy partilhado: o que está no formulário e o que está guardado. */
        val sharedProxy: SharedProxy = SharedProxy(),
        val savedSharedProxy: SharedProxy = SharedProxy(),
    ) {
        val sharedProxyDirty: Boolean get() = sharedProxy != savedSharedProxy
        fun isDirty(kind: ServiceKind) = forms[kind] != saved[kind]
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val s = container.settings.current()
            val forms = mapOf(
                ServiceKind.RADARR to s.radarr.toForm(ServiceKind.RADARR),
                ServiceKind.SONARR to s.sonarr.toForm(ServiceKind.SONARR),
                ServiceKind.SEERR to s.seerr.toForm(ServiceKind.SEERR),
                ServiceKind.QBIT to s.qbit.toForm(ServiceKind.QBIT),
                ServiceKind.FILEBROWSER to s.filebrowser.toForm(ServiceKind.FILEBROWSER),
            )
            _state.update {
                it.copy(loaded = true, forms = forms, saved = forms, sharedProxy = s.sharedProxy, savedSharedProxy = s.sharedProxy)
            }
        }
        refreshCacheSize()
        viewModelScope.launch {
            container.settings.settings.collect { s -> s?.let { v -> _state.update { it.copy(themeMode = v.themeMode, seerrPosterSize = v.seerrPrefs.posterSize) } } }
        }
    }

    fun setSeerrPosterSize(size: com.arrhub.app.data.settings.PosterSize) {
        _state.update { it.copy(seerrPosterSize = size) }
        viewModelScope.launch { container.settings.update { it.copy(seerrPrefs = it.seerrPrefs.copy(posterSize = size)) } }
    }

    fun setThemeMode(mode: ThemeMode) {
        _state.update { it.copy(themeMode = mode) }
        viewModelScope.launch { container.settings.update { it.copy(themeMode = mode) } }
    }

    // ---------- Cache de imagens ----------

    fun refreshCacheSize() {
        viewModelScope.launch {
            val size = withContext(Dispatchers.IO) { container.artwork.diskSize() }
            _state.update { it.copy(cacheSize = size) }
        }
    }

    fun cleanUnusedArtwork() = cacheAction {
        val freed = container.artwork.collectNow()
        if (freed > 0) "Libertados ${formatBytes(freed)}"
        else "Nada para limpar (abre o Radarr e o Sonarr pelo menos uma vez para a app saber o que está em uso)"
    }

    fun clearAllArtwork() = cacheAction {
        container.artwork.clearAll()
        "Cache de imagens limpo"
    }

    private fun cacheAction(block: suspend () -> String) {
        viewModelScope.launch {
            _state.update { it.copy(cacheBusy = true) }
            val msg = safeCall { block() }.getOrElse { it.userMessage() }
            val size = withContext(Dispatchers.IO) { container.artwork.diskSize() }
            _state.update { it.copy(cacheBusy = false, cacheSize = size, message = msg) }
        }
    }

    fun edit(kind: ServiceKind, form: ServiceForm) =
        _state.update { it.copy(forms = it.forms + (kind to form), results = it.results - kind) }

    fun messageShown() = _state.update { it.copy(message = null) }

    // ---------- Login do proxy partilhado ----------

    fun editSharedProxy(value: SharedProxy) = _state.update { it.copy(sharedProxy = value) }

    fun saveSharedProxy() {
        val value = _state.value.sharedProxy.let { it.copy(username = it.username.trim()) }
        viewModelScope.launch {
            container.settings.update { it.copy(sharedProxy = value) }
            container.qbitCookies.set(null)
            container.files.onConfigChanged()
            _state.update { it.copy(sharedProxy = value, savedSharedProxy = value, message = "Login do proxy guardado") }
        }
    }

    fun test(kind: ServiceKind) {
        // O teste usa também o login partilhado do formulário (se o serviço não tiver o seu).
        val cfg = _state.value.forms[kind]?.toConfig()?.let { _state.value.sharedProxy.applyTo(it) } ?: return
        viewModelScope.launch {
            _state.update { it.copy(testing = it.testing + kind, results = it.results - kind) }
            val result = safeCall {
                normalizeBaseUrl(cfg.baseUrl)
                when (kind) {
                    ServiceKind.RADARR -> container.radarr.test(cfg)
                    ServiceKind.SONARR -> container.sonarr.test(cfg)
                    ServiceKind.SEERR -> container.seerr.test(cfg)
                    ServiceKind.QBIT -> container.qbit.test(cfg)
                    ServiceKind.FILEBROWSER -> container.files.test(cfg)
                }
            }.fold({ TestResult(true, "Ligação OK · $it") }, { TestResult(false, it.userMessage()) })
            _state.update { it.copy(testing = it.testing - kind, results = it.results + (kind to result)) }
        }
    }

    fun save(kind: ServiceKind) {
        val form = _state.value.forms[kind] ?: return
        val cfg = form.toConfig()
        if (cfg.baseUrl.isNotBlank() && runCatching { normalizeBaseUrl(cfg.baseUrl) }.isFailure) {
            _state.update { it.copy(message = "URL inválido") }
            return
        }
        viewModelScope.launch {
            container.settings.update {
                when (kind) {
                    ServiceKind.RADARR -> it.copy(radarr = cfg)
                    ServiceKind.SONARR -> it.copy(sonarr = cfg)
                    // Credenciais novas → a sessão antiga deixa de ser válida.
                    ServiceKind.SEERR -> it.copy(seerr = cfg)
                    ServiceKind.QBIT -> it.copy(qbit = cfg, qbitCookie = "")
                    ServiceKind.FILEBROWSER -> it.copy(filebrowser = cfg)
                }
            }
            if (kind == ServiceKind.QBIT) container.qbitCookies.set(null)
            // Credenciais novas no File Browser: esquecer a sessão antiga e permitir novo login.
            if (kind == ServiceKind.FILEBROWSER) container.files.onConfigChanged()
            _state.update { it.copy(saved = it.saved + (kind to form), message = "${kind.label} guardado") }
        }
    }

    fun clear(kind: ServiceKind) {
        edit(kind, ServiceForm())
        save(kind)
    }

    fun logoutQbit() {
        container.qbitCookies.set(null)
        _state.update { it.copy(message = "Sessão do qBittorrent terminada") }
    }
}
