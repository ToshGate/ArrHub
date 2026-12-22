package com.arrhub.app.data.arr

import com.arrhub.app.data.settings.ArrPreferences
import com.arrhub.app.data.settings.ServiceConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/** Contrato comum para Radarr e Sonarr, para a UI ser partilhada. */
abstract class ArrRepository {
    abstract val kind: ArrKind
    abstract val configured: Flow<Boolean>

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Emite quando a biblioteca muda (ex.: algo foi adicionado noutro ecrã). */
    val changes: SharedFlow<Unit> = _changes
    protected fun notifyChanged() { _changes.tryEmit(Unit) }

    /** Usado pelos ecrãs de detalhe para avisar a biblioteca de que algo mudou. */
    fun libraryChanged() = notifyChanged()

    /** Predefinições ao adicionar e tamanho das capas deste serviço. */
    abstract val preferences: Flow<ArrPreferences>
    abstract suspend fun updatePreferences(transform: (ArrPreferences) -> ArrPreferences)

    abstract suspend fun test(cfg: ServiceConfig): String
    abstract suspend fun library(): List<MediaItem>
    abstract suspend fun queue(): List<QueueEntry>
    abstract suspend fun upcoming(): List<UpcomingEntry>
    abstract suspend fun lookup(term: String): List<LookupResult>
    abstract suspend fun qualityProfiles(): List<QualityProfile>
    abstract suspend fun rootFolders(): List<RootFolder>
    abstract suspend fun add(result: LookupResult, qualityProfileId: Int, rootFolder: String, searchNow: Boolean)
    abstract suspend fun search(id: Int)
    abstract suspend fun setMonitored(id: Int, monitored: Boolean)
    abstract suspend fun delete(id: Int, deleteFiles: Boolean)
    abstract suspend fun removeFromQueue(id: Int, blocklist: Boolean)
}

internal fun queueStatusLabel(status: String?, tracked: String?): String = when (tracked?.lowercase()) {
    "importpending" -> "Importação pendente"
    "importing" -> "A importar"
    "imported" -> "Importado"
    "failedpending" -> "Falha pendente"
    "failed" -> "Falhou"
    else -> when (status?.lowercase()) {
        "downloading" -> "A descarregar"
        "paused" -> "Em pausa"
        "queued" -> "Em fila"
        "completed" -> "Concluído"
        "delay" -> "Adiado"
        "downloadclientunavailable" -> "Cliente indisponível"
        "warning" -> "Aviso"
        "failed" -> "Falhou"
        null -> "—"
        else -> status.orEmpty()
    }
}

internal fun ArrQueueRecord.toEntry(title: String, subtitle: String) = QueueEntry(
    id = id,
    title = title,
    subtitle = subtitle,
    progress = if (size > 0) ((size - sizeleft) / size).toFloat().coerceIn(0f, 1f) else 0f,
    status = queueStatusLabel(status, trackedDownloadState),
    timeLeft = timeleft,
    error = errorMessage?.takeIf { it.isNotBlank() } ?: statusMessages.flatMap { it.messages }.firstOrNull(),
)
