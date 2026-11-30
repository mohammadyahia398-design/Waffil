package com.waffil.app

/** Pure helpers for recognising the comic/document formats Waffil can store. */
object FileTypes {
    val supportedExtensions: Set<String> = setOf("cbz", "cbr", "cb7", "zip", "rar", "pdf")

    fun extensionOf(name: String?): String =
        name.orEmpty().substringAfterLast('.', "").lowercase()

    fun isSupported(name: String?): Boolean = extensionOf(name) in supportedExtensions

    fun mimeFor(name: String?): String = when (extensionOf(name)) {
        "pdf" -> "application/pdf"
        "cbz", "zip" -> "application/zip"
        "cbr", "rar" -> "application/vnd.rar"
        "cb7" -> "application/x-7z-compressed"
        else -> "*/*"
    }
}
