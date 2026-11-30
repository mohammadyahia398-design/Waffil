package com.waffil.app.data.extensions

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.waffil.app.core.DispatcherProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import timber.log.Timber
import java.io.File
import java.io.IOException

private val Context.extensionsStore by preferencesDataStore(name = "waffil_extensions")

sealed interface FetchResult {
    data class Success(val extensions: List<ExtensionInfo>) : FetchResult
    data class Failure(val message: String) : FetchResult
}

/** The outcome of loading one repository of the user's list. */
data class RepoResult(
    val input: String,
    val indexUrl: String,
    val label: String,
    val result: FetchResult,
)

class ExtensionRepository(
    private val context: Context,
    private val client: OkHttpClient,
    dispatcherProvider: DispatcherProvider,
) {
    private val ioDispatcher = dispatcherProvider.io()
    private val reposKey = stringPreferencesKey("repo_urls")
    private val legacyKey = stringPreferencesKey("repo_url")

    /** Repository addresses as typed, in the order they were added. */
    val repos: Flow<List<String>> = context.extensionsStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { readList(it) }

    suspend fun currentRepos(): List<String> = repos.first()

    suspend fun addRepo(input: String) {
        context.extensionsStore.edit { prefs ->
            val list = readList(prefs)
            if (input !in list) writeList(prefs, list + input)
        }
    }

    suspend fun removeRepo(input: String) {
        context.extensionsStore.edit { prefs -> writeList(prefs, readList(prefs) - input) }
    }

    /** Reads the list; the single address saved by older versions becomes a one-item list. */
    private fun readList(prefs: Preferences): List<String> {
        val raw = prefs[reposKey]
        return if (raw != null) {
            raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            listOfNotNull(prefs[legacyKey]?.trim()?.takeIf { it.isNotEmpty() })
        }
    }

    private fun writeList(prefs: MutablePreferences, list: List<String>) {
        prefs[reposKey] = list.joinToString("\n")
        prefs.remove(legacyKey)
    }

    /** Saves the APK of an extension to the cache and returns it, or null on failure. */
    suspend fun download(info: ExtensionInfo): File? = withContext(ioDispatcher) {
        try {
            val dir = File(context.cacheDir, "extensions").apply { mkdirs() }
            val target = File(dir, "${info.pkg}.apk")
            val request = Request.Builder().url(ExtensionIndexParser.apkUrl(info.repoUrl, info.apk)).build()
            client.newBuilder().cache(null).build().newCall(request).execute().use { response ->
                val body = response.body
                if (!response.isSuccessful || body == null) {
                    null
                } else {
                    body.byteStream().use { input -> target.outputStream().use { output -> input.copyTo(output) } }
                    target
                }
            }
        } catch (e: IOException) {
            Timber.w(e, "Extension download failed")
            null
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Extension download address is not valid")
            null
        }
    }

    /** Loads every repository at the same time; one failing never hides the others. */
    suspend fun fetchAll(inputs: List<String>): List<RepoResult> = coroutineScope {
        inputs.map { input ->
            async {
                val indexUrl = ExtensionIndexParser.indexUrl(input)
                val label = if (indexUrl.isEmpty()) input else ExtensionIndexParser.repoLabel(indexUrl)
                val result = if (indexUrl.isEmpty()) FetchResult.Failure("The address is not valid.") else fetch(indexUrl)
                RepoResult(input, indexUrl, label, result)
            }
        }.awaitAll()
    }

    suspend fun fetch(indexUrl: String): FetchResult = withContext(ioDispatcher) {
        try {
            val request = Request.Builder().url(indexUrl).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    FetchResult.Failure("The server answered with error ${response.code}.")
                } else {
                    val list = ExtensionIndexParser.parse(response.body?.string().orEmpty(), indexUrl)
                    if (list.isEmpty()) FetchResult.Failure("No extensions found at this address.")
                    else FetchResult.Success(list)
                }
            }
        } catch (e: IOException) {
            Timber.w(e, "Extension index download failed")
            FetchResult.Failure("Could not reach the repository. Check the address and your connection.")
        } catch (e: JSONException) {
            Timber.w(e, "Extension index is not valid")
            FetchResult.Failure("This address is not an extension repository.")
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Extension repository address is not valid")
            FetchResult.Failure("The address is not valid.")
        }
    }
}
