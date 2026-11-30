package com.waffil.app.data.extensions

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import dalvik.system.PathClassLoader
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceFactory

/** Loads the sources of one installed Mihon extension from its APK. */
class ExtensionLoader(private val context: Context) {

    fun load(pkg: String): List<CatalogueSource> {
        val info = packageInfo(pkg)
        val app = info.applicationInfo ?: error("Missing application info")
        val meta = app.metaData ?: error("Missing extension metadata")

        val versionName = info.versionName.orEmpty()
        val declared = meta.getFloat(META_LIB).takeUnless { it == 0f }?.toString()?.toDoubleOrNull()
        val lib = declared ?: versionName.substringBeforeLast('.').toDoubleOrNull()
        if (lib == null || lib < MIN_LIB || lib > MAX_LIB) {
            error("Unsupported extension version ${versionName.ifEmpty { "unknown" }}")
        }

        val classes = meta.getString(META_CLASS)
        if (classes.isNullOrBlank()) error("Missing source class")

        val loader = DelegateLastLoader(app.sourceDir, context.classLoader)
        val result = ArrayList<CatalogueSource>()
        classes.split(";").map { it.trim() }.filter { it.isNotEmpty() }.forEach { entry ->
            val className = if (entry.startsWith(".")) pkg + entry else entry
            val instance = Class.forName(className, false, loader).getDeclaredConstructor().newInstance()
            val sources: List<Source> = when (instance) {
                is Source -> listOf(instance)
                is SourceFactory -> instance.createSources()
                else -> error("Unknown source class $className")
            }
            sources.filterIsInstance<CatalogueSource>().forEach { result.add(it) }
        }
        return result
    }

    private fun packageInfo(pkg: String): PackageInfo {
        val pm = context.packageManager
        return if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(PackageManager.GET_META_DATA.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, PackageManager.GET_META_DATA)
        }
    }

    private companion object {
        const val META_CLASS = "tachiyomi.extension.class"
        const val META_LIB = "tachiyomix.extensionLib"
        const val MIN_LIB = 1.4
        const val MAX_LIB = 1.6
    }
}

/** Looks in the extension first (after the boot classes), then in the app. */
private class DelegateLastLoader(dexPath: String, parent: ClassLoader) : PathClassLoader(dexPath, null, parent) {

    private val bootLoader: ClassLoader? = Any::class.java.classLoader

    override fun loadClass(name: String?, resolve: Boolean): Class<*> {
        findLoadedClass(name)?.let { return it }

        if (bootLoader != null) {
            try {
                return bootLoader.loadClass(name)
            } catch (_: ClassNotFoundException) {
                // not a boot class
            }
        }

        val fromExtension = try {
            return findClass(name)
        } catch (e: ClassNotFoundException) {
            e
        }

        return try {
            parent.loadClass(name)
        } catch (_: ClassNotFoundException) {
            throw fromExtension
        }
    }
}
