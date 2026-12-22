package com.arrhub.app.ui.manage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrhub.app.data.arr.QualityProfile
import com.arrhub.app.data.arr.RootFolder
import com.arrhub.app.data.manage.ArrManageRepository
import com.arrhub.app.data.manage.HealthItem
import com.arrhub.app.data.manage.ProviderSummary
import com.arrhub.app.data.manage.ProviderTemplate
import com.arrhub.app.data.manage.ProviderType
import com.arrhub.app.data.manage.SaveResult
import com.arrhub.app.data.manage.ValidationIssue
import com.arrhub.app.data.network.safeCall
import com.arrhub.app.data.network.userMessage
import com.arrhub.app.data.settings.ArrPreferences
import com.arrhub.app.ui.common.Load
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/** Ecrã de entrada: contagens por tipo + resumo da saúde do servidor. */
class ServerSettingsViewModel(private val repo: ArrManageRepository) : ViewModel() {

    data class State(
        val counts: Map<ProviderType, Load<Int>> = ProviderType.entries.associateWith { Load.Loading },
        val health: List<HealthItem>? = null,
        val refreshing: Boolean = false,
        val preferences: ArrPreferences = ArrPreferences(),
        val profiles: List<QualityProfile> = emptyList(),
        val rootFolders: List<RootFolder> = emptyList(),
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch { repo.changes.collect { load() } }
        viewModelScope.launch { repo.preferences.collect { p -> _state.update { it.copy(preferences = p) } } }
    }

    fun updatePreferences(transform: (ArrPreferences) -> ArrPreferences) {
        viewModelScope.launch { repo.updatePreferences(transform) }
    }

    fun load(pull: Boolean = false) {
        viewModelScope.launch {
            if (pull) _state.update { it.copy(refreshing = true) }
            coroutineScope {
                ProviderType.entries.forEach { type ->
                    launch {
                        val r: Load<Int> = safeCall { repo.providers(type).size }
                            .fold({ Load.Ready(it) }, { Load.Failed(it.userMessage()) })
                        _state.update { it.copy(counts = it.counts + (type to r)) }
                    }
                }
                launch {
                    safeCall { repo.health() }.onSuccess { h -> _state.update { it.copy(health = h) } }
                }
                launch {
                    safeCall { repo.qualityProfiles() }.onSuccess { p -> _state.update { it.copy(profiles = p) } }
                }
                launch {
                    safeCall { repo.rootFolders() }.onSuccess { r -> _state.update { it.copy(rootFolders = r) } }
                }
            }
            _state.update { it.copy(refreshing = false) }
        }
    }
}

/** Lista de indexers / clientes / listas / notificações / metadados. */
class ProviderListViewModel(
    private val repo: ArrManageRepository,
    val type: ProviderType,
) : ViewModel() {

    data class State(
        val items: Load<List<ProviderSummary>> = Load.Loading,
        val indexerStatus: Map<Int, String> = emptyMap(),
        val testResults: Map<Int, List<ValidationIssue>> = emptyMap(),
        val testingAll: Boolean = false,
        val templates: Load<List<ProviderTemplate>>? = null,
        val refreshing: Boolean = false,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch { repo.changes.collect { if (it == type) load() } }
    }

    fun load(pull: Boolean = false) {
        viewModelScope.launch {
            if (pull) _state.update { it.copy(refreshing = true) }
            val items: Load<List<ProviderSummary>> = safeCall { repo.providers(type) }
                .fold({ Load.Ready(it) }, { Load.Failed(it.userMessage()) })
            _state.update { it.copy(items = items) }
            if (type == ProviderType.INDEXER) {
                safeCall { repo.indexerStatus() }.onSuccess { st -> _state.update { it.copy(indexerStatus = st) } }
            }
            _state.update { it.copy(refreshing = false) }
        }
    }

    fun testAll() {
        viewModelScope.launch {
            _state.update { it.copy(testingAll = true) }
            safeCall { repo.testAll(type) }
                .onSuccess { results ->
                    val failed = results.count { (_, issues) -> issues.any { !it.warning } }
                    _state.update {
                        it.copy(
                            testResults = results,
                            message = if (failed == 0) "Todos os testes passaram" else "$failed com problemas",
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(message = e.userMessage()) } }
            _state.update { it.copy(testingAll = false) }
        }
    }

    fun loadTemplates() {
        if (_state.value.templates is Load.Ready) return
        viewModelScope.launch {
            _state.update { it.copy(templates = Load.Loading) }
            val r: Load<List<ProviderTemplate>> = safeCall { repo.templates(type) }
                .fold({ Load.Ready(it) }, { Load.Failed(it.userMessage()) })
            _state.update { it.copy(templates = r) }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
}

/** Editor de um provider (existente: id > 0; novo: a partir de implementation/preset do schema). */
class ProviderEditViewModel(
    private val repo: ArrManageRepository,
    val type: ProviderType,
    private val id: Int,
    private val implementation: String,
    private val preset: String,
) : ViewModel() {

    data class State(
        val obj: Load<JsonObject> = Load.Loading,
        val isNew: Boolean = true,
        val saving: Boolean = false,
        val testing: Boolean = false,
        val deleting: Boolean = false,
        val issues: List<ValidationIssue> = emptyList(),
        /** true depois de um teste sem erros (avisos podem existir). */
        val testPassed: Boolean = false,
        /** Mostrar "Guardar mesmo assim" (forceSave) depois de uma validação falhada. */
        val canForceSave: Boolean = false,
        val showAdvanced: Boolean = false,
        val profiles: List<QualityProfile> = emptyList(),
        val rootFolders: List<RootFolder> = emptyList(),
        val dirty: Boolean = false,
        val message: String? = null,
        val closed: Boolean = false,
    )

    private val _state = MutableStateFlow(State(isNew = id <= 0))
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val r: Load<JsonObject> = safeCall {
                if (id > 0) repo.provider(type, id) else repo.template(type, implementation, preset)
            }.fold({ Load.Ready(it) }, { Load.Failed(it.userMessage()) })
            _state.update { it.copy(obj = r) }
        }
        if (type == ProviderType.IMPORT_LIST) {
            viewModelScope.launch {
                safeCall {
                    coroutineScope {
                        val p = async { repo.qualityProfiles() }
                        val r = async { repo.rootFolders() }
                        p.await() to r.await()
                    }
                }.onSuccess { (profiles, roots) ->
                    _state.update { it.copy(profiles = profiles, rootFolders = roots) }
                }
            }
        }
    }

    /** Todas as edições passam por aqui: o objeto completo é preservado, só muda o que se edita. */
    fun update(transform: (JsonObject) -> JsonObject) {
        _state.update { s ->
            val current = (s.obj as? Load.Ready)?.data ?: return@update s
            s.copy(obj = Load.Ready(transform(current)), dirty = true, testPassed = false, canForceSave = false)
        }
    }

    fun setShowAdvanced(v: Boolean) = _state.update { it.copy(showAdvanced = v) }
    fun messageShown() = _state.update { it.copy(message = null) }

    fun test() {
        val obj = current() ?: return
        viewModelScope.launch {
            _state.update { it.copy(testing = true, issues = emptyList()) }
            safeCall { repo.test(type, obj) }
                .onSuccess { issues ->
                    val ok = issues.none { !it.warning }
                    _state.update {
                        it.copy(
                            issues = issues,
                            testPassed = ok,
                            message = if (ok) "Teste concluído com sucesso" else "O teste falhou",
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(message = e.userMessage()) } }
            _state.update { it.copy(testing = false) }
        }
    }

    fun save(force: Boolean = false) {
        val obj = current() ?: return
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            safeCall { repo.save(type, obj, force) }
                .onSuccess { result ->
                    when (result) {
                        SaveResult.Saved -> _state.update { it.copy(closed = true, dirty = false) }
                        is SaveResult.Invalid -> _state.update {
                            it.copy(issues = result.issues, canForceSave = true, message = "O servidor recusou a configuração")
                        }
                    }
                }
                .onFailure { e -> _state.update { it.copy(message = e.userMessage()) } }
            _state.update { it.copy(saving = false) }
        }
    }

    fun delete() {
        if (id <= 0) return
        viewModelScope.launch {
            _state.update { it.copy(deleting = true) }
            safeCall { repo.delete(type, id) }
                .onSuccess { _state.update { it.copy(closed = true) } }
                .onFailure { e -> _state.update { it.copy(message = e.userMessage()) } }
            _state.update { it.copy(deleting = false) }
        }
    }

    private fun current(): JsonObject? = (_state.value.obj as? Load.Ready)?.data
}
