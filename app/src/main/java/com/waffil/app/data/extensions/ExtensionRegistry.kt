package com.waffil.app.data.extensions

import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.remote.OnlineSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

/** Keeps the sources of installed extensions loaded and ready for Browse. */
class ExtensionRegistry(
    private val installer: ExtensionInstaller,
    private val loader: ExtensionLoader,
    dispatcherProvider: DispatcherProvider,
) {
    private val io = dispatcherProvider.io()
    private val scope = CoroutineScope(SupervisorJob() + io)
    private val mutex = Mutex()

    // pkg -> (version code, its sources); an extension is only loaded again when its version changes.
    private val cache = HashMap<String, Pair<Long, List<OnlineSource>>>()

    private val _sources = MutableStateFlow<List<OnlineSource>>(emptyList())
    val sources: StateFlow<List<OnlineSource>> = _sources.asStateFlow()

    private val _errors = MutableStateFlow<Map<String, String>>(emptyMap())
    val errors: StateFlow<Map<String, String>> = _errors.asStateFlow()

    fun start() {
        scope.launch { reload() }
    }

    suspend fun reload() = withContext(io) {
        mutex.withLock {
            val installed = installer.installed()
            cache.keys.retainAll(installed.keys)
            val loaded = ArrayList<OnlineSource>()
            val failures = HashMap<String, String>()
            installed.values.forEach { ext ->
                val cached = cache[ext.pkg]?.takeIf { it.first == ext.versionCode }
                if (cached != null) {
                    loaded.addAll(cached.second)
                } else {
                    try {
                        val sources = loader.load(ext.pkg).map { MihonSource(it) }
                        cache[ext.pkg] = ext.versionCode to sources
                        loaded.addAll(sources)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        Timber.w(e, "Extension ${ext.pkg} did not load")
                        failures[ext.pkg] = rootMessage(e)
                    }
                }
            }
            _sources.value = loaded.distinctBy { it.id }.sortedBy { it.name.lowercase() }
            _errors.value = failures
        }
    }

    private fun rootMessage(e: Throwable): String {
        var cause: Throwable = e
        while (cause.cause != null && cause.cause !== cause) cause = cause.cause!!
        return cause.message ?: cause.javaClass.simpleName
    }
}
