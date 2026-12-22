package com.arrhub.app.data.artwork

import android.content.Context
import coil3.SingletonImageLoader
import com.arrhub.app.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Gestão do cache de artwork (posters/fanart).
 *
 * O Coil já limita o cache em disco (LRU), mas não sabe quando uma imagem deixou de ser
 * precisa. Aqui faz-se uma "recolha de lixo" baseada no que a app realmente usa:
 *
 *  1. Cada imagem carregada com sucesso fica registada num índice ([record]).
 *  2. Sempre que a biblioteca do Radarr/Sonarr carrega, os repositórios indicam o conjunto
 *     de URLs vivos dessa fonte ([reportLive]). O conjunto fica guardado em disco, para a
 *     recolha funcionar mesmo que nesta sessão só abras um dos serviços.
 *  3. No máximo 1×/dia, e só quando TODAS as fontes configuradas já reportaram com sucesso,
 *     remove do cache as imagens indexadas que não estão em nenhum conjunto vivo e que não
 *     foram mostradas nas últimas 48 h (filmes/séries removidos, artwork substituído,
 *     resultados de pesquisa, serviços desconfigurados).
 *
 * Se uma biblioteca falhar a carregar não é reportada, por isso um erro de rede nunca apaga
 * o cache.
 */
class ArtworkCache(
    private val context: Context,
    private val scope: CoroutineScope,
    private val settings: SettingsRepository,
) {
    private val dir = File(context.filesDir, "artwork").apply { mkdirs() }
    private val indexFile = File(dir, "index.txt")
    private val lastGcFile = File(dir, "last_gc.txt")
    private fun liveFile(source: String) = File(dir, "live_$source.txt")

    /** chave do cache → última vez que a imagem foi mostrada (ms). */
    private val known = ConcurrentHashMap<String, Long>()
    private val live = ConcurrentHashMap<String, Set<String>>()
    private val mutex = Mutex()
    @Volatile private var loaded = false
    private var flushJob: Job? = null

    /** Chamado pelo Coil sempre que uma imagem é carregada com sucesso. */
    fun record(diskKey: String) {
        val now = System.currentTimeMillis()
        val previous = known.put(diskKey, now)
        // Só reescreve o índice para entradas novas ou com o carimbo desatualizado há > 1 h.
        if (previous == null || now - previous > TimeUnit.HOURS.toMillis(1)) scheduleFlush()
    }

    /** Conjunto de URLs atualmente usados por uma fonte (ex.: toda a biblioteca do Radarr). */
    fun reportLive(source: String, urls: Collection<String>) {
        val set = urls.toHashSet()
        live[source] = set
        scope.launch(Dispatchers.IO) {
            ensureLoaded()
            liveFile(source).writeText(set.joinToString("\n"))
            collectIfDue()
        }
    }

    /** Tamanho atual do cache em disco, em bytes. */
    fun diskSize(): Long = SingletonImageLoader.get(context).diskCache?.size ?: 0L

    /** Força a limpeza agora (botão nas definições). Devolve os bytes libertados. */
    suspend fun collectNow(): Long = collect(force = true)

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val loader = SingletonImageLoader.get(context)
            loader.diskCache?.clear()
            loader.memoryCache?.clear()
            known.clear()
            indexFile.delete()
        }
    }

    private suspend fun collectIfDue() {
        val last = lastGcFile.takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull() ?: 0L
        if (System.currentTimeMillis() - last < GC_INTERVAL_MS) return
        collect(force = false)
    }

    private suspend fun collect(force: Boolean): Long = withContext(Dispatchers.IO) {
        ensureLoaded()
        mutex.withLock {
            val s = settings.current()
            val required = buildList {
                if (s.radarr.isArrConfigured) add(SOURCE_RADARR)
                if (s.sonarr.isArrConfigured) add(SOURCE_SONARR)
            }
            // Sem uma fotografia fiável do que está em uso, não se apaga nada.
            if (required.isEmpty() || required.any { !live.containsKey(it) }) return@withContext 0L

            val inUse = required.flatMapTo(HashSet()) { live[it].orEmpty() }
            val loader = SingletonImageLoader.get(context)
            val disk = loader.diskCache ?: return@withContext 0L
            val before = disk.size

            // Margem de segurança: algo mostrado recentemente nunca é apagado, mesmo que a
            // fotografia de uma das fontes seja antiga (ex.: série acabada de adicionar).
            val now = System.currentTimeMillis()
            val stale = known.entries
                .filter { (key, lastUsed) -> key !in inUse && now - lastUsed > GRACE_MS }
                .map { it.key }
            stale.forEach { key ->
                disk.remove(key)
                known.remove(key)
            }
            loader.memoryCache?.let { memory ->
                memory.keys.filter { it.key !in inUse }.forEach { memory.remove(it) }
            }

            writeIndex()
            lastGcFile.writeText(System.currentTimeMillis().toString())
            if (force || stale.isNotEmpty()) (before - disk.size).coerceAtLeast(0L) else 0L
        }
    }

    private suspend fun ensureLoaded() {
        if (loaded) return
        mutex.withLock {
            if (loaded) return
            if (indexFile.exists()) {
                indexFile.forEachLine { line ->
                    val tab = line.indexOf('\t')
                    if (tab > 0) {
                        val ts = line.substring(0, tab).toLongOrNull() ?: 0L
                        known.merge(line.substring(tab + 1), ts) { a, b -> maxOf(a, b) }
                    }
                }
            }
            listOf(SOURCE_RADARR, SOURCE_SONARR).forEach { source ->
                if (!live.containsKey(source)) {
                    val f = liveFile(source)
                    if (f.exists()) live[source] = f.readLines().filter { it.isNotBlank() }.toHashSet()
                }
            }
            loaded = true
        }
    }

    private fun scheduleFlush() {
        flushJob?.cancel()
        flushJob = scope.launch(Dispatchers.IO) {
            delay(3_000) // agrupa escritas enquanto se faz scroll
            ensureLoaded()
            mutex.withLock { writeIndex() }
        }
    }

    private fun writeIndex() {
        val tmp = File(dir, "index.tmp")
        tmp.writeText(known.entries.joinToString("\n") { "${it.value}\t${it.key}" })
        tmp.renameTo(indexFile)
    }

    companion object {
        const val SOURCE_RADARR = "radarr"
        const val SOURCE_SONARR = "sonarr"
        private val GC_INTERVAL_MS = TimeUnit.HOURS.toMillis(24)
        private val GRACE_MS = TimeUnit.HOURS.toMillis(48)
    }
}

/**
 * Pede ao TMDB uma versão redimensionada em vez do original (que pode ter vários MB).
 * Os posters são mostrados no máximo a ~110 dp (≈330 px), por isso w342 chega; o fanart
 * ocupa a largura do ecrã, w1280 chega para telemóveis e tablets.
 */
fun optimizeArtworkUrl(url: String, coverType: String): String {
    if (!url.contains("image.tmdb.org/t/p/original/")) return url
    val size = if (coverType.equals("poster", ignoreCase = true)) "w342" else "w1280"
    return url.replaceFirst("/t/p/original/", "/t/p/$size/")
}
