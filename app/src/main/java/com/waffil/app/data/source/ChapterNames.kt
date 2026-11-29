package com.waffil.app.data.source

/** Pure helpers for naming and ordering local chapters. */
object ChapterNames {
    val ArchiveExtensions = setOf("cbz", "cbr", "cb7", "zip", "rar", "7z", "pdf")

    fun extension(name: String): String = name.substringAfterLast('.', "").lowercase()

    fun isChapterFile(name: String): Boolean = extension(name) in ArchiveExtensions

    fun stripExtension(name: String): String = if (isChapterFile(name)) name.substringBeforeLast('.') else name

    private val keyword = Regex("""(?i)(?:\b(?:chapter|chap|ch|episode|ep)|#)\.?\s*(\d+(?:\.\d+)?)""")
    private val volume = Regex("""(?i)\b(?:volume|vol|v)\.?\s*\d+""")
    private val anyNumber = Regex("""\d+(?:\.\d+)?""")

    /**
     * Best-effort chapter number from a file name: "Solo Leveling Ch. 12.5" -> 12.5.
     * The title is removed first so numbers inside it ("Kaiju No. 8") are not picked up.
     * Returns -1 when no number is found.
     */
    fun parseNumber(name: String, mangaTitle: String = ""): Float {
        var text = stripExtension(name)
        if (mangaTitle.isNotBlank() && text.startsWith(mangaTitle, ignoreCase = true)) text = text.substring(mangaTitle.length)
        keyword.find(text)?.let { return it.groupValues[1].toFloat() }
        val withoutVolume = volume.replace(text, " ")
        return anyNumber.find(withoutVolume)?.value?.toFloatOrNull() ?: -1f
    }

    /** Natural order by name: "Ch 2" before "Ch 10". */
    fun sortNatural(names: List<String>): List<String> =
        names.sortedWith { a, b -> PageNames.compareNatural(a.lowercase(), b.lowercase()) }
}
