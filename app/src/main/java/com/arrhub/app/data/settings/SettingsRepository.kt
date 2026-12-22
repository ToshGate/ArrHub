package com.arrhub.app.data.settings

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.Json

private val Context.secureStore by preferencesDataStore(name = "arrhub_secure")

/**
 * Guarda todas as definições (URLs, API keys, credenciais e cookie de sessão)
 * num único blob cifrado em DataStore. A sessão persiste entre arranques.
 */
class SettingsRepository(context: Context, scope: CoroutineScope) {

    private val dataStore = context.secureStore
    private val crypto = CryptoManager()
    // coerceInputValues: um valor de enum desconhecido volta ao valor por omissão em vez de
    // invalidar todas as definições guardadas.
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
    private val blobKey = stringPreferencesKey("blob")

    /** null enquanto ainda não foi lido do disco. */
    val settings: StateFlow<AppSettings?> = dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { decode(it[blobKey]) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    suspend fun current(): AppSettings = settings.filterNotNull().first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val updated = transform(decode(prefs[blobKey]))
            prefs[blobKey] = encode(updated)
        }
    }

    /** Preferências do Radarr ou do Sonarr (radarr = true / false). */
    fun arrPrefs(radarr: Boolean): Flow<ArrPreferences> =
        settings.map { s -> if (s == null) ArrPreferences() else if (radarr) s.radarrPrefs else s.sonarrPrefs }
            .distinctUntilChanged()

    suspend fun updateArrPrefs(radarr: Boolean, transform: (ArrPreferences) -> ArrPreferences) = update { s ->
        if (radarr) s.copy(radarrPrefs = transform(s.radarrPrefs)) else s.copy(sonarrPrefs = transform(s.sonarrPrefs))
    }

    private fun decode(blob: String?): AppSettings {
        if (blob.isNullOrEmpty()) return AppSettings()
        return runCatching {
            val plain = crypto.decrypt(Base64.decode(blob, Base64.NO_WRAP)).decodeToString()
            json.decodeFromString(AppSettings.serializer(), plain)
        }.getOrDefault(AppSettings())
    }

    private fun encode(settings: AppSettings): String {
        val bytes = crypto.encrypt(json.encodeToString(AppSettings.serializer(), settings).encodeToByteArray())
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
}
