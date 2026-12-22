package com.arrhub.app.files.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil3.ImageLoader
import coil3.SingletonImageLoader
import com.arrhub.app.files.AppGraph
import com.arrhub.app.files.data.ConflictException
import com.arrhub.app.files.data.ConflictPolicy
import com.arrhub.app.files.data.RemotePath
import com.arrhub.app.files.data.Resource
import com.arrhub.app.files.data.SessionExpiredException
import com.arrhub.app.files.data.friendlyError
import com.arrhub.app.files.download.DownloadRecord
import com.arrhub.app.files.transfer.TransferStatus
import com.arrhub.app.files.upload.UploadRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

enum class SortBy(val label: String) { NAME("Nome"), SIZE("Tamanho"), MODIFIED("Data de alteração") }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = AppGraph.get(app)
    private val repo = graph.repository
    private val uploadManager = graph.uploads
    private val downloadManager = graph.downloads

    /** O File Browser está configurado nas definições da ArrHub? (null = ainda a ler) */
    var configured by mutableStateOf<Boolean?>(null)
        private set
    var activeServer by mutableStateOf(repo.activeServer)
        private set

    var path by mutableStateOf("/")
        private set
    var items by mutableStateOf<List<Resource>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    var sortBy by mutableStateOf(runCatching { SortBy.valueOf(graph.settings.sortBy) }.getOrDefault(SortBy.NAME))
        private set
    var sortAscending by mutableStateOf(graph.settings.sortAscending)
        private set

    /** Listagem tal como veio do servidor; [items] é esta lista ordenada. */
    private var rawItems: List<Resource> = emptyList()

    private var lastImageLoader: ImageLoader? = null
    /** Miniaturas do servidor (com o token da sessão). */
    val imageLoader: ImageLoader
        get() = runCatching { repo.active().imageLoader }.getOrNull()?.also { lastImageLoader = it }
            ?: lastImageLoader
            ?: SingletonImageLoader.get(getApplication<Application>()).also { lastImageLoader = it }

    fun thumbnailUrl(item: Resource): String? = repo.thumbnailUrl(item)

    val uploads: StateFlow<List<UploadRecord>> = graph.uploadStore.items
    val downloads: StateFlow<List<DownloadRecord>> = graph.downloadStore.items

    /**
     * Item à espera de o utilizador escolher o destino no selector do sistema. Fica no
     * ViewModel para sobreviver à rotação do ecrã enquanto o selector está aberto.
     */
    var pendingDownload: Resource? = null

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** Mensagens curtas para a Snackbar. */
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var loadJob: Job? = null
    private val finishedSeen = mutableSetOf<String>()

    init {
        viewModelScope.launch { uploadManager.reconcile() }
        viewModelScope.launch { downloadManager.reconcile() }
        // Quando um upload para a pasta aberta termina, actualiza a listagem.
        viewModelScope.launch {
            graph.uploadStore.items.collect { list ->
                val newlyDone = list.filter { it.status == TransferStatus.DONE && finishedSeen.add(it.id) }
                val activeId = activeServer?.id
                if (configured == true && newlyDone.any { it.serverId == activeId && it.remoteDir == path }) load()
            }
        }
        // Configuração vinda das definições da ArrHub: (re)liga quando muda.
        viewModelScope.launch {
            graph.ready()
            var first = true
            graph.config.collect { cfg ->
                if (!first) {
                    graph.onConfigChanged()
                    clearFiles()
                }
                first = false
                activeServer = repo.activeServer
                configured = cfg?.isFilesConfigured == true && activeServer != null
                if (configured == true) load("/")
            }
        }
    }

    /** Voltar atrás dentro das pastas. */
    fun navigateBack(): Boolean = if (configured == true && path != "/") { back(); true } else false

    private fun clearFiles() {
        loadJob?.cancel()
        items = emptyList()
        rawItems = emptyList()
        path = "/"
        error = null
    }

    // --- Ficheiros ---

    fun load(newPath: String = path) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            loading = true
            error = null
            try {
                repo.renewIfNeeded()
                val listing = repo.list(newPath)
                path = RemotePath.normalize(listing.path.ifBlank { newPath })
                rawItems = listing.items.orEmpty()
                applySort()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SessionExpiredException) {
                sessionLost(e)
            } catch (e: Exception) {
                error = friendlyError(e)
            } finally {
                if (loadJob === coroutineContext[Job]) loading = false
            }
        }
    }

    /** Escolher o critério actual inverte o sentido; escolher outro começa no sentido natural. */
    fun sort(by: SortBy) {
        if (by == sortBy) {
            sortAscending = !sortAscending
        } else {
            sortBy = by
            // Tamanho e data fazem mais sentido do maior/mais recente para o menor/mais antigo.
            sortAscending = by == SortBy.NAME
        }
        graph.settings.sortBy = sortBy.name
        graph.settings.sortAscending = sortAscending
        applySort()
    }

    private fun applySort() {
        val comparator: Comparator<Resource> = when (sortBy) {
            SortBy.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            SortBy.SIZE -> compareBy { it.size }
            SortBy.MODIFIED -> compareBy { parseInstant(it.modified) }
        }
        // As pastas ficam sempre primeiro, seja qual for a ordem.
        items = rawItems.sortedWith(
            compareByDescending<Resource> { it.isDir }
                .then(if (sortAscending) comparator else comparator.reversed())
        )
    }

    fun open(item: Resource) {
        if (item.isDir) load(item.path)
    }

    fun back() {
        if (path != "/") load(RemotePath.parent(path))
    }

    fun delete(item: Resource) = mutate("\"${item.name}\" apagado.") { repo.delete(item.path) }

    fun createFolder(name: String) = mutate("Pasta criada.") { repo.createFolder(path, name) }

    fun rename(item: Resource, newName: String) =
        mutate("Nome alterado para \"${newName.trim()}\".") { repo.rename(item.path, newName) }

    private fun mutate(success: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                repo.renewIfNeeded()
                block()
                _messages.emit(success)
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SessionExpiredException) {
                sessionLost(e)
            } catch (e: Exception) {
                _messages.emit(friendlyError(e))
            }
        }
    }

    // --- Copiar e mover ---

    /** Copiar/mover à espera de o utilizador decidir o que fazer com um nome repetido. */
    data class PendingCopyMove(val item: Resource, val destinationDir: String, val copy: Boolean)

    var pendingConflict by mutableStateOf<PendingCopyMove?>(null)
        private set

    /** Pastas de [path], para o selector de destino. */
    suspend fun listFolders(path: String): List<Resource> {
        repo.renewIfNeeded()
        return repo.list(path).items.orEmpty()
            .filter { it.isDir }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    suspend fun createFolderIn(parent: String, name: String) {
        repo.renewIfNeeded()
        repo.createFolder(parent, name)
    }

    fun copyOrMove(item: Resource, destinationDir: String, copy: Boolean, policy: ConflictPolicy = ConflictPolicy.ASK) {
        pendingConflict = null
        viewModelScope.launch {
            val verb = if (copy) "copiar" else "mover"
            _messages.emit("A $verb \"${item.name}\"…")
            try {
                repo.renewIfNeeded()
                repo.copyOrMove(item.path, destinationDir, copy, policy)
                val where = if (destinationDir == "/") (activeServer?.displayName ?: "raiz") else RemotePath.name(destinationDir)
                _messages.emit("\"${item.name}\" ${if (copy) "copiado" else "movido"} para \"$where\".")
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ConflictException) {
                pendingConflict = PendingCopyMove(item, destinationDir, copy)
            } catch (e: SessionExpiredException) {
                sessionLost(e)
            } catch (e: Exception) {
                _messages.emit(friendlyError(e))
            }
        }
    }

    fun resolveConflict(policy: ConflictPolicy?) {
        val pending = pendingConflict ?: return
        pendingConflict = null
        if (policy != null) copyOrMove(pending.item, pending.destinationDir, pending.copy, policy)
    }

    // --- Uploads ---

    private fun activeId(): String? = activeServer?.id

    fun upload(uris: List<Uri>) {
        val serverId = activeId() ?: return
        val target = path
        viewModelScope.launch {
            val result = uploadManager.enqueueFiles(serverId, uris, target)
            val msg = buildString {
                if (result.queued > 0) append("${result.queued} ficheiro(s) em fila.")
                if (result.skipped.isNotEmpty()) {
                    if (isNotEmpty()) append(' ')
                    append("${result.skipped.size} ignorado(s): tamanho desconhecido.")
                }
            }
            if (msg.isNotEmpty()) _messages.emit(msg)
        }
    }

    fun uploadFolder(treeUri: Uri) {
        val serverId = activeId() ?: return
        val target = path
        viewModelScope.launch {
            _messages.emit("A ler a pasta…")
            try {
                repo.renewIfNeeded()
                val r = uploadManager.enqueueFolder(serverId, treeUri, target)
                val msg = buildString {
                    append("\"${r.folderName}\": ")
                    if (r.queued > 0) append("${r.queued} ficheiro(s), ${formatSize(r.totalBytes)} em fila.")
                    else append("sem ficheiros para enviar.")
                    if (r.skipped > 0) append(" ${r.skipped} ignorado(s).")
                    if (r.emptyDirsFailed > 0) append(" ${r.emptyDirsFailed} pasta(s) vazia(s) não criada(s).")
                }
                _messages.emit(msg)
                // Pastas vazias já existem no servidor; a pasta nova aparece logo na listagem.
                if (path == target && activeId() == serverId) load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SessionExpiredException) {
                sessionLost(e)
            } catch (e: Exception) {
                _messages.emit(friendlyError(e))
            }
        }
    }

    fun pauseUpload(id: String) = uploadManager.pause(id)
    fun resumeUpload(id: String) = uploadManager.resume(id)
    fun overrideUpload(id: String) = uploadManager.retryWithOverride(id)
    fun cancelUpload(id: String) {
        viewModelScope.launch { uploadManager.cancel(id) }
    }

    fun pauseBatch(batchId: String) = uploadManager.pauseBatch(batchId)
    fun resumeBatch(batchId: String) = uploadManager.resumeBatch(batchId)
    fun overrideBatch(batchId: String) = uploadManager.overrideBatchConflicts(batchId)
    fun cancelBatch(batchId: String) {
        viewModelScope.launch { uploadManager.cancelBatch(batchId) }
    }

    fun clearFinishedUploads() = uploadManager.clearFinished()

    // --- Downloads ---

    fun downloadFile(item: Resource, target: Uri) {
        val serverId = activeId() ?: return
        downloadManager.enqueueFile(serverId, item, target)
        _messages.tryEmit("A descarregar \"${item.name}\"…")
    }

    fun downloadArchive(folder: Resource, target: Uri) {
        val serverId = activeId() ?: return
        downloadManager.enqueueArchive(serverId, folder, target)
        _messages.tryEmit("A descarregar \"${folder.name}\" como ZIP…")
    }

    fun downloadFolder(folder: Resource, treeUri: Uri) {
        val serverId = activeId() ?: return
        viewModelScope.launch {
            _messages.emit("A preparar \"${folder.name}\"…")
            try {
                repo.renewIfNeeded()
                val r = downloadManager.enqueueFolder(serverId, folder, treeUri)
                val msg = buildString {
                    append("\"${r.folderName}\": ")
                    if (r.queued > 0) append("${r.queued} ficheiro(s), ${formatSize(r.totalBytes)} em fila.")
                    else append("pasta criada, sem ficheiros para descarregar.")
                    if (r.skipped > 0) append(" ${r.skipped} ligação(ões) simbólica(s) ignorada(s).")
                }
                _messages.emit(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SessionExpiredException) {
                sessionLost(e)
            } catch (e: Exception) {
                _messages.emit(friendlyError(e))
            }
        }
    }

    fun pauseDownload(id: String) = downloadManager.pause(id)
    fun resumeDownload(id: String) = downloadManager.resume(id)
    fun cancelDownload(id: String) {
        viewModelScope.launch { downloadManager.cancel(id) }
    }
    fun pauseDownloadBatch(batchId: String) = downloadManager.pauseBatch(batchId)
    fun resumeDownloadBatch(batchId: String) = downloadManager.resumeBatch(batchId)
    fun cancelDownloadBatch(batchId: String) {
        viewModelScope.launch { downloadManager.cancelBatch(batchId) }
    }
    fun clearFinishedDownloads() = downloadManager.clearFinished()

    /** Nome do servidor de uma transferência (para o painel, quando há vários servidores). */
    @Suppress("UNUSED_PARAMETER")
    fun serverName(serverId: String): String? = null

    fun showMessage(message: String) {
        _messages.tryEmit(message)
    }

    // --- Sessão ---

    /**
     * A sessão caiu sem o utilizador pedir. Se a palavra-passe ainda estiver guardada, o
     * login automático só falhou por agora (ex.: sem rede): mostra-se o erro e fica tudo como
     * está. Se já não estiver (mudou no servidor), pede-se de novo no editor.
     */
    private fun sessionLost(e: SessionExpiredException) {
        val server = activeServer ?: run { configured = false; return }
        repo.dropToken(server.id)
        if (repo.hasSession(server.id)) {
            error = "Não foi possível voltar a entrar no servidor. Puxa a lista para tentar de novo."
        } else {
            // Credenciais recusadas: o utilizador corrige-as nas Definições.
            clearFiles()
            error = e.message
        }
    }
}
