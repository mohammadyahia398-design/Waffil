package com.waffil.app.data.extensions

data class InstalledExtension(
    val pkg: String,
    val name: String,
    val versionName: String,
    val versionCode: Long,
)

enum class ExtensionStatus { NOT_INSTALLED, INSTALLED, UPDATE }

fun statusOf(info: ExtensionInfo, installed: InstalledExtension?): ExtensionStatus = when {
    installed == null -> ExtensionStatus.NOT_INSTALLED
    info.versionCode > installed.versionCode -> ExtensionStatus.UPDATE
    else -> ExtensionStatus.INSTALLED
}
