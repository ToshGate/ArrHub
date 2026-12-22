package com.arrhub.app.data.qbit

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Torrent(
    val hash: String = "",
    val name: String = "",
    val size: Long = 0,
    @SerialName("total_size") val totalSize: Long = 0,
    val progress: Double = 0.0,
    val dlspeed: Long = 0,
    val upspeed: Long = 0,
    val state: String = "",
    val eta: Long = 0,
    val ratio: Double = 0.0,
    val category: String = "",
    val tags: String = "",
    @SerialName("save_path") val savePath: String = "",
    @SerialName("added_on") val addedOn: Long = 0,
    @SerialName("completion_on") val completionOn: Long = 0,
    @SerialName("num_seeds") val numSeeds: Int = 0,
    @SerialName("num_leechs") val numLeechs: Int = 0,
    val downloaded: Long = 0,
    val uploaded: Long = 0,
) {
    // qBittorrent 4.x usa "paused*", 5.x usa "stopped*".
    val isPaused get() = state.startsWith("paused") || state.startsWith("stopped")
    val isError get() = state == "error" || state == "missingFiles"
    val isChecking get() = state.startsWith("checking") || state == "moving"
    val isComplete get() = progress >= 1.0
    val isSeeding get() = state in SEEDING_STATES
    val isDownloading get() = state in DOWNLOADING_STATES

    val stateLabel: String
        get() = when (state) {
            "downloading", "forcedDL" -> "A descarregar"
            "metaDL", "forcedMetaDL" -> "A obter metadados"
            "stalledDL" -> "Parado (DL)"
            "queuedDL" -> "Em fila (DL)"
            "uploading", "forcedUP" -> "A partilhar"
            "stalledUP" -> "Seeding"
            "queuedUP" -> "Em fila (UP)"
            "pausedDL", "stoppedDL" -> "Em pausa"
            "pausedUP", "stoppedUP" -> "Concluído"
            "checkingDL", "checkingUP", "checkingResumeData" -> "A verificar"
            "moving" -> "A mover"
            "error" -> "Erro"
            "missingFiles" -> "Ficheiros em falta"
            else -> state
        }
}

private val SEEDING_STATES = setOf("uploading", "stalledUP", "forcedUP", "queuedUP")
private val DOWNLOADING_STATES = setOf("downloading", "stalledDL", "metaDL", "forcedMetaDL", "forcedDL", "queuedDL")

@Serializable
data class TransferInfo(
    @SerialName("dl_info_speed") val dlSpeed: Long = 0,
    @SerialName("up_info_speed") val upSpeed: Long = 0,
    @SerialName("dl_info_data") val dlData: Long = 0,
    @SerialName("up_info_data") val upData: Long = 0,
    @SerialName("connection_status") val connectionStatus: String = "",
)

@Serializable
data class QbitCategory(val name: String = "", val savePath: String = "")

enum class TorrentFilter(val label: String, val matches: (Torrent) -> Boolean) {
    ALL("Todos", { true }),
    DOWNLOADING("A descarregar", { it.isDownloading }),
    SEEDING("A partilhar", { it.isSeeding }),
    PAUSED("Em pausa", { it.isPaused }),
    COMPLETED("Concluídos", { it.isComplete }),
    ERRORED("Erros", { it.isError }),
}
