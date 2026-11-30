package com.waffil.app.data

data class LegacyEntry(val uri: String, val name: String)

/** Pure parsing of the old SharedPreferences library (a set of URI strings). */
object LegacyLibrary {
    fun parse(raw: Set<String>?, nameFor: (String) -> String): List<LegacyEntry> =
        raw.orEmpty()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
            .map { LegacyEntry(it, nameFor(it)) }
}
