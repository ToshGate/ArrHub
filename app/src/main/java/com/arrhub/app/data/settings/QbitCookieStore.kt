package com.arrhub.app.data.settings

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Guarda o cookie de sessão do qBittorrent ("NOME=valor"). Chamado a partir das threads do OkHttp. */
interface QbitCookieStore {
    fun get(): String?
    fun set(value: String?)
}

/** Persiste o cookie cifrado para não ser preciso fazer login a cada arranque. */
class PersistentQbitCookieStore(
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) : QbitCookieStore {

    @Volatile private var overridden = false
    @Volatile private var cached: String? = null

    override fun get(): String? =
        if (overridden) cached
        else settings.settings.value?.qbitCookie?.takeIf { it.isNotBlank() }

    override fun set(value: String?) {
        cached = value?.takeIf { it.isNotBlank() }
        overridden = true
        scope.launch { settings.update { it.copy(qbitCookie = value.orEmpty()) } }
    }
}

/** Usado para "Testar ligação" sem tocar na sessão guardada. */
class InMemoryQbitCookieStore : QbitCookieStore {
    @Volatile private var value: String? = null
    override fun get(): String? = value
    override fun set(value: String?) { this.value = value }
}
