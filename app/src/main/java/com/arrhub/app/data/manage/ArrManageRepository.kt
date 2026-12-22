package com.arrhub.app.data.manage

import com.arrhub.app.data.arr.ArrKind
import com.arrhub.app.data.arr.QualityProfile
import com.arrhub.app.data.arr.RootFolder
import com.arrhub.app.data.network.ApiProvider
import com.arrhub.app.data.network.NotConfiguredException
import com.arrhub.app.data.network.ensureSuccess
import com.arrhub.app.data.settings.SettingsRepository
import com.arrhub.app.data.settings.ArrPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import retrofit2.HttpException
import retrofit2.Response
import okhttp3.ResponseBody

/** Gestão das definições do servidor (providers + sistema) para um Radarr ou Sonarr. */
class ArrManageRepository(
    val kind: ArrKind,
    private val settings: SettingsRepository,
    private val provider: ApiProvider,
) {
    private val _changes = MutableSharedFlow<ProviderType>(extraBufferCapacity = 4)
    /** Emite o tipo alterado depois de criar/editar/eliminar, para as listas recarregarem. */
    val changes: SharedFlow<ProviderType> = _changes

    private suspend fun api(): ArrManageApi {
        val s = settings.current()
        val cfg = s.effective(if (kind == ArrKind.RADARR) s.radarr else s.sonarr)
        if (!cfg.isArrConfigured) throw NotConfiguredException()
        return provider.arrManage(kind, cfg)
    }

    // ---------- Predefinições da app para este serviço ----------

    val preferences: Flow<ArrPreferences> = settings.arrPrefs(radarr = kind == ArrKind.RADARR)
    suspend fun updatePreferences(transform: (ArrPreferences) -> ArrPreferences) =
        settings.updateArrPrefs(radarr = kind == ArrKind.RADARR, transform)

    // ---------- Providers ----------

    suspend fun providers(type: ProviderType): List<ProviderSummary> =
        api().providers(type.path).map { it.toSummary(type) }.sortedBy { it.name.lowercase() }

    suspend fun provider(type: ProviderType, id: Int): JsonObject = api().provider(type.path, id)

    /** Modelos para adicionar: cada implementação e cada preset dela. */
    suspend fun templates(type: ProviderType): List<ProviderTemplate> =
        api().schema(type.path).flatMap { schema ->
            val impl = schema.str("implementation").orEmpty()
            val implName = schema.str("implementationName") ?: impl
            val base = ProviderTemplate(impl, "", implName, "Configuração personalizada")
            val presets = schema.jsonArrayOrEmpty("presets").mapNotNull { it as? JsonObject }.map { p ->
                ProviderTemplate(impl, p.str("name").orEmpty(), p.str("name") ?: implName, implName)
            }
            listOf(base) + presets
        }.sortedBy { it.title.lowercase() }

    /** Objeto novo (id 0) a partir do schema, opcionalmente de um preset. */
    suspend fun template(type: ProviderType, implementation: String, preset: String): JsonObject {
        val schema = api().schema(type.path).firstOrNull { it.str("implementation") == implementation }
            ?: throw IllegalArgumentException("Implementação \"$implementation\" não encontrada")
        val presetObj = if (preset.isNotBlank()) {
            schema.jsonArrayOrEmpty("presets").mapNotNull { it as? JsonObject }.firstOrNull { it.str("name") == preset }
        } else null
        val base = presetObj ?: schema
        // Garante os campos de identificação e um nome sugerido.
        return JsonObject(
            schema + base + mapOf(
                "id" to JsonPrimitive(0),
                "name" to JsonPrimitive(base.str("name")?.takeIf { it.isNotBlank() } ?: schema.str("implementationName").orEmpty()),
            ) - "presets"
        )
    }

    suspend fun save(type: ProviderType, obj: JsonObject, force: Boolean): SaveResult {
        val id = obj.int("id") ?: 0
        val api = api()
        val resp = if (id > 0) api.update(type.path, id, obj, force) else api.create(type.path, obj, force)
        return resp.toSaveResult().also { if (it is SaveResult.Saved) _changes.tryEmit(type) }
    }

    /** Lista vazia = teste OK. */
    suspend fun test(type: ProviderType, obj: JsonObject): List<ValidationIssue> {
        val resp = api().test(type.path, obj)
        if (resp.isSuccessful) return emptyList()
        if (resp.code() == 400) return parseValidation(resp.errorBody()?.string()).ifEmpty {
            listOf(ValidationIssue("", "O teste falhou", warning = false))
        }
        throw HttpException(resp)
    }

    /** id → problemas (lista vazia = OK). */
    suspend fun testAll(type: ProviderType): Map<Int, List<ValidationIssue>> {
        val resp = api().testAll(type.path)
        val body = if (resp.isSuccessful) resp.body()?.string() else resp.errorBody()?.string()
        if (!resp.isSuccessful && resp.code() != 400) throw HttpException(resp)
        val root = runCatching { manageJson.parseToJsonElement(body.orEmpty()) }.getOrNull() as? JsonArray
            ?: return emptyMap()
        return root.mapNotNull { it as? JsonObject }.associate { r ->
            val issues = r.jsonArrayOrEmpty("validationFailures").mapNotNull { it as? JsonObject }.map { f ->
                ValidationIssue(
                    f.str("propertyName").orEmpty(),
                    f.str("errorMessage").orEmpty(),
                    f.bool("isWarning") == true || f.str("severity").equals("warning", true),
                )
            }
            val valid = r.bool("isValid") ?: issues.none { !it.warning }
            val result: List<ValidationIssue> = when {
                valid && issues.isEmpty() -> emptyList()
                issues.isEmpty() -> listOf(ValidationIssue("", "Falhou", warning = false))
                else -> issues
            }
            (r.int("id") ?: 0) to result
        }
    }

    suspend fun delete(type: ProviderType, id: Int) {
        api().delete(type.path, id).ensureSuccess()
        _changes.tryEmit(type)
    }

    /** indexerId → descrição do estado (ex.: desativado temporariamente por falhas). */
    suspend fun indexerStatus(): Map<Int, String> =
        api().indexerStatus().mapNotNull { s ->
            val id = s.int("providerId") ?: s.int("indexerId") ?: return@mapNotNull null
            val until = s.str("disabledTill")
            id to (if (until != null) "Desativado temporariamente por falhas" else "Com falhas recentes")
        }.toMap()

    suspend fun qualityProfiles(): List<QualityProfile> = api().qualityProfiles()
    suspend fun rootFolders(): List<RootFolder> = api().rootFolders()

    private fun Response<ResponseBody>.toSaveResult(): SaveResult = when {
        isSuccessful -> SaveResult.Saved
        code() == 400 -> SaveResult.Invalid(
            parseValidation(errorBody()?.string()).ifEmpty { listOf(ValidationIssue("", "Pedido inválido", warning = false)) }
        )
        else -> throw HttpException(this)
    }

    // ---------- Sistema ----------

    suspend fun status(): List<Pair<String, String>> {
        val s = api().status()
        return STATUS_LABELS.mapNotNull { (key, label) ->
            val v = s[key] ?: return@mapNotNull null
            val text = when ((v as? JsonPrimitive)?.content) {
                null -> null
                "true" -> "Sim"
                "false" -> "Não"
                else -> (v as JsonPrimitive).content
            }
            text?.takeIf { it.isNotBlank() }?.let { label to it }
        }
    }

    suspend fun health(): List<HealthItem> = api().health()
    suspend fun diskSpace(): List<DiskSpace> = api().diskSpace()
    suspend fun tasks(): List<SystemTask> = api().tasks().sortedBy { it.name.lowercase() }
    suspend fun activeCommands(): List<CommandItem> = api().commands().filter { it.isActive }

    suspend fun runCommand(name: String) {
        api().command(buildJsonObject { put("name", name) }).ensureSuccess()
    }

    suspend fun backups(): List<BackupItem> = api().backups().sortedByDescending { it.time }
    suspend fun createBackup() = runCommand("Backup")
    suspend fun deleteBackup(id: Int) { api().deleteBackup(id).ensureSuccess() }

    suspend fun logs(page: Int, level: String?): LogPage = api().logs(page = page, level = level)

    suspend fun restart() { api().restart().ensureSuccess() }

    private companion object {
        val STATUS_LABELS = listOf(
            "appName" to "Aplicação",
            "instanceName" to "Instância",
            "version" to "Versão",
            "branch" to "Branch",
            "packageVersion" to "Pacote",
            "osName" to "Sistema operativo",
            "osVersion" to "Versão do SO",
            "isDocker" to "Docker",
            "runtimeName" to "Runtime",
            "runtimeVersion" to "Versão do runtime",
            "databaseType" to "Base de dados",
            "databaseVersion" to "Versão da BD",
            "authentication" to "Autenticação",
            "urlBase" to "URL base",
            "appData" to "Pasta de dados",
            "startupPath" to "Pasta da aplicação",
            "startTime" to "Iniciado em",
            "mode" to "Modo",
        )
    }
}

// ---------- Resumo para a lista ----------

private fun JsonObject.toSummary(type: ProviderType): ProviderSummary {
    val badges = mutableListOf<String>()
    val enabled: Boolean = when (type) {
        ProviderType.INDEXER -> {
            val rss = bool("enableRss") == true
            val auto = bool("enableAutomaticSearch") == true
            val inter = bool("enableInteractiveSearch") == true
            if (rss) badges += "RSS"
            if (auto) badges += "Pesquisa automática"
            if (inter) badges += "Interativa"
            str("protocol")?.let { badges += it.replaceFirstChar { c -> c.uppercase() } }
            int("priority")?.let { badges += "Prioridade $it" }
            rss || auto || inter
        }
        ProviderType.DOWNLOAD_CLIENT -> {
            str("protocol")?.let { badges += it.replaceFirstChar { c -> c.uppercase() } }
            int("priority")?.let { badges += "Prioridade $it" }
            bool("enable") == true
        }
        ProviderType.IMPORT_LIST -> {
            if (bool("enableAuto") == true || bool("enableAutomaticAdd") == true) badges += "Adiciona automaticamente"
            if (bool("searchOnAdd") == true || bool("searchForMissingEpisodes") == true) badges += "Pesquisa ao adicionar"
            bool("enabled") ?: bool("enableAutomaticAdd") ?: bool("enableAuto") ?: true
        }
        ProviderType.NOTIFICATION -> {
            val triggers = keys.count { k -> NOTIFICATION_TRIGGER.matches(k) && bool(k) == true }
            badges += if (triggers == 1) "1 evento" else "$triggers eventos"
            triggers > 0
        }
        ProviderType.METADATA -> bool("enable") == true
    }
    return ProviderSummary(
        id = int("id") ?: 0,
        name = str("name").orEmpty(),
        implementation = str("implementationName") ?: str("implementation").orEmpty(),
        enabled = enabled,
        badges = badges,
    )
}

internal val NOTIFICATION_TRIGGER = Regex("^on[A-Z][A-Za-z]*$")
