package com.arrhub.app.ui.manage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrhub.app.data.manage.ArrManageRepository
import com.arrhub.app.data.manage.BackupItem
import com.arrhub.app.data.manage.CommandItem
import com.arrhub.app.data.manage.DiskSpace
import com.arrhub.app.data.manage.HealthItem
import com.arrhub.app.data.manage.LogEntry
import com.arrhub.app.data.manage.SystemTask
import com.arrhub.app.data.network.safeCall
import com.arrhub.app.data.network.userMessage
import com.arrhub.app.ui.common.Load
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LogLevel(val label: String, val apiValue: String?) {
    ALL("Todos", null),
    INFO("Info", "info"),
    WARN("Avisos", "warn"),
    ERROR("Erros", "error"),
}

class SystemViewModel(private val repo: ArrManageRepository) : ViewModel() {

    data class State(
        val status: Load<List<Pair<String, String>>> = Load.Loading,
        val health: Load<List<HealthItem>> = Load.Loading,
        val disks: List<DiskSpace> = emptyList(),
        val tasks: Load<List<SystemTask>>? = null,
        val activeCommands: List<CommandItem> = emptyList(),
        val backups: Load<List<BackupItem>>? = null,
        val logs: Load<List<LogEntry>>? = null,
        val logLevel: LogLevel = LogLevel.ALL,
        val logPage: Int = 1,
        val logHasMore: Boolean = false,
        val loadingMoreLogs: Boolean = false,
        val busy: Boolean = false,
        val refreshing: Boolean = false,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var logsJob: Job? = null

    init { loadOverview() }

    /** Carrega o separador pedido na primeira vez que é aberto. */
    fun ensureTab(tab: Int) {
        val s = _state.value
        when (tab) {
            1 -> if (s.tasks == null) loadTasks()
            2 -> if (s.backups == null) loadBackups()
            3 -> if (s.logs == null) loadLogs(reset = true)
        }
    }

    fun refresh(tab: Int) {
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true) }
            when (tab) {
                0 -> loadOverviewNow()
                1 -> loadTasksNow()
                2 -> loadBackupsNow()
                else -> loadLogsNow(reset = true)
            }
            _state.update { it.copy(refreshing = false) }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }

    // ---------- Estado ----------

    private fun loadOverview() { viewModelScope.launch { loadOverviewNow() } }

    private suspend fun loadOverviewNow() {
        val status: Load<List<Pair<String, String>>> = safeCall { repo.status() }
            .fold({ Load.Ready(it) }, { Load.Failed(it.userMessage()) })
        val health: Load<List<HealthItem>> = safeCall { repo.health() }
            .fold({ Load.Ready(it) }, { Load.Failed(it.userMessage()) })
        val disks = safeCall { repo.diskSpace() }.getOrDefault(emptyList())
        _state.update { it.copy(status = status, health = health, disks = disks) }
    }

    fun restart() = action("O servidor está a reiniciar…") { repo.restart() }

    // ---------- Tarefas ----------

    private fun loadTasks() { viewModelScope.launch { loadTasksNow() } }

    private suspend fun loadTasksNow() {
        val tasks: Load<List<SystemTask>> = safeCall { repo.tasks() }
            .fold({ Load.Ready(it) }, { Load.Failed(it.userMessage()) })
        val active = safeCall { repo.activeCommands() }.getOrDefault(emptyList())
        _state.update { it.copy(tasks = tasks, activeCommands = active) }
    }

    fun runTask(task: SystemTask) {
        viewModelScope.launch {
            safeCall { repo.runCommand(task.taskName) }
                .onSuccess {
                    _state.update { it.copy(message = "${task.name}: iniciada") }
                    // Acompanha a execução durante alguns segundos.
                    repeat(10) {
                        delay(2_000)
                        loadTasksNow()
                        if (_state.value.activeCommands.none { c -> c.name.equals(task.taskName, true) }) return@launch
                    }
                }
                .onFailure { e -> _state.update { it.copy(message = e.userMessage()) } }
        }
    }

    // ---------- Backups ----------

    private fun loadBackups() { viewModelScope.launch { loadBackupsNow() } }

    private suspend fun loadBackupsNow() {
        val b: Load<List<BackupItem>> = safeCall { repo.backups() }
            .fold({ Load.Ready(it) }, { Load.Failed(it.userMessage()) })
        _state.update { it.copy(backups = b) }
    }

    fun createBackup() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            safeCall { repo.createBackup() }
                .onSuccess {
                    _state.update { it.copy(message = "A criar backup…") }
                    delay(4_000) // o backup corre como tarefa no servidor
                    loadBackupsNow()
                }
                .onFailure { e -> _state.update { it.copy(message = e.userMessage()) } }
            _state.update { it.copy(busy = false) }
        }
    }

    fun deleteBackup(b: BackupItem) = action("Backup eliminado", after = { loadBackupsNow() }) { repo.deleteBackup(b.id) }

    // ---------- Logs ----------

    fun setLogLevel(level: LogLevel) {
        if (level == _state.value.logLevel) return
        _state.update { it.copy(logLevel = level) }
        loadLogs(reset = true)
    }

    fun loadMoreLogs() {
        val s = _state.value
        if (!s.logHasMore || s.loadingMoreLogs) return
        loadLogs(reset = false)
    }

    private fun loadLogs(reset: Boolean) {
        logsJob?.cancel()
        logsJob = viewModelScope.launch { loadLogsNow(reset) }
    }

    private suspend fun loadLogsNow(reset: Boolean) {
        val s = _state.value
        val page = if (reset) 1 else s.logPage + 1
        if (reset) _state.update { it.copy(logs = Load.Loading) } else _state.update { it.copy(loadingMoreLogs = true) }
        safeCall { repo.logs(page, s.logLevel.apiValue) }
            .onSuccess { result ->
                _state.update {
                    val previous = if (reset) emptyList() else (it.logs as? Load.Ready)?.data.orEmpty()
                    val all = previous + result.records
                    it.copy(
                        logs = Load.Ready(all),
                        logPage = page,
                        logHasMore = all.size < result.totalRecords && result.records.isNotEmpty(),
                        loadingMoreLogs = false,
                    )
                }
            }
            .onFailure { e ->
                _state.update {
                    if (reset) it.copy(logs = Load.Failed(e.userMessage()), loadingMoreLogs = false)
                    else it.copy(message = e.userMessage(), loadingMoreLogs = false)
                }
            }
    }

    // ---------- Helpers ----------

    private fun action(success: String, after: (suspend () -> Unit)? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            safeCall { block() }
                .onSuccess {
                    _state.update { it.copy(message = success) }
                    after?.invoke()
                }
                .onFailure { e -> _state.update { it.copy(message = e.userMessage()) } }
            _state.update { it.copy(busy = false) }
        }
    }
}
