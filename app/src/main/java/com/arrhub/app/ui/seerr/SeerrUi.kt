package com.arrhub.app.ui.seerr

import androidx.compose.runtime.Composable
import com.arrhub.app.data.seerr.MediaState
import com.arrhub.app.data.seerr.DownloadStatus
import com.arrhub.app.data.seerr.RequestState
import com.arrhub.app.data.seerr.SeerrRequest
import com.arrhub.app.ui.common.StatusPill
import com.arrhub.app.ui.common.Tone
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Estado que interessa mostrar de um pedido: primeiro o do pedido, depois o do media. */
fun requestStatus(r: SeerrRequest): Pair<String, Tone> = when (RequestState.of(r.status)) {
    RequestState.PENDING -> "Pendente" to Tone.WARNING
    RequestState.DECLINED -> "Recusado" to Tone.ERROR
    RequestState.FAILED -> "Falhou" to Tone.ERROR
    RequestState.APPROVED, RequestState.COMPLETED -> {
        val media = r.media
        val state = MediaState.of(if (r.is4k) media?.status4k else media?.status)
        val downloads = (if (r.is4k) media?.downloadStatus4k else media?.downloadStatus).orEmpty()
        mediaStatus(state, downloads)
    }
}

/**
 * Disponível/parcial = verde; a descarregar (está mesmo na fila do Radarr/Sonarr) = cor do Seerr;
 * aprovado mas ainda sem media nem download = vermelho (em falta).
 */
fun mediaStatus(s: MediaState, downloads: List<DownloadStatus> = emptyList()): Pair<String, Tone> = when {
    s == MediaState.AVAILABLE -> s.label to Tone.SUCCESS
    downloads.isNotEmpty() -> {
        val size = downloads.sumOf { it.size }
        val left = downloads.sumOf { it.sizeLeft }
        val pct = if (size > 0) ((size - left) * 100 / size).toInt() else null
        (if (pct != null) "A descarregar $pct%" else "A descarregar") to Tone.ACCENT
    }
    s == MediaState.PARTIAL -> s.label to Tone.SUCCESS
    s == MediaState.PROCESSING -> "Aprovado" to Tone.ERROR
    s == MediaState.PENDING -> s.label to Tone.WARNING
    s == MediaState.BLOCKED || s == MediaState.DELETED -> s.label to Tone.ERROR
    else -> s.label to Tone.NEUTRAL
}

@Composable
fun MediaStatePill(s: MediaState, downloads: List<DownloadStatus> = emptyList()) {
    val (label, tone) = mediaStatus(s, downloads)
    StatusPill(label, tone)
}

private val dateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy")

fun formatSeerrDate(iso: String?): String? =
    iso?.let { runCatching { Instant.parse(it).atZone(ZoneId.systemDefault()).format(dateFormat) }.getOrNull() }

fun seasonsLabel(numbers: List<Int>): String? {
    if (numbers.isEmpty()) return null
    val sorted = numbers.sorted()
    return if (sorted.size > 4) "${sorted.size} temporadas" else sorted.joinToString(", ") { "T$it" }
}
