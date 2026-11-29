package com.waffil.app.data.source

/** Pure helpers for picking and ordering the image entries of a comic archive. */
object PageNames {
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

    fun isImage(path: String): Boolean {
        if (path.endsWith("/") || path.startsWith("__MACOSX")) return false
        val base = path.substringAfterLast('/')
        if (base.startsWith(".")) return false
        return base.substringAfterLast('.', "").lowercase() in imageExtensions
    }

    fun sortedImages(paths: List<String>): List<String> =
        paths.filter(::isImage).sortedWith { a, b -> compareNatural(a.lowercase(), b.lowercase()) }

    /** "page2" sorts before "page10". */
    fun compareNatural(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            if (a[i].isDigit() && b[j].isDigit()) {
                val startA = i
                val startB = j
                while (i < a.length && a[i].isDigit()) i++
                while (j < b.length && b[j].isDigit()) j++
                val numA = a.substring(startA, i).trimStart('0')
                val numB = b.substring(startB, j).trimStart('0')
                if (numA.length != numB.length) return numA.length - numB.length
                val cmp = numA.compareTo(numB)
                if (cmp != 0) return cmp
            } else {
                if (a[i] != b[j]) return a[i].compareTo(b[j])
                i++
                j++
            }
        }
        return (a.length - i) - (b.length - j)
    }
}
