package com.waffil.app.data.extensions

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.waffil.app.core.DispatcherProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import timber.log.Timber
import java.io.IOException

private val Context.extensionsStore by preferencesDataStore(name = "waffil_extensions")

sealed interface FetchResult {
    data class Success(val extensions: List<ExtensionInfo>) : FetchResult
    data class Failure(val message: String) : FetchResult
}

class ExtensionRepository(
    private val context: Context,
    private val client: OkHttpClient,
    dispatcherProvider: DispatcherProvider,
) {
    private val ioDispatcher = dispatcherProvider.io()
    private val repoKey = stringPreferencesKey("repo_url")

    /** The repository address the user entered last, as typed. */
    val repoUrl: Flow<String> = context.extensionsStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[repoKey].orEmpty() }

    suspend fun saveRepoUrl(url: String) {
        context.extensionsStore.edit { it[repoKey] = url }
    }

    suspend fun fetch(indexUrl: String): FetchResult = withContext(ioDispatcher) {
        try {
            val request = Request.Builder().url(indexUrl).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    FetchResult.Failure("The server answered with error ${response.code}.")
                } else {
                    val list = ExtensionIndexParser.parse(response.body?.string().orEmpty())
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
