package com.waffil.app.data.extensions

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.waffil.app.core.DispatcherProvider
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

/** Finds installed Mihon extensions and hands APKs to the system installer. */
class ExtensionInstaller(
    private val context: Context,
    dispatcherProvider: DispatcherProvider,
) {
    private val ioDispatcher = dispatcherProvider.io()

    suspend fun installed(): Map<String, InstalledExtension> = withContext(ioDispatcher) {
        val pm = context.packageManager
        val packages: List<PackageInfo> = try {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_CONFIGURATIONS.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(PackageManager.GET_CONFIGURATIONS)
            }
        } catch (e: RuntimeException) {
            Timber.w(e, "Could not list installed packages")
            emptyList()
        }
        packages
            .filter { info -> info.reqFeatures?.any { it.name == FEATURE } == true }
            .associate { info ->
                val code = if (Build.VERSION.SDK_INT >= 28) {
                    info.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    info.versionCode.toLong()
                }
                val label = info.applicationInfo?.loadLabel(pm)?.toString() ?: info.packageName
                info.packageName to InstalledExtension(
                    pkg = info.packageName,
                    name = label.removePrefix("Tachiyomi: "),
                    versionName = info.versionName.orEmpty(),
                    versionCode = code,
                )
            }
    }

    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Opens the system page where the user lets Waffil install apps. */
    fun permissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    fun installIntent(apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    fun uninstallIntent(pkg: String): Intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))

    companion object {
        const val FEATURE = "tachiyomi.extension"
    }
}
