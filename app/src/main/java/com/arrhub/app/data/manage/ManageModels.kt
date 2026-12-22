package com.arrhub.app.data.manage

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * Tipos de "providers" do Radarr/Sonarr. Todos partilham o mesmo formato na API v3:
 * lista, schema (modelos para adicionar), criar, editar, testar, testar todos e eliminar.
 */
enum class ProviderType(
    val path: String,
    val label: String,
    val singular: String,
    val canAdd: Boolean,
    val canTestAll: Boolean,
) {
    INDEXER("indexer", "Indexers", "indexer", canAdd = true, canTestAll = true),
    DOWNLOAD_CLIENT("downloadclient", "Clientes de download", "cliente de download", canAdd = true, canTestAll = true),
    IMPORT_LIST("importlist", "Listas de importação", "lista de importação", canAdd = true, canTestAll = true),
    NOTIFICATION("notification", "Notificações", "notificação", canAdd = true, canTestAll = true),
    // Os consumidores de metadados são fixos: só se ativam/configuram.
    METADATA("metadata", "Metadados", "metadados", canAdd = false, canTestAll = false),
}

// ---------- Campos dinâmicos (o mesmo schema que a interface web usa) ----------

@Serializable
data class SelectOption(
    val value: JsonElement = JsonNull,
    val name: String = "",
    val order: Int = 0,
    val hint: String? = null,
)

@Serializable
data class ProviderField(
    val order: Int = 0,
    val name: String = "",
    val label: String? = null,
    val unit: String? = null,
    val helpText: String? = null,
    val helpTextWarning: String? = null,
    val helpLink: String? = null,
    val value: JsonElement? = null,
    val type: String = "textbox",
    val advanced: Boolean = false,
    val selectOptions: List<SelectOption> = emptyList(),
    val selectOptionsProviderAction: String? = null,
    val section: String? = null,
    val hidden: String? = null,
    val privacy: String? = null,
    val placeholder: String? = null,
    val isFloat: Boolean = false,
) {
    val displayLabel: String get() = label?.takeIf { it.isNotBlank() } ?: humanize(name)
    val isSecret: Boolean
        get() = type.equals("password", true) ||
            privacy.equals("password", true) || privacy.equals("apiKey", true)

    /** "hidden" = nunca mostrar; "hiddenIfNotSet" = só mostrar se tiver valor. */
    val isVisible: Boolean
        get() = when (hidden?.lowercase()) {
            "hidden" -> false
            "hiddenifnotset" -> value != null && value !is JsonNull && value.toString() != "\"\"" && value.toString() != "[]"
            else -> true
        }
}

data class ProviderSummary(
    val id: Int,
    val name: String,
    val implementation: String,
    val enabled: Boolean,
    val badges: List<String>,
)

data class ProviderTemplate(
    val implementation: String,
    val preset: String,
    val title: String,
    val subtitle: String,
)

data class ValidationIssue(val property: String, val message: String, val warning: Boolean)

sealed interface SaveResult {
    data object Saved : SaveResult
    data class Invalid(val issues: List<ValidationIssue>) : SaveResult
}

// ---------- Sistema ----------

@Serializable
data class HealthItem(
    val source: String? = null,
    val type: String = "",
    val message: String = "",
    val wikiUrl: JsonElement? = null,
) {
    val isError get() = type.equals("error", true)
    val isWarning get() = type.equals("warning", true)
}

@Serializable
data class DiskSpace(val path: String = "", val label: String? = null, val freeSpace: Long = 0, val totalSpace: Long = 0)

@Serializable
data class SystemTask(
    val id: Int = 0,
    val name: String = "",
    val taskName: String = "",
    val interval: Int = 0,
    val lastExecution: String? = null,
    val lastStartTime: String? = null,
    val nextExecution: String? = null,
    val lastDuration: String? = null,
)

@Serializable
data class CommandItem(
    val id: Int = 0,
    val name: String = "",
    val commandName: String? = null,
    val status: String = "",
    val queued: String? = null,
    val started: String? = null,
    val ended: String? = null,
    val message: String? = null,
) {
    val isActive get() = status.equals("queued", true) || status.equals("started", true)
}

@Serializable
data class BackupItem(
    val id: Int = 0,
    val name: String = "",
    val path: String = "",
    val type: String = "",
    val size: Long = 0,
    val time: String? = null,
)

@Serializable
data class LogEntry(
    val id: Int = 0,
    val time: String? = null,
    val level: String = "",
    val logger: String? = null,
    val message: String = "",
    val exception: String? = null,
    val exceptionType: String? = null,
)

@Serializable
data class LogPage(
    val page: Int = 1,
    val pageSize: Int = 0,
    val totalRecords: Int = 0,
    val records: List<LogEntry> = emptyList(),
)

// ---------- Helpers de JSON (o objeto completo é sempre preservado ao editar) ----------

internal val manageJson = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false }

fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
fun JsonObject.withKey(key: String, value: JsonElement): JsonObject = JsonObject(this + (key to value))

fun JsonObject.fields(): List<ProviderField> =
    (this["fields"] as? JsonArray).orEmpty().mapNotNull { el ->
        runCatching { manageJson.decodeFromJsonElement(ProviderField.serializer(), el) }.getOrNull()
    }.sortedBy { it.order }

fun JsonObject.withFieldValue(name: String, value: JsonElement): JsonObject {
    val fields = (this["fields"] as? JsonArray) ?: return this
    val updated = JsonArray(fields.map { el ->
        val obj = el.jsonObject
        if ((obj["name"] as? JsonPrimitive)?.contentOrNull == name) JsonObject(obj + ("value" to value)) else obj
    })
    return withKey("fields", updated)
}

/** Texto legível para um valor primitivo (o que vai para uma caixa de texto). */
fun JsonElement?.asText(): String = when (this) {
    null, is JsonNull -> ""
    is JsonPrimitive -> contentOrNull.orEmpty()
    is JsonArray -> joinToString(", ") { (it as? JsonPrimitive)?.contentOrNull ?: it.toString() }
    is JsonObject -> toString()
}

/** "enableAutomaticSearch" → "Enable automatic search" */
fun humanize(key: String): String {
    if (key.isBlank()) return key
    val spaced = key.substringAfterLast('.')
        .replace(Regex("([a-z0-9])([A-Z])"), "$1 $2")
        .lowercase()
    return spaced.replaceFirstChar { it.uppercase() }
}

/** Erros de validação: array [{propertyName, errorMessage, isWarning|severity}] ou objeto {message}. */
fun parseValidation(body: String?): List<ValidationIssue> {
    if (body.isNullOrBlank()) return emptyList()
    val root = runCatching { manageJson.parseToJsonElement(body) }.getOrNull()
        ?: return listOf(ValidationIssue("", body.take(300), warning = false))
    fun parseOne(o: JsonObject) = ValidationIssue(
        property = o.str("propertyName").orEmpty(),
        message = o.str("errorMessage") ?: o.str("message") ?: o.toString(),
        warning = o.bool("isWarning") == true || o.str("severity").equals("warning", true),
    )
    return when (root) {
        is JsonArray -> root.mapNotNull { (it as? JsonObject)?.let(::parseOne) }
        is JsonObject -> listOf(parseOne(root))
        else -> listOf(ValidationIssue("", root.toString(), warning = false))
    }
}

internal fun JsonObject.jsonArrayOrEmpty(key: String): JsonArray = (this[key] as? JsonArray) ?: JsonArray(emptyList())

@Suppress("unused")
internal fun JsonElement.asObjectList(): List<JsonObject> = jsonArray.mapNotNull { it as? JsonObject }
